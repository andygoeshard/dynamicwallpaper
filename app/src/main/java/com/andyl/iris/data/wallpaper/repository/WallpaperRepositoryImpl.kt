package com.andyl.iris.data.wallpaper.repository

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.provider.DocumentsContract
import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.domain.helper.LiveTarget
import com.andyl.iris.domain.helper.LiveTargetStore
import com.andyl.iris.domain.helper.isVideoUri
import com.andyl.iris.domain.model.WallpaperId
import com.andyl.iris.domain.repository.WallpaperRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.core.net.toUri
import com.andyl.iris.domain.model.ScaleMode
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.InputStream

class WallpaperRepositoryImpl(
    private val context: Context
) : WallpaperRepository {

    private val overlayPrefs = context.getSharedPreferences("user_preferences", Context.MODE_PRIVATE)

    private fun resolveGalleryUri(path: String): String {
        if (!path.startsWith("gallery://")) return path

        // The user picks a folder with the system SAF picker, so no
        // READ_MEDIA_* permission is needed.
        val tree = overlayPrefs.getString("random_gallery_bucket", null)
        if (!tree.isNullOrBlank() && tree.startsWith("content://")) {
            randomImageFromTree(Uri.parse(tree))?.let { return it }
        }
        return randomAppImage() ?: path
    }

    private fun randomImageFromTree(treeUri: Uri): String? {
        return try {
            val images = mutableListOf<String>()
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)

            fun walk(parentId: String, depth: Int) {
                if (depth > 6 || images.size >= 2000) return
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
                context.contentResolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME
                    ),
                    null, null, null
                )?.use { c ->
                    while (c.moveToNext() && images.size < 2000) {
                        val id = c.getString(0) ?: continue
                        val mime = c.getString(1)
                        val name = c.getString(2)
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            walk(id, depth + 1)
                        } else if (mime?.startsWith("image/") == true || isImageName(name)) {
                            images.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString())
                        }
                    }
                }
            }

            walk(rootId, 0)
            images.randomOrNull()
        } catch (e: Exception) {
            Log.e("IRIS_WALLPAPER", "randomImageFromTree failed", e)
            null
        }
    }

    private fun randomAppImage(): String? {
        val dir = File(context.filesDir, "wallpapers")
        val images = dir.listFiles()
            ?.filter { it.isFile && isImageName(it.name) }
            ?.map { it.absolutePath }
            .orEmpty()
        return images.randomOrNull()
    }

    private fun isImageName(name: String?): Boolean {
        val lower = name?.lowercase(java.util.Locale.ROOT) ?: return false
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".png") || lower.endsWith(".webp") ||
            lower.endsWith(".heic") || lower.endsWith(".heif")
    }

    override suspend fun applyWallpaper(
        wallpaperId: WallpaperId,
        scaleMode: ScaleMode,
        target: Int,
        cropX: Float?,
        cropY: Float?,
        cropScale: Float?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val path = resolveGalleryUri(wallpaperId.value)
            Log.d("IRIS_WALLPAPER", ">>> START APPLYING: $path | Mode: $scaleMode | Crop: $cropX, $cropY, $cropScale")

            if (isVideoUri(path)) {
                Log.d("IRIS_WALLPAPER", ">>> Video detected, enabling live video: $path")
                overlayPrefs.edit()
                    .putString("live_video_path", path)
                    .putBoolean("live_video_enabled", true)
                    .apply()
                // The service runs in a separate process with its own prefs
                // cache; the dedicated file is what it actually reads.
                LiveTargetStore.write(context, LiveTarget(isVideo = true, path = path))
                return@runCatching path
            }

            val wallpaperManager = WallpaperManager.getInstance(context)

            val androidFlags = when (target) {
                1 -> WallpaperManager.FLAG_SYSTEM
                2 -> WallpaperManager.FLAG_LOCK
                else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }

            val metrics = context.resources.displayMetrics
            val screenWidth = metrics.widthPixels.toFloat()
            val screenHeight = metrics.heightPixels.toFloat()

            // 1. SAFE STREAM RETRIEVAL
            fun getInputStream(): InputStream {
                return if (path.startsWith("/") || path.startsWith("file://")) {
                    val cleanPath = path.removePrefix("file://")
                    val file = File(cleanPath)
                    if (!file.exists()) {
                        Log.e("IRIS_WALLPAPER", "File does not exist: $cleanPath")
                        throw Exception("File not found")
                    }
                    file.inputStream()
                } else {
                    context.contentResolver.openInputStream(path.toUri()) 
                        ?: throw Exception("ContentResolver null stream")
                }
            }

            // 2. PRE-DECODE FOR SIZE
            val options = BitmapFactory.Options().apply { 
                inJustDecodeBounds = true 
            }
            getInputStream().use {
                BitmapFactory.decodeStream(it, null, options)
            }

            // Manual crop: keep high res but cap to avoid OOM on 40MP photos (max 2048)
            options.inSampleSize = if (cropScale != null) {
                // Allow up to 2048 cap; 1 only if image already <2048, else 2
                calculateInSampleSize(options, 2048, 2048).coerceAtMost(2).coerceAtLeast(1)
            } else calculateInSampleSize(options, screenWidth.toInt(), screenHeight.toInt())
            options.inJustDecodeBounds = false
            options.inPreferredConfig = Bitmap.Config.ARGB_8888

            // 3. FULL DECODE AND SCALE
            getInputStream().use { input ->
                val originalBitmap = BitmapFactory.decodeStream(input, null, options)
                    ?: throw Exception("Bitmap decode failed")

                val finalBitmap = if (cropX != null && cropY != null && cropScale != null) {
                    applyManualCrop(originalBitmap, screenWidth, screenHeight, cropX, cropY, cropScale)
                } else {
                    when (scaleMode) {
                        ScaleMode.CROP -> centerCrop(originalBitmap, screenWidth, screenHeight)
                        ScaleMode.STRETCH -> stretchFill(originalBitmap, screenWidth, screenHeight)
                        ScaleMode.FIT -> centerFit(originalBitmap, screenWidth, screenHeight)
                    }
                }

                val bitmapWithOverlay = if (overlayPrefs.getBoolean("overlay_text_enabled", false)) {
                    val text = overlayPrefs.getString("overlay_text", null)
                    if (!text.isNullOrBlank()) {
                        drawTextOverlay(finalBitmap, text)
                    } else {
                        finalBitmap
                    }
                } else {
                    finalBitmap
                }

                // 4. APPLY TO SYSTEM
                wallpaperManager.setBitmap(bitmapWithOverlay, null, true, androidFlags)
                Log.d("IRIS_WALLPAPER", ">>> SUCCESS applying to target $androidFlags")

                // setBitmap replaces any live wallpaper; keep the cross-process
                // target file in sync so a later re-activation of the live
                // wallpaper shows this image instead of stale content.
                LiveTargetStore.write(context, LiveTarget(isVideo = false, path = path))

                // 5. CLEANUP - avoid double recycle
                if (finalBitmap !== originalBitmap) {
                    originalBitmap.recycle()
                }
                if (bitmapWithOverlay !== finalBitmap) {
                    finalBitmap.recycle()
                }
                bitmapWithOverlay.recycle()

                path
            }
        }.onFailure { e ->
            Log.e("IRIS_WALLPAPER", ">>> FATAL ERROR: ${e.message}", e)
        }
    }

    private fun drawTextOverlay(bitmap: Bitmap, text: String): Bitmap {
        val result = createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawBitmap(bitmap, 0f, 0f, highQualityPaint)

        val fontSize = bitmap.width * 0.045f
        val textPaint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textSize = fontSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(8f, 0f, 4f, android.graphics.Color.BLACK)
        }

        val scrimPaint = Paint().apply {
            color = android.graphics.Color.argb(140, 0, 0, 0)
        }

        val scrimHeight = fontSize * 2.6f
        val scrimTop = bitmap.height * 0.82f
        canvas.drawRect(0f, scrimTop - scrimHeight, bitmap.width.toFloat(), bitmap.height * 0.92f, scrimPaint)
        canvas.drawText(text, bitmap.width / 2f, scrimTop, textPaint)

        return result
    }

    override suspend fun resolvePhotoPath(wallpaperId: WallpaperId): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val path = resolveGalleryUri(wallpaperId.value)
            Log.d("IRIS_WALLPAPER", ">>> Resolved photo path: $path")
            path
        }
    }

    override suspend fun cropAndSaveWallpaper(
        wallpaperId: WallpaperId,
        cropX: Float,
        cropY: Float,
        cropScale: Float
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val path = wallpaperId.value
            val metrics = context.resources.displayMetrics
            val screenWidth = metrics.widthPixels.toFloat()
            val screenHeight = metrics.heightPixels.toFloat()

            fun getInputStream(): InputStream {
                return if (path.startsWith("/") || path.startsWith("file://")) {
                    File(path.removePrefix("file://")).inputStream()
                } else {
                    context.contentResolver.openInputStream(path.toUri()) ?: throw Exception("Stream null")
                }
            }

            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            // Cap initial decode to avoid OOM on huge images (e.g. 40MP)
            val boundOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            getInputStream().use { BitmapFactory.decodeStream(it, null, boundOpts) }
            options.inSampleSize = calculateInSampleSize(boundOpts, 2048, 2048).coerceAtLeast(1)
            getInputStream().use { input ->
                val original = BitmapFactory.decodeStream(input, null, options) ?: throw Exception("Decode fail")
                val cropped = applyManualCrop(original, screenWidth, screenHeight, cropX, cropY, cropScale)
                
                val outputFile = File(context.filesDir, "iris_cropped_${System.currentTimeMillis()}.jpg")
                outputFile.outputStream().use { out ->
                    cropped.compress(Bitmap.CompressFormat.JPEG, 100, out)
                }
                
                if (cropped != original) cropped.recycle()
                original.recycle()
                
                outputFile.absolutePath
            }
        }
    }

    private val highQualityPaint = Paint().apply {
        isAntiAlias = true
        isFilterBitmap = true
        isDither = true
    }

    private fun applyManualCrop(source: Bitmap, targetW: Float, targetH: Float, cropX: Float, cropY: Float, cropScale: Float): Bitmap {
        val sourceW = source.width.toFloat()
        val sourceH = source.height.toFloat()
        
        val fitScale = (targetW / sourceW).coerceAtMost(targetH / sourceH)
        val initialDx = (targetW - sourceW * fitScale) / 2f
        val initialDy = (targetH - sourceH * fitScale) / 2f
        
        val matrix = Matrix().apply { 
            postScale(fitScale, fitScale)
            postTranslate(initialDx, initialDy)
            
            postScale(cropScale, cropScale, targetW / 2f, targetH / 2f)
            postTranslate(cropX, cropY)
        }

        val result = createBitmap(targetW.toInt(), targetH.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(android.graphics.Color.BLACK)
        canvas.drawBitmap(source, matrix, highQualityPaint)
        return result
    }

    private fun centerCrop(source: Bitmap, targetW: Float, targetH: Float): Bitmap {
        val sourceW = source.width.toFloat()
        val sourceH = source.height.toFloat()
        val scale = (targetW / sourceW).coerceAtLeast(targetH / sourceH)
        val matrix = Matrix().apply { setScale(scale, scale) }
        val dx = (targetW - sourceW * scale) / 2f
        val dy = (targetH - sourceH * scale) / 2f
        matrix.postTranslate(dx, dy)
        val result = createBitmap(targetW.toInt(), targetH.toInt(), Bitmap.Config.ARGB_8888)
        Canvas(result).drawBitmap(source, matrix, highQualityPaint)
        return result
    }

    private fun stretchFill(source: Bitmap, targetW: Float, targetH: Float): Bitmap {
        val result = createBitmap(targetW.toInt(), targetH.toInt(), Bitmap.Config.ARGB_8888)
        val matrix = Matrix().apply { 
            setScale(targetW / source.width, targetH / source.height)
        }
        Canvas(result).drawBitmap(source, matrix, highQualityPaint)
        return result
    }

    private fun centerFit(source: Bitmap, targetW: Float, targetH: Float): Bitmap {
        val sourceW = source.width.toFloat()
        val sourceH = source.height.toFloat()
        val scale = (targetW / sourceW).coerceAtMost(targetH / sourceH)
        val matrix = Matrix().apply { setScale(scale, scale) }
        val dx = (targetW - sourceW * scale) / 2f
        val dy = (targetH - sourceH * scale) / 2f
        matrix.postTranslate(dx, dy)
        val result = createBitmap(targetW.toInt(), targetH.toInt(), Bitmap.Config.ARGB_8888)
        Canvas(result).drawBitmap(source, matrix, highQualityPaint)
        return result
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
