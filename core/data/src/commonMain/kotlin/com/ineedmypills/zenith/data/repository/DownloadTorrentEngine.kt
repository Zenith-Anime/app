package com.ineedmypills.zenith.data.repository

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.local.dao.ZenithDownloadDao
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DownloadStatus
import com.ineedmypills.zenith.domain.model.TorrentPhase
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.TorrentClient
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.Path
import kotlin.time.Clock

private const val LOG_TAG = "DownloadTorrentEngine"

@AppScope
public class DownloadTorrentEngine
    @Inject
    constructor(
        private val dao: ZenithDownloadDao,
        private val appDispatchers: AppDispatchers,
        private val torrentClient: TorrentClient,
    ) {
        public suspend fun downloadTorrent(
            mediaId: String,
            episodeNumber: Int,
            torrentUrl: String,
            episodeDir: Path,
            destFile: Path,
            onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)? = null,
        ) {
            withContext(appDispatchers.io) {
                if (!FileSystem.SYSTEM.exists(episodeDir)) {
                    FileSystem.SYSTEM.createDirectories(episodeDir)
                }

                val existingResumeData = dao.getDownload(mediaId, episodeNumber)?.resumeData
                Logger.withTag(LOG_TAG).i {
                    "Starting torrent download: mediaId=$mediaId, ep=$episodeNumber, hasResumeData=${existingResumeData != null}"
                }

                torrentClient.start(torrentUrl, episodeNumber, existingResumeData)

                try {
                    monitorTorrentProgress(mediaId, episodeNumber, destFile, onProgressUpdate)
                } finally {
                    torrentClient.getResumeData()?.let { dao.updateDownloadResumeData(mediaId, episodeNumber, it) }
                }
            }
        }

        private suspend fun monitorTorrentProgress(
            mediaId: String,
            episodeNumber: Int,
            destFile: Path,
            onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)?,
        ) {
            var lastDbWriteTime = 0L
            while (currentCoroutineContext().isActive) {
                val metrics = torrentClient.metrics.value
                val progress = (metrics.progress / 100f).coerceIn(0f, 1f)
                val speed = metrics.downloadSpeedBytesPerSec
                val now = Clock.System.now().toEpochMilliseconds()

                if (metrics.phase == TorrentPhase.ERROR) {
                    markTorrentFailed(mediaId, episodeNumber)
                    return
                }
                if (metrics.phase == TorrentPhase.FINISHED || progress >= 1.0f) {
                    markTorrentCompleted(mediaId, episodeNumber, destFile)
                    return
                }
                if (now - lastDbWriteTime >= 500L) {
                    publishTorrentProgress(mediaId, episodeNumber, progress, speed, onProgressUpdate)
                    lastDbWriteTime = now
                }
                delay(250)
            }
        }

        private suspend fun markTorrentFailed(
            mediaId: String,
            episodeNumber: Int,
        ) {
            dao.updateDownloadStatus(
                mediaId = mediaId,
                episodeNumber = episodeNumber,
                status = DownloadStatus.FAILED.name,
                localPath = null,
                errorMessage = "Torrent download failed",
            )
        }

        private suspend fun markTorrentCompleted(
            mediaId: String,
            episodeNumber: Int,
            destFile: Path,
        ) {
            val finalFile = torrentClient.getSelectedFilePath() ?: destFile.toString()
            val resumeData = torrentClient.getResumeData()
            dao.updateDownloadProgress(
                mediaId = mediaId,
                episodeNumber = episodeNumber,
                status = DownloadStatus.COMPLETED.name,
                progress = 1.0f,
                downloadedBytes = 1000L,
                totalBytes = 1000L,
                speedBytesPerSecond = 0L,
                etaSeconds = 0L,
            )
            if (resumeData != null) {
                dao.updateDownloadResumeData(mediaId, episodeNumber, resumeData)
            }
            dao.updateDownloadStatus(
                mediaId = mediaId,
                episodeNumber = episodeNumber,
                status = DownloadStatus.COMPLETED.name,
                localPath = finalFile,
                errorMessage = null,
            )
            Logger.withTag(LOG_TAG).i { "Torrent download finished: $finalFile" }
        }

        private suspend fun publishTorrentProgress(
            mediaId: String,
            episodeNumber: Int,
            progress: Float,
            speed: Long,
            onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)?,
        ) {
            val resumeData = torrentClient.getResumeData()
            val eta = if (speed > 0) ((1.0f - progress) * 1000L / speed).toLong() else 0L
            dao.updateDownloadProgress(
                mediaId = mediaId,
                episodeNumber = episodeNumber,
                status = DownloadStatus.DOWNLOADING.name,
                progress = progress,
                downloadedBytes = (progress * 1000L).toLong(),
                totalBytes = 1000L,
                speedBytesPerSecond = speed,
                etaSeconds = eta,
            )
            if (resumeData != null) {
                dao.updateDownloadResumeData(mediaId, episodeNumber, resumeData)
            }
            onProgressUpdate?.invoke(progress, speed, eta)
        }
    }
