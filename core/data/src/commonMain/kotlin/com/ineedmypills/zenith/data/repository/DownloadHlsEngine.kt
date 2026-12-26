package com.ineedmypills.zenith.data.repository

import arrow.resilience.retry
import com.ineedmypills.zenith.data.local.dao.ZenithDownloadDao
import com.ineedmypills.zenith.data.network.ProviderResilienceSchedule
import com.ineedmypills.zenith.data.repository.hls.HlsInitSegment
import com.ineedmypills.zenith.data.repository.hls.HlsMasterPlaylist
import com.ineedmypills.zenith.data.repository.hls.HlsMediaPlaylist
import com.ineedmypills.zenith.data.repository.hls.HlsMediaSegment
import com.ineedmypills.zenith.data.repository.hls.HlsPlaylistParser
import com.ineedmypills.zenith.data.repository.hls.HlsPlaylistWriter
import com.ineedmypills.zenith.data.repository.hls.isValidHlsSegment
import com.ineedmypills.zenith.data.repository.hls.resolveSegmentFileName
import com.ineedmypills.zenith.data.repository.hls.sliceByteRange
import com.ineedmypills.zenith.data.repository.hls.writeBytesAtomically
import com.ineedmypills.zenith.data.repository.hls.writeTextAtomically
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DownloadStatus
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.Path
import okio.buffer
import kotlin.time.Duration.Companion.milliseconds

public data class HlsDownloadRequest(
    val downloadUrl: String,
    val headers: Map<String, String>,
    val episodeDir: Path,
    val destFile: Path,
    val tempFile: Path,
    val animeId: Int,
    val episodeNumber: Int,
    val onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)? = null,
)

