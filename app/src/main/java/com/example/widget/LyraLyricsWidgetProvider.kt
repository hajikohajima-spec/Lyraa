package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import com.example.MainActivity
import com.example.R
import com.example.media.NowPlayingBus

data class WidgetLyricState(
    val title: String,
    val artist: String,
    val prevLine: String,
    val currentLine: String,
    val romanizedLine: String = "",
    val nextLine: String,
    val isLive: Boolean,
    val isSynced: Boolean,
    val isPlaying: Boolean,
)

class LyraLyricsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val state = readState(context)
        appWidgetIds.forEach { widgetId ->
            updateSingleWidget(context, appWidgetManager, widgetId, state)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_PLAY) {
            NowPlayingBus.togglePlayPause()
        }
    }

    companion object {
        private const val PREFS_NAME = "lyra_widget_prefs"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_PREV = "prev_line"
        private const val KEY_CURRENT = "current_line"
        private const val KEY_ROMANIZED = "romanized_line"
        private const val KEY_NEXT = "next_line"
        private const val KEY_LIVE = "is_live"
        private const val KEY_SYNCED = "is_synced"
        private const val KEY_PLAYING = "is_playing"

        const val ACTION_TOGGLE_PLAY = "com.aistudio.lyra.action.WIDGET_TOGGLE_PLAY"

        fun hasInstalledWidgets(context: Context): Boolean {
            return runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, LyraLyricsWidgetProvider::class.java)
                )
                ids.isNotEmpty()
            }.getOrDefault(false)
        }

        fun updateWidgetState(context: Context, state: WidgetLyricState) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                putString(KEY_TITLE, state.title)
                putString(KEY_ARTIST, state.artist)
                putString(KEY_PREV, state.prevLine)
                putString(KEY_CURRENT, state.currentLine)
                putString(KEY_ROMANIZED, state.romanizedLine)
                putString(KEY_NEXT, state.nextLine)
                putBoolean(KEY_LIVE, state.isLive)
                putBoolean(KEY_SYNCED, state.isSynced)
                putBoolean(KEY_PLAYING, state.isPlaying)
            }

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, LyraLyricsWidgetProvider::class.java)
            )
            ids.forEach { id ->
                updateSingleWidget(context, manager, id, state)
            }
        }

        private fun readState(context: Context): WidgetLyricState {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return WidgetLyricState(
                title = prefs.getString(KEY_TITLE, null) ?: context.getString(R.string.widget_no_track),
                artist = prefs.getString(KEY_ARTIST, null) ?: "Lyra",
                prevLine = prefs.getString(KEY_PREV, null).orEmpty(),
                currentLine = prefs.getString(KEY_CURRENT, null) ?: context.getString(R.string.widget_open_hint),
                romanizedLine = prefs.getString(KEY_ROMANIZED, null).orEmpty(),
                nextLine = prefs.getString(KEY_NEXT, null).orEmpty(),
                isLive = prefs.getBoolean(KEY_LIVE, false),
                isSynced = prefs.getBoolean(KEY_SYNCED, false),
                isPlaying = prefs.getBoolean(KEY_PLAYING, false),
            )
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            state: WidgetLyricState,
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_lyra_lyrics)

            views.setTextViewText(R.id.widget_title, state.title)
            views.setTextViewText(R.id.widget_artist, state.artist)

            val badgeText = when {
                state.isLive && state.isSynced -> "LIVE SYNC"
                state.isSynced -> "SYNCED"
                else -> "LYRA"
            }
            views.setTextViewText(R.id.widget_badge, badgeText)

            if (state.prevLine.isNotBlank()) {
                views.setTextViewText(R.id.widget_line_prev, state.prevLine)
                views.setViewVisibility(R.id.widget_line_prev, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_line_prev, View.GONE)
            }

            views.setTextViewText(
                R.id.widget_line_current,
                state.currentLine.ifBlank { context.getString(R.string.widget_open_hint) },
            )

            if (state.romanizedLine.isNotBlank()) {
                views.setTextViewText(R.id.widget_line_romanized, state.romanizedLine)
                views.setViewVisibility(R.id.widget_line_romanized, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_line_romanized, View.GONE)
            }

            if (state.nextLine.isNotBlank()) {
                views.setTextViewText(R.id.widget_line_next, state.nextLine)
                views.setViewVisibility(R.id.widget_line_next, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_line_next, View.GONE)
            }

            // Tap widget to launch Lyra
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)

            // Play/pause toggle for live media sessions
            if (state.isLive) {
                val toggleIntent = Intent(context, LyraLyricsWidgetProvider::class.java).apply {
                    action = ACTION_TOGGLE_PLAY
                }
                val togglePendingIntent = PendingIntent.getBroadcast(
                    context,
                    1,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_play_btn, togglePendingIntent)
                views.setImageViewResource(
                    R.id.widget_play_btn,
                    if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                )
                views.setViewVisibility(R.id.widget_play_btn, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_play_btn, View.GONE)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
