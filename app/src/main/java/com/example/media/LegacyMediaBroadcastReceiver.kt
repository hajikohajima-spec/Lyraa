package com.example.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.PlaybackSource
import com.example.data.parser.LrcParser

/**
 * Listens for legacy/vendor-specific media playback broadcasts emitted by Android music players
 * (Spotify Device Broadcast, Poweramp, Samsung Music, VLC, Apple Music, SoundCloud, Deezer,
 * Tidal, AIMP, Musicolet, Retro Music, Pulsar, etc.) as a fallback alongside MediaSession.
 */
class LegacyMediaBroadcastReceiver(
    private val onTrackBroadcast: (PlaybackSnapshot) -> Unit,
) : BroadcastReceiver() {

    private var lastTitle: String = ""
    private var lastArtist: String = ""
    private var lastAlbum: String = ""
    private var lastDurationMs: Long = 0L
    private var lastAppName: String = ""

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val extras = intent.extras ?: return

        val rawTitle = extras.getString("track")
            ?: extras.getString("title")
            ?: extras.getString("trackName")
            ?: lastTitle
        val rawArtist = extras.getString("artist")
            ?: extras.getString("albumArtist")
            ?: extras.getString("artistName")
            ?: lastArtist
        val rawAlbum = extras.getString("album")
            ?: extras.getString("albumName")
            ?: lastAlbum

        if (rawTitle.isNullOrBlank()) return

        val cleaned = LrcParser.normalizeMetadata(rawTitle, rawArtist.orEmpty(), rawAlbum.orEmpty())

        val durationMs = extractLongExtra(extras, "duration", "length", "trackLength")
            .let { raw ->
                // Spotify reports duration in ms; some older players report seconds
                if (raw in 1L..1500L) raw * 1000L else raw
            }
            .takeIf { it > 0L } ?: lastDurationMs

        val positionMs = extractLongExtra(extras, "position", "playbackPosition", "pos", "time")
            .coerceAtLeast(0L)

        val isPlaying = when {
            action.endsWith("playbackcomplete", ignoreCase = true) -> false
            extras.containsKey("playing") -> extras.getBoolean("playing", false)
            extras.containsKey("isplaying") -> extras.getBoolean("isplaying", false)
            extras.containsKey("playstate") -> extras.getBoolean("playstate", false)
            extras.containsKey("state") -> {
                val stateInt = extras.getInt("state", Int.MIN_VALUE)
                if (stateInt != Int.MIN_VALUE) {
                    stateInt == 1 || stateInt == 3
                } else {
                    extras.getBoolean("state", false)
                }
            }
            else -> true
        }

        val appLabel = guessAppNameFromAction(action).ifBlank { lastAppName }

        lastTitle = cleaned.title
        lastArtist = cleaned.artist
        lastAlbum = cleaned.album
        lastDurationMs = durationMs
        lastAppName = appLabel

        val snapshot = PlaybackSnapshot(
            title = cleaned.title,
            artist = cleaned.artist,
            album = cleaned.album,
            durationMs = durationMs,
            positionMs = positionMs,
            isPlaying = isPlaying,
            playbackSpeed = 1f,
            updatedAtElapsedMs = SystemClock.elapsedRealtime(),
            packageName = action.substringBeforeLast("."),
            sourceAppName = appLabel,
            source = PlaybackSource.LIVE_MEDIA,
        )
        onTrackBroadcast(snapshot)
    }

    private fun extractLongExtra(bundle: android.os.Bundle, vararg keys: String): Long {
        for (key in keys) {
            if (!bundle.containsKey(key)) continue
            val asLong = bundle.getLong(key, Long.MIN_VALUE)
            if (asLong != Long.MIN_VALUE && asLong >= 0L) return asLong
            val asInt = bundle.getInt(key, Int.MIN_VALUE)
            if (asInt != Int.MIN_VALUE && asInt >= 0) return asInt.toLong()
            val asDouble = bundle.getDouble(key, Double.NaN)
            if (!asDouble.isNaN() && asDouble >= 0.0) return asDouble.toLong()
            val asFloat = bundle.getFloat(key, Float.NaN)
            if (!asFloat.isNaN() && asFloat >= 0f) return asFloat.toLong()
            bundle.getString(key)?.toLongOrNull()?.let { if (it >= 0L) return it }
        }
        return 0L
    }

    private fun guessAppNameFromAction(action: String): String {
        val lower = action.lowercase()
        return when {
            "spotify" in lower -> "Spotify"
            "maxmpz" in lower -> "Poweramp"
            "samsung" in lower -> "Samsung Music"
            "apple" in lower -> "Apple Music"
            "amazon" in lower -> "Amazon Music"
            "soundcloud" in lower -> "SoundCloud"
            "deezer" in lower -> "Deezer"
            "tidal" in lower -> "Tidal"
            "pandora" in lower -> "Pandora"
            "vlc" in lower -> "VLC"
            "miui" in lower -> "Mi Music"
            "htc" in lower -> "HTC Music"
            "last" in lower -> "Last.fm"
            else -> "Music"
        }
    }

    companion object {
        val SUPPORTED_ACTIONS = listOf(
            "com.android.music.metachanged",
            "com.android.music.playstatechanged",
            "com.android.music.playbackcomplete",
            "com.spotify.music.metadatachanged",
            "com.spotify.music.playbackstatechanged",
            "com.maxmpz.audioplayer.TRACK_CHANGED",
            "com.maxmpz.audioplayer.STATUS_CHANGED",
            "com.samsung.sec.android.MusicPlayer.metachanged",
            "com.samsung.sec.android.MusicPlayer.playstatechanged",
            "com.samsung.music.metachanged",
            "com.htc.music.metachanged",
            "com.miui.player.metachanged",
            "com.amazon.mp3.metachanged",
            "com.apple.android.music.metachanged",
            "com.google.android.music.metachanged",
            "org.videolan.vlc.metachanged",
            "com.pandora.android.metachanged",
            "com.deezer.android.metachanged",
            "com.soundcloud.android.metachanged",
            "com.tidal.android.metachanged",
            "fm.last.android.metachanged",
        )

        fun register(context: Context, receiver: LegacyMediaBroadcastReceiver) {
            val filter = IntentFilter().apply {
                SUPPORTED_ACTIONS.forEach { addAction(it) }
            }
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED,
                )
            }
        }

        fun unregister(context: Context, receiver: LegacyMediaBroadcastReceiver) {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}
