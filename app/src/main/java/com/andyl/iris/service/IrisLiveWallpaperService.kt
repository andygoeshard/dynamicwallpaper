package com.andyl.iris.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.domain.helper.CrashReporter
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import android.util.Xml
import android.view.SurfaceHolder
import org.xmlpull.v1.XmlPullParser
import java.io.File

class IrisLiveWallpaperService : WallpaperService() {

    private data class Target(val isVideo: Boolean, val path: String?)

    override fun onCreateEngine(): Engine = LiveVideoEngine()

    @android.annotation.SuppressLint("NewApi")
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private inner class LiveVideoEngine : Engine() {

        private var player: ExoPlayer? = null
        private var surfaceHolder: SurfaceHolder? = null
        private var lastTarget: Target? = null
        private var handler: Handler? = null
        private var targetObserver: android.os.FileObserver? = null
        private var isVisible = true
        private var consecutiveErrors = 0
        private var playbackErrorRetries = 0
        private var lastErrorTime = 0L
        private var loggedVideoDecoders = false

        // Tracks the last path whose playback failed so periodic refreshes can
        // retry it (e.g. a video that was still being copied when first read).
        private var failedVideoPath: String? = null
        private var failureAttempts = 0

        // Animated GIF/WEBP rendering state. AnimatedImageDrawable (API 28+)
        // handles GIF and animated WEBP; Movie is the legacy fallback.
        private var gifDrawable: android.graphics.drawable.AnimatedImageDrawable? = null
        private var gifMovie: android.graphics.Movie? = null
        private var gifStartedAtMs = 0L
        private var gifPlaying = false

        private val gifFrameRunnable = object : Runnable {
            override fun run() {
                if (!gifPlaying) return
                surfaceHolder?.let { drawGifFrame(it) }
                handler?.postDelayed(this, GIF_FRAME_INTERVAL_MS)
            }
        }

        private val refreshRunnable = object : Runnable {
            override fun run() {
                try {
                    val holder = surfaceHolder
                    if (holder != null && isVisible) render(holder)
                } catch (e: Exception) {
                    Log.e("LIVE_WALLPAPER", "refresh error", e)
                }
                handler?.postDelayed(this, REFRESH_INTERVAL_MS)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            handler = Handler(Looper.getMainLooper())
            startTargetObserver()
        }

        // The worker writes LiveTargetStore from the app process. Polling every
        // 30s made image<->video switches (weather/hour changes) feel broken,
        // so react to the file change immediately. FileObserver works across
        // processes and doesn't need the polling to be fast.
        @Suppress("DEPRECATION")
        private fun startTargetObserver() {
            if (targetObserver != null) return
            try {
                val events = android.os.FileObserver.CREATE or
                    android.os.FileObserver.MOVED_TO or
                    android.os.FileObserver.CLOSE_WRITE or
                    android.os.FileObserver.DELETE
                val observer = object : android.os.FileObserver(
                    this@IrisLiveWallpaperService.filesDir.absolutePath, events
                ) {
                    override fun onEvent(event: Int, path: String?) {
                        if (path == "live_target.txt") {
                            handler?.post {
                                if (!isVisible) return@post
                                val holder = surfaceHolder ?: return@post
                                try {
                                    render(holder)
                                } catch (e: Exception) {
                                    Log.e("LIVE_WALLPAPER", "observer render error", e)
                                }
                            }
                        }
                    }
                }
                observer.startWatching()
                targetObserver = observer
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "Could not watch live target file", e)
            }
        }

        private fun stopTargetObserver() {
            try {
                targetObserver?.stopWatching()
            } catch (_: Exception) {
            }
            targetObserver = null
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            Log.d("LIVE_WALLPAPER", "Surface created")
            surfaceHolder = holder
            render(holder, force = true)
            handler?.removeCallbacks(refreshRunnable)
            handler?.postDelayed(refreshRunnable, REFRESH_INTERVAL_MS)
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            render(holder, force = true)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            Log.d("LIVE_WALLPAPER", "Visibility: $visible")
            isVisible = visible
            try {
                val holder = surfaceHolder
                if (holder != null) {
                    if (visible) {
                        render(holder, force = true)
                    } else {
                        player?.let { it.playWhenReady = false }
                        pauseGif()
                    }
                }
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "visibility error", e)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            Log.d("LIVE_WALLPAPER", "Surface destroyed")
            surfaceHolder = null
            handler?.removeCallbacks(refreshRunnable)
            releasePlayer()
            stopGif()
        }

        override fun onDestroy() {
            Log.d("LIVE_WALLPAPER", "Engine onDestroy")
            stopTargetObserver()
            handler?.removeCallbacks(refreshRunnable)
            handler = null
            releasePlayer()
            stopGif()
            super.onDestroy()
        }

        // This service runs in its own process (:wallpaper) while the worker
        // writes prefs from the app process. SharedPreferences' in-memory cache
        // is per-process, so reading it here would return stale values forever.
        // Read the backing XML straight from disk to always see the latest target.
        private fun readLivePrefs(): Map<String, String> {
            return try {
                val file = File(this@IrisLiveWallpaperService.dataDir, "shared_prefs/user_preferences.xml")
                if (!file.exists()) return emptyMap()
                File(file.absolutePath).inputStream().use { fis ->
                    val parser = Xml.newPullParser()
                    parser.setInput(fis, "UTF-8")
                    val map = HashMap<String, String>()
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        if (event == XmlPullParser.START_TAG) {
                            when (parser.name) {
                                "string" -> {
                                    val name = parser.getAttributeValue(null, "name")
                                    event = parser.next()
                                    map[name] = parser.text ?: ""
                                }
                                "boolean" -> {
                                    val name = parser.getAttributeValue(null, "name")
                                    map[name] = parser.getAttributeValue(null, "value")
                                }
                            }
                        }
                        event = parser.next()
                    }
                    map
                }
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "readLivePrefs failed", e)
                emptyMap()
            }
        }

        private fun currentTarget(): Target {
            // Preferred source: dedicated cross-process file written by the
            // worker. Fall back to prefs for anything written before the file
            // mechanism existed (or directly via the video picker).
            val store = com.andyl.iris.domain.helper.LiveTargetStore.read(applicationContext)
            if (store != null) {
                return Target(isVideo = store.isVideo, path = store.path)
            }
            val prefs = readLivePrefs()
            val videoEnabled = prefs["live_video_enabled"] == "true"
            val videoPath = prefs["live_video_path"]
            if (videoEnabled && !videoPath.isNullOrBlank()) {
                return Target(isVideo = true, path = videoPath)
            }
            val staticPath = prefs["live_static_path"]
            if (!staticPath.isNullOrBlank()) {
                return Target(isVideo = false, path = staticPath)
            }
            return Target(isVideo = false, path = null)
        }

        private fun render(holder: SurfaceHolder, force: Boolean = false) {
            val target = currentTarget()
            if (!force && target == lastTarget) {
                // Safety net: if the video stopped while we're visible,
                // restart it (covers devices where completion/error
                // listeners don't fire reliably).
                val current = player
                if (target.isVideo && isVisible) {
                    if (current != null) {
                        if (current.playbackState == Player.STATE_ENDED) {
                            try {
                                current.seekTo(0)
                                current.playWhenReady = true
                            } catch (e: Exception) {
                                Log.e("LIVE_WALLPAPER", "restarting ended video failed", e)
                            }
                        } else if (!current.isPlaying && current.playbackState == Player.STATE_READY) {
                            Log.d("LIVE_WALLPAPER", "Video paused/stalled, resuming...")
                            try {
                                current.playWhenReady = true
                            } catch (e: Exception) {
                                Log.e("LIVE_WALLPAPER", "resuming stalled video failed", e)
                            }
                        }
                    } else if (current == null && !target.path.isNullOrEmpty() &&
                        target.path == failedVideoPath &&
                        failureAttempts < MAX_PLAYBACK_RETRIES
                    ) {
                        // Previous start attempt failed (missing/corrupt file,
                        // codec error...). Retry periodically instead of staying
                        // on the fallback frame forever.
                        failureAttempts++
                        Log.d("LIVE_WALLPAPER", "Retrying failed video ($failureAttempts/$MAX_PLAYBACK_RETRIES): ${target.path}")
                        startPlayback(holder, target.path!!)
                    }
                }
                return
            }

            Log.d("LIVE_WALLPAPER", "Target changed -> isVideo=${target.isVideo} path=${target.path}")
            lastTarget = target
            failedVideoPath = null
            failureAttempts = 0
            playbackErrorRetries = 0
            releasePlayer()
            stopGif()

            when {
                target.path == null -> drawGradient(holder)
                target.isVideo -> startPlayback(holder, target.path)
                else -> drawStaticPhoto(holder, target.path)
            }
        }

        private fun markPlaybackFailed(videoPath: String) {
            if (failedVideoPath != videoPath) {
                failedVideoPath = videoPath
                failureAttempts = 1
            } else {
                failureAttempts++
            }
        }

        // Animated images (GIF/animated WEBP) are not playable by MediaPlayer.
        // Users pick them through the same flows as videos, copies may be
        // renamed to .mp4, and MediaStore content URIs carry no extension, so
        // detect by extension AND magic bytes.
        private fun isAnimatedImage(path: String): Boolean {
            val lower = path.lowercase(java.util.Locale.ROOT)
            if (lower.endsWith(".gif") || lower.endsWith(".webp")) return true
            return try {
                // Chequear magic bytes: GIF8 para GIF, RIFF....WEBP para WEBP (animado o estático)
                // Necesitamos hasta 12 bytes para WEBP; leemos 12 y chequeamos ambos.
                val header = ByteArray(12)
                val read = if (path.startsWith("content://")) {
                    applicationContext.contentResolver.openInputStream(android.net.Uri.parse(path))?.use {
                        it.read(header)
                    } ?: return false
                } else {
                    java.io.FileInputStream(File(path.removePrefix("file://"))).use {
                        it.read(header)
                    }
                }
                if (read >= 6 && String(header, 0, 3, Charsets.US_ASCII) == "GIF" && String(header, 0, 4, Charsets.US_ASCII).startsWith("GIF8")) {
                    return true
                }
                if (read >= 12) {
                    val riff = String(header, 0, 4, Charsets.US_ASCII)
                    val webp = String(header, 8, 4, Charsets.US_ASCII)
                    if (riff == "RIFF" && webp == "WEBP") return true
                }
                false
            } catch (e: Exception) {
                false
            }
        }

        private fun startPlayback(holder: SurfaceHolder, videoPath: String) {
            try {
                if (isAnimatedImage(videoPath)) {
                    Log.d("LIVE_WALLPAPER", "Animated image detected, animating instead of playing video: $videoPath")
                    startGifAnimation(holder, videoPath)
                    return
                }

                val isContentUri = videoPath.startsWith("content://")
                if (!isContentUri) {
                    val videoFile = File(videoPath.removePrefix("file://"))
                    if (!videoFile.exists()) {
                        Log.e("LIVE_WALLPAPER", "Video file missing: $videoPath")
                        CrashReporter.notifyIssue(applicationContext, "VIDEO_PLAYBACK", "Video file missing: $videoPath")
                        markPlaybackFailed(videoPath)
                        drawGradient(holder)
                        return
                    }
                }

                val current = player
                if (current != null && lastTarget?.path == videoPath) {
                    // The surface may have been recreated (exit picker, redraw...).
                    // Re-attach the same player so the video keeps showing.
                    try {
                        current.setVideoSurface(holder.surface)
                        current.playWhenReady = true
                    } catch (e: Exception) {
                        Log.e("LIVE_WALLPAPER", "re-attach error", e)
                    }
                    return
                }
                releasePlayer()

                val mediaUri = if (isContentUri) {
                    Uri.parse(videoPath)
                } else {
                    Uri.fromFile(File(videoPath.removePrefix("file://")))
                }
                if (!loggedVideoDecoders) {
                    loggedVideoDecoders = true
                    val decoders = runCatching {
                        MediaCodecUtil.getDecoderInfos("video/avc", false, false)
                            .joinToString(", ") { "${it.name}${if (it.softwareOnly) "(sw)" else "(hw)"}" }
                    }.getOrDefault("?")
                    Log.d("LIVE_WALLPAPER", "Available AVC decoders: $decoders")
                }
                // Decoder fallback is disabled by default in Media3. On some
                // Samsung Exynos devices the primary hardware decoder throws
                // while configuring standard H.264 videos; enabling fallback
                // lets ExoPlayer try the next available decoder (e.g. software).
                val renderersFactory = DefaultRenderersFactory(applicationContext)
                    .setEnableDecoderFallback(true)
                val exoPlayer = ExoPlayer.Builder(applicationContext, renderersFactory).build()
                player = exoPlayer
                exoPlayer.setVideoSurface(holder.surface)
                exoPlayer.setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                exoPlayer.volume = 0f
                exoPlayer.repeatMode = Player.REPEAT_MODE_ALL
                // Live wallpapers should never play audio; disabling the track
                // also avoids unnecessary audio decoders/audio focus on devices
                // where a reel's audio track causes playback issues.
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                exoPlayer.addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        playbackErrorRetries = 0
                        Log.d("LIVE_WALLPAPER", "First frame rendered: $videoPath")
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        Log.d(
                            "LIVE_WALLPAPER",
                            "ExoPlayer state=${playbackStateName(playbackState)} path=$videoPath"
                        )
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(
                            "LIVE_WALLPAPER",
                            "ExoPlayer error ${error.errorCodeName} (${error.errorCode}) path=$videoPath: ${error.message}",
                            error
                        )
                        val decoders = runCatching {
                            MediaCodecUtil.getDecoderInfos("video/avc", false, false)
                                .joinToString(",") { "${it.name}${if (it.softwareOnly)":sw" else ":hw"}" }
                        }.getOrDefault("?")
                        CrashReporter.notifyIssue(
                            applicationContext,
                            "VIDEO_PLAYBACK",
                            "ExoPlayer error ${error.errorCodeName} (${error.errorCode}) path=$videoPath: ${error.message} | decoders=$decoders",
                            error
                        )
                        val now = SystemClock.elapsedRealtime()
                        val fastRepeat = (now - lastErrorTime) < 1500
                        lastErrorTime = now
                        if (fastRepeat) consecutiveErrors++ else consecutiveErrors = 1
                        playbackErrorRetries++
                        if (player === exoPlayer) player = null
                        try {
                            exoPlayer.release()
                        } catch (_: Exception) {
                        }
                        if (consecutiveErrors > 3 || playbackErrorRetries >= 3) {
                            markPlaybackFailed(videoPath)
                            handler?.post {
                                if (lastTarget?.path != videoPath) return@post
                                surfaceHolder?.let { drawVideoFrameFallback(it, videoPath) }
                            }
                        } else {
                            handler?.post {
                                if (lastTarget?.path != videoPath) return@post
                                surfaceHolder?.let { startPlayback(it, videoPath) }
                            }
                        }
                    }
                })
                exoPlayer.setMediaItem(MediaItem.fromUri(mediaUri))
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
                consecutiveErrors = 0
                failedVideoPath = null
                failureAttempts = 0
                Log.d("LIVE_WALLPAPER", "Playback started with ExoPlayer: $videoPath")
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "startPlayback error", e)
                CrashReporter.notifyIssue(
                    applicationContext,
                    "VIDEO_PLAYBACK",
                    "startPlayback exception for $videoPath: ${e.message}",
                    e
                )
                releasePlayer()
                markPlaybackFailed(videoPath)
                drawVideoFrameFallback(holder, videoPath)
            }
        }

        private fun playbackStateName(state: Int): String = when (state) {
            Player.STATE_IDLE -> "IDLE"
            Player.STATE_BUFFERING -> "BUFFERING"
            Player.STATE_READY -> "READY"
            Player.STATE_ENDED -> "ENDED"
            else -> state.toString()
        }

        private fun drawVideoFrameFallback(holder: SurfaceHolder, videoPath: String) {
            var retriever: MediaMetadataRetriever? = null
            try {
                retriever = MediaMetadataRetriever()
                if (videoPath.startsWith("content://")) {
                    retriever.setDataSource(applicationContext, android.net.Uri.parse(videoPath))
                } else {
                    retriever.setDataSource(videoPath.removePrefix("file://"))
                }
                val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0)
                if (frame != null) {
                    Log.i("LIVE_WALLPAPER", "Drawing static video frame fallback: $videoPath")
                    drawStaticBitmap(holder, frame)
                } else {
                    drawGradient(holder)
                }
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "Video frame fallback failed: $videoPath", e)
                drawGradient(holder)
            } finally {
                try { retriever?.release() } catch (_: Exception) {}
            }
        }

        private fun drawStaticPhoto(holder: SurfaceHolder, rawPath: String) {
            // Remote URLs (search results / remote packs) must be materialized
            // to a local file before BitmapFactory can touch them. Download on
            // a background thread and render from the cached local file; never
            // re-enter the download path for an already cached URL.
            var path = rawPath
            if (rawPath.startsWith("http://") || rawPath.startsWith("https://")) {
                val cached = remoteCacheFile(rawPath)
                    ?.takeIf { it.exists() && it.length() > 0L }
                    ?.absolutePath
                if (cached == null) {
                    drawGradient(holder)
                    if (remoteFetchInProgress.add(rawPath)) {
                        Thread {
                            try {
                                val local = materializeRemote(rawPath)
                                if (local != null) {
                                    handler?.post {
                                        if (!isVisible) return@post
                                        if (lastTarget?.path != rawPath) return@post
                                        surfaceHolder?.let { render(it, force = true) }
                                    }
                                } else {
                                    Log.e("LIVE_WALLPAPER", "Remote photo download failed: $rawPath")
                                }
                            } finally {
                                remoteFetchInProgress.remove(rawPath)
                            }
                        }.start()
                    }
                    return
                }
                path = cached
            }

            // Animated images get a real animation loop instead of a frozen
            // first frame. Check after materialization so remote GIFs work too.
            if (isAnimatedImage(path)) {
                Log.d("LIVE_WALLPAPER", "Animated image in static slot, animating: $path")
                startGifAnimation(holder, path)
                return
            }

            val bitmap = decodePhoto(path, holder.surfaceFrame.width(), holder.surfaceFrame.height())
            if (bitmap == null) {
                Log.e("LIVE_WALLPAPER", "Photo decode failed, drawing gradient: $path")
                drawGradient(holder)
                return
            }
            drawStaticBitmap(holder, bitmap)
        }

        private fun drawStaticBitmap(holder: SurfaceHolder, bitmap: Bitmap) {
            try {
                val canvas = holder.lockCanvas()
                if (canvas == null) {
                    bitmap.recycle()
                    return
                }
                val w = canvas.width.toFloat()
                val h = canvas.height.toFloat()
                val scale = maxOf(w / bitmap.width, h / bitmap.height)
                val dw = bitmap.width * scale
                val dh = bitmap.height * scale
                val left = (w - dw) / 2f
                val top = (h - dh) / 2f
                val paint = Paint().apply {
                    isAntiAlias = true
                    isFilterBitmap = true
                }
                canvas.drawBitmap(bitmap, null, RectF(left, top, left + dw, top + dh), paint)
                holder.unlockCanvasAndPost(canvas)
                bitmap.recycle()
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "drawStaticPhoto error", e)
                bitmap.recycle()
                drawGradient(holder)
            }
        }

        private fun decodePhoto(path: String, reqW: Int, reqH: Int): Bitmap? {
            return try {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (path.startsWith("content://")) {
                    this@IrisLiveWallpaperService.contentResolver.openInputStream(android.net.Uri.parse(path))?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    }
                } else {
                    val file = File(path.removePrefix("file://"))
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath, options) else null
                }
                if (options.outWidth <= 0 || options.outHeight <= 0) return null

                var inSampleSize = 1
                if (reqW > 0 && reqH > 0) {
                    while (options.outWidth / (inSampleSize * 2) >= reqW &&
                        options.outHeight / (inSampleSize * 2) >= reqH
                    ) {
                        inSampleSize *= 2
                    }
                }
                val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }

                if (path.startsWith("content://")) {
                    this@IrisLiveWallpaperService.contentResolver.openInputStream(android.net.Uri.parse(path))?.use {
                        BitmapFactory.decodeStream(it, null, decodeOptions)
                    }
                } else {
                    val file = File(path.removePrefix("file://"))
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath, decodeOptions) else null
                }
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "decodePhoto failed", e)
                null
            }
        }

        private fun drawGradient(holder: SurfaceHolder) {
            try {
                val canvas = holder.lockCanvas() ?: return
                canvas.drawColor(Color.rgb(15, 18, 26))
                val paint = Paint()
                paint.shader = android.graphics.LinearGradient(
                    0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(),
                    Color.rgb(46, 34, 84), Color.rgb(15, 18, 26),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
                holder.unlockCanvasAndPost(canvas)
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "drawGradient error", e)
            }
        }

        private fun releasePlayer() {
            try {
                player?.let {
                    it.clearVideoSurface()
                    it.release()
                }
            } catch (_: Exception) {
            }
            player = null
        }

        // ---- Animated image (GIF / animated WEBP) rendering ----

        private fun startGifAnimation(holder: SurfaceHolder, path: String) {
            stopGif()
            try {
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    val source = if (path.startsWith("content://")) {
                        android.graphics.ImageDecoder.createSource(
                            applicationContext.contentResolver,
                            android.net.Uri.parse(path)
                        )
                    } else {
                        val file = File(path.removePrefix("file://"))
                        if (!file.exists()) {
                            Log.e("LIVE_WALLPAPER", "Animated image missing: $path")
                            CrashReporter.notifyIssue(applicationContext, "GIF_PLAYBACK", "Animated image missing: $path")
                            markPlaybackFailed(path)
                            drawGradient(holder)
                            return
                        }
                        android.graphics.ImageDecoder.createSource(file)
                    }
                    val frame = holder.surfaceFrame
                    val drawable = android.graphics.ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                        // Downscale huge sources to roughly the surface size.
                        if (frame.width() > 0 && frame.height() > 0 &&
                            info.size.width > frame.width() * 2 && info.size.height > frame.height() * 2
                        ) {
                            decoder.setTargetSampleSize(2)
                        }
                    }
                    if (drawable is android.graphics.drawable.AnimatedImageDrawable) {
                        gifDrawable = drawable
                    } else {
                        // Not actually animated (static WEBP, single-frame GIF):
                        // show the frame instead of failing.
                        Log.d("LIVE_WALLPAPER", "Static image in animated slot: $path")
                        val bmp = (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                        if (bmp != null) {
                            drawStaticBitmap(holder, bmp)
                        } else {
                            markPlaybackFailed(path)
                            drawGradient(holder)
                        }
                        return
                    }
                } else {
                    val stream = if (path.startsWith("content://")) {
                        applicationContext.contentResolver.openInputStream(android.net.Uri.parse(path))
                    } else {
                        val file = File(path.removePrefix("file://"))
                        if (!file.exists()) {
                            Log.e("LIVE_WALLPAPER", "Animated image missing: $path")
                            CrashReporter.notifyIssue(applicationContext, "GIF_PLAYBACK", "Animated image missing: $path")
                            markPlaybackFailed(path)
                            drawGradient(holder)
                            return
                        }
                        file.inputStream()
                    }
                    gifMovie = stream?.use { android.graphics.Movie.decodeStream(it) }
                    if (gifMovie == null || gifMovie?.duration() == 0) {
                        // Movie only handles GIFs; for anything else (WEBP...)
                        // fall back to the first frame.
                        Log.d("LIVE_WALLPAPER", "Movie decode failed, trying first frame: $path")
                        val bmp = decodePhoto(path, holder.surfaceFrame.width(), holder.surfaceFrame.height())
                        if (bmp != null) {
                            drawStaticBitmap(holder, bmp)
                        } else {
                            markPlaybackFailed(path)
                            drawGradient(holder)
                        }
                        return
                    }
                }
                failedVideoPath = null
                failureAttempts = 0
                gifStartedAtMs = SystemClock.elapsedRealtime()
                gifPlaying = true
                handler?.post(gifFrameRunnable)
                Log.d("LIVE_WALLPAPER", "Gif animation started: $path")
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "startGifAnimation error", e)
                CrashReporter.notifyIssue(
                    applicationContext,
                    "GIF_PLAYBACK",
                    "startGifAnimation failed for $path: ${e.message}",
                    e
                )
                markPlaybackFailed(path)
                drawGradient(holder)
            }
        }

        private fun drawGifFrame(holder: SurfaceHolder) {
            try {
                val canvas = holder.lockCanvas() ?: return
                val w = canvas.width.toFloat()
                val h = canvas.height.toFloat()

                val drawable = gifDrawable
                val movie = gifMovie
                when {
                    drawable != null -> {
                        if (android.os.Build.VERSION.SDK_INT >= 28 && !drawable.isRunning) drawable.start()
                        val iw = drawable.intrinsicWidth
                        val ih = drawable.intrinsicHeight
                        if (iw > 0 && ih > 0) {
                            val scale = maxOf(w / iw, h / ih)
                            val dw = iw * scale
                            val dh = ih * scale
                            val left = (w - dw) / 2f
                            val top = (h - dh) / 2f
                            drawable.setBounds(left.toInt(), top.toInt(), (left + dw).toInt(), (top + dh).toInt())
                        }
                        drawable.draw(canvas)
                    }
                    movie != null -> {
                        val duration = maxOf(movie.duration(), 1)
                        movie.setTime(((SystemClock.elapsedRealtime() - gifStartedAtMs) % duration).toInt())
                        val mw = movie.width().toFloat()
                        val mh = movie.height().toFloat()
                        val scale = maxOf(w / mw, h / mh)
                        canvas.save()
                        canvas.scale(scale, scale)
                        movie.draw(canvas, (w / scale - mw) / 2f, (h / scale - mh) / 2f, null)
                        canvas.restore()
                    }
                    else -> {
                        holder.unlockCanvasAndPost(canvas)
                        return
                    }
                }
                holder.unlockCanvasAndPost(canvas)
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "drawGifFrame error", e)
            }
        }

        private fun pauseGif() {
            gifPlaying = false
            handler?.removeCallbacks(gifFrameRunnable)
        }

        private fun stopGif() {
            pauseGif()
            try {
                gifDrawable?.stop()
            } catch (_: Exception) {
            }
            gifDrawable = null
            gifMovie = null
        }

        // ---- Remote materialization ----

        private fun remoteCacheFile(url: String): File? {
            // Validate https to avoid SSRF via crafted pack URLs.
            if (!url.startsWith("https://")) return null
            val cacheDir = File(applicationContext.filesDir, "remote_cache").apply { mkdirs() }
            val hash = java.security.MessageDigest.getInstance("MD5")
                .digest(url.toByteArray())
                .joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
            val ext = url.substringBefore('#').substringBefore('?').substringAfterLast('.', "").take(4)
            return File(cacheDir, "$hash.${ext.ifEmpty { "jpg" }}")
        }

        private fun materializeRemote(url: String): String? {
            val out = remoteCacheFile(url) ?: run {
                Log.w("LIVE_WALLPAPER", "materializeRemote blocked non-https: $url")
                return null
            }
            return try {
                if (!out.exists() || out.length() == 0L) {
                    var connection: java.net.HttpURLConnection? = null
                    val tmp = File(out.parentFile, "${out.name}.part")
                    try {
                        if (tmp.exists()) tmp.delete()
                        connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                        connection.connectTimeout = 15_000
                        connection.readTimeout = 30_000
                        connection.instanceFollowRedirects = true
                        connection.inputStream.use { input ->
                            tmp.outputStream().use { o -> input.copyTo(o) }
                        }
                        if (tmp.length() == 0L) {
                            tmp.delete()
                            return null
                        }
                        if (out.exists()) out.delete()
                        if (!tmp.renameTo(out)) {
                            tmp.delete()
                            return null
                        }
                    } catch (e: Exception) {
                        tmp.delete()
                        throw e
                    } finally {
                        connection?.disconnect()
                    }
                }
                out.absolutePath
            } catch (e: Exception) {
                Log.e("LIVE_WALLPAPER", "materializeRemote failed", e)
                CrashReporter.notifyIssue(
                    applicationContext,
                    "REMOTE_IMAGE",
                    "materializeRemote failed for $url: ${e.message}",
                    e
                )
                null
            }
        }
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 30_000L
        private const val MAX_PLAYBACK_RETRIES = 10
        private const val GIF_FRAME_INTERVAL_MS = 33L
        private val remoteFetchInProgress = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    }
}