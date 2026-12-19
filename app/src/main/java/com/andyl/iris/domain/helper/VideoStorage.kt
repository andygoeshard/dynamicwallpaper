package com.andyl.iris.domain.helper

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Manages the internal copies of user-picked videos/GIFs and worker-made copies.
 *
 * - Picking the same file twice reuses the same internal copy (dedupe by
 *   display name + size) instead of accumulating duplicates forever.
 * - Cleanup deletes copies that no wallpaper rule references anymore.
 */
object VideoStorage {

    const val MAX_AGE_UNREFERENCED_MS = 14L * 24 * 60 * 60 * 1000
    private const val TEMP_MAX_AGE_MS = 24L * 60 * 60 * 1000

    fun dir(context: Context): File = File(context.filesDir, "live_video").apply { mkdirs() }

    suspend fun copyPickedVideo(
        context: Context,
        uri: Uri,
        prefix: String
    ): String? = withContext(Dispatchers.IO) {
        var tmpFile: File? = null
        try {
            var displayName: String? = null
            var size = -1L
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        displayName = c.getString(0)
                        size = if (c.isNull(1)) -1L else c.getLong(1)
                    }
                }
            } catch (_: Exception) {
                // Some providers don't support SIZE in the projection.
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) displayName = c.getString(0)
                }
            }

            val ext = displayName
                ?.substringAfterLast('.', "")
                ?.lowercase(Locale.ROOT)
                ?.take(5)
                ?.ifEmpty { null }
                ?: "mp4"
            val key = "${displayName.orEmpty()}|$size"
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(key.toByteArray(Charsets.UTF_8))
                .joinToString("") { String.format(Locale.ROOT, "%02x", it) }
                .take(20)

            val dir = dir(context)
            val out = File(dir, "${prefix}_$hash.$ext")
            if (out.exists() && out.length() > 0L) return@withContext out.absolutePath

            val tmp = File(dir, "${out.name}.part")
            tmpFile = tmp
            if (tmp.exists()) tmp.delete()
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { o -> input.copyTo(o) }
            } ?: return@withContext null

            if (tmp.length() == 0L) {
                tmp.delete()
                return@withContext null
            }
            if (out.exists()) out.delete()
            if (tmp.renameTo(out)) {
                tmpFile = null
                out.absolutePath
            } else {
                tmp.delete()
                null
            }
        } catch (_: Exception) {
            try { tmpFile?.delete() } catch (_: Exception) {}
            null
        }
    }

    /**
     * Media stored in wallpaper rules should be local so scheduled updates
     * never depend on a temporary content:// permission (or on another
     * process being able to read it). Images keep their URI; videos/GIFs are
     * copied.
     */
    suspend fun ruleMediaPath(context: Context, uri: Uri): String {
        val raw = uri.toString()
        if (!raw.startsWith("content://")) return raw
        if (!isAnimatedOrVideo(context, raw)) return raw
        return copyPickedVideo(context, uri, "picked") ?: raw
    }

    /** Returns (bytes, fileCount) currently stored internally. */
    suspend fun usage(context: Context): Pair<Long, Int> = withContext(Dispatchers.IO) {
        val files = dir(context).listFiles()?.filter { it.isFile }.orEmpty()
        files.sumOf { it.length() } to files.size
    }

    /**
     * Deletes files not present in [referencedPaths]/[keepPaths] and older than
     * [maxAgeMs]. Returns freed bytes.
     */
    suspend fun cleanupUnreferenced(
        context: Context,
        referencedPaths: Set<String>,
        keepPaths: Set<String>,
        maxAgeMs: Long
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var freed = 0L
        dir(context).listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val path = file.absolutePath
            if (path in referencedPaths || path in keepPaths) return@forEach
            val age = now - file.lastModified()
            val stale = if (file.name.endsWith(".part")) {
                age > TEMP_MAX_AGE_MS
            } else {
                age > maxAgeMs
            }
            if (!stale) return@forEach
            val length = file.length()
            if (file.delete()) freed += length
        }
        freed
    }

    /**
     * Cleans stale downloaded/cropped image files from app storage that are no
     * longer referenced by any wallpaper rule and are older than [maxAgeMs].
     */
    suspend fun cleanupUnreferencedImages(
        context: Context,
        referencedPaths: Set<String>,
        keepPaths: Set<String>,
        maxAgeMs: Long
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var freed = 0L

        fun maybeDelete(file: File) {
            if (!file.isFile) return
            val path = file.absolutePath
            if (path in referencedPaths || path in keepPaths) return
            if (now - file.lastModified() <= maxAgeMs) return
            val length = file.length()
            if (file.delete()) freed += length
        }

        val wallpapersDir = File(context.filesDir, "wallpapers")
        if (wallpapersDir.exists()) {
            wallpapersDir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".part")) {
                    if (now - file.lastModified() > TEMP_MAX_AGE_MS && file.delete()) {
                        freed += file.length()
                    }
                } else {
                    maybeDelete(file)
                }
            }
        }
        context.filesDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("iris_cropped_")) maybeDelete(file)
        }
        freed
    }
}
