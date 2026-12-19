package com.andyl.iris.domain.helper

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream

// Every container/extension users realistically throw at us. Playback still
// depends on device codecs, but recognizing them routes them through the
// live-video pipeline instead of being treated as photos.
private val VIDEO_EXTENSIONS = listOf(
    "mp4", "m4v", "mov", "mkv", "webm", "3gp", "3g2", "avi",
    "wmv", "flv", "f4v", "mpg", "mpeg", "mpe", "m2v", "ts", "m2ts", "mts",
    "ogv", "asf", "divx", "vob", "rm", "rmvb"
)

private val ANIMATED_IMAGE_EXTENSIONS = listOf("gif", "webp", "apng")
private val IMAGE_FTYP_BRANDS = setOf(
    "heic", "heix", "hevc", "hevx", "mif1", "msf1", "heif", "avif", "avis"
)

enum class SniffedMediaKind { VIDEO, ANIMATED_IMAGE, UNKNOWN }

fun isVideoUri(uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    val lower = uri.lowercase(java.util.Locale.ROOT)
    // Para URLs remotas, strip query/fragment antes de chequear extensión; local files con # o ? son parte del nombre
    val toCheck = if (lower.startsWith("http://") || lower.startsWith("https://")) {
        lower.substringBefore('?').substringBefore('#')
    } else {
        lower
    }
    if (VIDEO_EXTENSIONS.any { toCheck.endsWith(".$it") }) return true
    if (lower.startsWith("content://")) {
        // MediaStore: /video/
        if (lower.contains("/video/")) return true
        // SAF DocumentsProvider: video%3A , video: (e.g. content://com.android.providers.media.documents/document/video%3A42)
        if (lower.contains("video%3a") || lower.contains("video:")) return true
    }
    return false
}

fun isAnimatedImageName(name: String?): Boolean {
    if (name.isNullOrBlank()) return false
    val lower = name.lowercase(java.util.Locale.ROOT)
    val toCheck = if (lower.startsWith("http://") || lower.startsWith("https://")) {
        lower.substringBefore('?').substringBefore('#')
    } else {
        lower
    }
    return ANIMATED_IMAGE_EXTENSIONS.any { toCheck.endsWith(".$it") }
}

fun isAnimatedImageUri(uri: String?): Boolean = isAnimatedImageName(uri)

/**
 * Sniff the first bytes to handle files whose URI/MIME/name don't reveal the
 * type (e.g. reels saved by Instagram downloaders as application/octet-stream).
 */
fun sniffMediaKind(context: Context, uri: String): SniffedMediaKind {
    return try {
        if (uri.startsWith("content://")) {
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
                val header = ByteArray(32)
                val read = input.read(header)
                classifyHeader(header, read)
            } ?: SniffedMediaKind.UNKNOWN
        } else {
            val file = File(uri.removePrefix("file://"))
            if (!file.exists()) return SniffedMediaKind.UNKNOWN
            FileInputStream(file).use { input ->
                val header = ByteArray(32)
                val read = input.read(header)
                classifyHeader(header, read)
            }
        }
    } catch (_: Exception) {
        SniffedMediaKind.UNKNOWN
    }
}

private fun classifyHeader(header: ByteArray, read: Int): SniffedMediaKind {
    if (read < 12) return SniffedMediaKind.UNKNOWN
    val ascii = { start: Int, len: Int -> String(header, start, len, Charsets.US_ASCII) }

    if (read >= 6 && ascii(0, 4).startsWith("GIF8")) {
        return SniffedMediaKind.ANIMATED_IMAGE
    }
    if (ascii(0, 4) == "RIFF") {
        val type = ascii(8, 4)
        if (type == "WEBP") return SniffedMediaKind.ANIMATED_IMAGE
        if (type == "AVI ") return SniffedMediaKind.VIDEO
    }
    if (ascii(0, 4) == "FLV1" || ascii(0, 3) == "FLV") return SniffedMediaKind.VIDEO
    if (ascii(0, 4) == "OggS") return SniffedMediaKind.VIDEO
    if (ascii(0, 4) == "fLaC") return SniffedMediaKind.UNKNOWN

    // ISO BMFF: MP4/MOV/3GP have "ftyp" at offset 4; HEIC/AVIF share the box.
    if (ascii(4, 4) == "ftyp") {
        val major = ascii(8, 4)
        if (major in IMAGE_FTYP_BRANDS) return SniffedMediaKind.UNKNOWN
        // Check compatible brands too (up to 24 bytes after the major brand).
        val brandBytes = minOf(read - 8, 24)
        val brandText = ascii(8, brandBytes)
        if (IMAGE_FTYP_BRANDS.any { brandText.contains(it) }) {
            return SniffedMediaKind.UNKNOWN
        }
        return SniffedMediaKind.VIDEO
    }

    // Matroska / WebM EBML header
    if (header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
        header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
    ) {
        return SniffedMediaKind.VIDEO
    }

    // MPEG program stream
    if (header[0] == 0x00.toByte() && header[1] == 0x00.toByte() &&
        header[2] == 0x01.toByte() && header[3] == 0xBA.toByte()
    ) {
        return SniffedMediaKind.VIDEO
    }

    return SniffedMediaKind.UNKNOWN
}

/**
 * Context-aware video detection: extension, content MIME type, display name
 * and finally file bytes for providers that report octet-stream/no extension.
 */
fun isVideoMedia(context: Context, uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    if (isVideoUri(uri)) return true
    if (!uri.startsWith("content://")) {
        if (uri.startsWith("file://") || uri.startsWith("/")) {
            if (sniffMediaKind(context, uri) == SniffedMediaKind.VIDEO) return true
        }
        return false
    }
    return try {
        val parsed = Uri.parse(uri)
        val mime = context.contentResolver.getType(parsed)
        if (mime?.startsWith("video/", ignoreCase = true) == true) return true
        val name = context.contentResolver.query(
            parsed,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
        if (isVideoUri(name)) return true
        // Many Instagram/downloaders save the file with a generic MIME and a
        // numeric/extension-less name. Inspect the container header.
        sniffMediaKind(context, uri) == SniffedMediaKind.VIDEO
    } catch (_: Exception) {
        false
    }
}

fun isAnimatedMedia(context: Context, uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    if (isAnimatedImageUri(uri)) return true
    if (!uri.startsWith("content://")) {
        return sniffMediaKind(context, uri) == SniffedMediaKind.ANIMATED_IMAGE ||
            uri.startsWith("http://") || uri.startsWith("https://")
    }
    return try {
        val parsed = Uri.parse(uri)
        val mime = context.contentResolver.getType(parsed)
        if (mime.equals("image/gif", ignoreCase = true)) return true
        val name = context.contentResolver.query(
            parsed,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
        if (isAnimatedImageName(name)) return true
        sniffMediaKind(context, uri) == SniffedMediaKind.ANIMATED_IMAGE
    } catch (_: Exception) {
        false
    }
}

/**
 * True when the URI points to a video or an animated image (GIF/WebP/APNG).
 * Resolves content:// display names / MIME types and file headers when the URI
 * has no useful extension, so files from Downloads/cloud providers still work.
 */
fun isAnimatedOrVideo(context: Context, uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    if (isVideoUri(uri) || isAnimatedImageUri(uri)) return true
    if (uri.startsWith("http://") || uri.startsWith("https://")) {
        // Remote URLs: extension-based checks above; MIME isn't available
        // without a network request.
        return false
    }
    return isVideoMedia(context, uri) || isAnimatedMedia(context, uri)
}
