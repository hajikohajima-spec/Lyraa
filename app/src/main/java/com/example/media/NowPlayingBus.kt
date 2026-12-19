package com.example.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.example.data.model.LyricsContent
import com.example.data.model.PlaybackSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

object NowPlayingBus {
    private val _liveSnapshot = MutableStateFlow<PlaybackSnapshot?>(null)
    val liveSnapshot: StateFlow<PlaybackSnapshot?> = _liveSnapshot.asStateFlow()

    private val _liveArtwork = MutableStateFlow<Bitmap?>(null)
    val liveArtwork: StateFlow<Bitmap?> = _liveArtwork.asStateFlow()

    private val _liveLyricsContent = MutableStateFlow<LyricsContent?>(null)
    val liveLyricsContent: StateFlow<LyricsContent?> = _liveLyricsContent.asStateFlow()

    private val _accessGranted = MutableStateFlow(false)
    val accessGranted: StateFlow<Boolean> = _accessGranted.asStateFlow()

    private var activeControllerRef: WeakReference<MediaController>? = null
    private var serviceRefreshCallback: (() -> Unit)? = null
    private var lastSessionUpdateElapsedMs: Long = 0L
    private var lastRebindAttemptElapsedMs: Long = 0L

    fun attachServiceRefresh(callback: (() -> Unit)?) {
        serviceRefreshCallback = callback
    }

    fun requestSessionRefresh(context: Context) {
        refreshAccessState(context)
        val callback = serviceRefreshCallback
        if (callback != null) {
            callback.invoke()
        } else if (_accessGranted.value) {
            requestServiceRebind(context)
        }
    }

    fun refreshAccessState(context: Context) {
        val enabled = isNotificationListenerEnabled(context)
        _accessGranted.value = enabled
        if (!enabled) {
            activeControllerRef = null
            _liveSnapshot.value = null
            _liveArtwork.value = null
            _liveLyricsContent.value = null
        } else if (serviceRefreshCallback == null) {
            requestServiceRebind(context)
        }
    }

    fun requestServiceRebind(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRebindAttemptElapsedMs < 4_000L) return
        lastRebindAttemptElapsedMs = now
        runCatching {
            val component = ComponentName(context, LyricNotificationListenerService::class.java)
            NotificationListenerService.requestRebind(component)
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        return try {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun updateLiveMedia(
        controller: MediaController?,
        snapshot: PlaybackSnapshot?,
        artwork: Bitmap?,
    ) {
        activeControllerRef = controller?.let { WeakReference(it) }
        if (snapshot != null) {
            lastSessionUpdateElapsedMs = SystemClock.elapsedRealtime()
        }
        _liveSnapshot.value = snapshot
        _liveArtwork.value = artwork
    }

    /**
     * Updates from a MediaStyle notification fallback when no direct MediaSession metadata exists.
     */
    fun updateFromNotificationFallback(snapshot: PlaybackSnapshot, artwork: Bitmap?) {
        val current = _liveSnapshot.value
        val activeController = activeControllerRef?.get()
        if (activeController != null && current != null && current.isPlaying &&
            SystemClock.elapsedRealtime() - lastSessionUpdateElapsedMs < 5_000L
        ) {
            return
        }
        activeControllerRef = null
        _liveSnapshot.value = snapshot
        if (artwork != null) _liveArtwork.value = artwork
    }

    /**
     * Updates from legacy/vendor broadcasts only when no live MediaSession is actively driving playback.
     */
    fun updateFromLegacyBroadcast(snapshot: PlaybackSnapshot) {
        val current = _liveSnapshot.value
        val hasRecentSession = activeControllerRef?.get() != null &&
            (SystemClock.elapsedRealtime() - lastSessionUpdateElapsedMs < 10_000L)
        if (hasRecentSession && current?.isPlaying == true) {
            return
        }
        _liveSnapshot.value = snapshot
        // Keep artwork only if same track
        if (current == null || !current.title.equals(snapshot.title, ignoreCase = true)) {
            _liveArtwork.value = null
        }
    }

    fun updateLiveLyrics(content: LyricsContent?) {
        _liveLyricsContent.value = content
    }

    fun clearLiveMedia() {
        activeControllerRef = null
        _liveSnapshot.value = null
        _liveArtwork.value = null
        _liveLyricsContent.value = null
    }

    fun hasActiveController(): Boolean = activeControllerRef?.get() != null

    fun togglePlayPause(): Boolean {
        val controller = activeControllerRef?.get() ?: return false
        val state = controller.playbackState?.state
        return try {
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun skipToNext(): Boolean {
        val controller = activeControllerRef?.get() ?: return false
        return try {
            controller.transportControls.skipToNext()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun skipToPrevious(): Boolean {
        val controller = activeControllerRef?.get() ?: return false
        return try {
            controller.transportControls.skipToPrevious()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun seekTo(positionMs: Long): Boolean {
        val controller = activeControllerRef?.get() ?: return false
        return try {
            controller.transportControls.seekTo(positionMs.coerceAtLeast(0L))
            true
        } catch (_: Exception) {
            false
        }
    }
}
