package com.andyl.iris.data.imagesprovider.repository

import android.content.Context
import com.andyl.iris.domain.helper.SniffedMediaKind
import com.andyl.iris.domain.helper.isAnimatedImageUri
import com.andyl.iris.domain.helper.sniffMediaKind
import com.andyl.iris.domain.helper.isVideoUri
import com.andyl.iris.domain.model.ImageResult
import com.andyl.iris.domain.repository.LocalImageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lists media owned by Iris itself. User gallery media is picked through the
 * Android system photo/file pickers, which don't require READ_MEDIA_*.
 */
class LocalImageRepositoryImpl(private val context: Context) : LocalImageRepository {
    override suspend fun getLocalImages(): List<ImageResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<ImageResult>()

        // Images downloaded/created by Iris.
        val wallpapersDir = File(context.filesDir, "wallpapers")
        if (wallpapersDir.exists()) {
            wallpapersDir.listFiles()
                ?.filter { it.isFile }
                ?.sortedByDescending { it.lastModified() }
                ?.forEach { file ->
                    results.add(
                        ImageResult(
                            id = "file_${file.absolutePath}",
                            urlSmall = file.absolutePath,
                            urlFull = file.absolutePath,
                            provider = "local",
                            alt = file.name
                        )
                    )
                }
        }

        // Videos / GIFs copied by Iris.
        val videosDir = File(context.filesDir, "live_video")
        if (videosDir.exists()) {
            videosDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") }
                ?.sortedByDescending { it.lastModified() }
                ?.forEach { file ->
                    val path = file.absolutePath
                    val sniffed = sniffMediaKind(context, path)
                    val animated = isVideoUri(path) || isAnimatedImageUri(path) ||
                        sniffed == SniffedMediaKind.VIDEO || sniffed == SniffedMediaKind.ANIMATED_IMAGE
                    if (!animated) return@forEach
                    results.add(
                        ImageResult(
                            id = "file_$path",
                            urlSmall = path,
                            urlFull = path,
                            provider = "localvideo",
                            alt = file.name,
                            isVideo = true
                        )
                    )
                }
        }

        results
    }
}