@AppScope
public class DownloadHlsEngine
    @Inject
    constructor(
        private val client: HttpClient,
        private val dao: ZenithDownloadDao,
        private val appDispatchers: AppDispatchers,
    ) {
        private val downloadSchedule =
            ProviderResilienceSchedule.create(
                maxRetries = 3,
                baseDelay = 500.milliseconds,
                maxDelay = 4000.milliseconds,
                jitter = true,
            )

        public suspend fun downloadHls(request: HlsDownloadRequest) {
            withContext(appDispatchers.io) {
                if (!FileSystem.SYSTEM.exists(request.episodeDir)) {
                    FileSystem.SYSTEM.createDirectories(request.episodeDir)
                }

                val mediaPlaylist = resolveMediaPlaylist(request.downloadUrl, request.headers)
                require(mediaPlaylist.segments.isNotEmpty()) {
                    "HLS media playlist contains no segments: ${request.downloadUrl}"
                }

                val keyFileMap = downloadEncryptionKeys(mediaPlaylist, request.headers, request.episodeDir)
                val mapFileMap = downloadInitSegments(mediaPlaylist, request.headers, request.episodeDir)
                val segmentFileNames = mediaPlaylist.segments.map(::resolveSegmentFileName)
                val localPlaylistText =
                    HlsPlaylistWriter.generateLocalMediaPlaylist(
                        mediaPlaylist = mediaPlaylist,
                        keyFileMap = keyFileMap,
                        initFileMap = mapFileMap,
                        segmentFileNames = segmentFileNames,
                    )

                val tracker =
                    createProgressTracker(
                        mediaPlaylist,
                        segmentFileNames,
                        request.episodeDir,
                        request.animeId,
                        request.episodeNumber,
                        request.onProgressUpdate,
                    )
                downloadMissingSegments(mediaPlaylist, segmentFileNames, request.headers, request.episodeDir, tracker)

                writeTextAtomically(request.tempFile, request.destFile, localPlaylistText)
                completeHlsDownload(request.animeId, request.episodeNumber, request.destFile, tracker.totalBytesDownloaded)
            }
        }

        private suspend fun resolveMediaPlaylist(
            downloadUrl: String,
            headers: Map<String, String>,
        ): HlsMediaPlaylist {
            val initialResp = fetchWithRetry(downloadUrl, headers)
            check(initialResp.status.value in 200..299) {
                "Failed to fetch initial playlist: HTTP ${initialResp.status} from $downloadUrl"
            }
            return when (val parsedInitial = HlsPlaylistParser.parse(initialResp.bodyAsText(), downloadUrl)) {
                is HlsMasterPlaylist -> fetchBestVariantPlaylist(parsedInitial, downloadUrl, headers)
                is HlsMediaPlaylist -> parsedInitial
            }
        }

        private suspend fun fetchBestVariantPlaylist(
            master: HlsMasterPlaylist,
            downloadUrl: String,
            headers: Map<String, String>,
        ): HlsMediaPlaylist {
            val bestVariant =
                HlsPlaylistParser.selectBestVariant(master)
                    ?: error("No playable variants found in master playlist: $downloadUrl")
            val variantResp = fetchWithRetry(bestVariant.uri, headers)
            check(variantResp.status.value in 200..299) {
                "Failed to fetch media playlist: HTTP ${variantResp.status} from ${bestVariant.uri}"
            }
            val parsedMedia = HlsPlaylistParser.parse(variantResp.bodyAsText(), bestVariant.uri)
            return parsedMedia as? HlsMediaPlaylist
                ?: error("Target variant is not a valid media playlist: ${bestVariant.uri}")
        }

        private suspend fun downloadEncryptionKeys(
            mediaPlaylist: HlsMediaPlaylist,
            headers: Map<String, String>,
            episodeDir: Path,
        ): Map<String, String> {
            val keyFileMap = mutableMapOf<String, String>()
            var keyIndex = 0
            for (key in mediaPlaylist.keys) {
                val keyUri = key.uri ?: continue
                if (keyFileMap.containsKey(keyUri)) continue
                val localKeyName = "enc_key_${keyIndex++}.bin"
                downloadKeyFileIfMissing(keyUri, headers, episodeDir / localKeyName, episodeDir / "$localKeyName.tmp")
                keyFileMap[keyUri] = localKeyName
            }
            return keyFileMap
        }

        private suspend fun downloadKeyFileIfMissing(
            keyUri: String,
            headers: Map<String, String>,
            localKeyFile: Path,
            tempKeyFile: Path,
        ) {
            val keyMeta = FileSystem.SYSTEM.metadataOrNull(localKeyFile)
            if (keyMeta != null && (keyMeta.size ?: 0L) > 0L) return
            val keyResp =
                downloadSchedule.retry {
                    client.get(keyUri) {
                        headers.forEach { (k, v) -> header(k, v) }
                    }
                }
            check(keyResp.status.value in 200..299) {
                "Failed to fetch encryption key: HTTP ${keyResp.status} from $keyUri"
            }
            writeBytesAtomically(tempKeyFile, localKeyFile, keyResp.bodyAsBytes())
        }

        private suspend fun downloadInitSegments(
            mediaPlaylist: HlsMediaPlaylist,
            headers: Map<String, String>,
            episodeDir: Path,
        ): Map<String, String> {
            val mapFileMap = mutableMapOf<String, String>()
            var mapIndex = 0
            for (seg in mediaPlaylist.segments) {
                val init = seg.initSegment ?: continue
                val mapKey = "${init.uri}|${init.byteRange?.offset?.toString().orEmpty()}|${init.byteRange?.length?.toString().orEmpty()}"
                if (mapFileMap.containsKey(mapKey)) continue
                val localMapName = "init_${mapIndex++}.mp4"
                downloadInitFileIfMissing(init, headers, episodeDir / localMapName, episodeDir / "$localMapName.tmp")
                mapFileMap[mapKey] = localMapName
                mapFileMap[init.uri] = localMapName
            }
            return mapFileMap
        }

        private suspend fun downloadInitFileIfMissing(
            init: HlsInitSegment,
            headers: Map<String, String>,
            localMapFile: Path,
            tempMapFile: Path,
        ) {
            val mapMeta = FileSystem.SYSTEM.metadataOrNull(localMapFile)
            if (mapMeta != null && (mapMeta.size ?: 0L) > 0L) return
            val mapResp = fetchWithRetry(init.uri, headers, init.byteRange?.toHttpRangeHeader())
            check(mapResp.status.value in 200..299) {
                "Failed to fetch init segment: HTTP ${mapResp.status} from ${init.uri}"
            }
            val initBytes = sliceByteRange(mapResp.bodyAsBytes(), init.byteRange, mapResp.status)
            writeBytesAtomically(tempMapFile, localMapFile, initBytes)
        }

        private fun createProgressTracker(
            mediaPlaylist: HlsMediaPlaylist,
            segmentFileNames: List<String>,
            episodeDir: Path,
            animeId: Int,
            episodeNumber: Int,
            onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)?,
        ): HlsProgressTracker {
            var downloadedSegments = 0
            var totalBytes = 0L
            for (seg in mediaPlaylist.segments) {
                val segFile = episodeDir / (segmentFileNames.getOrNull(seg.index) ?: "seg_${seg.index}.ts")
                val isEnc = seg.key != null && !seg.key.method.equals("NONE", ignoreCase = true)
                if (isValidHlsSegment(segFile, seg.byteRange, isEncrypted = isEnc)) {
                    downloadedSegments++
                    totalBytes += FileSystem.SYSTEM.metadataOrNull(segFile)?.size ?: 0L
                }
            }
            return HlsProgressTracker(
                totalSegments = mediaPlaylist.segments.size,
                initialSegments = downloadedSegments,
                initialBytes = totalBytes,
                dao = dao,
                animeId = animeId,
                episodeNumber = episodeNumber,
                onProgressUpdate = onProgressUpdate,
            )
        }

        private suspend fun downloadMissingSegments(
            mediaPlaylist: HlsMediaPlaylist,
            segmentFileNames: List<String>,
            headers: Map<String, String>,
            episodeDir: Path,
            tracker: HlsProgressTracker,
        ) {
            val semaphore = Semaphore(4)
            coroutineScope {
                mediaPlaylist.segments
                    .map { seg ->
                        async(appDispatchers.io) {
                            semaphore.withPermit {
                                val segFileName = segmentFileNames.getOrNull(seg.index) ?: "seg_${seg.index}.ts"
                                val segLength = downloadSingleSegment(seg, segFileName, headers, episodeDir)
                                if (segLength != null) {
                                    tracker.recordSegment(segLength)
                                }
                            }
                        }
                    }.forEach { it.await() }
            }
        }

        private suspend fun downloadSingleSegment(
            seg: HlsMediaSegment,
            segFileName: String,
            headers: Map<String, String>,
            episodeDir: Path,
        ): Long? {
            val segFile = episodeDir / segFileName
            val isEnc = seg.key != null && !seg.key.method.equals("NONE", ignoreCase = true)
            if (isValidHlsSegment(segFile, seg.byteRange, isEncrypted = isEnc)) return null

            val tempSegFile = episodeDir / "$segFileName.tmp"
            FileSystem.SYSTEM.delete(tempSegFile, mustExist = false)

            val segResp = fetchWithRetry(seg.uri, headers, seg.byteRange?.toHttpRangeHeader())
            check(segResp.status.value in 200..299) {
                "HTTP ${segResp.status} fetching segment ${seg.index} from ${seg.uri}"
            }
            val finalBytes = sliceByteRange(segResp.bodyAsBytes(), seg.byteRange, segResp.status)
            FileSystem.SYSTEM
                .sink(tempSegFile)
                .buffer()
                .use { it.write(finalBytes) }

            if (!isValidHlsSegment(tempSegFile, seg.byteRange, isEncrypted = isEnc)) {
                FileSystem.SYSTEM.delete(tempSegFile, mustExist = false)
                error("Downloaded segment $segFileName failed validation")
            }

            FileSystem.SYSTEM.delete(segFile, mustExist = false)
            FileSystem.SYSTEM.atomicMove(tempSegFile, segFile)
            return FileSystem.SYSTEM.metadataOrNull(segFile)?.size ?: 0L
        }

        private suspend fun fetchWithRetry(
            url: String,
            headers: Map<String, String>,
            rangeHeader: String? = null,
        ): HttpResponse =
            downloadSchedule.retry {
                client.get(url) {
                    headers.forEach { (k, v) -> header(k, v) }
                    rangeHeader?.let { header("Range", it) }
                    header("Accept", "*/*")
                }
            }

        private suspend fun completeHlsDownload(
            animeId: Int,
            episodeNumber: Int,
            destFile: Path,
            totalBytesDownloaded: Long,
        ) {
            dao.updateDownloadProgress(
                mediaId = animeId.toString(),
                episodeNumber = episodeNumber,
                status = DownloadStatus.COMPLETED.name,
                progress = 1.0f,
                downloadedBytes = totalBytesDownloaded,
                totalBytes = totalBytesDownloaded,
                speedBytesPerSecond = 0,
                etaSeconds = 0,
            )
            dao.updateDownloadStatus(
                mediaId = animeId.toString(),
                episodeNumber = episodeNumber,
                status = DownloadStatus.COMPLETED.name,
                localPath = destFile.toString(),
                errorMessage = null,
            )
        }
    }

