package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.BookmarkedCreatorEntity
import com.example.data.local.DownloadEntity
import com.example.data.model.MediaItem
import com.example.ui.components.MediaGridCard
import com.example.ui.components.VerticalFeedPager
import com.example.ui.components.rememberSizedImageRequest
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.MonoMetricStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookmarksScreen(
    viewModel: BookmarksViewModel,
    isMuted: Boolean,
    downloadsByGifId: Map<String, DownloadEntity>,
    downloadedGifIds: Set<String>,
    bookmarkedMediaIds: Set<String>,
    onToggleMute: () -> Unit,
    onDownloadClick: (MediaItem) -> Unit,
    onBookmarkMediaClick: (MediaItem) -> Unit,
    onAuthorClick: (String) -> Unit,
    onTagClick: (String) -> Unit,
    onShareClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var inVideoFeed by remember { mutableStateOf(false) }
    var focusedIndex by remember { mutableIntStateOf(0) }

    BackHandler(enabled = inVideoFeed) {
        inVideoFeed = false
    }

    if (inVideoFeed && state.videos.isNotEmpty()) {
        Box(modifier = modifier.fillMaxSize()) {
            VerticalFeedPager(
                items = state.videos,
                initialPage = focusedIndex.coerceIn(0, state.videos.lastIndex),
                downloadsByGifId = downloadsByGifId,
                downloadedGifIds = downloadedGifIds,
                bookmarkedMediaIds = bookmarkedMediaIds,
                isMuted = isMuted,
                onToggleMute = onToggleMute,
                onDownloadClick = onDownloadClick,
                onBookmarkClick = onBookmarkMediaClick,
                onAuthorClick = { username ->
                    inVideoFeed = false
                    onAuthorClick(username)
                },
                onTagClick = { tag ->
                    inVideoFeed = false
                    onTagClick(tag)
                },
                onShareClick = onShareClick,
                onPageChanged = { focusedIndex = it },
                onLoadMore = {},
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GlassScrim,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .clickable { inVideoFeed = false }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.bookmarks_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Text(
            text = stringResource(R.string.bookmarks_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            BookmarkTabPill(
                title = stringResource(R.string.bookmarks_tab_creators),
                count = state.creators.size,
                selected = state.selectedTab == BookmarkTab.CREATORS,
                testTag = "bookmarks_tab_creators",
                onClick = { viewModel.selectTab(BookmarkTab.CREATORS) },
                modifier = Modifier.weight(1f)
            )
            BookmarkTabPill(
                title = stringResource(R.string.bookmarks_tab_videos),
                count = state.videos.size,
                selected = state.selectedTab == BookmarkTab.VIDEOS,
                testTag = "bookmarks_tab_videos",
                onClick = { viewModel.selectTab(BookmarkTab.VIDEOS) },
                modifier = Modifier.weight(1f)
            )
            BookmarkTabPill(
                title = stringResource(R.string.bookmarks_tab_tags),
                count = state.tags.size,
                selected = state.selectedTab == BookmarkTab.TAGS,
                testTag = "bookmarks_tab_tags",
                onClick = { viewModel.selectTab(BookmarkTab.TAGS) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state.selectedTab) {
            BookmarkTab.CREATORS -> {
                if (state.creators.isEmpty()) {
                    BookmarksEmptyState(
                        icon = Icons.Rounded.Person,
                        title = stringResource(R.string.bookmarks_empty_creators_title),
                        subtitle = stringResource(R.string.bookmarks_empty_creators_subtitle),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("bookmarks_creators_list")
                    ) {
                        items(state.creators, key = { it.username }) { creator ->
                            BookmarkedCreatorCard(
                                creator = creator,
                                onClick = { onAuthorClick(creator.username) },
                                onRemove = { viewModel.removeCreator(creator.username) }
                            )
                        }
                    }
                }
            }

            BookmarkTab.VIDEOS -> {
                if (state.videos.isEmpty()) {
                    BookmarksEmptyState(
                        icon = Icons.Rounded.VideoLibrary,
                        title = stringResource(R.string.bookmarks_empty_videos_title),
                        subtitle = stringResource(R.string.bookmarks_empty_videos_subtitle),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.weight(1f)) {
                        val columns = when {
                            maxWidth >= 900.dp -> 4
                            maxWidth >= 600.dp -> 3
                            else -> 2
                        }
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(columns),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalItemSpacing = 10.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("bookmarks_videos_grid")
                        ) {
                            itemsIndexed(state.videos, key = { _, item -> item.id }) { index, item ->
                                MediaGridCard(
                                    item = item,
                                    downloadState = downloadsByGifId[item.id],
                                    isDownloaded = item.id in downloadedGifIds,
                                    isBookmarked = true,
                                    onClick = {
                                        focusedIndex = index
                                        inVideoFeed = true
                                    },
                                    onDownloadClick = { onDownloadClick(item) },
                                    onBookmarkClick = { viewModel.removeVideo(item.id) },
                                    onAuthorClick = { onAuthorClick(item.authorUsername) },
                                    onTagClick = onTagClick
                                )
                            }
                        }
                    }
                }
            }

            BookmarkTab.TAGS -> {
                if (state.tags.isEmpty()) {
                    BookmarksEmptyState(
                        icon = Icons.Rounded.Tag,
                        title = stringResource(R.string.bookmarks_empty_tags_title),
                        subtitle = stringResource(R.string.bookmarks_empty_tags_subtitle),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bookmarks_tags_flow")
                        ) {
                            state.tags.forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable { onTagClick(tag.tagName) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 12.dp, end = 2.dp)
                                    ) {
                                        Text(
                                            text = "#${tag.tagName}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        IconButton(
                                            onClick = { viewModel.removeTag(tag.tagName) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.downloads_action_delete),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkTabPill(
    title: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        border = if (!selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = modifier
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (count > 0) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = count.toString(),
                    style = MonoMetricStyle,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun BookmarkedCreatorCard(
    creator: BookmarkedCreatorEntity,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bookmarked_creator_${creator.username}")
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.size(48.dp)
            ) {
                val avatarRequest = rememberSizedImageRequest(creator.avatarUrl, 144, 144)
                if (avatarRequest != null) {
                    AsyncImage(
                        model = avatarRequest,
                        contentDescription = creator.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = creator.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (creator.verified) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = stringResource(R.string.creator_verified),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = "@${creator.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("remove_creator_${creator.username}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.downloads_action_delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BookmarksEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
