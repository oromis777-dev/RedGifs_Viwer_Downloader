package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadQuality
import com.example.data.local.DownloadStatus
import com.example.data.local.UserPreferences
import com.example.data.model.CreatorProfile
import com.example.data.model.DefaultDownloadQuality
import com.example.data.model.MediaItem
import com.example.download.EnqueueOutcome
import com.example.ui.components.QualityPickerSheet
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.BookmarksViewModel
import com.example.ui.screens.CreatorProfileScreen
import com.example.ui.screens.CreatorProfileViewModel
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.DownloadsViewModel
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.ExploreViewModel
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SearchViewModel
import kotlinx.coroutines.launch

object Routes {
    const val EXPLORE = "explore"
    const val SEARCH = "search"
    const val BOOKMARKS = "bookmarks"
    const val DOWNLOADS = "downloads"
    const val CREATOR = "creator/{username}"

    fun creator(username: String): String = "creator/${Uri.encode(username)}"
}

private data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_LEVEL_TABS = listOf(
    TopLevelTab(
        route = Routes.EXPLORE,
        labelRes = R.string.nav_explore,
        selectedIcon = Icons.Rounded.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_tab_explore"
    ),
    TopLevelTab(
        route = Routes.SEARCH,
        labelRes = R.string.nav_search,
        selectedIcon = Icons.Rounded.Search,
        unselectedIcon = Icons.Outlined.Search,
        testTag = "nav_tab_search"
    ),
    TopLevelTab(
        route = Routes.BOOKMARKS,
        labelRes = R.string.nav_bookmarks,
        selectedIcon = Icons.Rounded.Bookmark,
        unselectedIcon = Icons.Outlined.BookmarkBorder,
        testTag = "nav_tab_bookmarks"
    ),
    TopLevelTab(
        route = Routes.DOWNLOADS,
        labelRes = R.string.nav_downloads,
        selectedIcon = Icons.Rounded.Download,
        unselectedIcon = Icons.Outlined.Download,
        testTag = "nav_tab_downloads"
    )
)

