package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.FeedCategory
import com.example.data.model.MediaItem
import com.example.data.network.RedGifsRepository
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
    val focusedIndex: Int = 0
)

class ExploreViewModel(
    private val repository: RedGifsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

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

    fun setFocusedIndex(index: Int) {
        _uiState.update { it.copy(focusedIndex = index.coerceAtLeast(0)) }
    }

    private fun loadFeed(category: FeedCategory, reset: Boolean) {
        val nextPage = if (reset) 1 else _uiState.value.currentPage + 1
        _uiState.update { state ->
            state.copy(
                category = category,
                isLoading = reset,
                isLoadingMore = !reset,
                errorMessage = if (reset) null else state.errorMessage,
                focusedIndex = if (reset) 0 else state.focusedIndex
            )
        }

        viewModelScope.launch {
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
