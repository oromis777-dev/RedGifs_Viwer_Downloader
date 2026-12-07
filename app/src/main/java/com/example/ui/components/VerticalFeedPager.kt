package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.model.FormatUtils
import com.example.data.model.MediaItem
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.StatusSuccess

@Composable
fun VerticalFeedPager(
    items: List<MediaItem>,
    initialPage: Int,
    downloadsByGifId: Map<String, DownloadEntity>,
    downloadedGifIds: Set<String>,
    bookmarkedMediaIds: Set<String>,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onDownloadClick: (MediaItem) -> Unit,
    onBookmarkClick: (MediaItem) -> Unit,
    onAuthorClick: (String) -> Unit,
    onTagClick: (String) -> Unit,
    onShareClick: (MediaItem) -> Unit,
    onPageChanged: (Int) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeInitial = initialPage.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { items.size }
    )
    // Один спільний ExoPlayer на всю вертикальну стрічку з дисковим кешем 120 МБ!
    val sharedPlayer = rememberSharedFeedPlayer(isMuted = isMuted)

    LaunchedEffect(pagerState.settledPage, items.size) {
        if (items.isNotEmpty()) {
            onPageChanged(pagerState.settledPage)
            if (pagerState.settledPage >= items.size - 4) {
                onLoadMore()
            }
        }
    }

    VerticalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        key = { index -> items[index].id },
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("vertical_feed_pager")
    ) { page ->
        val item = items[page]
        val isActivePage = pagerState.settledPage == page
        val downloadState = downloadsByGifId[item.id]
        val isDownloaded = item.id in downloadedGifIds || downloadState?.status == DownloadStatus.COMPLETED
        val isBookmarked = item.id in bookmarkedMediaIds

        Box(modifier = Modifier.fillMaxSize()) {
            SharedVideoPlayerBox(
                sharedPlayer = sharedPlayer,
                videoUrl = item.bestPlaybackUrl,
                posterUrl = item.bestPreviewUrl,
                isImageOnly = item.isImage,
                isActive = isActivePage,
                showSeekBar = true,
                modifier = Modifier.fillMaxSize()
            )

            // Нижній градієнт для ідеальної читабельності автора й тегів
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xE60B0A0E))
                        )
                    )
            )

            // Права вертикальна скляна панель дій
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 72.dp)
            ) {
                // Аватар автора
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("feed_author_avatar_${item.id}")
                        .clickable { onAuthorClick(item.authorUsername) }
                ) {
                    val avatarRequest = rememberSizedImageRequest(item.authorAvatarUrl, 144, 144)
                    if (avatarRequest != null) {
                        AsyncImage(
                            model = avatarRequest,
                            contentDescription = stringResource(R.string.cd_open_creator),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = stringResource(R.string.cd_open_creator),
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Кнопка закладки відео
                FeedActionPill(
                    label = if (isBookmarked) "Збереж." else "Закладка",
                    containerColor = if (isBookmarked) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        GlassScrim
                    },
                    testTag = "feed_bookmark_${item.id}",
                    onClick = { onBookmarkClick(item) }
                ) {
                    Icon(
                        imageVector = if (isBookmarked) {
                            Icons.Rounded.Bookmark
                        } else {
                            Icons.Outlined.BookmarkBorder
                        },
                        contentDescription = stringResource(R.string.cd_toggle_bookmark),
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }

                // Кнопка завантаження з живим прогресом та постійним статусом
                FeedActionPill(
                    label = when {
                        downloadState?.status == DownloadStatus.DOWNLOADING -> "${downloadState.progressPercent}%"
                        downloadState?.status == DownloadStatus.QUEUED -> "Черга"
                        isDownloaded -> "Скачано"
                        else -> "Скачати"
                    },
                    containerColor = when {
                        isDownloaded -> Color(0xCC064E3B)
                        downloadState == null || downloadState.status == DownloadStatus.FAILED ->
                            MaterialTheme.colorScheme.primary
                        else -> GlassScrim
                    },
                    testTag = "feed_download_${item.id}",
                    onClick = { onDownloadClick(item) }
                ) {
                    when {
                        downloadState?.status == DownloadStatus.DOWNLOADING -> CircularProgressIndicator(
                            progress = { downloadState.progressFraction },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp)
                        )
                        downloadState?.status == DownloadStatus.QUEUED -> CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.secondary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        isDownloaded -> Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.badge_downloaded),
                            tint = StatusSuccess,
                            modifier = Modifier.size(24.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.cd_download_media),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Кнопка звуку
                FeedActionPill(
                    label = if (isMuted) "Тихо" else "Звук",
                    containerColor = GlassScrim,
                    testTag = "feed_mute_${item.id}",
                    onClick = onToggleMute
                ) {
                    Icon(
                        imageVector = if (isMuted) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = stringResource(R.string.cd_toggle_audio),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Кнопка поширення
                FeedActionPill(
                    label = "Поділ.",
                    containerColor = GlassScrim,
                    testTag = "feed_share_${item.id}",
                    onClick = { onShareClick(item) }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.cd_share_media),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Нижня ліва інформація про автора, метрики та теги
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 84.dp, bottom = 54.dp)
            ) {
                if (isDownloaded) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xCC064E3B),
                        border = BorderStroke(1.dp, StatusSuccess),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.badge_downloaded),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onAuthorClick(item.authorUsername) }
                ) {
                    Text(
                        text = "@${item.authorUsername}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.authorVerified) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = stringResource(R.string.creator_verified),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = FormatUtils.formatCount(item.views),
                            style = MonoMetricStyle,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = FormatUtils.formatCount(item.likes),
                            style = MonoMetricStyle,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    if (!item.isImage && item.durationSec > 0.0) {
                        Text(
                            text = FormatUtils.formatDuration(item.durationSec),
                            style = MonoMetricStyle,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                }

                if (item.tags.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(item.tags.take(6)) { tag ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GlassScrim,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier.clickable { onTagClick(tag) }
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedActionPill(
    label: String,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
    }
}
