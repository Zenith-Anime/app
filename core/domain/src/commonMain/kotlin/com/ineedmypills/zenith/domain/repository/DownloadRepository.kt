package com.ineedmypills.zenith.domain.repository

import com.ineedmypills.zenith.domain.model.DownloadItem
import com.ineedmypills.zenith.provider.model.MediaId
import kotlinx.coroutines.flow.Flow

public data class DownloadRequest(
    val mediaId: MediaId,
    val episodeNumber: Int,
    val animeName: String,
    val russianName: String?,
    val voiceoverName: String,
    val sourceType: String,
    val videoUrl: String,
)

public interface DownloadRepository {
    public fun getDownloadsFlow(): Flow<List<DownloadItem>>

    public fun getDownloadsForAnimeFlow(mediaId: MediaId): Flow<List<DownloadItem>>

    public suspend fun getDownloads(): List<DownloadItem>

    public suspend fun getDownloadsForAnime(mediaId: MediaId): List<DownloadItem>

    public suspend fun getDownload(
        mediaId: MediaId,
        episodeNumber: Int,
    ): DownloadItem?

    public suspend fun addDownload(request: DownloadRequest)

    public suspend fun pauseDownload(
        mediaId: MediaId,
        episodeNumber: Int,
    )

    public suspend fun resumeDownload(
        mediaId: MediaId,
        episodeNumber: Int,
    )

    public suspend fun deleteDownload(
        mediaId: MediaId,
        episodeNumber: Int,
    )

    public suspend fun deleteDownloads(
        mediaId: MediaId,
        episodeNumbers: List<Int>,
    )
}
