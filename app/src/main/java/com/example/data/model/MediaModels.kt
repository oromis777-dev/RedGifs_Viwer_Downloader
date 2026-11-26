package com.example.data.model

import java.util.Locale

enum class FeedCategory(val apiOrder: String) {
    TRENDING("trending"),
    TOP_WEEK("top7"),
    LATEST("latest")
}

enum class SearchOrder(val apiValue: String) {
    TRENDING("trending"),
    TOP_WEEK("top7"),
    TOP_ALL("top"),
    LATEST("latest")
}

enum class SearchMode {
    TAGS,
    CREATORS
}

enum class MediaContentType(val apiValue: String) {
    VIDEO("g"),
    IMAGE("i")
}

enum class FeedViewMode {
    GRID,
    VERTICAL_FEED
}

enum class DefaultDownloadQuality {
    ASK,
    HD,
    SD
}

data class MediaItem(
    val id: String,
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
    val tags: List<String>,
    val isImage: Boolean,
    val createDateEpochSec: Long
) {
    val aspectRatio: Float
        get() {
            if (width <= 0 || height <= 0) return 0.72f
            return (width.toFloat() / height.toFloat()).coerceIn(0.56f, 1.45f)
        }

    val gridThumbnailUrl: String?
        get() = thumbnailUrl ?: posterUrl ?: sdUrl ?: hdUrl

    val bestPreviewUrl: String?
        get() = posterUrl ?: thumbnailUrl ?: sdUrl ?: hdUrl

    val bestPlaybackUrl: String?
        get() = sdUrl ?: hdUrl ?: posterUrl

    val bestDownloadHdUrl: String?
        get() = hdUrl ?: sdUrl ?: posterUrl

    val bestDownloadSdUrl: String?
        get() = sdUrl ?: hdUrl ?: posterUrl

    val displayTitle: String
        get() = tags.take(3).joinToString(" • ") { "#$it" }.ifBlank { "RedGifs #$id" }

    val webWatchUrl: String
        get() = "https://www.redgifs.com/watch/$id"
}

data class CreatorProfile(
    val username: String,
    val displayName: String,
    val description: String,
    val followers: Long,
    val views: Long,
    val mediaCount: Int,
    val verified: Boolean,
    val avatarUrl: String?
)

data class TagInfo(
    val name: String,
    val count: Long
)

data class PagedMediaResult(
    val items: List<MediaItem>,
    val page: Int,
    val totalPages: Int,
    val totalItems: Int,
    val relatedTags: List<String> = emptyList()
) {
    val hasMore: Boolean get() = page < totalPages && items.isNotEmpty()
}

data class PagedCreatorsResult(
    val items: List<CreatorProfile>,
    val page: Int,
    val totalPages: Int,
    val totalItems: Int
) {
    val hasMore: Boolean get() = page < totalPages && items.isNotEmpty()
}

object FormatUtils {
    fun formatCount(count: Long): String = when {
        count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
        else -> count.toString()
    }

    fun formatDuration(seconds: Double): String {
        val totalSec = seconds.toInt().coerceAtLeast(0)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 Б"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f ГБ", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f МБ", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f КБ", kb)
            else -> "$bytes Б"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 КБ/с"
        val kb = bytesPerSec / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f МБ/с", mb)
            else -> String.format(Locale.US, "%.0f КБ/с", kb)
        }
    }
}
