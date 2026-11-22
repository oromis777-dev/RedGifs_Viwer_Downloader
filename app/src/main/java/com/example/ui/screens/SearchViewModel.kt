package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.FeedViewMode
import com.example.data.model.MediaContentType
import com.example.data.model.MediaItem
import com.example.data.model.SearchOrder
import com.example.data.model.TagInfo
import com.example.data.network.RedGifsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val submittedQuery: String = "",
    val order: SearchOrder = SearchOrder.TRENDING,
    val contentType: MediaContentType = MediaContentType.VIDEO,
    val viewMode: FeedViewMode = FeedViewMode.GRID,
    val trendingTags: List<TagInfo> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val results: List<MediaItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasSearched: Boolean = false,
    val errorMessage: String? = null,
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val focusedIndex: Int = 0
)

class SearchViewModel(
    private val repository: RedGifsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var suggestionJob: Job? = null

    init {
        loadTrendingTags()
    }

    private fun loadTrendingTags() {
        viewModelScope.launch {
            repository.fetchTrendingTags().onSuccess { tags ->
                _uiState.update { it.copy(trendingTags = tags.take(24)) }
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        suggestionJob?.cancel()
        if (newQuery.trim().length < 2) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(280L)
            repository.fetchTagSuggestions(newQuery).onSuccess { list ->
                _uiState.update { it.copy(suggestions = list) }
            }
        }
    }

    fun clearQuery() {
        suggestionJob?.cancel()
        _uiState.update {
            it.copy(
                query = "",
                submittedQuery = "",
                suggestions = emptyList(),
                results = emptyList(),
                hasSearched = false,
                errorMessage = null,
                viewMode = FeedViewMode.GRID
            )
        }
    }

    fun submitSearch(explicitQuery: String? = null) {
        val target = (explicitQuery ?: _uiState.value.query).trim()
        suggestionJob?.cancel()
        _uiState.update {
            it.copy(
                query = target,
                submittedQuery = target,
                suggestions = emptyList(),
                hasSearched = true,
                focusedIndex = 0
            )
        }
        executeSearch(reset = true)
    }

    fun selectOrder(order: SearchOrder) {
        if (_uiState.value.order == order) return
        _uiState.update { it.copy(order = order) }
        if (_uiState.value.hasSearched) {
            executeSearch(reset = true)
        }
    }

    fun selectContentType(type: MediaContentType) {
        if (_uiState.value.contentType == type) return
        _uiState.update { it.copy(contentType = type) }
        if (_uiState.value.hasSearched) {
            executeSearch(reset = true)
        }
    }

    fun toggleViewMode() {
        _uiState.update {
            it.copy(
                viewMode = if (it.viewMode == FeedViewMode.GRID) {
                    FeedViewMode.VERTICAL_FEED
                } else {
                    FeedViewMode.GRID
                }
            )
        }
    }

    fun setViewMode(mode: FeedViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun setFocusedIndex(index: Int) {
        _uiState.update { it.copy(focusedIndex = index.coerceAtLeast(0)) }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        executeSearch(reset = false)
    }

    private fun executeSearch(reset: Boolean) {
        val state = _uiState.value
        val nextPage = if (reset) 1 else state.currentPage + 1
        _uiState.update {
            it.copy(
                isLoading = reset,
                isLoadingMore = !reset,
                errorMessage = if (reset) null else it.errorMessage
            )
        }

        viewModelScope.launch {
            val res = repository.searchMedia(
                query = state.submittedQuery,
                order = state.order,
                contentType = state.contentType,
                page = nextPage
            )
            res.onSuccess { paged ->
                _uiState.update { cur ->
                    val merged = if (reset) {
                        paged.items
                    } else {
                        val existingIds = cur.results.mapTo(HashSet()) { it.id }
                        cur.results + paged.items.filter { it.id !in existingIds }
                    }
                    cur.copy(
                        results = merged,
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = null,
                        currentPage = paged.page,
                        hasMore = paged.hasMore
                    )
                }
            }.onFailure { err ->
                _uiState.update { cur ->
                    cur.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = err.localizedMessage ?: "Помилка пошуку"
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
                    return SearchViewModel(repository) as T
                }
            }
    }
}
