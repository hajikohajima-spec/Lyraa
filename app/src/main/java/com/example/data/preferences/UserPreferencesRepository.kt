package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.LyricTextAlign
import com.example.data.model.UserPreferences
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.LyricFontStyle
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore by preferencesDataStore(name = "lyra_settings")

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val LYRIC_FONT_SIZE = floatPreferencesKey("lyric_font_size")
        val LYRIC_FONT_STYLE = stringPreferencesKey("lyric_font_style")
        val LYRIC_TEXT_ALIGN = stringPreferencesKey("lyric_text_align")
        val AUTO_SCROLL = booleanPreferencesKey("auto_scroll")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_TIMESTAMPS = booleanPreferencesKey("show_timestamps")
        val SHOW_ROMANIZATION = booleanPreferencesKey("show_romanization")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            UserPreferences(
                themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }
                    .getOrDefault(ThemeMode.DARK),
                amoledBlack = prefs[Keys.AMOLED_BLACK] ?: true,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
                accentPalette = runCatching { AccentPalette.valueOf(prefs[Keys.ACCENT_PALETTE] ?: AccentPalette.VIOLET.name) }
                    .getOrDefault(AccentPalette.VIOLET),
                lyricFontSizeSp = (prefs[Keys.LYRIC_FONT_SIZE] ?: 24f).coerceIn(16f, 36f),
                lyricFontStyle = runCatching { LyricFontStyle.valueOf(prefs[Keys.LYRIC_FONT_STYLE] ?: LyricFontStyle.EXPRESSIVE.name) }
                    .getOrDefault(LyricFontStyle.EXPRESSIVE),
                lyricTextAlign = runCatching { LyricTextAlign.valueOf(prefs[Keys.LYRIC_TEXT_ALIGN] ?: LyricTextAlign.LEFT.name) }
                    .getOrDefault(LyricTextAlign.LEFT),
                autoScroll = prefs[Keys.AUTO_SCROLL] ?: true,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                showTimestamps = prefs[Keys.SHOW_TIMESTAMPS] ?: false,
                showRomanization = prefs[Keys.SHOW_ROMANIZATION] ?: true,
                recentSearches = prefs[Keys.RECENT_SEARCHES]
                    ?.split("||")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty(),
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun setLyricFontSize(sizeSp: Float) {
        context.dataStore.edit { it[Keys.LYRIC_FONT_SIZE] = sizeSp.coerceIn(16f, 36f) }
    }

    suspend fun setLyricFontStyle(style: LyricFontStyle) {
        context.dataStore.edit { it[Keys.LYRIC_FONT_STYLE] = style.name }
    }

    suspend fun setLyricTextAlign(align: LyricTextAlign) {
        context.dataStore.edit { it[Keys.LYRIC_TEXT_ALIGN] = align.name }
    }

    suspend fun setAutoScroll(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SCROLL] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setShowTimestamps(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_TIMESTAMPS] = enabled }
    }

    suspend fun setShowRomanization(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_ROMANIZATION] = enabled }
    }

    suspend fun addRecentSearch(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES]
                ?.split("||")
                ?.filter { it.isNotBlank() && !it.equals(cleaned, ignoreCase = true) }
                .orEmpty()
            val updated = (listOf(cleaned) + current).take(8)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("||")
        }
    }

    suspend fun clearRecentSearches() {
        context.dataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
    }
}
