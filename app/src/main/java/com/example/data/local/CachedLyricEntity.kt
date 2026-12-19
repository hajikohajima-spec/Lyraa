package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_lyrics")
data class CachedLyricEntity(
    @PrimaryKey val cacheKey: String,
    val trackId: Long? = null,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null,
    val isInstrumental: Boolean = false,
    val artworkUrl: String? = null,
    val isFavorite: Boolean = false,
    val cachedAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = System.currentTimeMillis(),
) {
    val hasSynced: Boolean get() = !syncedLyrics.isNullOrBlank()
    val byteSize: Long get() = ((syncedLyrics?.length ?: 0) + (plainLyrics?.length ?: 0)).toLong()
}
