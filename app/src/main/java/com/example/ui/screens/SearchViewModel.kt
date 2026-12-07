package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.CreatorProfile
import com.example.data.model.FeedViewMode
import com.example.data.model.MediaContentType
import com.example.data.model.MediaItem
import com.example.data.model.SearchMode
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
    val mode: SearchMode = SearchMode.TAGS,
    val query: String = "",
    val selectedTags: List<String> = emptyList(),
    val relatedTags: List<String> = emptyList(),
    val fallbackTagSuggestions: List<String> = emptyList(),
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
    val focusedIndex: Int = 0,
    val resultsContextId: Long = 0L,
    val gridFirstVisibleItemIndex: Int = 0,
    val gridFirstVisibleItemScrollOffset: Int = 0,
    val openedFromMediaId: String? = null,
    val focusedMediaId: String? = null,
    val pendingScrollToMediaId: String? = null,
    // Стан режиму «Автори»
    val creatorQuery: String = "",
    val submittedCreatorQuery: String = "",
    val creatorResults: List<CreatorProfile> = emptyList(),
    val isLoadingCreators: Boolean = false,
    val isLoadingMoreCreators: Boolean = false,
    val hasSearchedCreators: Boolean = false,
    val creatorsErrorMessage: String? = null,
    val creatorsPage: Int = 1,
    val creatorsHasMore: Boolean = false
) {
    val activeTagHeader: String
        get() = selectedTags.joinToString(" + ") { "#$it" }
}

