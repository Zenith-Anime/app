package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.filesDir
import com.ineedmypills.zenith.data.local.DownloadEntity
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeCacheDao
import com.ineedmypills.zenith.data.local.dao.ZenithDownloadDao
import com.ineedmypills.zenith.data.notification.AppNotificationManager
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DownloadItem
import com.ineedmypills.zenith.domain.model.DownloadStatus
import com.ineedmypills.zenith.domain.model.ResolutionResult
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DownloadRepository
import com.ineedmypills.zenith.domain.repository.DownloadRequest
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.time.Clock

@Inject
public data class DownloadRepositoryDeps(
    val context: PlatformContext,
    val dao: ZenithDownloadDao,
    val animeCacheDao: ZenithAnimeCacheDao,
    val resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
    val downloadNotificationManager: AppNotificationManager,
    val appDispatchers: AppDispatchers,
    val applicationScope: CoroutineScope,
)

@Inject
public data class DownloadEngines(
    val hlsEngine: DownloadHlsEngine,
    val httpEngine: DownloadHttpEngine,
    val torrentEngine: DownloadTorrentEngine,
    val networkObserverFactory: DownloadNetworkObserverFactory,
)

private data class EpisodeDownloadContext(
    val mediaId: MediaId,
    val episodeNumber: Int,
    val item: DownloadEntity,
    val cleanVideoUrl: String,
    val animeTitle: String,
    val posterUrl: String?,
    val intAnimeId: Int,
    val progressCallback: (Float, Long, Long) -> Unit,
)

/**
 * Implementation of DownloadRepository for caching media content offline.
 */
