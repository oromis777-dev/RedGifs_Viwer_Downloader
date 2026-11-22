package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.DefaultDownloadQuality
import com.example.download.DownloadCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DownloadFilterTab {
    ACTIVE,
    COMPLETED,
    FAILED
}

data class DownloadsUiState(
    val selectedTab: DownloadFilterTab = DownloadFilterTab.ACTIVE,
    val allItems: List<DownloadEntity> = emptyList(),
    val filteredItems: List<DownloadEntity> = emptyList(),
    val activeCount: Int = 0,
    val pausedCount: Int = 0,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val totalSpeedBytesPerSec: Long = 0L,
    val preferences: UserPreferences = UserPreferences()
)

class DownloadsViewModel(
    private val coordinator: DownloadCoordinator,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val selectedTabFlow = MutableStateFlow(DownloadFilterTab.ACTIVE)

    val uiState: StateFlow<DownloadsUiState> = combine(
        selectedTabFlow,
        coordinator.allDownloads,
        preferencesRepository.preferencesFlow
    ) { tab, all, prefs ->
        val active = all.filter {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.PAUSED
        }
        val completed = all.filter { it.status == DownloadStatus.COMPLETED }
        val failed = all.filter { it.status == DownloadStatus.FAILED }
        val speed = all.filter { it.status == DownloadStatus.DOWNLOADING }
            .sumOf { it.speedBytesPerSec }

        val visible = when (tab) {
            DownloadFilterTab.ACTIVE -> active
            DownloadFilterTab.COMPLETED -> completed
            DownloadFilterTab.FAILED -> failed
        }

        DownloadsUiState(
            selectedTab = tab,
            allItems = all,
            filteredItems = visible,
            activeCount = active.size,
            pausedCount = active.count { it.status == DownloadStatus.PAUSED },
            completedCount = completed.size,
            failedCount = failed.size,
            totalSpeedBytesPerSec = speed,
            preferences = prefs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DownloadsUiState()
    )

    fun selectTab(tab: DownloadFilterTab) {
        selectedTabFlow.value = tab
    }

    fun pause(id: String) = coordinator.pause(id)
    fun resume(id: String) = coordinator.resume(id)
    fun retry(id: String) = coordinator.retry(id)
    fun cancel(id: String) = coordinator.cancel(id)
    fun pauseAll() = coordinator.pauseAll()
    fun resumeAll() = coordinator.resumeAll()
    fun clearCompleted() = coordinator.clearCompleted()

    fun deleteItem(entity: DownloadEntity, deleteFromGallery: Boolean) {
        coordinator.deleteEntry(entity, deleteFromGallery)
    }

    fun setMaxConcurrentDownloads(limit: Int) {
        viewModelScope.launch {
            preferencesRepository.setMaxConcurrentDownloads(limit)
        }
    }

    fun setDefaultDownloadQuality(quality: DefaultDownloadQuality) {
        viewModelScope.launch {
            preferencesRepository.setDefaultDownloadQuality(quality)
        }
    }

    companion object {
        fun factory(
            coordinator: DownloadCoordinator,
            preferencesRepository: UserPreferencesRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DownloadsViewModel(coordinator, preferencesRepository) as T
            }
        }
    }
}
