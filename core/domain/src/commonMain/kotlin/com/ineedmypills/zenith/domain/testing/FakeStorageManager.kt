package com.ineedmypills.zenith.domain.testing

import com.ineedmypills.zenith.domain.model.StorageAnimeItem
import com.ineedmypills.zenith.domain.model.StorageStats
import com.ineedmypills.zenith.domain.repository.StorageManager

public class FakeStorageManager(
    initialStats: StorageStats = StorageStats(
        videoBytes = 1024L * 1024 * 500,
        posterBytes = 1024L * 1024 * 50,
        coilCacheBytes = 1024L * 1024 * 100,
        freeBytes = 1024L * 1024 * 1024 * 10,
        totalBytes = 1024L * 1024 * 1024 * 64,
    ),
    initialAnimeItems: List<StorageAnimeItem> = emptyList(),
) : StorageManager {
    public var stats: StorageStats = initialStats
    public var animeItems: List<StorageAnimeItem> = initialAnimeItems
    public var clearCoilCacheCallCount: Int = 0
    public var clearMetadataCacheCallCount: Int = 0
    public var shouldFail: Boolean = false
    public var errorMessage: String = "Storage error"

    override suspend fun getStorageStats(): StorageStats {
        check(!shouldFail) { errorMessage }
        return stats
    }

    override suspend fun getDownloadedAnimeItems(): List<StorageAnimeItem> {
        check(!shouldFail) { errorMessage }
        return animeItems
    }

    override suspend fun clearCoilCache() {
        check(!shouldFail) { errorMessage }
        clearCoilCacheCallCount++
        stats = stats.copy(coilCacheBytes = 0L)
    }

    override suspend fun clearMetadataCache() {
        check(!shouldFail) { errorMessage }
        clearMetadataCacheCallCount++
        stats = stats.copy(posterBytes = 0L)
    }
}
