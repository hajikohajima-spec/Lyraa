package com.example.data.repository

import com.example.data.local.CachedLyricEntity
import com.example.data.local.LyricDao
import com.example.data.model.LyricsContent
import com.example.data.model.TrackInfo
import com.example.data.parser.LrcParser
import com.example.data.remote.ItunesArtworkApi
import com.example.data.remote.LrclibApi
import com.example.data.remote.LrclibTrackDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.abs

data class SearchOutcome(
    val tracks: List<TrackInfo>,
    val isOffline: Boolean,
    val errorMessage: String? = null,
)

class LyricRepository(
    private val lyricDao: LyricDao,
    private val lrclibApi: LrclibApi,
    private val itunesApi: ItunesArtworkApi,
) {
    val cachedLyrics: Flow<List<CachedLyricEntity>> = lyricDao.observeAll()
    val favoriteLyrics: Flow<List<CachedLyricEntity>> = lyricDao.observeFavorites()

    suspend fun getLyricsForTrack(
        track: TrackInfo,
        forceRefresh: Boolean = false,
    ): LyricsContent? = withContext(Dispatchers.IO) {
        val cleaned = LrcParser.normalizeMetadata(track.title, track.artist, track.album)
        val cleanTitle = cleaned.title
        val cleanArtist = cleaned.artist
        val cleanAlbum = cleaned.album
        val cacheKey = track.cacheKey.ifBlank { LrcParser.buildCacheKey(cleanTitle, cleanArtist) }
        val cached = lyricDao.getByKey(cacheKey)

        // Return cached immediately when not forcing refresh
        if (cached != null && !forceRefresh) {
            lyricDao.updateLastPlayed(cacheKey, System.currentTimeMillis())
            val content = cached.toLyricsContent(isFromCache = true, isOfflineFallback = false)
            if (cached.artworkUrl.isNullOrBlank()) {
                val fetchedArt = fetchArtworkUrl(cleanTitle, cleanArtist)
                if (!fetchedArt.isNullOrBlank()) {
                    lyricDao.updateArtwork(cacheKey, fetchedArt)
                    return@withContext content.copy(track = content.track.copy(artworkUrl = fetchedArt))
                }
            }
            return@withContext content
        }

        // Multi-stage LRCLIB resolution so tracks from ANY player (Spotify, YouTube Music,
        // SoundCloud, browsers, local MP3s, etc.) resolve reliably even with messy tags.
        val networkResult = try {
            resolveBestFromLrclib(
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                durationMs = track.durationMs,
            )
        } catch (_: IOException) {
            return@withContext cached?.toLyricsContent(isFromCache = true, isOfflineFallback = true)
        } catch (_: Exception) {
            return@withContext cached?.toLyricsContent(isFromCache = true, isOfflineFallback = true)
        }

        if (networkResult == null) {
            return@withContext cached?.toLyricsContent(isFromCache = true, isOfflineFallback = false)
        }

        val resolvedTitle = networkResult.resolvedTitle.ifBlank { cleanTitle }
        val resolvedArtist = networkResult.artistName?.trim().takeUnless { it.isNullOrBlank() } ?: cleanArtist
        val resolvedAlbum = networkResult.albumName?.trim().takeUnless { it.isNullOrBlank() } ?: cleanAlbum

        val artworkUrl = track.artworkUrl
            ?: cached?.artworkUrl
            ?: fetchArtworkUrl(resolvedTitle, resolvedArtist)

        val entity = CachedLyricEntity(
            cacheKey = cacheKey,
            trackId = networkResult.id ?: track.trackId,
            title = resolvedTitle,
            artist = resolvedArtist,
            album = resolvedAlbum,
            durationMs = networkResult.duration?.let { (it * 1000.0).toLong() } ?: track.durationMs,
            syncedLyrics = networkResult.syncedLyrics,
            plainLyrics = networkResult.plainLyrics,
            isInstrumental = networkResult.instrumental == true,
            artworkUrl = artworkUrl,
            isFavorite = cached?.isFavorite ?: false,
            cachedAt = System.currentTimeMillis(),
            lastPlayedAt = System.currentTimeMillis(),
        )
        lyricDao.upsert(entity)
        entity.toLyricsContent(isFromCache = false, isOfflineFallback = false)
    }

    private suspend fun resolveBestFromLrclib(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
    ): LrclibTrackDto? {
        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else null
        val noFeatTitle = LrcParser.stripFeaturedArtists(title)
        val noFeatArtist = LrcParser.stripFeaturedArtists(artist)
            .split(",", "&", "/")
            .firstOrNull()
            ?.trim()
            .orEmpty()

        // 1) Exact match with album + duration
        if (artist.isNotBlank()) {
            val exact = runCatching {
                lrclibApi.getLyrics(
                    trackName = title,
                    artistName = artist,
                    albumName = album.takeIf { it.isNotBlank() },
                    durationSeconds = durationSec,
                )
            }.getOrNull()
            if (exact != null && exact.isSuccessful && exact.body() != null) {
                return exact.body()
            }

            // 2) Exact match without album (singles/YT Music often differ in album tag)
            if (album.isNotBlank()) {
                val exactNoAlbum = runCatching {
                    lrclibApi.getLyrics(
                        trackName = title,
                        artistName = artist,
                        albumName = null,
                        durationSeconds = durationSec,
                    )
                }.getOrNull()
                if (exactNoAlbum != null && exactNoAlbum.isSuccessful && exactNoAlbum.body() != null) {
                    return exactNoAlbum.body()
                }
            }

            // 3) Structured search by track + artist
            val byTrack = lrclibApi.searchByTrack(
                trackName = noFeatTitle,
                artistName = noFeatArtist.ifBlank { artist },
            )
            pickBestCandidate(byTrack, title, noFeatArtist.ifBlank { artist }, durationMs)?.let { return it }

            // 4) Free-text query with title + primary artist
            val qArtist = "$noFeatTitle ${noFeatArtist.ifBlank { artist }}".trim()
            val byQuery = lrclibApi.search(qArtist)
            pickBestCandidate(byQuery, title, noFeatArtist.ifBlank { artist }, durationMs)?.let { return it }
        }

        // 5) Fallback title-only query (catches YouTube channels / missing artist tags)
        val byTitleOnly = lrclibApi.search(noFeatTitle)
        return pickBestCandidate(byTitleOnly, noFeatTitle, noFeatArtist, durationMs)
    }

    suspend fun searchTracks(query: String): SearchOutcome = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext SearchOutcome(emptyList(), isOffline = false)

        val localEntities = lyricDao.searchLocal(trimmed)
        val localKeys = localEntities.associateBy { it.cacheKey }

        try {
            val remote = lrclibApi.search(trimmed)
            val mappedRemote = remote
                .filter { it.resolvedTitle.isNotBlank() && !it.artistName.isNullOrBlank() }
                .distinctBy { LrcParser.buildCacheKey(it.resolvedTitle, it.artistName.orEmpty()) }
                .take(25)
                .map { dto ->
                    val key = LrcParser.buildCacheKey(dto.resolvedTitle, dto.artistName.orEmpty())
                    val cached = localKeys[key]
                    TrackInfo(
                        cacheKey = key,
                        trackId = dto.id,
                        title = dto.resolvedTitle,
                        artist = dto.artistName.orEmpty().trim(),
                        album = dto.albumName.orEmpty().trim(),
                        durationMs = dto.duration?.let { (it * 1000.0).toLong() } ?: 0L,
                        artworkUrl = cached?.artworkUrl,
                        hasSyncedLyrics = !dto.syncedLyrics.isNullOrBlank(),
                        isInstrumental = dto.instrumental == true,
                        isCached = cached != null,
                        isFavorite = cached?.isFavorite ?: false,
                    )
                }

            val remoteKeys = mappedRemote.map { it.cacheKey }.toSet()
            val merged = mappedRemote + localEntities
                .filter { it.cacheKey !in remoteKeys }
                .map { it.toTrackInfo() }

            SearchOutcome(tracks = merged, isOffline = false)
        } catch (_: IOException) {
            SearchOutcome(
                tracks = localEntities.map { it.toTrackInfo() },
                isOffline = true,
                errorMessage = "You're offline. Showing cached matches.",
            )
        } catch (e: Exception) {
            SearchOutcome(
                tracks = localEntities.map { it.toTrackInfo() },
                isOffline = false,
                errorMessage = e.localizedMessage ?: "Search failed",
            )
        }
    }

    suspend fun loadCachedByKey(cacheKey: String): LyricsContent? = withContext(Dispatchers.IO) {
        val entity = lyricDao.getByKey(cacheKey) ?: return@withContext null
        lyricDao.updateLastPlayed(cacheKey, System.currentTimeMillis())
        entity.toLyricsContent(isFromCache = true, isOfflineFallback = false)
    }

    suspend fun fetchArtworkUrl(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        try {
            val term = "$title $artist".trim()
            if (term.isEmpty()) return@withContext null
            val response = itunesApi.searchArtwork(term = term, limit = 3)
            response.results.firstOrNull { it.artworkUrl100 != null }?.highResArtworkUrl
        } catch (_: Exception) {
            null
        }
    }

    suspend fun toggleFavorite(cacheKey: String, favorite: Boolean) {
        lyricDao.updateFavorite(cacheKey, favorite)
    }

    suspend fun deleteCached(cacheKey: String) {
        lyricDao.deleteByKey(cacheKey)
    }

    suspend fun clearCache(keepFavorites: Boolean) {
        if (keepFavorites) lyricDao.clearNonFavorites() else lyricDao.clearAll()
    }

    private fun pickBestCandidate(
        candidates: List<LrclibTrackDto>,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
    ): LrclibTrackDto? {
        if (candidates.isEmpty()) return null
        val withLyrics = candidates.filter {
            !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() || it.instrumental == true
        }
        val pool = withLyrics.ifEmpty { candidates }
        val normTitle = LrcParser.stripFeaturedArtists(targetTitle).lowercase()
        val normArtist = targetArtist.lowercase()

        return pool.sortedWith(
            compareByDescending<LrclibTrackDto> { dto ->
                val t = LrcParser.stripFeaturedArtists(dto.resolvedTitle).lowercase()
                t == normTitle || t.contains(normTitle) || normTitle.contains(t)
            }
                .thenByDescending { dto ->
                    normArtist.isNotEmpty() && dto.artistName.orEmpty().lowercase().let { a ->
                        a == normArtist || a.contains(normArtist) || normArtist.contains(a)
                    }
                }
                .thenByDescending { !it.syncedLyrics.isNullOrBlank() }
                .thenBy { dto ->
                    if (targetDurationMs > 0L && dto.duration != null) {
                        abs((dto.duration * 1000.0).toLong() - targetDurationMs)
                    } else {
                        0L
                    }
                }
        ).firstOrNull()
    }

    private fun CachedLyricEntity.toTrackInfo() = TrackInfo(
        cacheKey = cacheKey,
        trackId = trackId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        hasSyncedLyrics = hasSynced,
        isInstrumental = isInstrumental,
        isCached = true,
        isFavorite = isFavorite,
    )

    private fun CachedLyricEntity.toLyricsContent(
        isFromCache: Boolean,
        isOfflineFallback: Boolean,
    ): LyricsContent {
        val synced = LrcParser.parse(syncedLyrics)
        val plain = LrcParser.parsePlain(plainLyrics)
        val plainRomanized = plain.map { line -> com.example.data.parser.Romanizer.romanizeOrNull(line) }
        return LyricsContent(
            track = toTrackInfo(),
            syncedLines = synced,
            plainLines = plain,
            plainRomanizedLines = plainRomanized,
            rawSyncedLyrics = syncedLyrics,
            rawPlainLyrics = plainLyrics,
            isSynced = synced.isNotEmpty(),
            isFromCache = isFromCache,
            isOfflineFallback = isOfflineFallback,
            isFavorite = isFavorite,
            isInstrumental = isInstrumental,
        )
    }
}
