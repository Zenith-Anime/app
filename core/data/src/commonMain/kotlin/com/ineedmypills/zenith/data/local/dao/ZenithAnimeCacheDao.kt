package com.ineedmypills.zenith.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ineedmypills.zenith.data.local.AnimeCacheEntity
import com.ineedmypills.zenith.data.local.PosterCacheEntity

@Dao
public interface ZenithAnimeCacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAnimeCache(cache: List<AnimeCacheEntity>)

    @Query("SELECT * FROM animeCacheEntity WHERE type = :type ORDER BY timestamp DESC")
    public suspend fun getAnimeCacheByType(type: String): List<AnimeCacheEntity>

    @Query("SELECT * FROM animeCacheEntity WHERE mediaId = :mediaId AND type = :type LIMIT 1")
    public suspend fun getAnimeCacheByMediaIdAndType(
        mediaId: String,
        type: String
    ): AnimeCacheEntity?

    public suspend fun getAnimeCacheByIdAndType(
        id: Int,
        type: String
    ): AnimeCacheEntity? = getAnimeCacheByMediaIdAndType(id.toString(), type)

    @Query("SELECT * FROM animeCacheEntity WHERE type = :type AND timestamp >= :minTimestamp ORDER BY timestamp DESC")
    public suspend fun getAnimeCacheByTypeAndMinTimestamp(
        type: String,
        minTimestamp: Long
    ): List<AnimeCacheEntity>

    @Query("SELECT * FROM animeCacheEntity WHERE type = 'search' AND query = :query ORDER BY timestamp DESC")
    public suspend fun getSearchCache(query: String): List<AnimeCacheEntity>

    @Query("DELETE FROM animeCacheEntity WHERE type = :type")
    public suspend fun clearAnimeCacheByType(type: String)

    @Query("DELETE FROM animeCacheEntity WHERE timestamp < :minTimestamp")
    public suspend fun deleteExpiredAnimeCache(minTimestamp: Long)

    @Query("DELETE FROM animeCacheEntity")
    public suspend fun clearAllCache()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertPosterCache(poster: PosterCacheEntity)

    @Query("SELECT * FROM posterCacheEntity WHERE mediaId = :mediaId AND provider = :provider LIMIT 1")
    public suspend fun getPoster(
        mediaId: String,
        provider: String
    ): PosterCacheEntity?

    @Query("SELECT * FROM posterCacheEntity WHERE mediaId = :mediaId")
    public suspend fun getPostersForAnime(mediaId: String): List<PosterCacheEntity>

    @Query("SELECT * FROM posterCacheEntity")
    public suspend fun getAllPosters(): List<PosterCacheEntity>

    @Query("DELETE FROM posterCacheEntity WHERE timestamp < :minTimestamp")
    public suspend fun deleteExpiredPosters(minTimestamp: Long)

    @Query("SELECT * FROM animeCacheEntity WHERE type = :type ORDER BY timestamp DESC")
    public fun pagingSourceByType(type: String): PagingSource<Int, AnimeCacheEntity>

    @Query("SELECT * FROM animeCacheEntity WHERE type = 'search' AND query = :query ORDER BY timestamp DESC")
    public fun pagingSourceByQuery(query: String): PagingSource<Int, AnimeCacheEntity>
}
