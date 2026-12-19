package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LyricDao {
    @Query("SELECT * FROM cached_lyrics ORDER BY lastPlayedAt DESC")
    fun observeAll(): Flow<List<CachedLyricEntity>>

    @Query("SELECT * FROM cached_lyrics WHERE isFavorite = 1 ORDER BY lastPlayedAt DESC")
    fun observeFavorites(): Flow<List<CachedLyricEntity>>

    @Query(
        """
        SELECT * FROM cached_lyrics
        WHERE title LIKE '%' || :query || '%'
           OR artist LIKE '%' || :query || '%'
           OR album LIKE '%' || :query || '%'
        ORDER BY lastPlayedAt DESC
        """
    )
    suspend fun searchLocal(query: String): List<CachedLyricEntity>

    @Query("SELECT * FROM cached_lyrics WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getByKey(cacheKey: String): CachedLyricEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedLyricEntity)

    @Query("UPDATE cached_lyrics SET isFavorite = :favorite WHERE cacheKey = :cacheKey")
    suspend fun updateFavorite(cacheKey: String, favorite: Boolean)

    @Query("UPDATE cached_lyrics SET lastPlayedAt = :timestamp WHERE cacheKey = :cacheKey")
    suspend fun updateLastPlayed(cacheKey: String, timestamp: Long)

    @Query("UPDATE cached_lyrics SET artworkUrl = :artworkUrl WHERE cacheKey = :cacheKey")
    suspend fun updateArtwork(cacheKey: String, artworkUrl: String)

    @Query("DELETE FROM cached_lyrics WHERE cacheKey = :cacheKey")
    suspend fun deleteByKey(cacheKey: String)

    @Query("DELETE FROM cached_lyrics WHERE isFavorite = 0")
    suspend fun clearNonFavorites()

    @Query("DELETE FROM cached_lyrics")
    suspend fun clearAll()
}
