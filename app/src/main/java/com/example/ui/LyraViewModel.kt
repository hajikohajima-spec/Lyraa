package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.LyraApplication
import com.example.data.local.CachedLyricEntity
import com.example.data.model.LyricTextAlign
import com.example.data.model.LyricsContent
import com.example.data.model.LyricsUiState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.PlaybackSource
import com.example.data.model.TrackInfo
import com.example.data.model.UserPreferences
import com.example.data.parser.LrcParser
import com.example.media.LegacyMediaBroadcastReceiver
import com.example.media.NowPlayingBus
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.LyricFontStyle
import com.example.ui.theme.ThemeMode
import com.example.widget.LyraLyricsWidgetProvider
import com.example.widget.WidgetLyricState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class LyraTab(val label: String) {
    LYRICS("Lyrics"),
    SEARCH("Search"),
    LIBRARY("Library"),
    SETTINGS("Settings"),
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    SYNCED("Synced"),
    FAVORITES("Favorites"),
}

data class SearchUiState(
    val query: String = "",
    val results: List<TrackInfo> = emptyList(),
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val errorMessage: String? = null,
    val hasSearched: Boolean = false,
)

class LyraViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LyraApplication
    private val lyricRepository = app.lyricRepository
    private val prefsRepository = app.preferencesRepository

    val preferences: StateFlow<UserPreferences> = prefsRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UserPreferences(),
        )

    private val _currentTab = MutableStateFlow(LyraTab.LYRICS)
    val currentTab: StateFlow<LyraTab> = _currentTab.asStateFlow()

    private val _lyricsState = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _isLiveMode = MutableStateFlow(true)
    val isLiveMode: StateFlow<Boolean> = _isLiveMode.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _activeLineIndex = MutableStateFlow(-1)
    val activeLineIndex: StateFlow<Int> = _activeLineIndex.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _libraryQuery = MutableStateFlow("")
    val libraryQuery: StateFlow<String> = _libraryQuery.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    val accessGranted: StateFlow<Boolean> = NowPlayingBus.accessGranted
    val liveSnapshot: StateFlow<PlaybackSnapshot?> = NowPlayingBus.liveSnapshot
    val liveArtwork: StateFlow<Bitmap?> = NowPlayingBus.liveArtwork

    val allCachedLyrics: StateFlow<List<CachedLyricEntity>> = lyricRepository.cachedLyrics
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    val filteredLibrary: StateFlow<List<CachedLyricEntity>> = combine(
        allCachedLyrics,
        _libraryFilter,
        _libraryQuery,
    ) { items, filter, query ->
        val q = query.trim().lowercase()
        items.filter { entity ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.SYNCED -> entity.hasSynced
                LibraryFilter.FAVORITES -> entity.isFavorite
            }
            val matchesQuery = q.isEmpty() ||
                entity.title.lowercase().contains(q) ||
                entity.artist.lowercase().contains(q) ||
                entity.album.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private var lastLiveTrackKey: String? = null
    private var lastWidgetKey: String? = null
    private var searchJob: Job? = null
    private var lyricsFetchJob: Job? = null
    private var previewClockAnchorElapsedMs: Long = 0L
    private var previewClockAnchorPosMs: Long = 0L
    private val foregroundBroadcastReceiver = LegacyMediaBroadcastReceiver { snapshot ->
        NowPlayingBus.updateFromLegacyBroadcast(snapshot)
    }

    init {
        LegacyMediaBroadcastReceiver.register(app, foregroundBroadcastReceiver)
        NowPlayingBus.requestSessionRefresh(app)
        observeLiveMedia()
        observeBackgroundLyrics()
        startPositionTicker()
    }

    override fun onCleared() {
        LegacyMediaBroadcastReceiver.unregister(app, foregroundBroadcastReceiver)
        super.onCleared()
    }

    fun refreshAccessState() {
        NowPlayingBus.requestSessionRefresh(app)
    }

    fun syncNow() {
        NowPlayingBus.requestSessionRefresh(app)
        val snapshot = NowPlayingBus.liveSnapshot.value
        if (snapshot != null) {
            _isLiveMode.value = true
            val key = LrcParser.buildCacheKey(snapshot.title, snapshot.artist)
            lastLiveTrackKey = key
            fetchLyrics(
                TrackInfo(
                    cacheKey = key,
                    title = snapshot.title,
                    artist = snapshot.artist,
                    album = snapshot.album,
                    durationMs = snapshot.durationMs,
                ),
                forceRefresh = false,
            )
        } else {
            _bannerMessage.value = if (accessGranted.value) {
                "No active music player detected — start playing a song"
            } else {
                "Enable notification access to auto-detect music players"
            }
        }
    }

    fun selectTab(tab: LyraTab) {
        _currentTab.value = tab
    }

    /**
     * Triggered when the user taps the Lyrics tab: returns to the home live-sync view
     * and immediately re-polls active music apps to sync again.
     */
    fun goHomeAndResync() {
        _currentTab.value = LyraTab.LYRICS
        NowPlayingBus.requestSessionRefresh(app)

        val snapshot = NowPlayingBus.liveSnapshot.value
        if (snapshot != null) {
            _isLiveMode.value = true
            val key = LrcParser.buildCacheKey(snapshot.title, snapshot.artist)
            lastLiveTrackKey = key
            _isPlaying.value = snapshot.isPlaying
            _durationMs.value = snapshot.durationMs
            _positionMs.value = snapshot.currentEstimatedPositionMs(SystemClock.elapsedRealtime())
            fetchLyrics(
                TrackInfo(
                    cacheKey = key,
                    title = snapshot.title,
                    artist = snapshot.artist,
                    album = snapshot.album,
                    durationMs = snapshot.durationMs,
                ),
                forceRefresh = false,
            )
        } else {
            lyricsFetchJob?.cancel()
            lastLiveTrackKey = null
            _isLiveMode.value = true
            _isPlaying.value = false
            _positionMs.value = 0L
            _durationMs.value = 0L
            _activeLineIndex.value = -1
            _lyricsState.value = LyricsUiState.Idle
        }
    }

    fun consumeBanner() {
        _bannerMessage.value = null
    }

    private fun observeBackgroundLyrics() {
        viewModelScope.launch {
            NowPlayingBus.liveLyricsContent.collect { content ->
                if (content == null || !_isLiveMode.value) return@collect
                val snapshot = NowPlayingBus.liveSnapshot.value ?: return@collect
                val snapKey = LrcParser.buildCacheKey(snapshot.title, snapshot.artist)
                if (content.track.cacheKey == snapKey) {
                    val currentState = _lyricsState.value
                    if (currentState is LyricsUiState.Loading || currentState is LyricsUiState.Idle) {
                        lyricsFetchJob?.cancel()
                        val effectiveDuration = when {
                            snapshot.durationMs > 0L -> snapshot.durationMs
                            content.track.durationMs > 0L -> content.track.durationMs
                            content.syncedLines.isNotEmpty() -> content.syncedLines.last().timeMs + 8_000L
                            else -> 0L
                        }
                        if (effectiveDuration > 0L) _durationMs.value = effectiveDuration
                        _lyricsState.value = LyricsUiState.Success(content)
                        syncActiveLineAndWidget()
                    }
                }
            }
        }
    }

    private fun observeLiveMedia() {
        viewModelScope.launch {
            NowPlayingBus.liveSnapshot.collect { snapshot ->
                if (snapshot == null) {
                    lastLiveTrackKey = null
                    if (_isLiveMode.value && _lyricsState.value !is LyricsUiState.Idle) {
                        _isPlaying.value = false
                    }
                    return@collect
                }
                val newKey = LrcParser.buildCacheKey(snapshot.title, snapshot.artist)
                val trackChanged = newKey != lastLiveTrackKey
                if (trackChanged) {
                    lastLiveTrackKey = newKey
                    _isLiveMode.value = true
                    val track = TrackInfo(
                        cacheKey = newKey,
                        title = snapshot.title,
                        artist = snapshot.artist,
                        album = snapshot.album,
                        durationMs = snapshot.durationMs,
                    )
                    val preloaded = NowPlayingBus.liveLyricsContent.value
                    if (preloaded != null && preloaded.track.cacheKey == newKey) {
                        _lyricsState.value = LyricsUiState.Success(preloaded)
                    } else {
                        fetchLyrics(track, forceRefresh = false)
                    }
                }
                if (_isLiveMode.value) {
                    _isPlaying.value = snapshot.isPlaying
                    if (snapshot.durationMs > 0L) _durationMs.value = snapshot.durationMs
                    _positionMs.value = snapshot.currentEstimatedPositionMs(SystemClock.elapsedRealtime())
                    syncActiveLineAndWidget()
                }
            }
        }
    }

    private fun startPositionTicker() {
        viewModelScope.launch {
            while (isActive) {
                if (_isLiveMode.value) {
                    val snapshot = NowPlayingBus.liveSnapshot.value
                    if (snapshot != null && snapshot.isPlaying) {
                        _positionMs.value = snapshot.currentEstimatedPositionMs(SystemClock.elapsedRealtime())
                        syncActiveLineAndWidget()
                    }
                } else if (_isPlaying.value) {
                    val now = SystemClock.elapsedRealtime()
                    val elapsed = (now - previewClockAnchorElapsedMs).coerceAtLeast(0L)
                    val total = _durationMs.value
                    val nextPos = previewClockAnchorPosMs + elapsed
                    if (total > 0L && nextPos >= total) {
                        _positionMs.value = total
                        _isPlaying.value = false
                    } else {
                        _positionMs.value = nextPos
                    }
                    syncActiveLineAndWidget()
                }
                delay(120L)
            }
        }
    }

    private fun syncActiveLineAndWidget() {
        val state = _lyricsState.value
        if (state !is LyricsUiState.Success) {
            _activeLineIndex.value = -1
            return
        }
        val content = state.content
        if (content.isSynced && content.syncedLines.isNotEmpty()) {
            val idx = LrcParser.findActiveLineIndex(content.syncedLines, _positionMs.value)
            if (idx != _activeLineIndex.value) {
                _activeLineIndex.value = idx
                pushWidgetUpdate(content, idx)
            } else {
                val widgetKey = "${content.track.cacheKey}|$idx|${_isPlaying.value}|${_isLiveMode.value}"
                if (widgetKey != lastWidgetKey) {
                    pushWidgetUpdate(content, idx)
                }
            }
        } else {
            _activeLineIndex.value = -1
            val widgetKey = "${content.track.cacheKey}|plain|${_isPlaying.value}|${_isLiveMode.value}"
            if (widgetKey != lastWidgetKey) {
                pushWidgetUpdate(content, -1)
            }
        }
    }

    private fun pushWidgetUpdate(content: LyricsContent, activeIndex: Int) {
        val widgetKey = "${content.track.cacheKey}|$activeIndex|${_isPlaying.value}|${_isLiveMode.value}"
        lastWidgetKey = widgetKey
        val prevLine: String
        val currentLine: String
        val romanizedLine: String
        val nextLine: String
        val showRoman = preferences.value.showRomanization
        if (content.isSynced && activeIndex in content.syncedLines.indices) {
            prevLine = content.syncedLines.getOrNull(activeIndex - 1)?.text.orEmpty()
            currentLine = content.syncedLines[activeIndex].text
            romanizedLine = if (showRoman) content.syncedLines[activeIndex].romanizedText.orEmpty() else ""
            nextLine = content.syncedLines.getOrNull(activeIndex + 1)?.text.orEmpty()
        } else {
            val firstIdx = content.plainLines.indexOfFirst { it.isNotBlank() }
            prevLine = ""
            currentLine = if (firstIdx >= 0) content.plainLines[firstIdx]
                else if (content.isInstrumental) "♪ Instrumental ♪" else content.track.title
            romanizedLine = if (showRoman && firstIdx >= 0) content.plainRomanizedLines.getOrNull(firstIdx).orEmpty() else ""
            nextLine = if (firstIdx >= 0) content.plainLines.drop(firstIdx + 1).firstOrNull { it.isNotBlank() }.orEmpty() else ""
        }

        LyraLyricsWidgetProvider.updateWidgetState(
            context = app,
            state = WidgetLyricState(
                title = content.track.title,
                artist = content.track.artist,
                prevLine = prevLine,
                currentLine = currentLine,
                romanizedLine = romanizedLine,
                nextLine = nextLine,
                isLive = _isLiveMode.value && NowPlayingBus.liveSnapshot.value != null,
                isSynced = content.isSynced,
                isPlaying = _isPlaying.value,
            ),
        )
    }

    fun openTrack(track: TrackInfo, startPreviewPlayback: Boolean = true) {
        _isLiveMode.value = false
        _currentTab.value = LyraTab.LYRICS
        _positionMs.value = 0L
        _durationMs.value = track.durationMs
        _activeLineIndex.value = 0
        previewClockAnchorElapsedMs = SystemClock.elapsedRealtime()
        previewClockAnchorPosMs = 0L
        _isPlaying.value = startPreviewPlayback
        fetchLyrics(track, forceRefresh = false)
    }

    fun openCachedTrack(entity: CachedLyricEntity) {
        _isLiveMode.value = false
        _currentTab.value = LyraTab.LYRICS
        _positionMs.value = 0L
        _durationMs.value = entity.durationMs
        _activeLineIndex.value = 0
        previewClockAnchorElapsedMs = SystemClock.elapsedRealtime()
        previewClockAnchorPosMs = 0L
        _isPlaying.value = true

        lyricsFetchJob?.cancel()
        lyricsFetchJob = viewModelScope.launch {
            val content = lyricRepository.loadCachedByKey(entity.cacheKey)
            if (content != null) {
                if (content.track.durationMs > 0L) _durationMs.value = content.track.durationMs
                _lyricsState.value = LyricsUiState.Success(content)
                syncActiveLineAndWidget()
                pushWidgetUpdate(content, if (content.isSynced) 0 else -1)
            }
        }
    }

    fun returnToLive() {
        NowPlayingBus.requestSessionRefresh(app)
        val snapshot = NowPlayingBus.liveSnapshot.value ?: return
        _isLiveMode.value = true
        val key = LrcParser.buildCacheKey(snapshot.title, snapshot.artist)
        lastLiveTrackKey = key
        _isPlaying.value = snapshot.isPlaying
        _durationMs.value = snapshot.durationMs
        _positionMs.value = snapshot.currentEstimatedPositionMs(SystemClock.elapsedRealtime())
        fetchLyrics(
            TrackInfo(
                cacheKey = key,
                title = snapshot.title,
                artist = snapshot.artist,
                album = snapshot.album,
                durationMs = snapshot.durationMs,
            ),
            forceRefresh = false,
        )
    }

    fun refreshCurrentLyrics() {
        if (_isLiveMode.value) {
            NowPlayingBus.requestSessionRefresh(app)
        }
        val track = when (val s = _lyricsState.value) {
            is LyricsUiState.Success -> s.content.track
            is LyricsUiState.Empty -> s.track
            is LyricsUiState.Loading -> s.track
            LyricsUiState.Idle -> return
        }
        fetchLyrics(track, forceRefresh = true)
    }

    private fun fetchLyrics(track: TrackInfo, forceRefresh: Boolean) {
        lyricsFetchJob?.cancel()
        lyricsFetchJob = viewModelScope.launch {
            _lyricsState.value = LyricsUiState.Loading(track)
            val content = lyricRepository.getLyricsForTrack(track, forceRefresh = forceRefresh)
            if (content == null) {
                _lyricsState.value = LyricsUiState.Empty(
                    track = track,
                    message = "No lyrics found for \"${track.title}\". Try searching manually.",
                    isOffline = false,
                )
            } else {
                val effectiveDuration = when {
                    content.track.durationMs > 0L -> content.track.durationMs
                    track.durationMs > 0L -> track.durationMs
                    content.syncedLines.isNotEmpty() -> content.syncedLines.last().timeMs + 8_000L
                    else -> 180_000L
                }
                if (!_isLiveMode.value || _durationMs.value <= 0L) {
                    _durationMs.value = effectiveDuration
                }
                _lyricsState.value = LyricsUiState.Success(content)
                if (content.isOfflineFallback) {
                    _bannerMessage.value = "Offline — loaded from local cache"
                }
                syncActiveLineAndWidget()
                val startIdx = if (content.isSynced) {
                    LrcParser.findActiveLineIndex(content.syncedLines, _positionMs.value)
                } else -1
                pushWidgetUpdate(content, startIdx)
            }
        }
    }

    fun togglePlayPause() {
        if (_isLiveMode.value && NowPlayingBus.hasActiveController()) {
            if (!NowPlayingBus.togglePlayPause()) {
                _isPlaying.value = !_isPlaying.value
            }
        } else {
            val next = !_isPlaying.value
            previewClockAnchorPosMs = _positionMs.value
            previewClockAnchorElapsedMs = SystemClock.elapsedRealtime()
            _isPlaying.value = next
            syncActiveLineAndWidget()
        }
    }

    fun skipNext() {
        if (_isLiveMode.value && NowPlayingBus.hasActiveController()) {
            NowPlayingBus.skipToNext()
        } else {
            val content = (_lyricsState.value as? LyricsUiState.Success)?.content ?: return
            if (!content.isSynced || content.syncedLines.isEmpty()) return
            val nextIdx = (_activeLineIndex.value + 1).coerceAtMost(content.syncedLines.lastIndex)
            seekTo(content.syncedLines[nextIdx].timeMs)
        }
    }

    fun skipPrevious() {
        if (_isLiveMode.value && NowPlayingBus.hasActiveController()) {
            NowPlayingBus.skipToPrevious()
        } else {
            val content = (_lyricsState.value as? LyricsUiState.Success)?.content ?: return
            if (!content.isSynced || content.syncedLines.isEmpty()) return
            val prevIdx = (_activeLineIndex.value - 1).coerceAtLeast(0)
            seekTo(content.syncedLines[prevIdx].timeMs)
        }
    }

    fun seekTo(targetMs: Long) {
        val clamped = if (_durationMs.value > 0L) targetMs.coerceIn(0L, _durationMs.value) else targetMs.coerceAtLeast(0L)
        if (_isLiveMode.value && NowPlayingBus.hasActiveController()) {
            NowPlayingBus.seekTo(clamped)
        } else {
            previewClockAnchorPosMs = clamped
            previewClockAnchorElapsedMs = SystemClock.elapsedRealtime()
        }
        _positionMs.value = clamped
        syncActiveLineAndWidget()
    }

    fun toggleFavoriteCurrent() {
        val state = _lyricsState.value as? LyricsUiState.Success ?: return
        val newFav = !state.content.isFavorite
        viewModelScope.launch {
            lyricRepository.toggleFavorite(state.content.track.cacheKey, newFav)
            _lyricsState.value = LyricsUiState.Success(
                state.content.copy(
                    isFavorite = newFav,
                    track = state.content.track.copy(isFavorite = newFav),
                )
            )
        }
    }

    fun toggleFavoriteByKey(cacheKey: String, currentlyFavorite: Boolean) {
        val newFav = !currentlyFavorite
        viewModelScope.launch {
            lyricRepository.toggleFavorite(cacheKey, newFav)
            val state = _lyricsState.value
            if (state is LyricsUiState.Success && state.content.track.cacheKey == cacheKey) {
                _lyricsState.value = LyricsUiState.Success(
                    state.content.copy(
                        isFavorite = newFav,
                        track = state.content.track.copy(isFavorite = newFav),
                    )
                )
            }
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchState.value = _searchState.value.copy(query = newQuery)
        searchJob?.cancel()
        if (newQuery.isBlank()) {
            _searchState.value = SearchUiState()
            return
        }
        searchJob = viewModelScope.launch {
            delay(350L)
            executeSearch(newQuery)
        }
    }

    fun submitSearch(query: String) {
        _searchState.value = _searchState.value.copy(query = query)
        searchJob?.cancel()
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            prefsRepository.addRecentSearch(query)
            executeSearch(query)
        }
    }

    fun searchAndOpenTopResult(query: String) {
        _currentTab.value = LyraTab.SEARCH
        submitSearch(query)
    }

    private suspend fun executeSearch(query: String) {
        _searchState.value = _searchState.value.copy(isLoading = true, errorMessage = null)
        val outcome = lyricRepository.searchTracks(query)
        _searchState.value = _searchState.value.copy(
            results = outcome.tracks,
            isLoading = false,
            isOffline = outcome.isOffline,
            errorMessage = outcome.errorMessage,
            hasSearched = true,
        )
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun setLibraryQuery(query: String) {
        _libraryQuery.value = query
    }

    fun deleteCached(cacheKey: String) {
        viewModelScope.launch {
            lyricRepository.deleteCached(cacheKey)
        }
    }

    fun clearCache(keepFavorites: Boolean) {
        viewModelScope.launch {
            lyricRepository.clearCache(keepFavorites)
            _bannerMessage.value = if (keepFavorites) "Cleared non-favorite cache" else "Offline cache cleared"
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { prefsRepository.clearRecentSearches() }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAmoledBlack(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setDynamicColor(enabled) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { prefsRepository.setAccentPalette(palette) }
    }

    fun setLyricFontSize(sizeSp: Float) {
        viewModelScope.launch { prefsRepository.setLyricFontSize(sizeSp) }
    }

    fun setLyricFontStyle(style: LyricFontStyle) {
        viewModelScope.launch { prefsRepository.setLyricFontStyle(style) }
    }

    fun setLyricTextAlign(align: LyricTextAlign) {
        viewModelScope.launch { prefsRepository.setLyricTextAlign(align) }
    }

    fun setAutoScroll(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAutoScroll(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setKeepScreenOn(enabled) }
    }

    fun setShowTimestamps(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setShowTimestamps(enabled) }
    }

    fun setShowRomanization(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setShowRomanization(enabled)
            val state = _lyricsState.value
            if (state is LyricsUiState.Success) {
                lastWidgetKey = null
                pushWidgetUpdate(state.content, _activeLineIndex.value)
            }
        }
    }
}
