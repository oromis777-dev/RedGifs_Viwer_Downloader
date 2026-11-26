package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.MediaItem

@Entity(tableName = "bookmarked_creators")
data class BookmarkedCreatorEntity(
    @PrimaryKey val username: String,
    val displayName: String,
    val avatarUrl: String?,
    val verified: Boolean,
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bookmarked_media")
data class BookmarkedMediaEntity(
    @PrimaryKey val gifId: String,
    val authorUsername: String,
    val authorDisplayName: String,
    val authorAvatarUrl: String?,
    val authorVerified: Boolean,
    val hdUrl: String?,
    val sdUrl: String?,
    val posterUrl: String?,
    val thumbnailUrl: String?,
    val durationSec: Double,
    val hasAudio: Boolean,
    val width: Int,
    val height: Int,
    val views: Long,
    val likes: Long,
    val tagsCsv: String,
    val isImage: Boolean,
    val savedAt: Long = System.currentTimeMillis()
) {
    fun toMediaItem(): MediaItem = MediaItem(
        id = gifId,
        authorUsername = authorUsername,
        authorDisplayName = authorDisplayName,
        authorAvatarUrl = authorAvatarUrl,
        authorVerified = authorVerified,
        hdUrl = hdUrl,
        sdUrl = sdUrl,
        posterUrl = posterUrl,
        thumbnailUrl = thumbnailUrl,
        durationSec = durationSec,
        hasAudio = hasAudio,
        width = width,
        height = height,
        views = views,
        likes = likes,
        tags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() },
        isImage = isImage,
        createDateEpochSec = savedAt / 1000L
    )

    companion object {
        fun fromMediaItem(item: MediaItem): BookmarkedMediaEntity = BookmarkedMediaEntity(
            gifId = item.id,
            authorUsername = item.authorUsername,
            authorDisplayName = item.authorDisplayName,
            authorAvatarUrl = item.authorAvatarUrl,
            authorVerified = item.authorVerified,
            hdUrl = item.hdUrl,
            sdUrl = item.sdUrl,
            posterUrl = item.posterUrl,
            thumbnailUrl = item.thumbnailUrl,
            durationSec = item.durationSec,
            hasAudio = item.hasAudio,
            width = item.width,
            height = item.height,
            views = item.views,
            likes = item.likes,
            tagsCsv = item.tags.joinToString(","),
            isImage = item.isImage,
            savedAt = System.currentTimeMillis()
        )
    }
}

@Entity(tableName = "bookmarked_tags")
data class BookmarkedTagEntity(
    @PrimaryKey val tagName: String,
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloaded_history")
data class DownloadedHistoryEntity(
    @PrimaryKey val gifId: String,
    val lastQuality: String,
    val downloadedAt: Long = System.currentTimeMillis()
)
