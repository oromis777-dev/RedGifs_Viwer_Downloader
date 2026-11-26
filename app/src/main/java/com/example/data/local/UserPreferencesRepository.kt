package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DefaultDownloadQuality
import com.example.data.model.FeedViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.redFlowDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "redflow_preferences"
)

data class UserPreferences(
    val maxConcurrentDownloads: Int = 2,
    val defaultDownloadQuality: DefaultDownloadQuality = DefaultDownloadQuality.ASK,
    val feedViewMode: FeedViewMode = FeedViewMode.GRID,
    val autoplayMuted: Boolean = false,
    val hideDownloadedInGrid: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
        val DEFAULT_DOWNLOAD_QUALITY = stringPreferencesKey("default_download_quality")
        val FEED_VIEW_MODE = stringPreferencesKey("feed_view_mode")
        val AUTOPLAY_MUTED = booleanPreferencesKey("autoplay_muted")
        val HIDE_DOWNLOADED_IN_GRID = booleanPreferencesKey("hide_downloaded_in_grid")
    }

    val preferencesFlow: Flow<UserPreferences> = context.redFlowDataStore.data.map { prefs ->
        UserPreferences(
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT_DOWNLOADS] ?: 2).coerceIn(1, 5),
            defaultDownloadQuality = prefs[Keys.DEFAULT_DOWNLOAD_QUALITY]
                ?.let { runCatching { DefaultDownloadQuality.valueOf(it) }.getOrNull() }
                ?: DefaultDownloadQuality.ASK,
            feedViewMode = prefs[Keys.FEED_VIEW_MODE]
                ?.let { runCatching { FeedViewMode.valueOf(it) }.getOrNull() }
                ?: FeedViewMode.GRID,
            autoplayMuted = prefs[Keys.AUTOPLAY_MUTED] ?: false,
            hideDownloadedInGrid = prefs[Keys.HIDE_DOWNLOADED_IN_GRID] ?: false
        )
    }

    suspend fun setMaxConcurrentDownloads(limit: Int) {
        context.redFlowDataStore.edit { prefs ->
            prefs[Keys.MAX_CONCURRENT_DOWNLOADS] = limit.coerceIn(1, 5)
        }
    }

    suspend fun setDefaultDownloadQuality(quality: DefaultDownloadQuality) {
        context.redFlowDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_DOWNLOAD_QUALITY] = quality.name
        }
    }

    suspend fun setFeedViewMode(mode: FeedViewMode) {
        context.redFlowDataStore.edit { prefs ->
            prefs[Keys.FEED_VIEW_MODE] = mode.name
        }
    }

    suspend fun setAutoplayMuted(muted: Boolean) {
        context.redFlowDataStore.edit { prefs ->
            prefs[Keys.AUTOPLAY_MUTED] = muted
        }
    }

    suspend fun setHideDownloadedInGrid(hide: Boolean) {
        context.redFlowDataStore.edit { prefs ->
            prefs[Keys.HIDE_DOWNLOADED_IN_GRID] = hide
        }
    }
}
