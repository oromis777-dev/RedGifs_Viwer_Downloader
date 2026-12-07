package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.CreatorProfile
import com.example.data.model.MediaItem
import com.example.data.network.RedGifsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreatorProfileUiState(
    val username: String = "",
    val profile: CreatorProfile? = null,
    val items: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val inFeedPlayer: Boolean = false,
    val focusedIndex: Int = 0,
    val openedFromMediaId: String? = null,
    val focusedMediaId: String? = null,
    val gridFirstVisibleItemIndex: Int = 0,
    val gridFirstVisibleItemScrollOffset: Int = 0,
    val pendingScrollToMediaId: String? = null
)

class CreatorProfileViewModel(
    private val username: String,
    private val repository: RedGifsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreatorProfileUiState(username = username))
    val uiState: StateFlow<CreatorProfileUiState> = _uiState.asStateFlow()

    private var initialLoadJob: Job? = null
    private var loadMoreJob: Job? = null

    init {
        loadInitial()
    }

    fun retry() = loadInitial()

    fun openPlayerAt(
        index: Int,
        mediaId: String,
        gridIndex: Int,
        gridOffset: Int
    ) {
        _uiState.update {
            it.copy(
                inFeedPlayer = true,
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
            if (!cur.inFeedPlayer) return@update cur
            val swipedToAnotherVideo = cur.focusedMediaId != null &&
                cur.focusedMediaId != cur.openedFromMediaId
            cur.copy(
                inFeedPlayer = false,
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

    private fun loadInitial() {
        initialLoadJob?.cancel()
        loadMoreJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                errorMessage = null,
                inFeedPlayer = false,
                focusedIndex = 0,
                openedFromMediaId = null,
                focusedMediaId = null,
                gridFirstVisibleItemIndex = 0,
                gridFirstVisibleItemScrollOffset = 0,
                pendingScrollToMediaId = null
            )
        }
        initialLoadJob = viewModelScope.launch {
            val profileDeferred = async { repository.fetchCreatorProfile(username) }
            val mediaDeferred = async { repository.fetchCreatorMedia(username, page = 1) }

            val profileRes = profileDeferred.await()
            val mediaRes = mediaDeferred.await()

            val profile = profileRes.getOrNull() ?: CreatorProfile(
                username = username,
                displayName = username,
                description = "",
                followers = 0L,
                views = 0L,
                mediaCount = mediaRes.getOrNull()?.totalItems ?: 0,
                verified = false,
                avatarUrl = null
            )

            mediaRes.onSuccess { paged ->
                _uiState.update {
                    it.copy(
                        profile = profile,
                        items = paged.items,
                        isLoading = false,
                        errorMessage = null,
                        currentPage = paged.page,
                        hasMore = paged.hasMore
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        profile = profile,
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Не вдалося завантажити профіль"
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        val nextPage = state.currentPage + 1
        _uiState.update { it.copy(isLoadingMore = true) }

        loadMoreJob = viewModelScope.launch {
            repository.fetchCreatorMedia(username = username, page = nextPage)
                .onSuccess { paged ->
                    _uiState.update { cur ->
                        val existing = cur.items.mapTo(HashSet()) { it.id }
                        cur.copy(
                            items = cur.items + paged.items.filter { it.id !in existing },
                            isLoadingMore = false,
                            currentPage = paged.page,
                            hasMore = paged.hasMore
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    companion object {
        fun factory(
            username: String,
            repository: RedGifsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CreatorProfileViewModel(username, repository) as T
            }
        }
    }
}
