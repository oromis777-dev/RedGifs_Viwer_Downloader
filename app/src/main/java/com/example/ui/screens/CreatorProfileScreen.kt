package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.model.CreatorProfile
import com.example.data.model.FormatUtils
import com.example.data.model.MediaItem
import com.example.ui.components.MediaGridCard
import com.example.ui.components.VerticalFeedPager
import com.example.ui.components.rememberSizedImageRequest
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.StatusSuccess
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@Composable
fun CreatorProfileScreen(
    viewModel: CreatorProfileViewModel,
    isMuted: Boolean,
    hideDownloaded: Boolean,
    isCreatorBookmarked: Boolean,
    downloadsByGifId: Map<String, DownloadEntity>,
    downloadedGifIds: Set<String>,
    bookmarkedMediaIds: Set<String>,
    onBack: () -> Unit,
    onToggleHideDownloaded: () -> Unit,
    onToggleBookmarkCreator: (CreatorProfile) -> Unit,
    onToggleMute: () -> Unit,
    onDownloadClick: (MediaItem) -> Unit,
    onBookmarkMediaClick: (MediaItem) -> Unit,
    onTagClick: (String) -> Unit,
    onShareClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val visibleItems = remember(state.items, hideDownloaded, downloadedGifIds) {
        if (hideDownloaded) {
            state.items.filter { it.id !in downloadedGifIds }
        } else {
            state.items
        }
    }

    val gridState = key(state.username) {
        rememberLazyStaggeredGridState(
            initialFirstVisibleItemIndex = state.gridFirstVisibleItemIndex,
            initialFirstVisibleItemScrollOffset = state.gridFirstVisibleItemScrollOffset
        )
    }

    LaunchedEffect(state.inFeedPlayer, state.isLoading, visibleItems.isEmpty()) {
        if (state.inFeedPlayer && !state.isLoading && visibleItems.isEmpty()) {
            viewModel.closePlayer()
        }
    }

    LaunchedEffect(visibleItems.size, hideDownloaded, state.hasMore, state.isLoading, state.isLoadingMore) {
        if (hideDownloaded && visibleItems.size < 6 && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            viewModel.loadMore()
        }
    }

    LaunchedEffect(gridState, state.username, state.inFeedPlayer) {
        if (state.inFeedPlayer) return@LaunchedEffect
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                if (gridState.layoutInfo.totalItemsCount > 0 &&
                    viewModel.uiState.value.pendingScrollToMediaId == null
                ) {
                    viewModel.saveGridScrollPosition(
                        gridState.firstVisibleItemIndex,
                        gridState.firstVisibleItemScrollOffset
                    )
                }
            }
    }

    val capturedUsername = state.username
    DisposableEffect(gridState, capturedUsername) {
        onDispose {
            val cur = viewModel.uiState.value
            if (cur.username == capturedUsername &&
                !cur.inFeedPlayer &&
                gridState.layoutInfo.totalItemsCount > 0 &&
                cur.pendingScrollToMediaId == null
            ) {
                viewModel.saveGridScrollPosition(
                    gridState.firstVisibleItemIndex,
                    gridState.firstVisibleItemScrollOffset
                )
            }
        }
    }

    LaunchedEffect(state.inFeedPlayer, state.pendingScrollToMediaId, visibleItems.size, state.profile != null) {
        val targetMediaId = state.pendingScrollToMediaId ?: return@LaunchedEffect
        if (state.inFeedPlayer) return@LaunchedEffect
        if (visibleItems.isEmpty()) {
            viewModel.consumePendingScroll()
            return@LaunchedEffect
        }
        val itemIdx = visibleItems.indexOfFirst { it.id == targetMediaId }
            .takeIf { it >= 0 }
            ?: state.focusedIndex.coerceIn(0, visibleItems.lastIndex)
        val headerOffset = if (state.profile != null) 1 else 0
        val targetGridIndex = (itemIdx + headerOffset).coerceAtLeast(0)
        gridState.scrollToItem(targetGridIndex, 0)
        viewModel.consumePendingScroll(appliedGridIndex = targetGridIndex, appliedGridOffset = 0)
    }

    BackHandler {
        if (state.inFeedPlayer) {
            viewModel.closePlayer()
        } else {
            onBack()
        }
    }

    if (state.inFeedPlayer && visibleItems.isNotEmpty()) {
        Box(modifier = modifier.fillMaxSize()) {
            VerticalFeedPager(
                items = visibleItems,
                initialPage = state.focusedIndex.coerceIn(0, visibleItems.lastIndex),
                downloadsByGifId = downloadsByGifId,
                downloadedGifIds = downloadedGifIds,
                bookmarkedMediaIds = bookmarkedMediaIds,
                isMuted = isMuted,
                onToggleMute = onToggleMute,
                onDownloadClick = onDownloadClick,
                onBookmarkClick = onBookmarkMediaClick,
                onAuthorClick = { viewModel.closePlayer() },
                onTagClick = { tag ->
                    viewModel.closePlayer()
                    onTagClick(tag)
                },
                onShareClick = onShareClick,
                onPageChanged = { page ->
                    viewModel.onFeedPageChanged(page, visibleItems.getOrNull(page)?.id)
                },
                onLoadMore = { viewModel.loadMore() },
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GlassScrim,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .clickable { viewModel.closePlayer() }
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
                        text = "@${state.username}",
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("creator_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "@${state.username}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Фільтр «Приховати скачані»
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (hideDownloaded) Color(0x3310B981) else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (hideDownloaded) StatusSuccess else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .padding(end = 8.dp)
                    .testTag("creator_hide_downloaded_toggle")
                    .clickable(onClick = onToggleHideDownloaded)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = if (hideDownloaded) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = stringResource(R.string.filter_hide_downloaded),
                        tint = if (hideDownloaded) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        when {
            state.isLoading && state.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            state.errorMessage != null && state.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.errorMessage ?: stringResource(R.string.error_generic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.retry() }) {
                            Text(text = stringResource(R.string.action_retry))
                        }
                    }
                }
            }
            else -> {
                val shouldLoadMore by remember(gridState, visibleItems.size) {
                    derivedStateOf {
                        val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        visibleItems.isNotEmpty() && last >= visibleItems.size - 6
                    }
                }
                LaunchedEffect(shouldLoadMore) {
                    if (shouldLoadMore) viewModel.loadMore()
                }

                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val columns = when {
                        maxWidth >= 900.dp -> 4
                        maxWidth >= 600.dp -> 3
                        else -> 2
                    }
                    LazyVerticalStaggeredGrid(
                        state = gridState,
                        columns = StaggeredGridCells.Fixed(columns),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalItemSpacing = 10.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        state.profile?.let { profile ->
                            item(span = StaggeredGridItemSpan.FullLine) {
                                CreatorHeaderCard(
                                    profile = profile,
                                    isBookmarked = isCreatorBookmarked,
                                    onToggleBookmark = { onToggleBookmarkCreator(profile) }
                                )
                            }
                        }

                        itemsIndexed(
                            items = visibleItems,
                            key = { _, item -> item.id }
                        ) { index, item ->
                            MediaGridCard(
                                item = item,
                                downloadState = downloadsByGifId[item.id],
                                isDownloaded = item.id in downloadedGifIds,
                                isBookmarked = item.id in bookmarkedMediaIds,
                                onClick = {
                                    viewModel.openPlayerAt(
                                        index = index,
                                        mediaId = item.id,
                                        gridIndex = gridState.firstVisibleItemIndex,
                                        gridOffset = gridState.firstVisibleItemScrollOffset
                                    )
                                },
                                onDownloadClick = { onDownloadClick(item) },
                                onBookmarkClick = { onBookmarkMediaClick(item) },
                                onAuthorClick = {},
                                onTagClick = onTagClick
                            )
                        }

                        if (state.isLoadingMore) {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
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

@Composable
private fun CreatorHeaderCard(
    profile: CreatorProfile,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.size(64.dp)
                ) {
                    val avatarRequest = rememberSizedImageRequest(profile.avatarUrl, 192, 192)
                    if (avatarRequest != null) {
                        AsyncImage(
                            model = avatarRequest,
                            contentDescription = profile.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (profile.verified) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = stringResource(R.string.creator_verified),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (profile.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = profile.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CreatorStat(
                    value = FormatUtils.formatCount(profile.followers),
                    label = stringResource(R.string.creator_followers)
                )
                CreatorStat(
                    value = FormatUtils.formatCount(profile.views),
                    label = stringResource(R.string.creator_views)
                )
                CreatorStat(
                    value = profile.mediaCount.toString(),
                    label = stringResource(R.string.creator_videos)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isBookmarked) {
                OutlinedButton(
                    onClick = onToggleBookmark,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("creator_bookmark_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.creator_bookmark_saved))
                }
            } else {
                Button(
                    onClick = onToggleBookmark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("creator_bookmark_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.creator_bookmark_add))
                }
            }
        }
    }
}

@Composable
private fun CreatorStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MonoMetricStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
