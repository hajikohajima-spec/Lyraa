package com.example.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.os.BundleCompat
import com.example.LyraApplication
import com.example.data.model.LyricsContent
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.PlaybackSource
import com.example.data.model.TrackInfo
import com.example.data.parser.LrcParser
import com.example.widget.LyraLyricsWidgetProvider
import com.example.widget.WidgetLyricState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LyricNotificationListenerService : NotificationListenerService() {
    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var broadcastReceiver: LegacyMediaBroadcastReceiver? = null
    private var bgFetchJob: Job? = null
    private var bgWidgetTickerJob: Job? = null
    private var lastFetchedKey: String? = null
    private var currentLiveLyrics: LyricsContent? = null
    private var lastWidgetSignature: String? = null
    private val appLabelCache = mutableMapOf<String, String>()

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        selectBestController(mergeWithNotificationSessions(controllers.orEmpty()))
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // Re-evaluate all sessions when playback starts/pauses so switching apps works seamlessly
            if (state?.state == PlaybackState.STATE_PAUSED || state?.state == PlaybackState.STATE_STOPPED) {
                refreshActiveSessions()
            } else {
                publishCurrentController()
            }
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishCurrentController()
        }

        override fun onSessionDestroyed() {
            refreshActiveSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        NowPlayingBus.attachServiceRefresh { refreshActiveSessions() }
        NowPlayingBus.refreshAccessState(this)
        registerLegacyReceiver()
        setupMediaSessionListener()
        startBackgroundWidgetTicker()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NowPlayingBus.attachServiceRefresh(null)
        unregisterLegacyReceiver()
        detachController()
        bgFetchJob?.cancel()
        bgWidgetTickerJob?.cancel()
        currentLiveLyrics = null
        lastFetchedKey = null
        NowPlayingBus.clearLiveMedia()
        NowPlayingBus.refreshAccessState(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val notification = sbn.notification ?: return
        val isMediaNotification = notification.category == Notification.CATEGORY_TRANSPORT ||
            notification.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true

        if (isMediaNotification) {
            refreshActiveSessions()
        } else if (sbn.packageName == activeController?.packageName) {
            publishCurrentController()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName == activeController?.packageName) {
            refreshActiveSessions()
        }
    }

    override fun onDestroy() {
        NowPlayingBus.attachServiceRefresh(null)
        unregisterLegacyReceiver()
        detachController()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun registerLegacyReceiver() {
        if (broadcastReceiver != null) return
        val receiver = LegacyMediaBroadcastReceiver { snapshot ->
            NowPlayingBus.updateFromLegacyBroadcast(snapshot)
            handleSnapshotForBackgroundSync(snapshot)
        }
        broadcastReceiver = receiver
        LegacyMediaBroadcastReceiver.register(this, receiver)
    }

    private fun unregisterLegacyReceiver() {
        broadcastReceiver?.let { LegacyMediaBroadcastReceiver.unregister(this, it) }
        broadcastReceiver = null
    }

    private fun setupMediaSessionListener() {
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        mediaSessionManager = manager
        val component = ComponentName(this, LyricNotificationListenerService::class.java)
        try {
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component, mainHandler)
            refreshActiveSessions()
        } catch (_: SecurityException) {
            fallbackToActiveNotifications()
        } catch (_: Exception) {
            fallbackToActiveNotifications()
        }
    }

    private fun refreshActiveSessions() {
        val manager = mediaSessionManager
        val component = ComponentName(this, LyricNotificationListenerService::class.java)
        val systemControllers = if (manager != null) {
            try {
                manager.getActiveSessions(component).orEmpty()
            } catch (_: SecurityException) {
                emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        val merged = mergeWithNotificationSessions(systemControllers)
        if (merged.isNotEmpty()) {
            selectBestController(merged)
        } else {
            detachController()
            if (!fallbackToActiveNotifications()) {
                // Keep existing legacy broadcast track if active, otherwise leave idle cleanly
                if (NowPlayingBus.liveSnapshot.value?.packageName?.isNotEmpty() == true &&
                    !NowPlayingBus.hasActiveController()
                ) {
                    return
                }
                currentLiveLyrics = null
                lastFetchedKey = null
                NowPlayingBus.clearLiveMedia()
            }
        }
    }

    /**
     * Some browsers, older players, and third-party audio apps post a MediaStyle notification
     * with EXTRA_MEDIA_SESSION without appearing reliably in getActiveSessions().
     */
    private fun mergeWithNotificationSessions(
        systemControllers: List<MediaController>,
    ): List<MediaController> {
        val seenTokens = systemControllers.map { it.sessionToken }.toMutableSet()
        val combined = systemControllers.toMutableList()

        val activeNotifs = runCatching { activeNotifications }.getOrNull() ?: return combined
        for (sbn in activeNotifs) {
            if (sbn.packageName == packageName) continue
            val extras = sbn.notification?.extras ?: continue
            val token = runCatching {
                BundleCompat.getParcelable(extras, Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            }.getOrNull() ?: continue
            if (token in seenTokens) continue
            runCatching {
                val controller = MediaController(this, token)
                seenTokens.add(token)
                combined.add(controller)
            }
        }
        return combined
    }

    private fun selectBestController(controllers: List<MediaController>) {
        val valid = controllers.filter {
            it.packageName != packageName && (hasValidTitle(it.metadata) || hasNotificationTitleFor(it.packageName))
        }

        val chosen = valid.sortedWith(
            compareByDescending<MediaController> { statePriority(it.playbackState?.state) }
                .thenByDescending { hasValidTitle(it.metadata) }
                .thenByDescending { it.playbackState?.lastPositionUpdateTime ?: 0L }
        ).firstOrNull()

        if (chosen == null) {
            detachController()
            fallbackToActiveNotifications()
            return
        }

        if (chosen.sessionToken != activeController?.sessionToken) {
            detachController()
            activeController = chosen
            runCatching { chosen.registerCallback(controllerCallback, mainHandler) }
        }
        publishCurrentController()
    }

    private fun statePriority(state: Int?): Int = when (state) {
        PlaybackState.STATE_PLAYING -> 5
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        -> 4
        PlaybackState.STATE_PAUSED -> 3
        PlaybackState.STATE_CONNECTING -> 2
        PlaybackState.STATE_STOPPED, PlaybackState.STATE_NONE -> 1
        else -> 0
    }

    private fun detachController() {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
    }

    private fun hasValidTitle(metadata: MediaMetadata?): Boolean {
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        return !title.isNullOrBlank()
    }

    private fun hasNotificationTitleFor(pkg: String): Boolean {
        val notif = findMediaNotificationForPackage(pkg) ?: return false
        return !notif.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank()
    }

    private fun findMediaNotificationForPackage(pkg: String): StatusBarNotification? {
        val notifs = runCatching { activeNotifications }.getOrNull() ?: return null
        return notifs.firstOrNull { sbn ->
            sbn.packageName == pkg && (
                sbn.notification?.category == Notification.CATEGORY_TRANSPORT ||
                    sbn.notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
                )
        }
    }

    private fun publishCurrentController() {
        val controller = activeController
        if (controller == null) {
            fallbackToActiveNotifications()
            return
        }

        val metadata = controller.metadata
        val fallbackNotif = findMediaNotificationForPackage(controller.packageName)
        val notifExtras = fallbackNotif?.notification?.extras

        val rawTitle = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: notifExtras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: run {
                fallbackToActiveNotifications()
                return
            }

        val rawArtist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: notifExtras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: ""

        val rawAlbum = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: notifExtras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            ?: ""

        val cleaned = LrcParser.normalizeMetadata(rawTitle, rawArtist, rawAlbum)
        if (cleaned.title.isBlank()) {
            fallbackToActiveNotifications()
            return
        }

        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val playbackState = controller.playbackState
        val state = playbackState?.state
        val isPlaying = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        val positionMs = playbackState?.position?.coerceAtLeast(0L) ?: 0L
        val speed = playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        val updatedAt = playbackState?.lastPositionUpdateTime?.takeIf { it > 0L }
            ?: SystemClock.elapsedRealtime()

        val artwork: Bitmap? = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: extractNotificationLargeIcon(fallbackNotif)

        val snapshot = PlaybackSnapshot(
            title = cleaned.title,
            artist = cleaned.artist,
            album = cleaned.album,
            durationMs = durationMs,
            positionMs = positionMs,
            isPlaying = isPlaying,
            playbackSpeed = speed,
            updatedAtElapsedMs = updatedAt,
            packageName = controller.packageName.orEmpty(),
            sourceAppName = resolveAppLabel(controller.packageName.orEmpty()),
            source = PlaybackSource.LIVE_MEDIA,
        )

        NowPlayingBus.updateLiveMedia(controller, snapshot, artwork)
        handleSnapshotForBackgroundSync(snapshot)
    }

    private fun fallbackToActiveNotifications(): Boolean {
        val activeNotifs = runCatching { activeNotifications }.getOrNull() ?: return false
        val mediaNotif = activeNotifs.firstOrNull { sbn ->
            sbn.packageName != packageName &&
                sbn.notification?.category == Notification.CATEGORY_TRANSPORT &&
                !sbn.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank()
        } ?: return false

        val extras = mediaNotif.notification.extras ?: return false
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawArtist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val rawAlbum = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val cleaned = LrcParser.normalizeMetadata(rawTitle, rawArtist, rawAlbum)
        if (cleaned.title.isBlank()) return false

        val snapshot = PlaybackSnapshot(
            title = cleaned.title,
            artist = cleaned.artist,
            album = cleaned.album,
            durationMs = 0L,
            positionMs = 0L,
            isPlaying = true,
            playbackSpeed = 1f,
            updatedAtElapsedMs = SystemClock.elapsedRealtime(),
            packageName = mediaNotif.packageName.orEmpty(),
            sourceAppName = resolveAppLabel(mediaNotif.packageName.orEmpty()),
            source = PlaybackSource.LIVE_MEDIA,
        )
        NowPlayingBus.updateFromNotificationFallback(snapshot, extractNotificationLargeIcon(mediaNotif))
        handleSnapshotForBackgroundSync(snapshot)
        return true
    }

    private fun extractNotificationLargeIcon(sbn: StatusBarNotification?): Bitmap? {
        val notif = sbn?.notification ?: return null
        return runCatching {
            val icon = notif.getLargeIcon()
            val drawable = icon?.loadDrawable(this)
            (drawable as? BitmapDrawable)?.bitmap
        }.getOrNull()
    }

    private fun resolveAppLabel(pkg: String): String {
        if (pkg.isBlank()) return "Music"
        appLabelCache[pkg]?.let { return it }
        val known = when {
            "spotify" in pkg -> "Spotify"
            "youtube.music" in pkg -> "YouTube Music"
            "android.youtube" in pkg -> "YouTube"
            "apple.android.music" in pkg -> "Apple Music"
            "soundcloud" in pkg -> "SoundCloud"
            "tidal" in pkg -> "Tidal"
            "deezer" in pkg -> "Deezer"
            "amazon.mp3" in pkg -> "Amazon Music"
            "videolan.vlc" in pkg -> "VLC"
            "maxmpz.audioplayer" in pkg -> "Poweramp"
            "android.chrome" in pkg -> "Chrome"
            "mozilla.firefox" in pkg -> "Firefox"
            "sec.android.app.music" in pkg -> "Samsung Music"
            else -> null
        }
        if (known != null) {
            appLabelCache[pkg] = known
            return known
        }
        val resolved = runCatching {
            val pm = packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            pm.getApplicationLabel(appInfo).toString()
        }.getOrNull().orEmpty().ifBlank { "Music" }
        appLabelCache[pkg] = resolved
        return resolved
    }

    private fun handleSnapshotForBackgroundSync(snapshot: PlaybackSnapshot) {
        val key = LrcParser.buildCacheKey(snapshot.title, snapshot.artist)
        if (key != lastFetchedKey) {
            lastFetchedKey = key
            bgFetchJob?.cancel()
            bgFetchJob = serviceScope.launch {
                val app = application as? LyraApplication ?: return@launch
                val track = TrackInfo(
                    cacheKey = key,
                    title = snapshot.title,
                    artist = snapshot.artist,
                    album = snapshot.album,
                    durationMs = snapshot.durationMs,
                )
                val fetched = runCatching { app.lyricRepository.getLyricsForTrack(track) }.getOrNull()
                if (lastFetchedKey == key) {
                    currentLiveLyrics = fetched
                    NowPlayingBus.updateLiveLyrics(fetched)
                    pushWidgetUpdateNow(snapshot, fetched)
                }
            }
        } else {
            pushWidgetUpdateNow(snapshot, currentLiveLyrics)
        }
    }

    /**
     * Keeps home screen widgets updating in real time even when Lyra's UI is closed.
     */
    private fun startBackgroundWidgetTicker() {
        bgWidgetTickerJob?.cancel()
        bgWidgetTickerJob = serviceScope.launch {
            while (isActive) {
                val snapshot = NowPlayingBus.liveSnapshot.value
                val lyrics = currentLiveLyrics
                if (snapshot != null && snapshot.isPlaying && lyrics != null &&
                    LyraLyricsWidgetProvider.hasInstalledWidgets(this@LyricNotificationListenerService)
                ) {
                    pushWidgetUpdateNow(snapshot, lyrics)
                }
                delay(450L)
            }
        }
    }

    private fun pushWidgetUpdateNow(snapshot: PlaybackSnapshot, lyrics: LyricsContent?) {
        if (!LyraLyricsWidgetProvider.hasInstalledWidgets(this)) return
        val positionMs = snapshot.currentEstimatedPositionMs(SystemClock.elapsedRealtime())
        val activeIdx = if (lyrics?.isSynced == true && lyrics.syncedLines.isNotEmpty()) {
            LrcParser.findActiveLineIndex(lyrics.syncedLines, positionMs)
        } else -1

        val signature = "${snapshot.title}|${snapshot.artist}|$activeIdx|${snapshot.isPlaying}|${lyrics?.isSynced}"
        if (signature == lastWidgetSignature) return
        lastWidgetSignature = signature

        val prevLine: String
        val currentLine: String
        val romanizedLine: String
        val nextLine: String
        when {
            lyrics != null && lyrics.isSynced && activeIdx in lyrics.syncedLines.indices -> {
                prevLine = lyrics.syncedLines.getOrNull(activeIdx - 1)?.text.orEmpty()
                currentLine = lyrics.syncedLines[activeIdx].text
                romanizedLine = lyrics.syncedLines[activeIdx].romanizedText.orEmpty()
                nextLine = lyrics.syncedLines.getOrNull(activeIdx + 1)?.text.orEmpty()
            }
            lyrics != null && lyrics.plainLines.isNotEmpty() -> {
                val firstIdx = lyrics.plainLines.indexOfFirst { it.isNotBlank() }
                prevLine = ""
                currentLine = if (firstIdx >= 0) lyrics.plainLines[firstIdx] else ""
                romanizedLine = if (firstIdx >= 0) lyrics.plainRomanizedLines.getOrNull(firstIdx).orEmpty() else ""
                nextLine = if (firstIdx >= 0) lyrics.plainLines.drop(firstIdx + 1).firstOrNull { it.isNotBlank() }.orEmpty() else ""
            }
            else -> {
                prevLine = ""
                currentLine = snapshot.title
                romanizedLine = com.example.data.parser.Romanizer.romanizeOrNull(snapshot.title).orEmpty()
                nextLine = snapshot.sourceAppName
            }
        }

        LyraLyricsWidgetProvider.updateWidgetState(
            context = this,
            state = WidgetLyricState(
                title = lyrics?.track?.title ?: snapshot.title,
                artist = lyrics?.track?.artist?.ifBlank { snapshot.artist } ?: snapshot.artist.ifBlank { snapshot.sourceAppName },
                prevLine = prevLine,
                currentLine = currentLine,
                romanizedLine = romanizedLine,
                nextLine = nextLine,
                isLive = true,
                isSynced = lyrics?.isSynced == true,
                isPlaying = snapshot.isPlaying,
            ),
        )
    }
}