class SearchViewModel(
    private val repository: RedGifsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var suggestionJob: Job? = null
    private var tagSearchJob: Job? = null
    private var creatorSearchJob: Job? = null
    private var creatorDebounceJob: Job? = null

    init {
        loadTrendingTags()
    }

    private fun loadTrendingTags() {
        viewModelScope.launch {
            repository.fetchTrendingTags().onSuccess { tags ->
                _uiState.update { it.copy(trendingTags = tags.take(28)) }
            }
        }
    }

    fun selectMode(mode: SearchMode) {
        if (_uiState.value.mode == mode) return
        _uiState.update {
            it.copy(
                mode = mode,
                viewMode = FeedViewMode.GRID
            )
        }
        val state = _uiState.value
        if (mode == SearchMode.CREATORS && state.creatorQuery.trim().length >= 2 && !state.hasSearchedCreators) {
            submitCreatorSearch()
        }
    }

    fun onQueryChange(newQuery: String) {
        val currentMode = _uiState.value.mode
        if (currentMode == SearchMode.CREATORS) {
            _uiState.update { it.copy(creatorQuery = newQuery) }
            creatorDebounceJob?.cancel()
            val cleaned = newQuery.trim().removePrefix("@").trim()
            if (cleaned.length < 2) {
                if (cleaned.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            submittedCreatorQuery = "",
                            creatorResults = emptyList(),
                            hasSearchedCreators = false,
                            creatorsErrorMessage = null
                        )
                    }
                }
                return
            }
            creatorDebounceJob = viewModelScope.launch {
                delay(380L)
                submitCreatorSearch(newQuery)
            }
            return
        }

        _uiState.update { it.copy(query = newQuery) }
        suggestionJob?.cancel()
        val lastToken = newQuery.substringAfterLast(",").trim().removePrefix("#").trim()
        if (lastToken.length < 2) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(260L)
            repository.fetchTagSuggestions(lastToken).onSuccess { list ->
                val activeLower = _uiState.value.selectedTags.mapTo(HashSet()) { it.lowercase() }
                val filtered = list.filter { it.lowercase() !in activeLower }
                _uiState.update { it.copy(suggestions = filtered) }
            }
        }
    }

    fun clearInputOrAll() {
        val state = _uiState.value
        if (state.mode == SearchMode.CREATORS) {
            creatorDebounceJob?.cancel()
            creatorSearchJob?.cancel()
            _uiState.update {
                it.copy(
                    creatorQuery = "",
                    submittedCreatorQuery = "",
                    creatorResults = emptyList(),
                    hasSearchedCreators = false,
                    isLoadingCreators = false,
                    isLoadingMoreCreators = false,
                    creatorsErrorMessage = null,
                    creatorsPage = 1,
                    creatorsHasMore = false
                )
            }
            return
        }
        suggestionJob?.cancel()
        if (state.query.isNotEmpty()) {
            _uiState.update { it.copy(query = "", suggestions = emptyList()) }
        } else {
            clearAllTags()
        }
    }

    fun clearAllTags() {
        suggestionJob?.cancel()
        tagSearchJob?.cancel()
        _uiState.update {
            it.copy(
                query = "",
                selectedTags = emptyList(),
                relatedTags = emptyList(),
                fallbackTagSuggestions = emptyList(),
                suggestions = emptyList(),
                results = emptyList(),
                hasSearched = false,
                isLoading = false,
                isLoadingMore = false,
                errorMessage = null,
                viewMode = FeedViewMode.GRID,
                focusedIndex = 0,
                currentPage = 1,
                hasMore = false,
                resultsContextId = it.resultsContextId + 1L,
                gridFirstVisibleItemIndex = 0,
                gridFirstVisibleItemScrollOffset = 0,
                openedFromMediaId = null,
                focusedMediaId = null,
                pendingScrollToMediaId = null
            )
        }
    }

    /**
     * Відкриває конкретний тег із будь-якого іншого екрана (Стрічка, Картка, Закладки, Профіль).
     * Гарантовано скидає режим на TAGS і GRID, замінюючи активну добірку на цей тег і позицію скролу на 0.
     */
    fun openSingleTag(rawTag: String) {
        val cleaned = normalizeSingleTag(rawTag) ?: return
        suggestionJob?.cancel()
        _uiState.update {
            it.copy(
                mode = SearchMode.TAGS,
                query = "",
                selectedTags = listOf(cleaned),
                relatedTags = emptyList(),
                fallbackTagSuggestions = emptyList(),
                suggestions = emptyList(),
                hasSearched = true,
                viewMode = FeedViewMode.GRID,
                focusedIndex = 0,
                resultsContextId = it.resultsContextId + 1L,
                gridFirstVisibleItemIndex = 0,
                gridFirstVisibleItemScrollOffset = 0,
                openedFromMediaId = null,
                focusedMediaId = null,
                pendingScrollToMediaId = null
            )
        }
        executeTagSearch(reset = true)
    }

    /**
     * Додає тег до поточної комбінації (до 5 тегів одночасно) і оновлює видачу з позиції 0.
     */
    fun addTag(rawTag: String) {
        val cleaned = normalizeSingleTag(rawTag) ?: return
        suggestionJob?.cancel()
        val currentState = _uiState.value
        val current = currentState.selectedTags
        val exists = current.any { it.equals(cleaned, ignoreCase = true) }
        if (exists && currentState.hasSearched && currentState.results.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    mode = SearchMode.TAGS,
                    query = "",
                    suggestions = emptyList()
                )
            }
            return
        }
        val updated = when {
            exists -> current
            current.size >= MAX_COMBINED_TAGS -> current.drop(1) + cleaned
            else -> current + cleaned
        }
        _uiState.update {
            it.copy(
                mode = SearchMode.TAGS,
                query = "",
                selectedTags = updated,
                suggestions = emptyList(),
                fallbackTagSuggestions = emptyList(),
                hasSearched = true,
                viewMode = FeedViewMode.GRID,
                focusedIndex = 0,
                resultsContextId = it.resultsContextId + 1L,
                gridFirstVisibleItemIndex = 0,
                gridFirstVisibleItemScrollOffset = 0,
                openedFromMediaId = null,
                focusedMediaId = null,
                pendingScrollToMediaId = null
            )
        }
        executeTagSearch(reset = true)
    }

    fun removeTag(tag: String) {
        val updated = _uiState.value.selectedTags.filterNot { it.equals(tag, ignoreCase = true) }
        if (updated.isEmpty()) {
            clearAllTags()
            return
        }
        _uiState.update {
            it.copy(
                selectedTags = updated,
                fallbackTagSuggestions = emptyList(),
                viewMode = FeedViewMode.GRID,
                focusedIndex = 0,
                resultsContextId = it.resultsContextId + 1L,
                gridFirstVisibleItemIndex = 0,
                gridFirstVisibleItemScrollOffset = 0,
                openedFromMediaId = null,
                focusedMediaId = null,
                pendingScrollToMediaId = null
            )
        }
        executeTagSearch(reset = true)
    }

    fun submitCurrentInput() {
        val state = _uiState.value
        if (state.mode == SearchMode.CREATORS) {
            submitCreatorSearch()
            return
        }

        suggestionJob?.cancel()
        val rawTokens = state.query
            .split(",")
            .mapNotNull { normalizeSingleTag(it) }

        if (rawTokens.isNotEmpty()) {
            val merged = (state.selectedTags + rawTokens)
                .distinctBy { it.lowercase() }
                .takeLast(MAX_COMBINED_TAGS)
            _uiState.update {
                it.copy(
                    query = "",
                    selectedTags = merged,
                    suggestions = emptyList(),
                    fallbackTagSuggestions = emptyList(),
                    hasSearched = true,
                    viewMode = FeedViewMode.GRID,
                    focusedIndex = 0,
                    resultsContextId = it.resultsContextId + 1L,
                    gridFirstVisibleItemIndex = 0,
                    gridFirstVisibleItemScrollOffset = 0,
                    openedFromMediaId = null,
                    focusedMediaId = null,
                    pendingScrollToMediaId = null
                )
            }
            executeTagSearch(reset = true)
        } else if (state.selectedTags.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    resultsContextId = it.resultsContextId + 1L,
                    gridFirstVisibleItemIndex = 0,
                    gridFirstVisibleItemScrollOffset = 0,
                    focusedIndex = 0,
                    openedFromMediaId = null,
                    focusedMediaId = null,
                    pendingScrollToMediaId = null
                )
            }
            executeTagSearch(reset = true)
        }
    }

    fun submitCreatorSearch(explicitQuery: String? = null) {
        val target = (explicitQuery ?: _uiState.value.creatorQuery).trim()
        val cleaned = target.removePrefix("@").trim()
        creatorDebounceJob?.cancel()
        if (cleaned.isBlank()) return
        _uiState.update {
            it.copy(
                creatorQuery = target,
                submittedCreatorQuery = cleaned,
                hasSearchedCreators = true
            )
        }
        executeCreatorSearch(reset = true)
    }

    fun selectOrder(order: SearchOrder) {
        if (_uiState.value.order == order) return
        val willSearch = _uiState.value.hasSearched && _uiState.value.selectedTags.isNotEmpty()
        _uiState.update {
            it.copy(
                order = order,
                resultsContextId = if (willSearch) it.resultsContextId + 1L else it.resultsContextId,
                gridFirstVisibleItemIndex = if (willSearch) 0 else it.gridFirstVisibleItemIndex,
                gridFirstVisibleItemScrollOffset = if (willSearch) 0 else it.gridFirstVisibleItemScrollOffset,
                focusedIndex = if (willSearch) 0 else it.focusedIndex,
                openedFromMediaId = if (willSearch) null else it.openedFromMediaId,
                focusedMediaId = if (willSearch) null else it.focusedMediaId,
                pendingScrollToMediaId = if (willSearch) null else it.pendingScrollToMediaId
            )
        }
        if (willSearch) {
            executeTagSearch(reset = true)
        }
    }

    fun selectContentType(type: MediaContentType) {
        if (_uiState.value.contentType == type) return
        val willSearch = _uiState.value.hasSearched && _uiState.value.selectedTags.isNotEmpty()
        _uiState.update {
            it.copy(
                contentType = type,
                resultsContextId = if (willSearch) it.resultsContextId + 1L else it.resultsContextId,
                gridFirstVisibleItemIndex = if (willSearch) 0 else it.gridFirstVisibleItemIndex,
                gridFirstVisibleItemScrollOffset = if (willSearch) 0 else it.gridFirstVisibleItemScrollOffset,
                focusedIndex = if (willSearch) 0 else it.focusedIndex,
                openedFromMediaId = if (willSearch) null else it.openedFromMediaId,
                focusedMediaId = if (willSearch) null else it.focusedMediaId,
                pendingScrollToMediaId = if (willSearch) null else it.pendingScrollToMediaId
            )
        }
        if (willSearch) {
            executeTagSearch(reset = true)
        }
    }

    fun openPlayerAt(
        index: Int,
        mediaId: String?,
        gridIndex: Int,
        gridOffset: Int
    ) {
        _uiState.update {
            it.copy(
                viewMode = FeedViewMode.VERTICAL_FEED,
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

    fun closePlayer() {
        _uiState.update { cur ->
            if (cur.viewMode != FeedViewMode.VERTICAL_FEED) return@update cur
            val swipedToAnotherVideo = cur.focusedMediaId != null &&
                cur.focusedMediaId != cur.openedFromMediaId
            cur.copy(
                viewMode = FeedViewMode.GRID,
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

    fun setViewMode(mode: FeedViewMode) {
        if (mode == FeedViewMode.GRID) {
            closePlayer()
        } else {
            _uiState.update { it.copy(viewMode = mode) }
        }
    }

    fun setFocusedIndex(index: Int) {
        _uiState.update { it.copy(focusedIndex = index.coerceAtLeast(0)) }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.mode == SearchMode.CREATORS) {
            if (state.isLoadingCreators || state.isLoadingMoreCreators || !state.creatorsHasMore) return
            executeCreatorSearch(reset = false)
            return
        }
        if (state.isLoading || state.isLoadingMore || !state.hasMore || state.selectedTags.isEmpty()) return
        executeTagSearch(reset = false)
    }

    private fun executeTagSearch(reset: Boolean) {
        val state = _uiState.value
        val tagsToQuery = state.selectedTags
        if (tagsToQuery.isEmpty()) return

        if (reset) {
            tagSearchJob?.cancel()
        }
        val nextPage = if (reset) 1 else state.currentPage + 1
        _uiState.update {
            it.copy(
                isLoading = reset,
                isLoadingMore = !reset,
                errorMessage = if (reset) null else it.errorMessage,
                fallbackTagSuggestions = if (reset) emptyList() else it.fallbackTagSuggestions
            )
        }

        tagSearchJob = viewModelScope.launch {
            val res = repository.searchMediaByTags(
                tags = tagsToQuery,
                order = state.order,
                contentType = state.contentType,
                page = nextPage
            )
            res.onSuccess { paged ->
                val selectedLower = tagsToQuery.mapTo(HashSet()) { it.lowercase() }
                val filteredRelated = paged.relatedTags
                    .filter { it.lowercase() !in selectedLower }
                    .take(18)

                // Якщо запит за одним тегом дав 0 результатів, підтягуємо схожі реальні теги
                val fallbackSuggestions = if (reset && paged.items.isEmpty() && tagsToQuery.size == 1) {
                    repository.fetchTagSuggestions(tagsToQuery.first())
                        .getOrDefault(emptyList())
                        .filter { !it.equals(tagsToQuery.first(), ignoreCase = true) }
                        .take(8)
                } else {
                    emptyList()
                }

                _uiState.update { cur ->
                    val merged = if (reset) {
                        paged.items
                    } else {
                        val existingIds = cur.results.mapTo(HashSet()) { it.id }
                        cur.results + paged.items.filter { it.id !in existingIds }
                    }
                    cur.copy(
                        results = merged,
                        relatedTags = if (reset || cur.relatedTags.isEmpty()) filteredRelated else cur.relatedTags,
                        fallbackTagSuggestions = if (reset) fallbackSuggestions else cur.fallbackTagSuggestions,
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

    private fun executeCreatorSearch(reset: Boolean) {
        val state = _uiState.value
        val query = state.submittedCreatorQuery
        if (query.isBlank()) return

        if (reset) {
            creatorSearchJob?.cancel()
        }
        val nextPage = if (reset) 1 else state.creatorsPage + 1
        _uiState.update {
            it.copy(
                isLoadingCreators = reset,
                isLoadingMoreCreators = !reset,
                creatorsErrorMessage = if (reset) null else it.creatorsErrorMessage
            )
        }

        creatorSearchJob = viewModelScope.launch {
            val res = repository.searchCreators(
                query = query,
                page = nextPage
            )
            res.onSuccess { paged ->
                _uiState.update { cur ->
                    val merged = if (reset) {
                        paged.items
                    } else {
                        val existing = cur.creatorResults.mapTo(HashSet()) { it.username.lowercase() }
                        cur.creatorResults + paged.items.filter { it.username.lowercase() !in existing }
                    }
                    cur.copy(
                        creatorResults = merged,
                        isLoadingCreators = false,
                        isLoadingMoreCreators = false,
                        creatorsErrorMessage = null,
                        creatorsPage = paged.page,
                        creatorsHasMore = paged.hasMore
                    )
                }
            }.onFailure { err ->
                _uiState.update { cur ->
                    cur.copy(
                        isLoadingCreators = false,
                        isLoadingMoreCreators = false,
                        creatorsErrorMessage = err.localizedMessage ?: "Помилка пошуку авторів"
                    )
                }
            }
        }
    }

    private fun normalizeSingleTag(raw: String): String? {
        val cleaned = raw.trim().removePrefix("#").trim()
        return cleaned.takeIf { it.isNotBlank() }
    }

    companion object {
        private const val MAX_COMBINED_TAGS = 5

        fun factory(repository: RedGifsRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SearchViewModel(repository) as T
                }
            }
    }
}
