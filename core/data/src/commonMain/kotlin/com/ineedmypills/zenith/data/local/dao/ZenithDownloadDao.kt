package com.ineedmypills.zenith.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ineedmypills.zenith.data.local.DownloadEntity
import com.ineedmypills.zenith.data.local.TorrentResumeEntity
import kotlinx.coroutines.flow.Flow

@Dao
public interface ZenithDownloadDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertDownload(download: DownloadEntity)

    @Query("SELECT * FROM downloadEntity WHERE mediaId = :mediaId AND episodeNumber = :episodeNumber LIMIT 1")
    public suspend fun getDownload(
        mediaId: String,
        episodeNumber: Int
    ): DownloadEntity?

    @Query("SELECT * FROM downloadEntity ORDER BY timestamp DESC")
    public fun getDownloadsFlow(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloadEntity WHERE mediaId = :mediaId ORDER BY episodeNumber ASC")
    public fun getDownloadsForAnimeFlow(mediaId: String): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloadEntity ORDER BY timestamp DESC")
    public suspend fun getDownloads(): List<DownloadEntity>

    @Query("SELECT * FROM downloadEntity WHERE mediaId = :mediaId ORDER BY episodeNumber ASC")
    public suspend fun getDownloadsForAnime(mediaId: String): List<DownloadEntity>

    @Query(
        """
        UPDATE downloadEntity
        SET progress = :progress,
            downloadedBytes = :downloadedBytes,
            totalBytes = :totalBytes,
            speedBytesPerSecond = :speedBytesPerSecond,
            etaSeconds = :etaSeconds,
            status = :status
        WHERE mediaId = :mediaId AND episodeNumber = :episodeNumber
    """,
    )
    public suspend fun updateDownloadProgress(
        mediaId: String,
        episodeNumber: Int,
        status: String,
        progress: Float,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSecond: Long = 0,
        etaSeconds: Long = 0,
    )

    @Query(
        """
        UPDATE downloadEntity
        SET status = :status,
            localPath = :localPath,
            errorMessage = :errorMessage
        WHERE mediaId = :mediaId AND episodeNumber = :episodeNumber
    """,
    )
    public suspend fun updateDownloadStatus(
        mediaId: String,
        episodeNumber: Int,
        status: String,
        localPath: String?,
        errorMessage: String?,
    )

    @Query("UPDATE downloadEntity SET resumeData = :resumeData WHERE mediaId = :mediaId AND episodeNumber = :episodeNumber")
    public suspend fun updateDownloadResumeData(
        mediaId: String,
        episodeNumber: Int,
        resumeData: ByteArray?,
    )

    @Query("DELETE FROM downloadEntity WHERE mediaId = :mediaId AND episodeNumber = :episodeNumber")
    public suspend fun deleteDownload(
        mediaId: String,
        episodeNumber: Int
    )

    @Query("DELETE FROM downloadEntity WHERE mediaId = :mediaId AND episodeNumber IN (:episodeNumbers)")
    public suspend fun deleteDownloads(
        mediaId: String,
        episodeNumbers: List<Int>
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertTorrentResume(torrentResume: TorrentResumeEntity)

    public suspend fun insertTorrentResume(
        infoHash: String,
        magnetUri: String,
        targetEpisode: Long,
        resumeData: ByteArray?,
        timestamp: Long,
    ) {
        insertTorrentResume(TorrentResumeEntity(infoHash, magnetUri, targetEpisode, resumeData, timestamp))
    }

    @Query("SELECT * FROM torrentResumeEntity WHERE infoHash = :infoHash LIMIT 1")
    public suspend fun getTorrentResume(infoHash: String): TorrentResumeEntity?

    @Query("SELECT * FROM torrentResumeEntity")
    public suspend fun getAllTorrentResumes(): List<TorrentResumeEntity>

    @Query("DELETE FROM torrentResumeEntity WHERE infoHash = :infoHash")
    public suspend fun deleteTorrentResume(infoHash: String)
}
