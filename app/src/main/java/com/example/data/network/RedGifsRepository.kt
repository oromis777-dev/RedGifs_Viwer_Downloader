package com.example.data.network

import com.example.data.model.CreatorProfile
import com.example.data.model.FeedCategory
import com.example.data.model.MediaContentType
import com.example.data.model.MediaItem
import com.example.data.model.PagedMediaResult
import com.example.data.model.SearchOrder
import com.example.data.model.TagInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RedGifsRepository(
    private val api: RedGifsApiService
) {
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
                            searchText = null,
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
                            searchText = null,
                            order = FeedCategory.TOP_WEEK.apiOrder,
                            count = count,
                            page = page,
                            type = MediaContentType.VIDEO.apiValue
                        )
                    } catch (_: Exception) {
                        api.searchGifs(
                            searchText = null,
                            order = "best",
                            count = count,
                            page = page,
                            type = MediaContentType.VIDEO.apiValue
                        )
                    }
                }
                FeedCategory.LATEST -> api.searchGifs(
                    searchText = null,
                    order = FeedCategory.LATEST.apiOrder,
                    count = count,
                    page = page,
                    type = MediaContentType.VIDEO.apiValue
                )
            }
            response.toPagedResult(fallbackPage = page)
        }
    }

    suspend fun searchMedia(
        query: String,
        order: SearchOrder,
        contentType: MediaContentType,
        page: Int = 1,
        count: Int = 20
    ): Result<PagedMediaResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = query.trim().removePrefix("#").trim().ifBlank { null }
            val response = api.searchGifs(
                searchText = cleaned,
                order = order.apiValue,
                count = count,
                page = page,
                type = contentType.apiValue
            )
            response.toPagedResult(fallbackPage = page)
        }
    }

    suspend fun fetchTrendingTags(): Result<List<TagInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            api.getTrendingTags().tags
                .orEmpty()
                .filterNotNull()
                .mapNotNull { dto ->
                    val name = dto.name?.trim().orEmpty()
                    if (name.isBlank()) null else TagInfo(name = name, count = dto.count ?: 0L)
                }
        }
    }

    suspend fun fetchTagSuggestions(query: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = query.trim().removePrefix("#").trim()
            if (cleaned.length < 2) return@runCatching emptyList()
            api.getTagSuggestions(cleaned)
                .filterNotNull()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(12)
        }
    }

    suspend fun fetchCreatorProfile(username: String): Result<CreatorProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val dto = api.getUserProfile(username)
            val resolvedUsername = dto.username?.takeIf { it.isNotBlank() } ?: username
            CreatorProfile(
                username = resolvedUsername,
                displayName = dto.name?.takeIf { it.isNotBlank() } ?: resolvedUsername,
                description = dto.description.orEmpty().trim(),
                followers = dto.followers ?: 0L,
                views = dto.views ?: 0L,
                mediaCount = dto.gifs ?: 0,
                verified = dto.verified ?: false,
                avatarUrl = dto.profileImageUrl
            )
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

        val resolvedPage = page?.takeIf { it > 0 } ?: fallbackPage
        val resolvedTotalPages = (pages ?: 1).coerceAtLeast(1)
        return PagedMediaResult(
            items = mapped,
            page = resolvedPage,
            totalPages = resolvedTotalPages,
            totalItems = total ?: mapped.size
        )
    }
}
