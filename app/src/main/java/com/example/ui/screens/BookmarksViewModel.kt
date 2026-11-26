package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.BookmarkedCreatorEntity
import com.example.data.local.BookmarkedTagEntity
import com.example.data.local.BookmarksRepository
import com.example.data.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BookmarkTab {
    CREATORS,
    VIDEOS,
    TAGS
}

data class BookmarksUiState(
    val selectedTab: BookmarkTab = BookmarkTab.CREATORS,
    val creators: List<BookmarkedCreatorEntity> = emptyList(),
    val videos: List<MediaItem> = emptyList(),
    val tags: List<BookmarkedTagEntity> = emptyList()
)

class BookmarksViewModel(
    private val repository: BookmarksRepository
) : ViewModel() {

    private val selectedTabFlow = MutableStateFlow(BookmarkTab.CREATORS)

    val uiState: StateFlow<BookmarksUiState> = combine(
        selectedTabFlow,
        repository.bookmarkedCreators,
        repository.bookmarkedMedia,
        repository.bookmarkedTags
    ) { tab, creators, videos, tags ->
        BookmarksUiState(
            selectedTab = tab,
            creators = creators,
            videos = videos,
            tags = tags
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BookmarksUiState()
    )

    fun selectTab(tab: BookmarkTab) {
        selectedTabFlow.value = tab
    }

    fun removeCreator(username: String) {
        viewModelScope.launch {
            repository.removeCreator(username)
        }
    }

    fun removeVideo(gifId: String) {
        viewModelScope.launch {
            repository.removeMedia(gifId)
        }
    }

    fun removeTag(tagName: String) {
        viewModelScope.launch {
            repository.removeTag(tagName)
        }
    }

    companion object {
        fun factory(repository: BookmarksRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return BookmarksViewModel(repository) as T
                }
            }
    }
}
