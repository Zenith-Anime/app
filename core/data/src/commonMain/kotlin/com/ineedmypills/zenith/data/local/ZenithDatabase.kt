package com.ineedmypills.zenith.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeCacheDao
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeFtsDao
import com.ineedmypills.zenith.data.local.dao.ZenithBookmarkDao
import com.ineedmypills.zenith.data.local.dao.ZenithDownloadDao
import com.ineedmypills.zenith.data.local.dao.ZenithSettingsDao
import com.ineedmypills.zenith.data.local.dao.ZenithWatchHistoryDao

@Database(
    entities = [
        BookmarkEntity::class,
        WatchHistoryEntity::class,
        DownloadEntity::class,
        TorrentResumeEntity::class,
        AnimeCacheEntity::class,
        PosterCacheEntity::class,
        MediaExternalIdEntity::class,
        ProviderSettingEntity::class,
        SettingsEntity::class,
        AnimeFtsEntity::class,
    ],
    version = 1,
)
@ConstructedBy(ZenithDatabaseConstructor::class)
public abstract class ZenithDatabase : RoomDatabase() {
    public abstract fun bookmarkDao(): ZenithBookmarkDao

    public abstract fun watchHistoryDao(): ZenithWatchHistoryDao

    public abstract fun downloadDao(): ZenithDownloadDao

    public abstract fun animeCacheDao(): ZenithAnimeCacheDao

    public abstract fun settingsDao(): ZenithSettingsDao

    public abstract fun animeFtsDao(): ZenithAnimeFtsDao
}

public expect object ZenithDatabaseConstructor : RoomDatabaseConstructor<ZenithDatabase> {
    override fun initialize(): ZenithDatabase
}
