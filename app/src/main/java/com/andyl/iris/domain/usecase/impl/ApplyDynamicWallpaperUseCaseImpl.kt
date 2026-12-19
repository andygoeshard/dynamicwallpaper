package com.andyl.iris.domain.usecase.impl

import android.content.Context
import android.os.BatteryManager
import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.domain.helper.LiveTarget
import com.andyl.iris.domain.helper.LiveTargetStore
import com.andyl.iris.domain.helper.CrashReporter
import com.andyl.iris.domain.helper.VideoStorage
import com.andyl.iris.domain.helper.isIrisLiveWallpaperActive
import com.andyl.iris.domain.helper.isAnimatedOrVideo
import com.andyl.iris.domain.helper.LiveWallpaperNotifier
import com.andyl.iris.domain.helper.isVideoMedia
import com.andyl.iris.domain.repository.LocationRepository
import com.andyl.iris.domain.repository.PremiumRepository
import com.andyl.iris.domain.repository.UserPreferencesRepository
import com.andyl.iris.domain.repository.WallpaperRepository
import com.andyl.iris.domain.repository.WeatherRepository
import com.andyl.iris.domain.usecase.contract.ApplyDynamicWallpaperUseCase
import com.andyl.iris.domain.usecase.contract.DetectTimeOfDayUseCase
import com.andyl.iris.domain.usecase.contract.ResolveWallpaperUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

