package com.ineedmypills.zenith.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bookmarkEntity",
    indices = [Index(value = ["timestamp"], name = "idx_bookmark_timestamp")],
)
public data class BookmarkEntity(
    @PrimaryKey
    val mediaId: String,
    val status: String,
    val animeJson: String,
    val timestamp: Long = kotlin.time.Clock.System
        .now()
        .toEpochMilliseconds(),
) {
    val animeId: Int get() = mediaId.toIntOrNull() ?: 0

    public constructor(
        animeId: Int,
        status: String,
        animeJson: String,
        timestamp: Long = kotlin.time.Clock.System
            .now()
            .toEpochMilliseconds(),
    ) : this(
        mediaId = animeId.toString(),
        status = status,
        animeJson = animeJson,
        timestamp = timestamp,
    )
}

@Entity(
    tableName = "watchHistoryEntity",
    primaryKeys = ["mediaId", "episodeNumber"],
)
public data class WatchHistoryEntity(
    val mediaId: String,
    val episodeNumber: Int,
    val position: Long,
    val duration: Long,
    val timestamp: Long = kotlin.time.Clock.System
        .now()
        .toEpochMilliseconds(),
) {
    val animeId: Int get() = mediaId.toIntOrNull() ?: 0

    public constructor(
        animeId: Int,
        episodeNumber: Int,
        position: Long,
        duration: Long,
        timestamp: Long = kotlin.time.Clock.System
            .now()
            .toEpochMilliseconds(),
    ) : this(
        mediaId = animeId.toString(),
        episodeNumber = episodeNumber,
        position = position,
        duration = duration,
        timestamp = timestamp,
    )
}

@Entity(
    tableName = "downloadEntity",
    primaryKeys = ["mediaId", "episodeNumber"],
)
public data class DownloadEntity(
    val mediaId: String,
    val episodeNumber: Int,
    val animeName: String,
    val russianName: String? = null,
    val voiceoverName: String,
    val sourceType: String,
    val videoUrl: String,
    val localPath: String? = null,
    val status: String,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val etaSeconds: Long = 0L,
    val errorMessage: String? = null,
    val timestamp: Long = kotlin.time.Clock.System
        .now()
        .toEpochMilliseconds(),
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val resumeData: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DownloadEntity) return false
        return matchesMetadata(other) && matchesProgress(other) && resumeData.contentEquals(other.resumeData)
    }

    private fun matchesMetadata(other: DownloadEntity): Boolean =
        mediaId == other.mediaId &&
            episodeNumber == other.episodeNumber &&
            animeName == other.animeName &&
            russianName == other.russianName &&
            voiceoverName == other.voiceoverName &&
            sourceType == other.sourceType &&
            videoUrl == other.videoUrl &&
            localPath == other.localPath

    private fun matchesProgress(other: DownloadEntity): Boolean =
        status == other.status &&
            progress == other.progress &&
            downloadedBytes == other.downloadedBytes &&
            totalBytes == other.totalBytes &&
            speedBytesPerSecond == other.speedBytesPerSecond &&
            etaSeconds == other.etaSeconds &&
            errorMessage == other.errorMessage &&
            timestamp == other.timestamp

    override fun hashCode(): Int {
        var result = mediaId.hashCode()
        result = 31 * result + episodeNumber
        result = 31 * result + animeName.hashCode()
        result = 31 * result + (russianName?.hashCode() ?: 0)
        result = 31 * result + voiceoverName.hashCode()
        result = 31 * result + sourceType.hashCode()
        result = 31 * result + videoUrl.hashCode()
        result = 31 * result + (localPath?.hashCode() ?: 0)
        result = 31 * result + status.hashCode()
        result = 31 * result + progress.hashCode()
        result = 31 * result + downloadedBytes.hashCode()
        result = 31 * result + totalBytes.hashCode()
        result = 31 * result + speedBytesPerSecond.hashCode()
        result = 31 * result + etaSeconds.hashCode()
        result = 31 * result + (errorMessage?.hashCode() ?: 0)
        result = 31 * result + timestamp.hashCode()
        result = 31 * result + (resumeData?.contentHashCode() ?: 0)
        return result
    }
}

@Entity(tableName = "torrentResumeEntity")
public data class TorrentResumeEntity(
    @PrimaryKey
    val infoHash: String,
    val magnetUri: String,
    val targetEpisode: Long,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val resumeData: ByteArray? = null,
    val timestamp: Long = kotlin.time.Clock.System
        .now()
        .toEpochMilliseconds(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TorrentResumeEntity) return false
        if (infoHash != other.infoHash) return false
        if (magnetUri != other.magnetUri) return false
        if (targetEpisode != other.targetEpisode) return false
        if (timestamp != other.timestamp) return false
        if (resumeData != null) {
            if (other.resumeData == null) return false
            if (!resumeData.contentEquals(other.resumeData)) return false
        } else if (other.resumeData != null) {
            return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = infoHash.hashCode()
        result = 31 * result + magnetUri.hashCode()
        result = 31 * result + targetEpisode.hashCode()
        result = 31 * result + (resumeData?.contentHashCode() ?: 0)
        result = 31 * result + timestamp.hashCode()
        return result
    }
}

@Entity(
    tableName = "animeCacheEntity",
    primaryKeys = ["mediaId", "type", "query"],
)
public data class AnimeCacheEntity(
    val mediaId: String,
    val json: String,
    val type: String,
    val query: String = "",
    val timestamp: Long = kotlin.time.Clock.System
        .now()
        .toEpochMilliseconds(),
) {
    val id: Int get() = mediaId.toIntOrNull() ?: 0

    public constructor(
        id: Int,
        json: String,
        type: String,
        query: String = "",
        timestamp: Long = kotlin.time.Clock.System
            .now()
            .toEpochMilliseconds(),
    ) : this(
        mediaId = id.toString(),
        json = json,
        type = type,
        query = query,
        timestamp = timestamp,
    )
}

@Entity(
    tableName = "posterCacheEntity",
    primaryKeys = ["mediaId", "provider"],
)
public data class PosterCacheEntity(
    val mediaId: String,
    val url: String,
    val provider: String,
    val timestamp: Long = kotlin.time.Clock.System
        .now()
        .toEpochMilliseconds(),
) {
    val animeId: Int get() = mediaId.toIntOrNull() ?: 0

    public constructor(
        animeId: Int,
        url: String,
        provider: String,
        timestamp: Long = kotlin.time.Clock.System
            .now()
            .toEpochMilliseconds(),
    ) : this(
        mediaId = animeId.toString(),
        url = url,
        provider = provider,
        timestamp = timestamp,
    )
}

@Entity(
    tableName = "media_external_id",
    primaryKeys = ["mediaId", "providerId"],
    indices = [Index(value = ["providerId", "externalId"], name = "idx_media_external_id_lookup")],
)
public data class MediaExternalIdEntity(val mediaId: String, val providerId: String, val externalId: String,)

@Entity(
    tableName = "provider_setting",
    primaryKeys = ["providerId", "key"],
)
public data class ProviderSettingEntity(val providerId: String, val key: String, val value: String,)

@Entity(tableName = "settingsEntity")
public data class SettingsEntity(
    @PrimaryKey
    val key: String,
    val settingValue: String,
)

@Entity(tableName = "anime_fts")
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61)
public data class AnimeFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Int = 0,
    val mediaId: String,
    val russian: String,
    val english: String,
    val romaji: String,
    val synonyms: String,
    val synopsis: String,
)
