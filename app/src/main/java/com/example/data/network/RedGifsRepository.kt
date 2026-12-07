package com.example.data.network

import com.example.data.model.CreatorProfile
import com.example.data.model.FeedCategory
import com.example.data.model.MediaContentType
import com.example.data.model.MediaItem
import com.example.data.model.PagedCreatorsResult
import com.example.data.model.PagedMediaResult
import com.example.data.model.SearchOrder
import com.example.data.model.TagInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RedGifsRepository(
    private val api: RedGifsApiService
) {
    private data class CacheEntry<T>(
        val value: T,
        val expiresAtMs: Long
    )

    private val cacheLock = Any()
    private var trendingTagsCache: CacheEntry<List<TagInfo>>? = null
    private val tagSuggestionsCache = object : LinkedHashMap<String, CacheEntry<List<String>>>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<List<String>>>?): Boolean {
            return size > MAX_SUGGESTION_CACHE_ENTRIES
        }
    }
    private val creatorProfileCache = object : LinkedHashMap<String, CacheEntry<CreatorProfile>>(36, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<CreatorProfile>>?): Boolean {
            return size > MAX_PROFILE_CACHE_ENTRIES
        }
    }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    companion object {
        private const val TRENDING_TAGS_TTL_MS = 5L * 60L * 1000L
        private const val SUGGESTIONS_TTL_MS = 2L * 60L * 1000L
        private const val CREATOR_PROFILE_TTL_MS = 2L * 60L * 1000L
        private const val MAX_SUGGESTION_CACHE_ENTRIES = 40
        private const val MAX_PROFILE_CACHE_ENTRIES = 30
    }

    suspend fun fetchFeed(
        category: FeedCategory,
        page: Int = 1,
        count: Int = 20
    ): Result<PagedMediaResult> = withContext(Dispatchers.IO) {
        runCatching {
            val response = when (category) {
                FeedCategory.TRENDING -> {
                    try {
                        api.getTrendingFeed(count = count, page = page)
                    } catch (_: Exception) {
                        api.searchGifs(
                            tags = null,
                            order = FeedCategory.TRENDING.apiOrder,
                            count = count,
                            page = page,
                            type = MediaContentType.VIDEO.apiValue
                        )
                    }
                }
                FeedCategory.TOP_WEEK -> {
                    try {
                        api.searchGifs(
                            tags = null,
                            order = FeedCategory.TOP_WEEK.apiOrder,
                            count = count,
                            page = page,
                            type = MediaContentType.VIDEO.apiValue
                        )
                    } catch (_: Exception) {
                        api.searchGifs(
                            tags = null,
                            order = SearchOrder.TOP_ALL.apiValue,
                            count = count,
                            page = page,
                            type = MediaContentType.VIDEO.apiValue
                        )
                    }
                }
                FeedCategory.LATEST -> api.searchGifs(
                    tags = null,
                    order = FeedCategory.LATEST.apiOrder,
                    count = count,
                    page = page,
                    type = MediaContentType.VIDEO.apiValue
                )
            }
            response.toPagedResult(fallbackPage = page)
        }
    }

    suspend fun searchMediaByTags(
        tags: List<String>,
        order: SearchOrder,
        contentType: MediaContentType,
        page: Int = 1,
        count: Int = 20
    ): Result<PagedMediaResult> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedTags = tags
                .map { it.trim().removePrefix("#").trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
            val tagsParam = normalizedTags.joinToString(",").ifBlank { null }
            val response = api.searchGifs(
                tags = tagsParam,
                order = order.apiValue,
                count = count,
                page = page,
                type = contentType.apiValue
            )
            response.toPagedResult(fallbackPage = page)
        }
    }

    suspend fun searchCreators(
        query: String,
        page: Int = 1,
        count: Int = 20
    ): Result<PagedCreatorsResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = query.trim().removePrefix("@").trim()
            if (cleaned.isBlank()) {
                return@runCatching PagedCreatorsResult(
                    items = emptyList(),
                    page = 1,
                    totalPages = 1,
                    totalItems = 0
                )
            }
            val response = api.searchCreators(
                query = cleaned,
                count = count,
                page = page
            )
            val mapped = response.items
                .orEmpty()
                .filterNotNull()
                .mapNotNull { dto -> dto.toCreatorProfileOrNull() }
                .distinctBy { it.username.lowercase() }

            val resolvedPage = response.page?.takeIf { it > 0 } ?: page
            val resolvedTotalPages = (response.pages ?: 1).coerceAtLeast(1)
            PagedCreatorsResult(
                items = mapped,
                page = resolvedPage,
                totalPages = resolvedTotalPages,
                totalItems = response.total ?: mapped.size
            )
        }
    }

    suspend fun fetchTrendingTags(): Result<List<TagInfo>> = withContext(Dispatchers.IO) {
        val now = nowMs()
        synchronized(cacheLock) {
            trendingTagsCache?.takeIf { it.expiresAtMs > now }?.let { cached ->
                return@withContext Result.success(cached.value)
            }
        }
        runCatching {
            val mapped = api.getTrendingTags().tags
                .orEmpty()
                .filterNotNull()
                .mapNotNull { dto ->
                    val name = dto.name?.trim().orEmpty()
                    if (name.isBlank()) null else TagInfo(name = name, count = dto.count ?: 0L)
                }
            if (mapped.isNotEmpty()) {
                synchronized(cacheLock) {
                    trendingTagsCache = CacheEntry(mapped, nowMs() + TRENDING_TAGS_TTL_MS)
                }
            }
            mapped
        }
    }

    suspend fun fetchTagSuggestions(query: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("#").trim()
        if (cleaned.length < 2) return@withContext Result.success(emptyList())

        val cacheKey = cleaned.lowercase()
        val now = nowMs()
        synchronized(cacheLock) {
            val cached = tagSuggestionsCache[cacheKey]
            if (cached != null && cached.expiresAtMs > now) {
                return@withContext Result.success(cached.value)
            }
        }

        runCatching {
            val mapped = api.getTagSuggestions(cleaned)
                .filterNotNull()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(12)
            synchronized(cacheLock) {
                tagSuggestionsCache[cacheKey] = CacheEntry(mapped, nowMs() + SUGGESTIONS_TTL_MS)
            }
            mapped
        }
    }

    suspend fun fetchCreatorProfile(username: String): Result<CreatorProfile> = withContext(Dispatchers.IO) {
        val cacheKey = username.trim().lowercase()
        val now = nowMs()
        synchronized(cacheLock) {
            val cached = creatorProfileCache[cacheKey]
            if (cached != null && cached.expiresAtMs > now) {
                return@withContext Result.success(cached.value)
            }
        }

        runCatching {
            val dto = api.getUserProfile(username)
            val resolvedUsername = dto.username?.takeIf { it.isNotBlank() } ?: username
            val profile = CreatorProfile(
                username = resolvedUsername,
                displayName = dto.name?.takeIf { it.isNotBlank() } ?: resolvedUsername,
                description = dto.description.orEmpty().trim(),
                followers = dto.followers ?: 0L,
                views = dto.views ?: 0L,
                mediaCount = dto.gifs ?: 0,
                verified = dto.verified ?: false,
                avatarUrl = dto.profileImageUrl
            )
            synchronized(cacheLock) {
                creatorProfileCache[cacheKey] = CacheEntry(profile, nowMs() + CREATOR_PROFILE_TTL_MS)
            }
            profile
        }
    }

    suspend fun fetchCreatorMedia(
        username: String,
        page: Int = 1,
        count: Int = 20
    ): Result<PagedMediaResult> = withContext(Dispatchers.IO) {
        runCatching {
            val response = api.searchUserMedia(
                username = username,
                order = "new",
                count = count,
                page = page,
                type = MediaContentType.VIDEO.apiValue
            )
            response.toPagedResult(fallbackPage = page)
        }
    }

    private fun UserDto.toCreatorProfileOrNull(): CreatorProfile? {
        val uname = username?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return CreatorProfile(
            username = uname,
            displayName = name?.trim()?.takeIf { it.isNotBlank() } ?: uname,
            description = description.orEmpty().trim(),
            followers = followers ?: 0L,
            views = views ?: 0L,
            mediaCount = gifs ?: 0,
            verified = verified ?: false,
            avatarUrl = profileImageUrl?.takeIf { it.isNotBlank() }
        )
    }

    private fun GifsSearchResponseDto.toPagedResult(fallbackPage: Int): PagedMediaResult {
        val userMap = users
            .orEmpty()
            .filterNotNull()
            .filter { !it.username.isNullOrBlank() }
            .associateBy { it.username!!.lowercase() }

        val mapped = gifs
            .orEmpty()
            .filterNotNull()
            .mapNotNull { dto ->
                val id = dto.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val urls = dto.urls ?: GifUrlsDto()
                if (urls.hd == null && urls.sd == null && urls.poster == null && urls.thumbnail == null) {
                    return@mapNotNull null
                }
                val rawUser = dto.userName?.takeIf { it.isNotBlank() } ?: "creator"
                val user = userMap[rawUser.lowercase()]
                val hasVideoUrl = !urls.sd.isNullOrBlank() || !urls.hd.isNullOrBlank() || !urls.silent.isNullOrBlank()
                val isImageItem = (dto.type == 2) || !hasVideoUrl

                MediaItem(
                    id = id,
                    authorUsername = rawUser,
                    authorDisplayName = user?.name?.takeIf { it.isNotBlank() } ?: rawUser,
                    authorAvatarUrl = user?.profileImageUrl,
                    authorVerified = (dto.verified == true) || (user?.verified == true),
                    hdUrl = urls.hd,
                    sdUrl = urls.sd ?: urls.silent,
                    posterUrl = urls.poster,
                    thumbnailUrl = urls.thumbnail ?: urls.vthumbnail,
                    durationSec = dto.duration ?: 0.0,
                    hasAudio = dto.hasAudio ?: false,
                    width = dto.width ?: 720,
                    height = dto.height ?: 1280,
                    views = dto.views ?: 0L,
                    likes = dto.likes ?: 0L,
                    tags = dto.tags.orEmpty().filterNotNull().map { it.trim() }.filter { it.isNotBlank() },
                    isImage = isImageItem,
                    createDateEpochSec = dto.createDate ?: 0L
                )
            }

        val related = tags
            .orEmpty()
            .filterNotNull()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

        val resolvedPage = page?.takeIf { it > 0 } ?: fallbackPage
        val resolvedTotalPages = (pages ?: 1).coerceAtLeast(1)
        return PagedMediaResult(
            items = mapped,
            page = resolvedPage,
            totalPages = resolvedTotalPages,
            totalItems = total ?: mapped.size,
            relatedTags = related
        )
    }
}
