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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.model.CreatorProfile
import com.example.data.model.FeedViewMode
import com.example.data.model.FormatUtils
import com.example.data.model.MediaContentType
import com.example.data.model.MediaItem
import com.example.data.model.SearchMode
import com.example.data.model.SearchOrder
import com.example.ui.components.ActiveTagsBar
import com.example.ui.components.MediaGridCard
import com.example.ui.components.RelatedTagsBar
import com.example.ui.components.SearchCreatorsContent
import com.example.ui.components.SearchModeSwitcher
import com.example.ui.components.VerticalFeedPager
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.StatusSuccess
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    isMuted: Boolean,
    hideDownloaded: Boolean,
    downloadsByGifId: Map<String, DownloadEntity>,
    downloadedGifIds: Set<String>,
    bookmarkedMediaIds: Set<String>,
    bookmarkedTagNamesLower: Set<String>,
    bookmarkedCreatorUsernames: Set<String>,
    onToggleHideDownloaded: () -> Unit,
    onToggleMute: () -> Unit,
    onDownloadClick: (MediaItem) -> Unit,
    onBookmarkMediaClick: (MediaItem) -> Unit,
    onToggleBookmarkTag: (String) -> Unit,
    onToggleBookmarkCreator: (CreatorProfile) -> Unit,
    onAuthorClick: (String) -> Unit,
    onShareClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current

    val visibleResults = remember(state.results, hideDownloaded, downloadedGifIds) {
        if (hideDownloaded) {
            state.results.filter { it.id !in downloadedGifIds }
        } else {
            state.results
        }
    }

    val activeInputValue = if (state.mode == SearchMode.TAGS) state.query else state.creatorQuery
    val isInTagPlayer = state.mode == SearchMode.TAGS &&
        state.viewMode == FeedViewMode.VERTICAL_FEED &&
        visibleResults.isNotEmpty()

    val gridState = key(state.resultsContextId) {
        rememberLazyStaggeredGridState(
            initialFirstVisibleItemIndex = state.gridFirstVisibleItemIndex,
            initialFirstVisibleItemScrollOffset = state.gridFirstVisibleItemScrollOffset
        )
    }

    LaunchedEffect(state.mode, state.viewMode, state.isLoading, visibleResults.isEmpty()) {
        if (state.mode == SearchMode.TAGS &&
            state.viewMode == FeedViewMode.VERTICAL_FEED &&
            !state.isLoading &&
            visibleResults.isEmpty()
        ) {
            viewModel.closePlayer()
        }
    }

    LaunchedEffect(
        state.mode,
        state.hasSearched,
        visibleResults.size,
        hideDownloaded,
        state.hasMore,
        state.isLoading,
        state.isLoadingMore
    ) {
        if (state.mode == SearchMode.TAGS &&
            state.hasSearched &&
            hideDownloaded &&
            visibleResults.size < 6 &&
            state.hasMore &&
            !state.isLoading &&
            !state.isLoadingMore
        ) {
            viewModel.loadMore()
        }
    }

    LaunchedEffect(gridState, state.resultsContextId, state.mode, state.viewMode) {
        if (state.mode != SearchMode.TAGS || state.viewMode != FeedViewMode.GRID) return@LaunchedEffect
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

    val capturedContextId = state.resultsContextId
    DisposableEffect(gridState, capturedContextId) {
        onDispose {
            val cur = viewModel.uiState.value
            if (cur.resultsContextId == capturedContextId &&
                cur.mode == SearchMode.TAGS &&
                cur.viewMode == FeedViewMode.GRID &&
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

    LaunchedEffect(state.mode, state.viewMode, state.pendingScrollToMediaId, visibleResults.size) {
        val targetMediaId = state.pendingScrollToMediaId ?: return@LaunchedEffect
        if (state.mode != SearchMode.TAGS || state.viewMode != FeedViewMode.GRID) return@LaunchedEffect
        if (visibleResults.isEmpty()) {
            viewModel.consumePendingScroll()
            return@LaunchedEffect
        }
        val targetIndex = visibleResults.indexOfFirst { it.id == targetMediaId }
            .takeIf { it >= 0 }
            ?: state.focusedIndex.coerceIn(0, visibleResults.lastIndex)
        gridState.scrollToItem(targetIndex, 0)
        viewModel.consumePendingScroll(appliedGridIndex = targetIndex, appliedGridOffset = 0)
    }

    BackHandler(enabled = isInTagPlayer) {
        viewModel.closePlayer()
    }

    if (isInTagPlayer) {
        Box(modifier = modifier.fillMaxSize()) {
            VerticalFeedPager(
                items = visibleResults,
                initialPage = state.focusedIndex.coerceIn(0, visibleResults.lastIndex),
                downloadsByGifId = downloadsByGifId,
                downloadedGifIds = downloadedGifIds,
                bookmarkedMediaIds = bookmarkedMediaIds,
                isMuted = isMuted,
                onToggleMute = onToggleMute,
                onDownloadClick = onDownloadClick,
                onBookmarkClick = onBookmarkMediaClick,
                onAuthorClick = onAuthorClick,
                onTagClick = { tag -> viewModel.openSingleTag(tag) },
                onShareClick = onShareClick,
                onPageChanged = { page ->
                    viewModel.onFeedPageChanged(page, visibleResults.getOrNull(page)?.id)
                },
                onLoadMore = { viewModel.loadMore() },
                modifier = Modifier.fillMaxSize()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GlassScrim,
                    modifier = Modifier.clickable { viewModel.closePlayer() }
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
                            text = state.activeTagHeader.ifBlank { stringResource(R.string.nav_search) },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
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
        // Сегментований перемикач Теги / Автори
        SearchModeSwitcher(
            selectedMode = state.mode,
            onSelectMode = { viewModel.selectMode(it) },
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp)
        )

        // Пошуковий рядок + перемикач режиму сітка/стрічка
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = activeInputValue,
                onValueChange = { viewModel.onQueryChange(it) },
                placeholder = {
                    Text(
                        text = stringResource(
                            if (state.mode == SearchMode.TAGS) {
                                R.string.search_placeholder
                            } else {
                                R.string.search_placeholder_creators
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    val showClear = activeInputValue.isNotEmpty() ||
                        (state.mode == SearchMode.TAGS && state.selectedTags.isNotEmpty())
                    if (showClear) {
                        IconButton(
                            onClick = { viewModel.clearInputOrAll() },
                            modifier = Modifier.testTag("search_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        viewModel.submitCurrentInput()
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("search_input_field")
            )

            if (state.mode == SearchMode.TAGS && visibleResults.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("search_view_mode_toggle")
                        .clickable {
                            if (state.viewMode == FeedViewMode.GRID) {
                                val safeIndex = gridState.firstVisibleItemIndex.coerceIn(0, visibleResults.lastIndex)
                                viewModel.openPlayerAt(
                                    index = safeIndex,
                                    mediaId = visibleResults.getOrNull(safeIndex)?.id,
                                    gridIndex = gridState.firstVisibleItemIndex,
                                    gridOffset = gridState.firstVisibleItemScrollOffset
                                )
                            } else {
                                viewModel.closePlayer()
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.viewMode == FeedViewMode.GRID) {
                                Icons.Rounded.ViewAgenda
                            } else {
                                Icons.Rounded.GridView
                            },
                            contentDescription = stringResource(R.string.cd_switch_view_mode),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (state.mode == SearchMode.CREATORS) {
            SearchCreatorsContent(
                creators = state.creatorResults,
                isLoading = state.isLoadingCreators,
                isLoadingMore = state.isLoadingMoreCreators,
                hasSearched = state.hasSearchedCreators,
                errorMessage = state.creatorsErrorMessage,
                bookmarkedCreatorUsernames = bookmarkedCreatorUsernames,
                onRetry = { viewModel.submitCreatorSearch() },
                onLoadMore = { viewModel.loadMore() },
                onCreatorClick = onAuthorClick,
                onToggleBookmarkCreator = onToggleBookmarkCreator,
                modifier = Modifier.weight(1f)
            )
            return
        }

        // Автопідказки тегів (додають тег до комбінації)
        if (state.suggestions.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                items(state.suggestions, key = { it.lowercase() }) { suggestion ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.clickable {
                            keyboardController?.hide()
                            viewModel.addTag(suggestion)
                        }
                    ) {
                        Text(
                            text = "+ #$suggestion",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // Активні обрані теги (мультитеги)
        ActiveTagsBar(
            selectedTags = state.selectedTags,
            bookmarkedTagNamesLower = bookmarkedTagNamesLower,
            onRemoveTag = { viewModel.removeTag(it) },
            onToggleBookmarkTag = onToggleBookmarkTag,
            onClearAll = { viewModel.clearAllTags() }
        )

        // Фільтри сортування, типу контенту та приховування завантажених
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            items(SearchOrder.entries) { order ->
                val label = when (order) {
                    SearchOrder.TRENDING -> stringResource(R.string.sort_trending)
                    SearchOrder.TOP_WEEK -> stringResource(R.string.sort_top_week)
                    SearchOrder.TOP_ALL -> stringResource(R.string.sort_top_all)
                    SearchOrder.LATEST -> stringResource(R.string.sort_latest)
                }
                FilterChip(
                    selected = state.order == order,
                    onClick = { viewModel.selectOrder(order) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("search_sort_${order.name.lowercase()}")
                )
            }
            items(MediaContentType.entries) { type ->
                val label = when (type) {
                    MediaContentType.VIDEO -> stringResource(R.string.media_type_video)
                    MediaContentType.IMAGE -> stringResource(R.string.media_type_image)
                }
                FilterChip(
                    selected = state.contentType == type,
                    onClick = { viewModel.selectContentType(type) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
            item(key = "search_hide_downloaded") {
                FilterChip(
                    selected = hideDownloaded,
                    onClick = onToggleHideDownloaded,
                    leadingIcon = {
                        Icon(
                            imageVector = if (hideDownloaded) {
                                Icons.Rounded.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.filter_hide_downloaded)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0x3310B981),
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = StatusSuccess
                    )
                )
            }
        }

        // Супутні теги з відповіді API для уточнення теми
        if (state.hasSearched && state.selectedTags.isNotEmpty() && !state.isLoading) {
            RelatedTagsBar(
                relatedTags = state.relatedTags,
                onAddTag = { viewModel.addTag(it) }
            )
        }

        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            !state.hasSearched -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.search_trending_tags),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        state.trendingTags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .testTag("trending_tag_${tag.name}")
                                    .clickable {
                                        keyboardController?.hide()
                                        viewModel.openSingleTag(tag.name)
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = "#${tag.name}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (tag.count > 0L) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = FormatUtils.formatCount(tag.count),
                                            style = MonoMetricStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.trendingTags.isEmpty()) {
                        Spacer(modifier = Modifier.height(40.dp))
                        Text(
                            text = stringResource(R.string.search_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.search_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            state.errorMessage != null && state.results.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.errorMessage ?: stringResource(R.string.error_generic),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(onClick = { viewModel.submitCurrentInput() }) {
                            Text(text = stringResource(R.string.action_retry))
                        }
                    }
                }
            }
            visibleResults.isEmpty() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Text(
                        text = stringResource(R.string.search_no_results),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (state.fallbackTagSuggestions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.search_maybe_you_meant),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            state.fallbackTagSuggestions.forEach { suggested ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.clickable { viewModel.openSingleTag(suggested) }
                                ) {
                                    Text(
                                        text = "#$suggested",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val shouldLoadMore by remember(gridState, visibleResults.size) {
                    derivedStateOf {
                        val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        visibleResults.isNotEmpty() && last >= visibleResults.size - 6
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
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("search_results_grid")
                    ) {
                        itemsIndexed(
                            items = visibleResults,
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
                                onAuthorClick = {
                                    viewModel.saveGridScrollPosition(
                                        gridState.firstVisibleItemIndex,
                                        gridState.firstVisibleItemScrollOffset
                                    )
                                    onAuthorClick(item.authorUsername)
                                },
                                onTagClick = { tag -> viewModel.openSingleTag(tag) }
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