class ApplyDynamicWallpaperUseCaseImpl(
    private val locationRepository: LocationRepository,
    private val weatherRepository: WeatherRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val detectTimeOfDayUseCase: DetectTimeOfDayUseCase,
    private val resolveWallpaperUseCase: ResolveWallpaperUseCase,
    private val wallpaperRepository: WallpaperRepository,
    private val premiumRepository: PremiumRepository,
    private val context: Context,
) : ApplyDynamicWallpaperUseCase {

    private val mutex = Mutex()

    // Rules can reference videos as: a plain local path (already copied by the
    // UI), a content:// URI (document/MediaStore picker), an https URL (remote
    // pack) or a file:// URI. Normalize everything to a playable local path so
    // IrisLiveWallpaperService can actually render it. Returns null when the
    // video could not be materialized locally.
    private fun stableHash(value: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }.take(24)
    }

    private suspend fun ensureLocalVideo(rawUri: String): String? {
        return try {
            when {
                rawUri.startsWith("file://") -> rawUri.removePrefix("file://")
                    .takeIf { java.io.File(it).let { f -> f.exists() && f.length() > 0L } }
                rawUri.startsWith("/") -> rawUri
                    .takeIf { java.io.File(it).let { f -> f.exists() && f.length() > 0L } }
                else -> {
                    val dir = java.io.File(context.filesDir, "live_video").apply { mkdirs() }
                    // Keep the original extension (gifs picked as "videos"
                    // would otherwise be misnamed .mp4).
                    val ext = if (rawUri.startsWith("content://")) {
                        try {
                            context.contentResolver.query(
                                android.net.Uri.parse(rawUri),
                                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
                            )?.use { c ->
                                if (c.moveToFirst()) {
                                    c.getString(0)?.substringAfterLast('.', "")?.lowercase(java.util.Locale.ROOT)?.take(5)
                                } else null
                            }
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        rawUri.substringBefore('#').substringBefore('?').substringAfterLast('.', "").take(5)
                    }
                    // Stable file name per source. With a timestamped name every
                    // periodic update created a brand-new copy of the video
                    // (hundreds of MB per day accumulating for 14 days) and
                    // forced the live wallpaper to restart playback every hour.
                    val out = java.io.File(dir, "rule_${stableHash(rawUri)}.${ext?.ifEmpty { null } ?: "mp4"}")
                    cleanupOldLiveVideos(dir, keepBesidesActive = out.absolutePath)
                    if (out.exists() && out.length() > 0L) {
                        Log.d("IRIS_WORKER", "♻️ Reusing local video copy: ${out.absolutePath}")
                        return out.absolutePath
                    }
                    val tmp = java.io.File(dir, "${out.name}.part")
                    if (tmp.exists()) tmp.delete()
                    val input = if (rawUri.startsWith("content://")) {
                        context.contentResolver.openInputStream(android.net.Uri.parse(rawUri))
                    } else {
                        // Limit remote video size to 100MB and enforce https
                        if (!rawUri.startsWith("https://")) {
                            Log.w("IRIS_WORKER", "Blocked non-https video: $rawUri")
                            null
                        } else {
                            val connection = java.net.URL(rawUri).openConnection() as java.net.HttpURLConnection
                            connection.connectTimeout = 15_000
                            connection.readTimeout = 30_000
                            val len = connection.contentLengthLong
                            if (len > 100L * 1024 * 1024) {
                                Log.w("IRIS_WORKER", "Video too large ($len bytes), aborting: $rawUri")
                                connection.disconnect()
                                null
                            } else {
                                connection.inputStream
                            }
                        }
                    }
                    if (input == null) return null
                    // Cap copy to 100MB max. Write to a temp file first so a
                    // cancelled/failed copy never leaves a corrupt video
                    // pretending to be valid.
                    val maxBytes = 100L * 1024 * 1024
                    var copied: Long = 0
                    input.use { stream ->
                        tmp.outputStream().use { o ->
                            val buffer = ByteArray(8192)
                            var read: Int
                            while (stream.read(buffer).also { read = it } != -1) {
                                copied += read
                                if (copied > maxBytes) {
                                    Log.w("IRIS_WORKER", "Video exceeded 100MB cap, truncating")
                                    break
                                }
                                o.write(buffer, 0, read)
                            }
                        }
                    }
                    if (tmp.length() == 0L) {
                        tmp.delete()
                        null
                    } else {
                        if (out.exists()) out.delete()
                        if (tmp.renameTo(out)) {
                            out.absolutePath
                        } else {
                            Log.e("IRIS_WORKER", "Could not move video copy into place")
                            tmp.delete()
                            null
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("IRIS_WORKER", "ensureLocalVideo failed", e)
            null
        }
    }

    // Worker-managed copies (rule_* and *.part) can be deleted once stale: the
    // original source (content URI / URL) is still available and will be
    // copied again if the rule is used later.
    //
    // NEVER delete custom_*/local_* files: those are copies made when the user
    // picked a video/GIF from the gallery, and wallpaper rules store that
    // internal path. Deleting them after 14 days left rules pointing to a
    // missing file, so the video simply stopped appearing when its weather/time
    // slot came around again.
    private suspend fun cleanupOldLiveVideos(dir: java.io.File, keepBesidesActive: String? = null) {
        try {
            val now = System.currentTimeMillis()
            val activeVideo = preferencesRepository.getLiveVideoPath()
            dir.listFiles()?.forEach { f ->
                val workerManaged = f.name.startsWith("rule_") || f.name.endsWith(".part")
                if (!workerManaged) return@forEach
                val stale = (now - f.lastModified()) > MAX_VIDEO_AGE_MS
                if (stale && f.absolutePath != activeVideo && f.absolutePath != keepBesidesActive) {
                    f.delete()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("IRIS_WORKER", "cleanupOldLiveVideos failed", e)
        }
    }

    private fun isLiveWallpaperActive(): Boolean = isIrisLiveWallpaperActive(context)

    private suspend fun isBatteryLow(): Boolean {
        val threshold = preferencesRepository.getBatterySaverThreshold()
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            ?: return false
        val level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return level >= 0 && level < threshold
    }

    private suspend fun cleanupStoredVideos() {
        try {
            val referenced = preferencesRepository.getReferencedMediaPaths()
            val keep = buildSet {
                preferencesRepository.getLiveVideoPath()?.let { add(it) }
                LiveTargetStore.read(context)?.path?.let { add(it) }
                preferencesRepository.getLastAppliedWallpaper()?.let { add(it) }
            }
            VideoStorage.cleanupUnreferenced(
                context,
                referencedPaths = referenced,
                keepPaths = keep,
                maxAgeMs = VideoStorage.MAX_AGE_UNREFERENCED_MS
            )
            VideoStorage.cleanupUnreferencedImages(
                context,
                referencedPaths = referenced,
                keepPaths = keep,
                maxAgeMs = VideoStorage.MAX_AGE_UNREFERENCED_MS
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("IRIS_WORKER", "cleanupStoredVideos failed: ${e.message}")
        }
    }

    private suspend fun isManualVideoActive(): Boolean {
        if (!preferencesRepository.getLiveVideoManual()) return false
        val store = LiveTargetStore.read(context)
        if (store != null && !store.isVideo) return false
        if (!preferencesRepository.getLiveVideoEnabled()) return false
        val path = store?.path ?: preferencesRepository.getLiveVideoPath() ?: return false
        val file = java.io.File(path)
        return file.exists() && file.length() > 0L
    }

    override suspend operator fun invoke(
        packId: String?,
        respectManualVideo: Boolean,
        fixedTimeOverride: String?
    ) {
        // Wait instead of skipping: a scheduled update and a manual change
        // must not be dropped or interleaved.
        mutex.lock()
        try {
            if (!respectManualVideo) {
                // A UI/rule-driven apply means dynamic mode is in charge again.
                preferencesRepository.setLiveVideoManual(false)
            } else {
                // Scheduled worker: opportunistically remove old unreferenced copies.
                cleanupStoredVideos()
            }
            Log.d("IRIS_WORKER", "🚀 Starting ApplyDynamicWallpaper process...")
            preferencesRepository.refreshFeaturedPacks()

            var effectivePackId = packId
            var geofencePackId: String? = null
            try {
                val places = preferencesRepository.getPlaces()
                if (places.isNotEmpty()) {
                    val loc = locationRepository.getCurrentLocation()
                    // Priority: place with the smallest radius among those that match
                    // (inside a normal zone, or outside an inverted zone).
                    val matched = places.filter { place ->
                        val inside = place.contains(loc.latitude, loc.longitude)
                        if (place.invert) !inside else inside
                    }
                    val place = matched.minByOrNull { it.radiusMeters }
                    if (place != null && place.packId != null) {
                        Log.d("IRIS_WORKER", "📍 Geofence hit: '${place.name}' -> pack ${place.packId}" +
                            " | invert=${place.invert} radius=${place.radiusMeters}")
                        geofencePackId = place.packId
                        effectivePackId = place.packId
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("IRIS_WORKER", "Geofence resolution failed: ${e.message}")
            }

            // Fixed-time alarms carry the pack that owns the rule. If that
            // pack is not active (and no geofence overrides it), do nothing:
            // alarms from non-active packs must not change the wallpaper.
            if (fixedTimeOverride != null && geofencePackId == null && packId != null) {
                val activePackId = preferencesRepository.getActivePackId()
                if (packId != activePackId) {
                    Log.d(
                        "IRIS_WORKER",
                        "⏭️ Fixed alarm belongs to non-active pack ($packId, active=$activePackId); skipping"
                    )
                    return
                }
            }

            val isVideoConfig = effectivePackId?.startsWith("video_") == true

            if (!isVideoConfig) {
            val config = preferencesRepository.getWallpaperConfig(effectivePackId)

            if (respectManualVideo && preferencesRepository.getLiveVideoManual() && !isManualVideoActive()) {
                // Stale flag (the manual video was removed/replaced): resume updates.
                preferencesRepository.setLiveVideoManual(false)
            }

            // OPTIMIZATION: Check for weather-independent rules FIRST
            val now = java.time.LocalDateTime.now()
            val timeKey = fixedTimeOverride
                ?: String.format(java.util.Locale.ROOT, "%02d:%02d", now.hour, now.minute)
            val dayName = now.dayOfWeek.name.lowercase(java.util.Locale.ROOT)
            
            val hasFixedTime = config.fixedTimeRules.containsKey(timeKey) || 
                              config.fixedTimeRules.containsKey("$timeKey-1") || 
                              config.fixedTimeRules.containsKey("$timeKey-2")
            
            val hasDailyMatch = config.dailyRules.containsKey(dayName) || 
                               config.dailyRules.containsKey("$dayName-1") || 
                               config.dailyRules.containsKey("$dayName-2")

            val batterySaver = preferencesRepository.getBatterySaverEnabled()
            if (batterySaver && !hasFixedTime && !hasDailyMatch && isBatteryLow()) {
                Log.d("IRIS_WORKER", "🔋 Battery saver active + low battery: skipping weather-based update to save power.")
                return
            }

            val temperatureRulesEnabled = premiumRepository.isTemperatureRulesEnabled()
            var detectedWeather: com.andyl.iris.domain.model.Weather? = null
            var currentSunrise: String? = null
            var currentSunset: String? = null
            var currentTemperature: Double? = null

            // Only fetch weather if we DON'T have an overriding fixed/daily rule
            // OR if weather/temperature is actually used in this pack.
            // Temperature rules need the temperature even when all weather
            // conditions are disabled.
            if (!hasFixedTime && !hasDailyMatch &&
                (config.enabledWeathers.isNotEmpty() ||
                    (temperatureRulesEnabled && config.temperatureRules.isNotEmpty()))
            ) {
                try {
                    Log.d("IRIS_WORKER", "1. Fetching location for weather-based update...")
                    val location = locationRepository.getCurrentLocation()
                    val weatherInfo = weatherRepository.getCurrentWeather(location)
                    
                    currentSunrise = weatherInfo.sunrise
                    currentSunset = weatherInfo.sunset
                    detectedWeather = weatherInfo.weather
                    currentTemperature = if (temperatureRulesEnabled) weatherInfo.temperature else null
                    
                    Log.d("IRIS_WORKER", "✅ Weather detected: $detectedWeather")
                    preferencesRepository.saveLastWeather(detectedWeather)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("IRIS_WORKER", "❌ Weather fetch failed: ${e.message}")
                }
            } else {
                Log.d("IRIS_WORKER", "⏩ Skipping weather fetch (Fixed: $hasFixedTime, Daily: $hasDailyMatch, Enabled: ${config.enabledWeathers.size})")
            }

            // If the network is unavailable, reuse the last successfully
            // fetched weather so weather-specific rules (including videos/GIFs)
            // can still win instead of silently falling back to another
            // weather group.
            if (detectedWeather == null) {
                val cachedWeather = preferencesRepository.getLastWeather()
                if (cachedWeather != null && config.enabledWeathers.contains(cachedWeather)) {
                    detectedWeather = cachedWeather
                    Log.d("IRIS_WORKER", "🌤️ Using cached weather: $cachedWeather")
                }
            }

            val timeOfDay = detectTimeOfDayUseCase(currentSunrise, currentSunset)
            val finalWeather = if (detectedWeather != null && config.enabledWeathers.contains(detectedWeather)) {
                detectedWeather
            } else null

            val configuredRulesSummary = buildList {
                config.rules.forEach { rule ->
                    if (rule.wallpaperId.value.isNotBlank()) {
                        add("W:${rule.weather.queryTerm}/${rule.timeOfDay.name}/t${rule.target}=${rule.wallpaperId.value}")
                    }
                }
                config.dailyRules.forEach { (key, value) ->
                    if (value.isNotBlank()) add("D:$key=$value")
                }
                config.fixedTimeRules.forEach { (key, value) ->
                    if (value.isNotBlank()) add("F:$key=$value")
                }
                config.temperatureRules.forEach { (key, value) ->
                    if (value.isNotBlank()) add("T:$key=$value")
                }
            }.joinToString(" | ")
            Log.d(
                "IRIS_WORKER",
                "📋 weather=$finalWeather time=$timeOfDay enabled=${config.enabledWeathers} " +
                    "fixedNow=$hasFixedTime dailyNow=$hasDailyMatch"
            )
            Log.d("IRIS_WORKER", "📋 Configured rules: ${configuredRulesSummary.ifBlank { "none" }}")

            preferencesRepository.saveLastUpdateTime(System.currentTimeMillis())

            val rulesToApply = resolveWallpaperUseCase(
                finalWeather, timeOfDay, config,
                if (temperatureRulesEnabled) currentTemperature else null,
                fixedTimeOverride
            )
            Log.d("IRIS_WORKER", "4. Rules to apply: ${rulesToApply.size}")

            // A manually picked video should not be replaced by image-only
            // weather/time updates, but a scheduled video/GIF rule must still
            // be able to take over.
            if (respectManualVideo && isManualVideoActive()) {
                val scheduledAnimation = rulesToApply.any { rule ->
                    rule.wallpaperId.value.isNotEmpty() && (
                        isVideoMedia(context, rule.wallpaperId.value) ||
                            isAnimatedOrVideo(context, rule.wallpaperId.value)
                        )
                }
                if (!scheduledAnimation) {
                    Log.d("IRIS_WORKER", "🎬 Keeping manually picked video; update has no video/GIF rule")
                    return
                }
                Log.d("IRIS_WORKER", "🎬 Scheduled video/GIF rule wins over manual video")
                preferencesRepository.setLiveVideoManual(false)
            }

            if (rulesToApply.isNotEmpty()) {
                val activeVideoPath = preferencesRepository.getLiveVideoPath()
                var appliedSystemUri: String? = null
                var homeIsVideo = false
                var needsLiveActivation = false
                val liveWallpaperActive = isLiveWallpaperActive()
                Log.d(
                    "IRIS_WORKER",
                    "🎯 liveActive=$liveWallpaperActive manual=${preferencesRepository.getLiveVideoManual()} " +
                        "weather=$finalWeather time=$timeOfDay rules=" +
                        rulesToApply.joinToString { "target=${it.target}:${it.wallpaperId.value}" }
                )
                CrashReporter.setKey("iris_live_active", liveWallpaperActive.toString())
                CrashReporter.setKey(
                    "iris_rules",
                    rulesToApply.joinToString(",") { "t${it.target}:${it.wallpaperId.value}" }
                )

                // The live wallpaper can only display one item at a time. When
                // several rules resolve at once (home + lock, or a fallback
                // group) picking the last one in iteration order made videos
                // and photos overwrite each other depending on ordering.
                // Choose a single deterministic rule for the live surface:
                // "both" > home > lock.
                val liveRule = if (liveWallpaperActive) {
                    rulesToApply.firstOrNull { it.target == 3 }
                        ?: rulesToApply.firstOrNull { it.target == 1 }
                        ?: rulesToApply.firstOrNull { it.target == 2 }
                        ?: rulesToApply.firstOrNull()
                } else null

                rulesToApply.forEach { rule ->
                    if (liveWallpaperActive && liveRule != null && rule != liveRule) {
                        Log.d(
                            "IRIS_WORKER",
                            "⏭️ Skipping rule target=${rule.target} for live surface; winner is target=${liveRule.target}"
                        )
                        return@forEach
                    }
                    if (rule.wallpaperId.value.isNotEmpty()) {
                        val uri = rule.wallpaperId.value
                        val isVideo = isVideoMedia(context, uri)
                        val isAnimated = !isVideo && isAnimatedOrVideo(context, uri)
                        when {
                            isVideo -> {
                                val videoPath = ensureLocalVideo(uri)
                                if (videoPath == null) {
                                    Log.e("IRIS_WORKER", "⚠️ Video rule could not be materialized, skipping: $uri")
                                    CrashReporter.setKey("iris_video_last_stage", "materialize_failed")
                                    CrashReporter.notifyIssue(
                                        context,
                                        "VIDEO_APPLY",
                                        "Could not materialize video rule uri=$uri pack=${effectivePackId ?: "active"} liveActive=$liveWallpaperActive"
                                    )
                                    return@forEach
                                }
                                CrashReporter.setKey("iris_video_last_stage", "materialized")
                                CrashReporter.setKey("iris_video_last_rule", uri)
                                Log.d("IRIS_WORKER", "🎬 Video rule active, switching live video to $videoPath")
                                preferencesRepository.setLiveVideoPath(videoPath)
                                preferencesRepository.setLiveVideoEnabled(true)
                                preferencesRepository.setLiveStaticPath(null)
                                LiveTargetStore.write(context, LiveTarget(isVideo = true, path = videoPath))
                                CrashReporter.setKey("iris_video_last_path", videoPath)
                                CrashReporter.setKey("iris_video_last_stage", "store_written")
                                val stored = LiveTargetStore.read(context)
                                if (stored?.isVideo != true || stored.path != videoPath || !java.io.File(videoPath).exists()) {
                                    Log.e("IRIS_WORKER", "⚠️ Live target mismatch after video rule: stored=$stored")
                                    CrashReporter.notifyIssue(
                                        context,
                                        "VIDEO_APPLY",
                                        "LiveTargetStore mismatch after video rule uri=$uri local=$videoPath stored=$stored"
                                    )
                                }
                                if (!liveWallpaperActive) {
                                    CrashReporter.notifyIssue(
                                        context,
                                        "VIDEO_LIVE",
                                        "Video rule applied but Iris is not the live wallpaper. uri=$uri local=$videoPath"
                                    )
                                    if (respectManualVideo) needsLiveActivation = true
                                }
                                if ((liveWallpaperActive || rule.target != 2) && appliedSystemUri == null) {
                                    appliedSystemUri = videoPath
                                    homeIsVideo = true
                                }
                            }
                            isAnimated -> {
                                // Copy GIF/WebP to internal storage so the live
                                // service can read it without relying on content
                                // URI permissions in another process.
                                val local = ensureLocalVideo(uri)
                                if (local == null) {
                                    Log.e("IRIS_WORKER", "⚠️ Animated image could not be materialized, skipping: $uri")
                                    CrashReporter.setKey("iris_animated_last_stage", "materialize_failed")
                                    CrashReporter.notifyIssue(
                                        context,
                                        "GIF_APPLY",
                                        "Could not materialize animated rule uri=$uri pack=${effectivePackId ?: "active"} liveActive=$liveWallpaperActive"
                                    )
                                    return@forEach
                                }
                                CrashReporter.setKey("iris_animated_last_stage", "materialized")
                                CrashReporter.setKey("iris_animated_last_rule", uri)
                                CrashReporter.setKey("iris_animated_last_path", local)
                                Log.d("IRIS_WORKER", "🖼️ Animated rule active -> $local (liveActive=$liveWallpaperActive)")
                                if (liveWallpaperActive) {
                                    preferencesRepository.setLiveStaticPath(local)
                                    preferencesRepository.setLiveVideoEnabled(false)
                                    preferencesRepository.setLiveVideoPath(null)
                                    LiveTargetStore.write(context, LiveTarget(isVideo = false, path = local))
                                    CrashReporter.setKey("iris_animated_last_stage", "store_written")
                                    val stored = LiveTargetStore.read(context)
                                    if (stored == null || stored.isVideo || stored.path != local || !java.io.File(local).exists()) {
                                        CrashReporter.notifyIssue(
                                            context,
                                            "GIF_APPLY",
                                            "LiveTargetStore mismatch after animated rule uri=$uri local=$local stored=$stored"
                                        )
                                    }
                                    if (appliedSystemUri == null) appliedSystemUri = local
                                } else {
                                    CrashReporter.notifyIssue(
                                        context,
                                        "GIF_LIVE",
                                        "Animated rule resolved but Iris is not the live wallpaper. uri=$uri local=$local"
                                    )
                                    if (respectManualVideo) needsLiveActivation = true
                                    val resolved = wallpaperRepository.applyWallpaper(
                                        wallpaperId = com.andyl.iris.domain.model.WallpaperId(local),
                                        scaleMode = rule.scaleMode,
                                        target = rule.target,
                                        cropX = rule.cropX,
                                        cropY = rule.cropY,
                                        cropScale = rule.cropScale
                                    ).getOrNull()
                                    if (!resolved.isNullOrEmpty()) {
                                        LiveTargetStore.write(context, LiveTarget(isVideo = false, path = resolved))
                                    }
                                    if (appliedSystemUri == null && !resolved.isNullOrEmpty()) {
                                        appliedSystemUri = resolved
                                    }
                                }
                            }
                            liveWallpaperActive -> {
                                // The live wallpaper service is the active wallpaper.
                                // Applying a static bitmap via WallpaperManager would
                                // replace the live wallpaper and kill the video.
                                // Instead, hand the photo to the service so it paints
                                // it as a static frame.
                                val resolved = wallpaperRepository.resolvePhotoPath(rule.wallpaperId).getOrNull()
                                Log.d("IRIS_WORKER", "🖼️ Live wallpaper active, routing photo to service: $resolved")
                                if (!resolved.isNullOrEmpty()) {
                                    preferencesRepository.setLiveStaticPath(resolved)
                                    preferencesRepository.setLiveVideoEnabled(false)
                                    preferencesRepository.setLiveVideoPath(null)
                                    LiveTargetStore.write(context, LiveTarget(isVideo = false, path = resolved))
                                    if (appliedSystemUri == null) {
                                        appliedSystemUri = resolved
                                    }
                                }
                            }
                            else -> {
                                val resolved = wallpaperRepository.applyWallpaper(
                                    wallpaperId = rule.wallpaperId,
                                    scaleMode = rule.scaleMode,
                                    target = rule.target,
                                    cropX = rule.cropX,
                                    cropY = rule.cropY,
                                    cropScale = rule.cropScale
                                ).getOrNull()
                                if (resolved == null) {
                                    CrashReporter.setKey("iris_media_failed_uri", uri)
                                    CrashReporter.notifyIssue(
                                        context,
                                        "MEDIA_APPLY",
                                        "Could not apply media rule uri=$uri (if it is a video/GIF it may have been misdetected or unreadable)"
                                    )
                                }
                                if (!resolved.isNullOrEmpty()) {
                                    LiveTargetStore.write(context, LiveTarget(isVideo = false, path = resolved))
                                }
                                if (appliedSystemUri == null && !resolved.isNullOrEmpty()) {
                                    appliedSystemUri = resolved
                                }
                            }
                        }
                    }
                }

                if (liveWallpaperActive) {
                    LiveWallpaperNotifier.cancel(context)
                } else if (respectManualVideo && needsLiveActivation &&
                    preferencesRepository.getNotificationsEnabled()
                ) {
                    LiveWallpaperNotifier.notifyNeeded(context)
                }

                Log.d(
                    "IRIS_WORKER",
                    "✅ Apply finished: appliedUri=$appliedSystemUri homeIsVideo=$homeIsVideo liveActive=$liveWallpaperActive"
                )

                // A photo rule took over the home screen: leave live video mode
                // so the next rule (photo or video) can be applied too.
                // Otherwise a single video would lock the wallpaper forever.
                if (appliedSystemUri != null && !homeIsVideo) {
                    preferencesRepository.setLiveVideoEnabled(false)
                }

                // If a live video is the active wallpaper, do NOT let an image
                // rule's URI overwrite the "last applied" used by the home
                // preview. Keep pointing to the live video so the UI matches
                // what the user actually sees.
                val storedUri = if (homeIsVideo) {
                    appliedSystemUri ?: activeVideoPath
                } else {
                    appliedSystemUri
                }
                if (!storedUri.isNullOrBlank()) {
                    preferencesRepository.saveLastAppliedWallpaper(storedUri)
                    preferencesRepository.addWallpaperHistoryEntry(
                        uri = storedUri,
                        weather = finalWeather,
                        timestamp = System.currentTimeMillis()
                    )
                } else {
                    Log.w("IRIS_WORKER", "No rule could be applied; keeping previous wallpaper preview")
                }
            }
            }
        } finally {
            mutex.unlock()
        }
    }
}

private const val MAX_VIDEO_AGE_MS = 14L * 24 * 60 * 60 * 1000
