package com.ineedmypills.zenith.domain.repository

import com.ineedmypills.zenith.domain.model.StorageAnimeItem
import com.ineedmypills.zenith.domain.model.StorageStats

public interface StorageManager {
    public suspend fun getStorageStats(): StorageStats

    public suspend fun getDownloadedAnimeItems(): List<StorageAnimeItem>

    public suspend fun clearCoilCache()

    public suspend fun clearMetadataCache()
}
