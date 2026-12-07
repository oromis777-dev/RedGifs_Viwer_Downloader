package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.FeedCategory
import com.example.data.model.MediaItem
import com.example.data.network.RedGifsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreUiState(
    val category: FeedCategory = FeedCategory.TRENDING,
    val items: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val currentPage: Int = 1,
    val hasMore: Boolean = true,
    val focusedIndex: Int = 0,
    val feedContextId: Long = 0L,
    val gridFirstVisibleItemIndex: Int = 0,
    val gridFirstVisibleItemScrollOffset: Int = 0,
    val openedFromMediaId: String? = null,
    val focusedMediaId: String? = null,
    val pendingScrollToMediaId: String? = null
)

class ExploreViewModel(
    private val repository: RedGifsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private var feedJob: Job? = null

    init {
        loadFeed(category = FeedCategory.TRENDING, reset = true)
    }

    fun selectCategory(category: FeedCategory) {
        if (_uiState.value.category == category && _uiState.value.items.isNotEmpty()) return
        loadFeed(category = category, reset = true)
    }

    fun refresh() {
        loadFeed(category = _uiState.value.category, reset = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        loadFeed(category = state.category, reset = false)
    }

    fun openFeedAt(
        index: Int,
        mediaId: String?,
        gridIndex: Int,
        gridOffset: Int
    ) {
        _uiState.update {
            it.copy(
                focusedIndex = index.coerceAtLeast(0),
                openedFromMediaId = mediaId,
                focusedMediaId = mediaId,
                gridFirstVisibleItemIndex = gridIndex.coerceAtLeast(0),
                gridFirstVisibleItemScrollOffset = gridOffset.coerceAtLeast(0),
                pendingScrollToMediaId = null
            )
        }
    }

    fun onFeedPageChanged(index: Int, mediaId: String?) {
        _uiState.update {
            it.copy(
                focusedIndex = index.coerceAtLeast(0),
                focusedMediaId = mediaId ?: it.focusedMediaId
            )
        }
    }

    fun prepareReturnToGrid() {
        _uiState.update { cur ->
            val swipedToAnotherVideo = cur.focusedMediaId != null &&
                cur.focusedMediaId != cur.openedFromMediaId
            cur.copy(
                pendingScrollToMediaId = if (swipedToAnotherVideo) cur.focusedMediaId else null
            )
        }
    }

    fun saveGridScrollPosition(index: Int, offset: Int) {
        val safeIndex = index.coerceAtLeast(0)
        val safeOffset = offset.coerceAtLeast(0)
        val cur = _uiState.value
        if (cur.gridFirstVisibleItemIndex == safeIndex && cur.gridFirstVisibleItemScrollOffset == safeOffset) {
            return
        }
        _uiState.update {
            it.copy(
                gridFirstVisibleItemIndex = safeIndex,
                gridFirstVisibleItemScrollOffset = safeOffset
            )
        }
    }

    fun consumePendingScroll(appliedGridIndex: Int? = null, appliedGridOffset: Int = 0) {
        _uiState.update { cur ->
            cur.copy(
                pendingScrollToMediaId = null,
                gridFirstVisibleItemIndex = appliedGridIndex?.coerceAtLeast(0) ?: cur.gridFirstVisibleItemIndex,
                gridFirstVisibleItemScrollOffset = if (appliedGridIndex != null) {
                    appliedGridOffset.coerceAtLeast(0)
                } else {
                    cur.gridFirstVisibleItemScrollOffset
                }
            )
        }
    }

    private fun loadFeed(category: FeedCategory, reset: Boolean) {
        if (reset) {
            feedJob?.cancel()
        }
        val nextPage = if (reset) 1 else _uiState.value.currentPage + 1
        _uiState.update { state ->
            state.copy(
                category = category,
                isLoading = reset,
                isLoadingMore = !reset,
                errorMessage = if (reset) null else state.errorMessage,
                focusedIndex = if (reset) 0 else state.focusedIndex,
                feedContextId = if (reset) state.feedContextId + 1L else state.feedContextId,
                gridFirstVisibleItemIndex = if (reset) 0 else state.gridFirstVisibleItemIndex,
                gridFirstVisibleItemScrollOffset = if (reset) 0 else state.gridFirstVisibleItemScrollOffset,
                openedFromMediaId = if (reset) null else state.openedFromMediaId,
                focusedMediaId = if (reset) null else state.focusedMediaId,
                pendingScrollToMediaId = if (reset) null else state.pendingScrollToMediaId
            )
        }

        feedJob = viewModelScope.launch {
            val result = repository.fetchFeed(category = category, page = nextPage)
            result.onSuccess { paged ->
                _uiState.update { state ->
                    val merged = if (reset) {
                        paged.items
                    } else {
                        val existingIds = state.items.mapTo(HashSet()) { it.id }
                        state.items + paged.items.filter { it.id !in existingIds }
                    }
                    state.copy(
                        items = merged,
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = null,
                        currentPage = paged.page,
                        hasMore = paged.hasMore
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = err.localizedMessage ?: "Помилка завантаження стрічки"
                    )
                }
            }
        }
    }

    companion object {
        fun factory(repository: RedGifsRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ExploreViewModel(repository) as T
                }
            }
    }
}
