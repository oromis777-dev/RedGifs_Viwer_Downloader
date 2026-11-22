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
        count: Int = 30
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
        count: Int = 30
    ): Result<PagedMediaResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = query.trim().ifBlank { null }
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
                .filter { it.name.isNotBlank() }
                .map { TagInfo(name = it.name, count = it.count) }
        }
    }

    suspend fun fetchTagSuggestions(query: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (query.trim().length < 2) return@runCatching emptyList()
            api.getTagSuggestions(query.trim()).filter { it.isNotBlank() }.take(12)
        }
    }

    suspend fun fetchCreatorProfile(username: String): Result<CreatorProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val dto = api.getUserProfile(username)
            CreatorProfile(
                username = dto.username.ifBlank { username },
                displayName = dto.name?.takeIf { it.isNotBlank() } ?: dto.username.ifBlank { username },
                description = dto.description.orEmpty().trim(),
                followers = dto.followers,
                views = dto.views,
                mediaCount = dto.gifs,
                verified = dto.verified,
                avatarUrl = dto.profileImageUrl
            )
        }
    }

    suspend fun fetchCreatorMedia(
        username: String,
        page: Int = 1,
        count: Int = 30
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
        val userMap = users.associateBy { it.username.lowercase() }
        val mapped = gifs
            .filter { it.id.isNotBlank() && (it.urls.hd != null || it.urls.sd != null || it.urls.poster != null) }
            .map { dto ->
                val user = userMap[dto.userName.lowercase()]
                MediaItem(
                    id = dto.id,
                    authorUsername = dto.userName.ifBlank { "creator" },
                    authorDisplayName = user?.name?.takeIf { it.isNotBlank() }
                        ?: dto.userName.ifBlank { "RedGifs" },
                    authorAvatarUrl = user?.profileImageUrl,
                    authorVerified = dto.verified || (user?.verified == true),
                    hdUrl = dto.urls.hd,
                    sdUrl = dto.urls.sd ?: dto.urls.silent,
                    posterUrl = dto.urls.poster,
                    thumbnailUrl = dto.urls.thumbnail ?: dto.urls.vthumbnail,
                    durationSec = dto.duration,
                    hasAudio = dto.hasAudio,
                    width = dto.width,
                    height = dto.height,
                    views = dto.views,
                    likes = dto.likes,
                    tags = dto.tags.filter { it.isNotBlank() },
                    isImage = dto.type == 2,
                    createDateEpochSec = dto.createDate
                )
            }
        return PagedMediaResult(
            items = mapped,
            page = if (page > 0) page else fallbackPage,
            totalPages = pages.coerceAtLeast(1),
            totalItems = total
        )
    }
}