private class HlsProgressTracker(
    private val totalSegments: Int,
    initialSegments: Int,
    initialBytes: Long,
    private val dao: ZenithDownloadDao,
    private val animeId: Int,
    private val episodeNumber: Int,
    private val onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)?,
) {
    private val mutex = Mutex()
    private var downloadedSegments = initialSegments
    var totalBytesDownloaded: Long = initialBytes
        private set
    private var lastDbWriteTime = 0L
    private var lastDownloadedBytes = initialBytes
    private var lastProgress = if (totalSegments > 0) initialSegments.toFloat() / totalSegments else 0f

    suspend fun recordSegment(segLength: Long) {
        mutex.withLock {
            downloadedSegments++
            totalBytesDownloaded += segLength

            val now = kotlin.time.Clock.System
                .now()
                .toEpochMilliseconds()
            val timeDelta = now - lastDbWriteTime
            val progress = if (totalSegments > 0) downloadedSegments.toFloat() / totalSegments else 0f
            val shouldPublish =
                timeDelta >= 500L || (progress - lastProgress >= 0.02f) || downloadedSegments == totalSegments
            if (!shouldPublish) return@withLock

            val bytesDelta = totalBytesDownloaded - lastDownloadedBytes
            val speed = if (timeDelta > 0) (bytesDelta * 1000L) / timeDelta else 0L
            val avgSegSize = totalBytesDownloaded / downloadedSegments.coerceAtLeast(1)
            val estimatedTotalBytes = avgSegSize * totalSegments
            val remainingBytes = (estimatedTotalBytes - totalBytesDownloaded).coerceAtLeast(0L)
            val eta = if (speed > 0) remainingBytes / speed else 0L

            dao.updateDownloadProgress(
                mediaId = animeId.toString(),
                episodeNumber = episodeNumber,
                status = DownloadStatus.DOWNLOADING.name,
                progress = progress,
                downloadedBytes = totalBytesDownloaded,
                totalBytes = estimatedTotalBytes,
                speedBytesPerSecond = speed,
                etaSeconds = eta,
            )
            onProgressUpdate?.invoke(progress, speed, eta)
            lastDbWriteTime = now
            lastDownloadedBytes = totalBytesDownloaded
            lastProgress = progress
        }
    }
}
