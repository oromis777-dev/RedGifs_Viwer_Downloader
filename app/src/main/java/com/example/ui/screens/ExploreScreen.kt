package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.model.FeedCategory
import com.example.data.model.FeedViewMode
import com.example.data.model.MediaItem
import com.example.ui.components.MediaGridCard
import com.example.ui.components.VerticalFeedPager
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.StatusSuccess
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    viewMode: FeedViewMode,
    isMuted: Boolean,
    hideDownloaded: Boolean,
    downloadsByGifId: Map<String, DownloadEntity>,
    downloadedGifIds: Set<String>,
    bookmarkedMediaIds: Set<String>,
    onToggleViewMode: (FeedViewMode) -> Unit,
    onToggleHideDownloaded: () -> Unit,
    onToggleMute: () -> Unit,
    onDownloadClick: (MediaItem) -> Unit,
    onBookmarkClick: (MediaItem) -> Unit,
    onAuthorClick: (String) -> Unit,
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

    val gridState = key(state.feedContextId) {
        rememberLazyStaggeredGridState(
            initialFirstVisibleItemIndex = state.gridFirstVisibleItemIndex,
            initialFirstVisibleItemScrollOffset = state.gridFirstVisibleItemScrollOffset
        )
    }

    // Якщо фільтр сховав більшість поточних елементів, автоматично підтягуємо наступну сторінку
    LaunchedEffect(visibleItems.size, hideDownloaded, state.hasMore, state.isLoading, state.isLoadingMore) {
        if (hideDownloaded && visibleItems.size < 6 && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            viewModel.loadMore()
        }
    }

    LaunchedEffect(gridState, state.feedContextId, viewMode) {
        if (viewMode != FeedViewMode.GRID) return@LaunchedEffect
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

    val capturedContextId = state.feedContextId
    DisposableEffect(gridState, capturedContextId) {
        onDispose {
            val cur = viewModel.uiState.value
            if (cur.feedContextId == capturedContextId &&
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

    LaunchedEffect(viewMode, state.pendingScrollToMediaId, visibleItems.size) {
        val targetMediaId = state.pendingScrollToMediaId ?: return@LaunchedEffect
        if (viewMode != FeedViewMode.GRID) return@LaunchedEffect
        if (visibleItems.isEmpty()) {
            viewModel.consumePendingScroll()
            return@LaunchedEffect
        }
        val targetIndex = visibleItems.indexOfFirst { it.id == targetMediaId }
            .takeIf { it >= 0 }
            ?: state.focusedIndex.coerceIn(0, visibleItems.lastIndex)
        gridState.scrollToItem(targetIndex, 0)
        viewModel.consumePendingScroll(appliedGridIndex = targetIndex, appliedGridOffset = 0)
    }

    BackHandler(enabled = viewMode == FeedViewMode.VERTICAL_FEED) {
        viewModel.prepareReturnToGrid()
        onToggleViewMode(FeedViewMode.GRID)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            state.isLoading && state.items.isEmpty() -> {
                ExploreLoadingState()
            }
            state.errorMessage != null && state.items.isEmpty() -> {
                ExploreErrorState(
                    message = state.errorMessage ?: stringResource(R.string.error_generic),
                    onRetry = { viewModel.refresh() }
                )
            }
            else -> {
                AnimatedContent(
                    targetState = viewMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "explore_view_mode"
                ) { mode ->
                    if (mode == FeedViewMode.VERTICAL_FEED && visibleItems.isNotEmpty()) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            VerticalFeedPager(
                                items = visibleItems,
                                initialPage = state.focusedIndex.coerceIn(0, visibleItems.lastIndex),
                                downloadsByGifId = downloadsByGifId,
                                downloadedGifIds = downloadedGifIds,
                                bookmarkedMediaIds = bookmarkedMediaIds,
                                isMuted = isMuted,
                                onToggleMute = onToggleMute,
                                onDownloadClick = onDownloadClick,
                                onBookmarkClick = onBookmarkClick,
                                onAuthorClick = onAuthorClick,
                                onTagClick = onTagClick,
                                onShareClick = onShareClick,
                                onPageChanged = { page ->
                                    viewModel.onFeedPageChanged(page, visibleItems.getOrNull(page)?.id)
                                },
                                onLoadMore = { viewModel.loadMore() },
                                modifier = Modifier.fillMaxSize()
                            )

                            ExploreTopHeader(
                                selectedCategory = state.category,
                                viewMode = viewMode,
                                hideDownloaded = hideDownloaded,
                                overlayOnVideo = true,
                                onSelectCategory = { viewModel.selectCategory(it) },
                                onToggleViewMode = {
                                    viewModel.prepareReturnToGrid()
                                    onToggleViewMode(FeedViewMode.GRID)
                                },
                                onToggleHideDownloaded = onToggleHideDownloaded,
                                onRefresh = { viewModel.refresh() },
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            ExploreTopHeader(
                                selectedCategory = state.category,
                                viewMode = viewMode,
                                hideDownloaded = hideDownloaded,
                                overlayOnVideo = false,
                                onSelectCategory = { viewModel.selectCategory(it) },
                                onToggleViewMode = {
                                    if (visibleItems.isNotEmpty()) {
                                        val safeIdx = gridState.firstVisibleItemIndex.coerceIn(0, visibleItems.lastIndex)
                                        viewModel.openFeedAt(
                                            index = safeIdx,
                                            mediaId = visibleItems.getOrNull(safeIdx)?.id,
                                            gridIndex = gridState.firstVisibleItemIndex,
                                            gridOffset = gridState.firstVisibleItemScrollOffset
                                        )
                                    }
                                    onToggleViewMode(FeedViewMode.VERTICAL_FEED)
                                },
                                onToggleHideDownloaded = onToggleHideDownloaded,
                                onRefresh = { viewModel.refresh() }
                            )

                            ExploreGridContent(
                                gridState = gridState,
                                items = visibleItems,
                                isLoadingMore = state.isLoadingMore,
                                downloadsByGifId = downloadsByGifId,
                                downloadedGifIds = downloadedGifIds,
                                bookmarkedMediaIds = bookmarkedMediaIds,
                                onCardClick = { index ->
                                    viewModel.openFeedAt(
                                        index = index,
                                        mediaId = visibleItems.getOrNull(index)?.id,
                                        gridIndex = gridState.firstVisibleItemIndex,
                                        gridOffset = gridState.firstVisibleItemScrollOffset
                                    )
                                    onToggleViewMode(FeedViewMode.VERTICAL_FEED)
                                },
                                onDownloadClick = onDownloadClick,
                                onBookmarkClick = onBookmarkClick,
                                onAuthorClick = { username ->
                                    viewModel.saveGridScrollPosition(
                                        gridState.firstVisibleItemIndex,
                                        gridState.firstVisibleItemScrollOffset
                                    )
                                    onAuthorClick(username)
                                },
                                onTagClick = onTagClick,
                                onLoadMore = { viewModel.loadMore() },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreTopHeader(
    selectedCategory: FeedCategory,
    viewMode: FeedViewMode,
    hideDownloaded: Boolean,
    overlayOnVideo: Boolean,
    onSelectCategory: (FeedCategory) -> Unit,
    onToggleViewMode: () -> Unit,
    onToggleHideDownloaded: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgModifier = if (overlayOnVideo) {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(Color(0xCC0B0A0E), Color.Transparent)
            )
        )
    } else {
        Modifier.background(MaterialTheme.colorScheme.background)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(bgModifier)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (overlayOnVideo) GlassScrim else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .testTag("explore_view_mode_toggle")
                        .clickable(onClick = onToggleViewMode)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (viewMode == FeedViewMode.GRID) {
                                Icons.Rounded.ViewAgenda
                            } else {
                                Icons.Rounded.GridView
                            },
                            contentDescription = stringResource(R.string.cd_switch_view_mode),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (viewMode == FeedViewMode.GRID) {
                                stringResource(R.string.view_mode_feed)
                            } else {
                                stringResource(R.string.view_mode_grid)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("explore_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh),
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(FeedCategory.entries) { category ->
                val selected = category == selectedCategory
                val label = when (category) {
                    FeedCategory.TRENDING -> stringResource(R.string.tab_trending)
                    FeedCategory.TOP_WEEK -> stringResource(R.string.tab_top_week)
                    FeedCategory.LATEST -> stringResource(R.string.tab_latest)
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = when {
                        selected -> MaterialTheme.colorScheme.primary
                        overlayOnVideo -> GlassScrim
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = if (!selected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    } else null,
                    modifier = Modifier
                        .testTag("explore_tab_${category.name.lowercase()}")
                        .clickable { onSelectCategory(category) }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }

            // Фільтр «Приховати скачані»
            if (!overlayOnVideo) {
                item(key = "filter_hide_downloaded") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (hideDownloaded) {
                            Color(0x3310B981)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            if (hideDownloaded) StatusSuccess else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .testTag("explore_hide_downloaded_toggle")
                            .clickable(onClick = onToggleHideDownloaded)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (hideDownloaded) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = null,
                                tint = if (hideDownloaded) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.filter_hide_downloaded),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hideDownloaded) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreGridContent(
    gridState: LazyStaggeredGridState,
    items: List<MediaItem>,
    isLoadingMore: Boolean,
    downloadsByGifId: Map<String, DownloadEntity>,
    downloadedGifIds: Set<String>,
    bookmarkedMediaIds: Set<String>,
    onCardClick: (Int) -> Unit,
    onDownloadClick: (MediaItem) -> Unit,
    onBookmarkClick: (MediaItem) -> Unit,
    onAuthorClick: (String) -> Unit,
    onTagClick: (String) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shouldLoadMore by remember(gridState, items.size) {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            items.isNotEmpty() && lastVisible >= items.size - 6
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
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
            modifier = Modifier
                .fillMaxSize()
                .testTag("explore_media_grid")
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.id }
            ) { index, item ->
                MediaGridCard(
                    item = item,
                    downloadState = downloadsByGifId[item.id],
                    isDownloaded = item.id in downloadedGifIds,
                    isBookmarked = item.id in bookmarkedMediaIds,
                    onClick = { onCardClick(index) },
                    onDownloadClick = { onDownloadClick(item) },
                    onBookmarkClick = { onBookmarkClick(item) },
                    onAuthorClick = { onAuthorClick(item.authorUsername) },
                    onTagClick = onTagClick
                )
            }

            if (isLoadingMore) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreLoadingState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(42.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Завантаження стрічки RedGifs…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExploreErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier.testTag("explore_retry_button")
            ) {
                Text(text = stringResource(R.string.action_retry))
            }
        }
    }
}
