package com.example.data.model

import androidx.compose.runtime.Immutable
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.LyricFontStyle
import com.example.ui.theme.ThemeMode

@Immutable
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val romanizedText: String? = null,
)

@Immutable
data class TrackInfo(
    val cacheKey: String,
    val trackId: Long? = null,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val hasSyncedLyrics: Boolean = false,
    val isInstrumental: Boolean = false,
    val isCached: Boolean = false,
    val isFavorite: Boolean = false,
)

@Immutable
data class LyricsContent(
    val track: TrackInfo,
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLines: List<String> = emptyList(),
    val plainRomanizedLines: List<String?> = emptyList(),
    val rawSyncedLyrics: String? = null,
    val rawPlainLyrics: String? = null,
    val isSynced: Boolean = false,
    val isFromCache: Boolean = false,
    val isOfflineFallback: Boolean = false,
    val isFavorite: Boolean = false,
    val isInstrumental: Boolean = false,
)

@Immutable
data class PlaybackSnapshot(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1f,
    val updatedAtElapsedMs: Long = 0L,
    val packageName: String = "",
    val sourceAppName: String = "",
    val source: PlaybackSource = PlaybackSource.LIVE_MEDIA,
) {
    fun currentEstimatedPositionMs(nowElapsedMs: Long): Long {
        if (!isPlaying || updatedAtElapsedMs <= 0L) return positionMs.coerceAtLeast(0L)
        val delta = ((nowElapsedMs - updatedAtElapsedMs).coerceAtLeast(0L) * playbackSpeed).toLong()
        val est = positionMs + delta
        return if (durationMs > 0L) est.coerceIn(0L, durationMs) else est.coerceAtLeast(0L)
    }
}

enum class PlaybackSource {
    LIVE_MEDIA,
    PREVIEW,
}

enum class LyricTextAlign(val displayName: String) {
    LEFT("Left"),
    CENTER("Center"),
}

@Immutable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val amoledBlack: Boolean = true,
    val dynamicColor: Boolean = true,
    val accentPalette: AccentPalette = AccentPalette.VIOLET,
    val lyricFontSizeSp: Float = 24f,
    val lyricFontStyle: LyricFontStyle = LyricFontStyle.EXPRESSIVE,
    val lyricTextAlign: LyricTextAlign = LyricTextAlign.LEFT,
    val autoScroll: Boolean = true,
    val keepScreenOn: Boolean = true,
    val showTimestamps: Boolean = false,
    val showRomanization: Boolean = true,
    val recentSearches: List<String> = emptyList(),
)

sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data class Loading(val track: TrackInfo) : LyricsUiState
    data class Success(val content: LyricsContent) : LyricsUiState
    data class Empty(val track: TrackInfo, val message: String, val isOffline: Boolean = false) : LyricsUiState
}
