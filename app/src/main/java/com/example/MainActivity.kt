package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.LyricsUiState
import com.example.ui.LyraTab
import com.example.ui.LyraViewModel
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LyricsScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LyraTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: LyraViewModel = viewModel()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()

            LyraTheme(
                themeMode = preferences.themeMode,
                amoledBlack = preferences.amoledBlack,
                dynamicColor = preferences.dynamicColor,
                accentPalette = preferences.accentPalette,
            ) {
                LyraApp(viewModel = viewModel)
            }
        }
    }
}

private data class NavItem(
    val tab: LyraTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val NAV_ITEMS = listOf(
    NavItem(LyraTab.LYRICS, "Lyrics", Icons.Rounded.Lyrics, Icons.Outlined.Lyrics),
    NavItem(LyraTab.SEARCH, "Search", Icons.Rounded.Search, Icons.Outlined.Search),
    NavItem(LyraTab.LIBRARY, "Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavItem(LyraTab.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

@Composable
private fun LyraApp(viewModel: LyraViewModel) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val isLiveMode by viewModel.isLiveMode.collectAsStateWithLifecycle()
    val liveSnapshot by viewModel.liveSnapshot.collectAsStateWithLifecycle()
    val liveArtwork by viewModel.liveArtwork.collectAsStateWithLifecycle()
    val accessGranted by viewModel.accessGranted.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val positionMs by viewModel.positionMs.collectAsStateWithLifecycle()
    val durationMs by viewModel.durationMs.collectAsStateWithLifecycle()
    val activeLineIndex by viewModel.activeLineIndex.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val allCached by viewModel.allCachedLyrics.collectAsStateWithLifecycle()
    val filteredLibrary by viewModel.filteredLibrary.collectAsStateWithLifecycle()
    val libraryFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val libraryQuery by viewModel.libraryQuery.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    // Refresh Notification Listener permission whenever returning from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAccessState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep screen on when viewing lyrics if enabled
    DisposableEffect(view, preferences.keepScreenOn, currentTab) {
        view.keepScreenOn = preferences.keepScreenOn && currentTab == LyraTab.LYRICS
        onDispose { view.keepScreenOn = false }
    }

    // Show transient offline/cache snackbars
    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeBanner()
    }

    // Require 2 back presses within 2 seconds on the Lyrics screen to exit the app
    var lastBackPressElapsedMs by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = true) {
        if (currentTab != LyraTab.LYRICS) {
            viewModel.selectTab(LyraTab.LYRICS)
        } else {
            val now = SystemClock.elapsedRealtime()
            if (now - lastBackPressElapsedMs <= 2_000L) {
                (context as? Activity)?.finish()
            } else {
                lastBackPressElapsedMs = now
                Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val openNotificationSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    val totalBytes = remember(allCached) { allCached.sumOf { it.byteSize } }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (item.tab == LyraTab.LYRICS) {
                                        viewModel.goHomeAndResync()
                                    } else {
                                        viewModel.selectTab(item.tab)
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (item.tab == LyraTab.LYRICS) {
                                        viewModel.goHomeAndResync()
                                    } else {
                                        viewModel.selectTab(item.tab)
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { Text(item.label) },
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    when (currentTab) {
                        LyraTab.LYRICS -> LyricsScreen(
                            lyricsState = lyricsState,
                            preferences = preferences,
                            isLiveMode = isLiveMode,
                            hasLiveSession = liveSnapshot != null,
                            sourceAppName = liveSnapshot?.sourceAppName.orEmpty(),
                            accessGranted = accessGranted,
                            isPlaying = isPlaying,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            activeLineIndex = activeLineIndex,
                            liveArtwork = liveArtwork,
                            onOpenNotificationSettings = openNotificationSettings,
                            onSyncNow = { viewModel.syncNow() },
                            onOpenSearch = { viewModel.selectTab(LyraTab.SEARCH) },
                            onQuickSearch = { q -> viewModel.searchAndOpenTopResult(q) },
                            onReturnToLive = { viewModel.returnToLive() },
                            onRefresh = { viewModel.refreshCurrentLyrics() },
                            onToggleFavorite = { viewModel.toggleFavoriteCurrent() },
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onSkipNext = { viewModel.skipNext() },
                            onSkipPrevious = { viewModel.skipPrevious() },
                            onSeekTo = { ms -> viewModel.seekTo(ms) },
                            onFontSizeChange = { viewModel.setLyricFontSize(it) },
                            onFontStyleChange = { viewModel.setLyricFontStyle(it) },
                            onAlignChange = { viewModel.setLyricTextAlign(it) },
                            onShowTimestampsChange = { viewModel.setShowTimestamps(it) },
                            onShowRomanizationChange = { viewModel.setShowRomanization(it) },
                        )

                        LyraTab.SEARCH -> SearchScreen(
                            searchState = searchState,
                            recentSearches = preferences.recentSearches,
                            onQueryChange = { viewModel.onSearchQueryChange(it) },
                            onSubmitQuery = { viewModel.submitSearch(it) },
                            onClearRecentSearches = { viewModel.clearRecentSearches() },
                            onTrackClick = { viewModel.openTrack(it) },
                        )

                        LyraTab.LIBRARY -> LibraryScreen(
                            items = filteredLibrary,
                            totalCount = allCached.size,
                            totalBytes = totalBytes,
                            activeFilter = libraryFilter,
                            query = libraryQuery,
                            onFilterChange = { viewModel.setLibraryFilter(it) },
                            onQueryChange = { viewModel.setLibraryQuery(it) },
                            onItemClick = { viewModel.openCachedTrack(it) },
                            onToggleFavorite = { viewModel.toggleFavoriteByKey(it.cacheKey, it.isFavorite) },
                            onDeleteItem = { viewModel.deleteCached(it.cacheKey) },
                            onOpenSearch = { viewModel.selectTab(LyraTab.SEARCH) },
                        )

                        LyraTab.SETTINGS -> {
                            val currentSuccess = lyricsState as? LyricsUiState.Success
                            val previewLine = currentSuccess?.content?.syncedLines
                                ?.getOrNull(activeLineIndex.coerceAtLeast(0))?.text
                                ?: currentSuccess?.content?.plainLines?.firstOrNull { it.isNotBlank() }
                                ?: "Play any song to sync lyrics live on your home screen"
                            SettingsScreen(
                                preferences = preferences,
                                accessGranted = accessGranted,
                                cachedCount = allCached.size,
                                cachedBytes = totalBytes,
                                previewTitle = currentSuccess?.content?.track?.title ?: "No song playing",
                                previewArtist = currentSuccess?.content?.track?.artist ?: "Lyra",
                                previewLine = previewLine,
                                onThemeModeChange = { viewModel.setThemeMode(it) },
                                onAmoledChange = { viewModel.setAmoledBlack(it) },
                                onDynamicColorChange = { viewModel.setDynamicColor(it) },
                                onAccentPaletteChange = { viewModel.setAccentPalette(it) },
                                onFontSizeChange = { viewModel.setLyricFontSize(it) },
                                onFontStyleChange = { viewModel.setLyricFontStyle(it) },
                                onAlignChange = { viewModel.setLyricTextAlign(it) },
                                onShowTimestampsChange = { viewModel.setShowTimestamps(it) },
                                onShowRomanizationChange = { viewModel.setShowRomanization(it) },
                                onAutoScrollChange = { viewModel.setAutoScroll(it) },
                                onKeepScreenOnChange = { viewModel.setKeepScreenOn(it) },
                                onOpenNotificationSettings = openNotificationSettings,
                                onClearCache = { viewModel.clearCache(it) },
                            )
                        }
                    }
                }
            }
        }
    }
}