@AppScope
public class DownloadRepositoryImpl
    @Inject
    constructor(
        private val deps: DownloadRepositoryDeps,
        private val engines: DownloadEngines,
    ) : DownloadRepository {
        private val activeJobs = mutableMapOf<String, Job>()
        private val jobMutex = Mutex()
        private val downloadSemaphore = Semaphore(2)
        private var networkObserver: DownloadNetworkObserver? = null

        init {
            resumePendingDownloads()
            networkObserver = engines.networkObserverFactory
                .create(
                    scope = deps.applicationScope,
                    appDispatchers = deps.appDispatchers,
                    onNetworkAvailable = { resumePendingDownloads() },
                ).apply { register() }
        }

        private fun resumePendingDownloads() {
            deps.applicationScope.launch(deps.appDispatchers.io) {
                try {
                    deps.dao
                        .getDownloads()
                        .filter { download ->
                            download.status == DownloadStatus.DOWNLOADING.name ||
                                download.status == DownloadStatus.PENDING.name
                        }
                        .forEach { startDownloadJob(MediaId(it.mediaId), it.episodeNumber) }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    // Best-effort resume on reconnect.
                }
            }
        }

        override fun getDownloadsFlow(): Flow<List<DownloadItem>> = deps.dao.getDownloadsFlow().map { list ->
            list.map { it.toDomain() }
        }

        override fun getDownloadsForAnimeFlow(mediaId: MediaId): Flow<List<DownloadItem>> =
            deps.dao.getDownloadsForAnimeFlow(mediaId.value).map { list ->
                list.map { it.toDomain() }
            }

        override suspend fun getDownloads(): List<DownloadItem> = deps.dao.getDownloads().map { it.toDomain() }

        override suspend fun getDownloadsForAnime(mediaId: MediaId): List<DownloadItem> = deps.dao.getDownloadsForAnime(mediaId.value).map {
            it.toDomain()
        }

        override suspend fun getDownload(
            mediaId: MediaId,
            episodeNumber: Int,
        ): DownloadItem? = deps.dao.getDownload(mediaId.value, episodeNumber)?.toDomain()

        override suspend fun addDownload(request: DownloadRequest) {
            val entity =
                DownloadEntity(
                    mediaId = request.mediaId.value,
                    episodeNumber = request.episodeNumber,
                    animeName = request.animeName,
                    russianName = request.russianName,
                    voiceoverName = request.voiceoverName,
                    sourceType = request.sourceType,
                    videoUrl = request.videoUrl,
                    localPath = null,
                    status = DownloadStatus.PENDING.name,
                    progress = 0f,
                    downloadedBytes = 0,
                    totalBytes = 0,
                    speedBytesPerSecond = 0,
                    etaSeconds = 0,
                    errorMessage = null,
                    timestamp = Clock.System.now().toEpochMilliseconds(),
                    resumeData = null,
                )
            deps.dao.insertDownload(entity)
            startDownloadJob(request.mediaId, request.episodeNumber)
        }

        override suspend fun pauseDownload(
            mediaId: MediaId,
            episodeNumber: Int,
        ) {
            val key = "${mediaId.value}-$episodeNumber"
            jobMutex.withLock {
                activeJobs[key]?.cancel()
                activeJobs.remove(key)
            }
            deps.dao.updateDownloadStatus(
                mediaId = mediaId.value,
                episodeNumber = episodeNumber,
                status = DownloadStatus.PENDING.name,
                localPath = null,
                errorMessage = null,
            )
        }

        override suspend fun resumeDownload(
            mediaId: MediaId,
            episodeNumber: Int,
        ) {
            startDownloadJob(mediaId, episodeNumber)
        }

        override suspend fun deleteDownload(
            mediaId: MediaId,
            episodeNumber: Int,
        ) {
            deleteDownloads(mediaId, listOf(episodeNumber))
        }

        override suspend fun deleteDownloads(
            mediaId: MediaId,
            episodeNumbers: List<Int>,
        ) {
            if (episodeNumbers.isEmpty()) return
            jobMutex.withLock {
                for (ep in episodeNumbers) {
                    val key = "${mediaId.value}-$ep"
                    activeJobs[key]?.cancel()
                    activeJobs.remove(key)
                }
            }
            for (ep in episodeNumbers) {
                val item = deps.dao.getDownload(mediaId.value, ep)
                if (item?.localPath != null) {
                    val path = item.localPath.toPath()
                    val parent = path.parent
                    if (parent != null && parent.name.startsWith("ep_")) {
                        FileSystem.SYSTEM.deleteRecursively(parent)
                    } else if (FileSystem.SYSTEM.exists(path)) {
                        FileSystem.SYSTEM.delete(path, mustExist = false)
                    }
                }
            }
            val animeDir = deps.context.filesDir / "downloads/${mediaId.value}"
            if (FileSystem.SYSTEM.exists(animeDir) && FileSystem.SYSTEM.listOrNull(animeDir).isNullOrEmpty()) {
                FileSystem.SYSTEM.deleteRecursively(animeDir)
            }
            deps.dao.deleteDownloads(mediaId.value, episodeNumbers)
        }

        private fun startDownloadJob(
            mediaId: MediaId,
            episodeNumber: Int,
        ) {
            val key = "${mediaId.value}-$episodeNumber"
            deps.applicationScope.launch {
                jobMutex.withLock {
                    if (activeJobs.containsKey(key)) return@launch
                    val job =
                        deps.applicationScope.launch(deps.appDispatchers.io) {
                            runDownload(mediaId, episodeNumber)
                        }
                    activeJobs[key] = job
                }
            }
        }

        private suspend fun runDownload(
            mediaId: MediaId,
            episodeNumber: Int,
        ) {
            val key = "${mediaId.value}-$episodeNumber"
            try {
                downloadSemaphore.withPermit {
                    executeDownloadWithPermit(mediaId, episodeNumber)
                }
            } finally {
                jobMutex.withLock {
                    activeJobs.remove(key)
                    if (activeJobs.isEmpty()) {
                        deps.downloadNotificationManager.dismissDownload()
                    }
                }
            }
        }

        private suspend fun executeDownloadWithPermit(
            mediaId: MediaId,
            episodeNumber: Int,
        ) {
            val item = deps.dao.getDownload(mediaId.value, episodeNumber)
            if (item == null || item.status == DownloadStatus.COMPLETED.name) return

            val animeTitle = item.russianName ?: item.animeName
            val posterUrl =
                deps.animeCacheDao.getPoster(mediaId.value, "Catalog")?.url
                    ?: deps.animeCacheDao.getAllPosters().firstOrNull { it.mediaId == mediaId.value }?.url
            val intAnimeId = mediaId.value.toIntOrNull() ?: 0
            deps.dao.updateDownloadStatus(mediaId.value, episodeNumber, DownloadStatus.DOWNLOADING.name, null, null)

            val progressCallback: (Float, Long, Long) -> Unit = { progress, speed, eta ->
                deps.downloadNotificationManager.showDownloadProgress(
                    animeTitle, episodeNumber, progress, speed, eta, activeJobs.size.coerceAtLeast(1), posterUrl, intAnimeId,
                )
            }
            progressCallback(0f, 0L, 0L)

            try {
                val cleanVideoUrl = item.videoUrl.substringBefore("?quality=")
                val download =
                    EpisodeDownloadContext(
                        mediaId = mediaId,
                        episodeNumber = episodeNumber,
                        item = item,
                        cleanVideoUrl = cleanVideoUrl,
                        animeTitle = animeTitle,
                        posterUrl = posterUrl,
                        intAnimeId = intAnimeId,
                        progressCallback = progressCallback,
                    )
                val isTorrent =
                    item.sourceType.equals("torrent", ignoreCase = true) ||
                        cleanVideoUrl.startsWith("magnet:") ||
                        cleanVideoUrl.contains(".torrent")
                if (isTorrent) {
                    executeTorrentDownload(download)
                } else {
                    executeProviderDownload(download)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (ignored: Exception) {
                reportDownloadFailure(
                    mediaId, episodeNumber, animeTitle, posterUrl, intAnimeId,
                    ignored.message ?: "Unknown error"
                )
            }
        }

        private suspend fun executeTorrentDownload(download: EpisodeDownloadContext) {
            val episodeDir = buildEpisodeDir(download.mediaId, download.episodeNumber, download.item.voiceoverName)
            engines.torrentEngine.downloadTorrent(
                download.mediaId.value,
                download.episodeNumber,
                download.cleanVideoUrl,
                episodeDir,
                episodeDir / "video.mkv",
                download.progressCallback,
            )
            val isCompleted =
                deps.dao
                    .getDownload(download.mediaId.value, download.episodeNumber)
                    ?.status == DownloadStatus.COMPLETED.name
            if (isCompleted) {
                deps.downloadNotificationManager.showDownloadComplete(
                    download.animeTitle,
                    download.episodeNumber,
                    download.posterUrl,
                    download.intAnimeId,
                )
            }
        }

        private suspend fun executeProviderDownload(download: EpisodeDownloadContext) {
            val selectedQuality = download.item.videoUrl.substringAfter("?quality=", "").takeIf { it.isNotEmpty() }
            val sourceType = download.item.sourceType.trim()
            require(sourceType.isNotEmpty()) { "Cannot resume provider download without a provider ID" }
            val resolved =
                deps.resolveEpisodeUrlUseCase(
                    download.mediaId,
                    download.cleanVideoUrl,
                    download.episodeNumber,
                    ProviderId(sourceType.lowercase()),
                )
            if (resolved !is ResolutionResult.Success) {
                val errorMsg = if (resolved is ResolutionResult.Error) resolved.message else "Failed to resolve stream link"
                reportDownloadFailure(
                    download.mediaId,
                    download.episodeNumber,
                    download.animeTitle,
                    download.posterUrl,
                    download.intAnimeId,
                    errorMsg,
                )
                return
            }

            val downloadUrl = selectedQuality?.let { resolved.qualities[it] } ?: resolved.url
            val episodeDir = buildEpisodeDir(download.mediaId, download.episodeNumber, download.item.voiceoverName)
            if (!FileSystem.SYSTEM.exists(episodeDir)) FileSystem.SYSTEM.createDirectories(episodeDir)
            if (downloadUrl.substringBefore("?").contains(".m3u")) {
                engines.hlsEngine.downloadHls(
                    HlsDownloadRequest(
                        downloadUrl = downloadUrl,
                        headers = resolved.headers,
                        episodeDir = episodeDir,
                        destFile = episodeDir / "playlist.m3u8",
                        tempFile = episodeDir / "playlist.m3u8.tmp",
                        animeId = download.intAnimeId,
                        episodeNumber = download.episodeNumber,
                        onProgressUpdate = download.progressCallback,
                    ),
                )
            } else {
                engines.httpEngine.downloadHttp(
                    downloadUrl, resolved.headers, episodeDir / "video.mp4",
                    episodeDir / "video.mp4.tmp", download.intAnimeId, download.episodeNumber, download.progressCallback,
                )
            }
            deps.downloadNotificationManager.showDownloadComplete(
                download.animeTitle,
                download.episodeNumber,
                download.posterUrl,
                download.intAnimeId,
            )
        }

        private fun buildEpisodeDir(
            mediaId: MediaId,
            episodeNumber: Int,
            voiceoverName: String,
        ) =
            deps.context.filesDir /
                "downloads/${mediaId.value}/ep_${episodeNumber}_${voiceoverName.replace("[^a-zA-Z0-9]".toRegex(), "_")}"

        private suspend fun reportDownloadFailure(
            mediaId: MediaId,
            episodeNumber: Int,
            animeTitle: String,
            posterUrl: String?,
            intAnimeId: Int,
            errorMsg: String,
        ) {
            deps.dao.updateDownloadStatus(mediaId.value, episodeNumber, DownloadStatus.FAILED.name, null, errorMsg)
            deps.downloadNotificationManager.showDownloadError(animeTitle, episodeNumber, errorMsg, posterUrl, intAnimeId)
        }
    }