@Composable
fun RedFlowApp(
    container: AppContainer,
    openDownloadsSignal: Int
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val exploreViewModel: ExploreViewModel = viewModel(
        factory = ExploreViewModel.factory(container.mediaRepository)
    )
    val searchViewModel: SearchViewModel = viewModel(
        factory = SearchViewModel.factory(container.mediaRepository)
    )
    val bookmarksViewModel: BookmarksViewModel = viewModel(
        factory = BookmarksViewModel.factory(container.bookmarksRepository)
    )
    val downloadsViewModel: DownloadsViewModel = viewModel(
        factory = DownloadsViewModel.factory(
            container.downloadCoordinator,
            container.preferencesRepository
        )
    )

    val preferences by container.preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = UserPreferences()
    )
    val allDownloads by container.downloadCoordinator.allDownloads.collectAsStateWithLifecycle(
        initialValue = emptyList()
    )
    val activeDownloadsCount by container.downloadCoordinator.activeCountFlow.collectAsStateWithLifecycle(
        initialValue = 0
    )
    val downloadedHistoryGifIds by container.bookmarksRepository.downloadedHistoryGifIds
        .collectAsStateWithLifecycle(initialValue = emptySet())
    val bookmarkedMediaIds by container.bookmarksRepository.bookmarkedMediaIds
        .collectAsStateWithLifecycle(initialValue = emptySet())
    val bookmarkedCreatorUsernames by container.bookmarksRepository.bookmarkedCreatorUsernames
        .collectAsStateWithLifecycle(initialValue = emptySet())
    val bookmarkedTagNamesLower by container.bookmarksRepository.bookmarkedTagNamesLower
        .collectAsStateWithLifecycle(initialValue = emptySet())

    val downloadsByGifId: Map<String, DownloadEntity> = remember(allDownloads) {
        allDownloads
            .sortedByDescending { it.updatedAt }
            .associateBy { it.gifId }
    }

    // Постійний набір завантажених відео (історія + активні завершені)
    val downloadedGifIds: Set<String> = remember(downloadedHistoryGifIds, allDownloads) {
        buildSet {
            addAll(downloadedHistoryGifIds)
            allDownloads.forEach { entity ->
                if (entity.status == DownloadStatus.COMPLETED) {
                    add(entity.gifId)
                }
            }
        }
    }

    var qualitySheetMedia by remember { mutableStateOf<MediaItem?>(null) }
    var pendingDownloadAfterPermission by remember { mutableStateOf<Pair<MediaItem, DownloadQuality>?>(null) }

    fun performEnqueue(item: MediaItem, quality: DownloadQuality) {
        coroutineScope.launch {
            val outcome = container.downloadCoordinator.enqueue(item, quality)
            val msg = when (outcome) {
                EnqueueOutcome.ENQUEUED -> context.getString(R.string.snackbar_download_queued, quality.name)
                EnqueueOutcome.ALREADY_EXISTS -> context.getString(R.string.snackbar_download_exists)
                EnqueueOutcome.NO_URL -> context.getString(R.string.error_generic)
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingDownloadAfterPermission?.let { (item, quality) ->
            pendingDownloadAfterPermission = null
            performEnqueue(item, quality)
        }
    }

    fun startDownloadWithPermissionCheck(item: MediaItem, quality: DownloadQuality) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingDownloadAfterPermission = item to quality
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        performEnqueue(item, quality)
    }

    fun requestDownload(item: MediaItem) {
        when (preferences.defaultDownloadQuality) {
            DefaultDownloadQuality.ASK -> qualitySheetMedia = item
            DefaultDownloadQuality.HD -> startDownloadWithPermissionCheck(item, DownloadQuality.HD)
            DefaultDownloadQuality.SD -> startDownloadWithPermissionCheck(item, DownloadQuality.SD)
        }
    }

    fun toggleMediaBookmark(item: MediaItem) {
        coroutineScope.launch {
            val added = container.bookmarksRepository.toggleMedia(item)
            val msg = context.getString(
                if (added) R.string.snackbar_bookmark_added else R.string.snackbar_bookmark_removed
            )
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun toggleCreatorBookmark(profile: CreatorProfile) {
        coroutineScope.launch {
            val added = container.bookmarksRepository.toggleCreator(profile)
            val msg = context.getString(
                if (added) R.string.snackbar_bookmark_added else R.string.snackbar_bookmark_removed
            )
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun toggleTagBookmark(tag: String) {
        coroutineScope.launch {
            val added = container.bookmarksRepository.toggleTag(tag)
            val msg = context.getString(
                if (added) R.string.snackbar_bookmark_added else R.string.snackbar_bookmark_removed
            )
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun toggleHideDownloaded() {
        coroutineScope.launch {
            container.preferencesRepository.setHideDownloadedInGrid(!preferences.hideDownloadedInGrid)
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openTagInSearch(tag: String) {
        searchViewModel.openSingleTag(tag)
        navigateTopLevel(Routes.SEARCH)
    }

    fun openCreatorProfile(username: String) {
        if (username.isBlank()) return
        navController.navigate(Routes.creator(username)) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(openDownloadsSignal) {
        if (openDownloadsSignal > 0) {
            navigateTopLevel(Routes.DOWNLOADS)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in setOf(
        Routes.EXPLORE,
        Routes.SEARCH,
        Routes.BOOKMARKS,
        Routes.DOWNLOADS
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp
                    ) {
                        TOP_LEVEL_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        badgeCount = if (tab.route == Routes.DOWNLOADS) activeDownloadsCount else 0
                                    )
                                },
                                label = { Text(text = stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TOP_LEVEL_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        badgeCount = if (tab.route == Routes.DOWNLOADS) activeDownloadsCount else 0
                                    )
                                },
                                label = { Text(text = stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.EXPLORE,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(Routes.EXPLORE) {
                            ExploreScreen(
                                viewModel = exploreViewModel,
                                viewMode = preferences.feedViewMode,
                                isMuted = preferences.autoplayMuted,
                                hideDownloaded = preferences.hideDownloadedInGrid,
                                downloadsByGifId = downloadsByGifId,
                                downloadedGifIds = downloadedGifIds,
                                bookmarkedMediaIds = bookmarkedMediaIds,
                                onToggleViewMode = { newMode ->
                                    coroutineScope.launch {
                                        container.preferencesRepository.setFeedViewMode(newMode)
                                    }
                                },
                                onToggleHideDownloaded = { toggleHideDownloaded() },
                                onToggleMute = {
                                    coroutineScope.launch {
                                        container.preferencesRepository.setAutoplayMuted(!preferences.autoplayMuted)
                                    }
                                },
                                onDownloadClick = { requestDownload(it) },
                                onBookmarkClick = { toggleMediaBookmark(it) },
                                onAuthorClick = { openCreatorProfile(it) },
                                onTagClick = { openTagInSearch(it) },
                                onShareClick = { shareMediaLink(context, it) }
                            )
                        }

                        composable(Routes.SEARCH) {
                            SearchScreen(
                                viewModel = searchViewModel,
                                isMuted = preferences.autoplayMuted,
                                hideDownloaded = preferences.hideDownloadedInGrid,
                                downloadsByGifId = downloadsByGifId,
                                downloadedGifIds = downloadedGifIds,
                                bookmarkedMediaIds = bookmarkedMediaIds,
                                bookmarkedTagNamesLower = bookmarkedTagNamesLower,
                                bookmarkedCreatorUsernames = bookmarkedCreatorUsernames,
                                onToggleHideDownloaded = { toggleHideDownloaded() },
                                onToggleMute = {
                                    coroutineScope.launch {
                                        container.preferencesRepository.setAutoplayMuted(!preferences.autoplayMuted)
                                    }
                                },
                                onDownloadClick = { requestDownload(it) },
                                onBookmarkMediaClick = { toggleMediaBookmark(it) },
                                onToggleBookmarkTag = { toggleTagBookmark(it) },
                                onToggleBookmarkCreator = { toggleCreatorBookmark(it) },
                                onAuthorClick = { openCreatorProfile(it) },
                                onShareClick = { shareMediaLink(context, it) }
                            )
                        }

                        composable(Routes.BOOKMARKS) {
                            BookmarksScreen(
                                viewModel = bookmarksViewModel,
                                isMuted = preferences.autoplayMuted,
                                downloadsByGifId = downloadsByGifId,
                                downloadedGifIds = downloadedGifIds,
                                bookmarkedMediaIds = bookmarkedMediaIds,
                                onToggleMute = {
                                    coroutineScope.launch {
                                        container.preferencesRepository.setAutoplayMuted(!preferences.autoplayMuted)
                                    }
                                },
                                onDownloadClick = { requestDownload(it) },
                                onBookmarkMediaClick = { toggleMediaBookmark(it) },
                                onAuthorClick = { openCreatorProfile(it) },
                                onTagClick = { openTagInSearch(it) },
                                onShareClick = { shareMediaLink(context, it) }
                            )
                        }

                        composable(Routes.DOWNLOADS) {
                            DownloadsScreen(viewModel = downloadsViewModel)
                        }

                        composable(
                            route = Routes.CREATOR,
                            arguments = listOf(navArgument("username") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val username = backStackEntry.arguments?.getString("username").orEmpty()
                            val creatorVm: CreatorProfileViewModel = viewModel(
                                key = "creator_$username",
                                factory = CreatorProfileViewModel.factory(
                                    username = username,
                                    repository = container.mediaRepository
                                )
                            )
                            CreatorProfileScreen(
                                viewModel = creatorVm,
                                isMuted = preferences.autoplayMuted,
                                hideDownloaded = preferences.hideDownloadedInGrid,
                                isCreatorBookmarked = username.lowercase() in bookmarkedCreatorUsernames,
                                downloadsByGifId = downloadsByGifId,
                                downloadedGifIds = downloadedGifIds,
                                bookmarkedMediaIds = bookmarkedMediaIds,
                                onBack = { navController.popBackStack() },
                                onToggleHideDownloaded = { toggleHideDownloaded() },
                                onToggleBookmarkCreator = { toggleCreatorBookmark(it) },
                                onToggleMute = {
                                    coroutineScope.launch {
                                        container.preferencesRepository.setAutoplayMuted(!preferences.autoplayMuted)
                                    }
                                },
                                onDownloadClick = { requestDownload(it) },
                                onBookmarkMediaClick = { toggleMediaBookmark(it) },
                                onTagClick = { tag ->
                                    navController.popBackStack()
                                    openTagInSearch(tag)
                                },
                                onShareClick = { shareMediaLink(context, it) }
                            )
                        }
                    }
                }
            }
        }
    }

    qualitySheetMedia?.let { media ->
        QualityPickerSheet(
            mediaItem = media,
            onDismiss = { qualitySheetMedia = null },
            onSelectQuality = { quality, rememberChoice ->
                qualitySheetMedia = null
                if (rememberChoice) {
                    coroutineScope.launch {
                        container.preferencesRepository.setDefaultDownloadQuality(
                            if (quality == DownloadQuality.HD) {
                                DefaultDownloadQuality.HD
                            } else {
                                DefaultDownloadQuality.SD
                            }
                        )
                    }
                }
                startDownloadWithPermissionCheck(media, quality)
            }
        )
    }
}

@Composable
private fun TabIconWithBadge(
    tab: TopLevelTab,
    selected: Boolean,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = Color.Black
                ) {
                    Text(text = if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(
                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                contentDescription = stringResource(tab.labelRes)
            )
        }
    } else {
        Icon(
            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
            contentDescription = stringResource(tab.labelRes)
        )
    }
}

private fun shareMediaLink(context: Context, item: MediaItem) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, item.displayTitle)
        putExtra(Intent.EXTRA_TEXT, item.webWatchUrl)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, item.displayTitle))
    }
}
