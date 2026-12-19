package com.andyl.iris.data.imagesprovider.repository

import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.data.database.dao.ImageCacheDao
import com.andyl.iris.data.database.entity.CachedImage
import com.andyl.iris.data.imagesprovider.datasource.PexelsRemoteDataSource
import com.andyl.iris.data.imagesprovider.datasource.PixabayRemoteDataSource
import com.andyl.iris.data.imagesprovider.datasource.UnsplashRemoteDataSource
import com.andyl.iris.domain.model.ImageResult
import com.andyl.iris.domain.repository.ImageRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class UnifiedImageRepositoryImpl(
    private val unsplashDataSource: UnsplashRemoteDataSource,
    private val pexelsDataSource: PexelsRemoteDataSource,
    private val pixabayDataSource: PixabayRemoteDataSource,
    private val cacheDao: ImageCacheDao
) : ImageRepository {

    // Global cap on concurrent provider calls to avoid hitting API rate limits
    // (heroes + pack previews + searches fire many requests in parallel).
    private val apiSemaphore = Semaphore(4)

    override suspend fun searchImages(query: String, forceRefresh: Boolean): Result<List<ImageResult>> {
        val cleanQuery = query.lowercase().trim()
        if (cleanQuery.isEmpty()) return Result.success(emptyList())

        val localResults = cacheDao.getImagesByQuery(cleanQuery)
            .map { it.toDomain() }
            .distinctBy { it.id }
        
        if (!forceRefresh && localResults.size >= 80) {
            return Result.success(localResults.shuffled())
        }

        return coroutineScope {
            val uDef = async { apiSemaphore.withPermit { unsplashDataSource.searchPhotos(cleanQuery).getOrNull()?.results?.map { it.toDomain() } ?: emptyList() } }
            val pDef = async { apiSemaphore.withPermit { pexelsDataSource.searchPhotos(cleanQuery, perPage = 40).getOrNull()?.photos?.map { it.toDomain() } ?: emptyList() } }
            val pixDef = async { apiSemaphore.withPermit { pixabayDataSource.searchPhotos(cleanQuery, perPage = 40).getOrNull()?.hits?.map { it.toDomain() } ?: emptyList() } }

            val uRes = uDef.await()
            val pRes = pDef.await()
            val pixRes = pixDef.await()
            
            val combined = interleave(uRes, pRes, pixRes)

            if (combined.isNotEmpty()) {
                try {
                    // No unique DB index exists on (query, imageId): remove the
                    // previous copies first so repeated searches don't grow
                    // duplicate cache rows forever.
                    cacheDao.deleteByQueryAndIds(cleanQuery, combined.map { it.id })
                    cacheDao.insertImages(combined.map { it.toEntity(cleanQuery) })
                } catch (_: Exception) {
                }
                // Periodic cache eviction: keep DB bounded (avoid 10k+ rows)
                try {
                    if (cacheDao.getCacheCount() > 1000) {
                        val expiry = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                        cacheDao.clearOldCache(expiry)
                    }
                } catch (_: Exception) {}
            }
            
            val finalResult = (combined + localResults)
                .distinctBy { it.id }
                .shuffled()
            
            Result.success(finalResult)
        }
    }

    override suspend fun getRandomImages(query: String, count: Int): Result<List<ImageResult>> {
        return searchImages(query, forceRefresh = true).map { it.shuffled().take(count) }
    }

    private fun interleave(vararg lists: List<ImageResult>): List<ImageResult> {
        val result = mutableListOf<ImageResult>()
        val iterators = lists.map { it.iterator() }
        var hasMore = true
        while (hasMore) {
            hasMore = false
            for (it in iterators) {
                if (it.hasNext()) {
                    result.add(it.next())
                    hasMore = true
                }
            }
        }
        return result
    }

    // --- MAPPING LOGIC (DETERMINISTIC FRAMING) ---

    private fun com.andyl.iris.data.imagesprovider.dto.UnsplashImage.toDomain() = ImageResult(
        id = "u_$id",
        urlSmall = urls.regular ?: urls.small, 
        urlFull = urls.raw ?: urls.full,   
        provider = "unsplash",
        alt = alt_description
    )

    private fun com.andyl.iris.data.imagesprovider.dto.PexelsPhoto.toDomain() = ImageResult(
        id = "p_$id",
        urlSmall = src.large,   
        urlFull = src.original,
        provider = "pexels",
        alt = alt
    )

    private fun com.andyl.iris.data.imagesprovider.dto.PixabayHit.toDomain() = ImageResult(
        id = "pix_$id",
        urlSmall = webformatURL,
        urlFull = largeImageURL,
        provider = "pixabay",
        alt = tags
    )

    private fun CachedImage.toDomain() = ImageResult(
        id = imageId,
        urlSmall = imageUrlSmall,
        urlFull = imageUrlFull,
        provider = provider,
        alt = description
    )

    private fun ImageResult.toEntity(query: String) = CachedImage(
        query = query,
        provider = provider,
        imageUrlSmall = urlSmall,
        imageUrlFull = urlFull,
        imageId = id,
        description = alt
    )
}
