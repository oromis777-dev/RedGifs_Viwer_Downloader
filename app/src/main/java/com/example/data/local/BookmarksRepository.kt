package com.example.data.local

import com.example.data.model.CreatorProfile
import com.example.data.model.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BookmarksRepository(
    private val bookmarkDao: BookmarkDao
) {
    val bookmarkedCreators: Flow<List<BookmarkedCreatorEntity>> =
        bookmarkDao.observeBookmarkedCreators()

    val bookmarkedCreatorUsernames: Flow<Set<String>> =
        bookmarkDao.observeBookmarkedCreators().map { list ->
            list.mapTo(HashSet()) { it.username.lowercase() }
        }

    val bookmarkedMedia: Flow<List<MediaItem>> =
        bookmarkDao.observeBookmarkedMedia().map { list ->
            list.map { it.toMediaItem() }
        }

    val bookmarkedMediaIds: Flow<Set<String>> =
        bookmarkDao.observeBookmarkedMediaIds().map { it.toHashSet() }

    val bookmarkedTags: Flow<List<BookmarkedTagEntity>> =
        bookmarkDao.observeBookmarkedTags()

    val bookmarkedTagNamesLower: Flow<Set<String>> =
        bookmarkDao.observeBookmarkedTagNames().map { list ->
            list.mapTo(HashSet()) { it.lowercase() }
        }

    val downloadedHistoryGifIds: Flow<Set<String>> =
        bookmarkDao.observeDownloadedHistoryGifIds().map { it.toHashSet() }

    fun observeIsCreatorBookmarked(username: String): Flow<Boolean> =
        bookmarkDao.observeIsCreatorBookmarked(username)

    suspend fun toggleCreator(profile: CreatorProfile): Boolean {
        val existing = bookmarkDao.getCreator(profile.username)
        return if (existing != null) {
            bookmarkDao.deleteCreator(profile.username)
            false
        } else {
            bookmarkDao.upsertCreator(
                BookmarkedCreatorEntity(
                    username = profile.username,
                    displayName = profile.displayName,
                    avatarUrl = profile.avatarUrl,
                    verified = profile.verified
                )
            )
            true
        }
    }

    suspend fun toggleCreatorFromMedia(item: MediaItem): Boolean {
        val existing = bookmarkDao.getCreator(item.authorUsername)
        return if (existing != null) {
            bookmarkDao.deleteCreator(item.authorUsername)
            false
        } else {
            bookmarkDao.upsertCreator(
                BookmarkedCreatorEntity(
                    username = item.authorUsername,
                    displayName = item.authorDisplayName,
                    avatarUrl = item.authorAvatarUrl,
                    verified = item.authorVerified
                )
            )
            true
        }
    }

    suspend fun removeCreator(username: String) {
        bookmarkDao.deleteCreator(username)
    }

    suspend fun toggleMedia(item: MediaItem): Boolean {
        val existing = bookmarkDao.getMedia(item.id)
        return if (existing != null) {
            bookmarkDao.deleteMedia(item.id)
            false
        } else {
            bookmarkDao.upsertMedia(BookmarkedMediaEntity.fromMediaItem(item))
            true
        }
    }

    suspend fun removeMedia(gifId: String) {
        bookmarkDao.deleteMedia(gifId)
    }

    suspend fun toggleTag(rawTag: String): Boolean {
        val cleaned = rawTag.trim().removePrefix("#").trim()
        if (cleaned.isBlank()) return false
        val existing = bookmarkDao.getTag(cleaned)
        return if (existing != null) {
            bookmarkDao.deleteTag(cleaned)
            false
        } else {
            bookmarkDao.upsertTag(BookmarkedTagEntity(tagName = cleaned))
            true
        }
    }

    suspend fun removeTag(tagName: String) {
        bookmarkDao.deleteTag(tagName)
    }
}
