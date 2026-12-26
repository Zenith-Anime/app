package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.local.dao.ZenithDownloadDao
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DownloadStatus
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.Path
import okio.buffer

private const val BUFFER_SIZE = 64 * 1024
private val CONTENT_RANGE_REGEX = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""", RegexOption.IGNORE_CASE)

private data class HttpResumePlan(val appendMode: Boolean, val totalBytes: Long, val initialDownloaded: Long,)

@AppScope
public class DownloadHttpEngine
    @Inject
    constructor(
        private val client: HttpClient,
        private val dao: ZenithDownloadDao,
        private val appDispatchers: AppDispatchers,
    ) {
        public suspend fun downloadHttp(
            downloadUrl: String,
            headers: Map<String, String>,
            destFile: Path,
            tempFile: Path,
            animeId: Int,
            episodeNumber: Int,
            onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)? = null,
        ) {
            val alreadyDownloaded = FileSystem.SYSTEM.metadataOrNull(tempFile)?.size ?: 0L
            val statement =
                client.get(downloadUrl) {
                    headers.forEach { (k, v) -> header(k, v) }
                    if (alreadyDownloaded > 0) header("Range", "bytes=$alreadyDownloaded-")
                }

            val channel: ByteReadChannel = statement.bodyAsChannel()
            if (statement.status.value !in 200..299) {
                channel.cancel()
                error("HTTP download failed with status ${statement.status.value}: ${statement.status.description}")
            }

            val plan = resolveResumePlan(statement, channel, alreadyDownloaded)
            withContext(appDispatchers.io) {
                val downloaded =
                    streamChannelToFile(
                        channel = channel,
                        tempFile = tempFile,
                        plan = plan,
                        animeId = animeId,
                        episodeNumber = episodeNumber,
                        onProgressUpdate = onProgressUpdate,
                    )
                FileSystem.SYSTEM.delete(destFile, mustExist = false)
                FileSystem.SYSTEM.atomicMove(tempFile, destFile)
                markHttpDownloadComplete(animeId, episodeNumber, destFile, downloaded)
            }
        }

        private fun resolveResumePlan(
            statement: HttpResponse,
            channel: ByteReadChannel,
            alreadyDownloaded: Long,
        ): HttpResumePlan {
            val isPartial = statement.status == HttpStatusCode.PartialContent
            var resolvedTotalBytes: Long? = null
            val appendMode =
                if (isPartial && alreadyDownloaded > 0) {
                    val rangeMatch = statement.headers[HttpHeaders.ContentRange]?.let { CONTENT_RANGE_REGEX.find(it) }
                    val rangeStart = rangeMatch?.groupValues?.getOrNull(1)?.toLongOrNull()
                    val totalLength = rangeMatch?.groupValues?.getOrNull(3)?.toLongOrNull()
                    if (totalLength != null && totalLength > 0L) resolvedTotalBytes = totalLength
                    when (rangeStart) {
                        null, alreadyDownloaded -> true

                        0L -> false

                        else -> {
                            channel.cancel()
                            error("Server returned mismatched Content-Range start ($rangeStart != $alreadyDownloaded)")
                        }
                    }
                } else {
                    false
                }

            val responseLength = statement.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0L
            val totalBytes =
                resolvedTotalBytes ?: if (appendMode) alreadyDownloaded + responseLength else responseLength
            val initialDownloaded = if (appendMode) alreadyDownloaded else 0L
            return HttpResumePlan(appendMode, totalBytes, initialDownloaded)
        }

        private suspend fun streamChannelToFile(
            channel: ByteReadChannel,
            tempFile: Path,
            plan: HttpResumePlan,
            animeId: Int,
            episodeNumber: Int,
            onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)?,
        ): Long {
            var completed = false
            try {
                val rawSink = if (plan.appendMode) FileSystem.SYSTEM.appendingSink(tempFile) else FileSystem.SYSTEM.sink(tempFile)
                val downloaded =
                    rawSink.buffer().use { output ->
                        copyChannelToSink(channel, output, plan, animeId, episodeNumber, onProgressUpdate)
                    }
                completed = true
                return downloaded
            } finally {
                if (!completed) channel.cancel()
            }
        }

        private suspend fun copyChannelToSink(
            channel: ByteReadChannel,
            output: okio.BufferedSink,
            plan: HttpResumePlan,
            animeId: Int,
            episodeNumber: Int,
            onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)?,
        ): Long {
            var downloaded = plan.initialDownloaded
            var lastDbWriteTime = 0L
            var lastDownloadedBytes = downloaded
            var lastProgress = 0f
            val transferBuffer = ByteArray(BUFFER_SIZE)

            while (!channel.isClosedForRead) {
                val bytesRead = channel.readAvailable(transferBuffer, 0, transferBuffer.size)
                if (bytesRead <= 0) break
                output.write(transferBuffer, 0, bytesRead)
                downloaded += bytesRead

                val now = kotlin.time.Clock.System
                    .now()
                    .toEpochMilliseconds()
                val timeDelta = now - lastDbWriteTime
                val progress = if (plan.totalBytes > 0) downloaded.toFloat() / plan.totalBytes else 0f
                if (timeDelta >= 500L || (progress - lastProgress >= 0.02f)) {
                    publishHttpProgress(
                        snapshot = HttpProgressSnapshot(
                            animeId = animeId,
                            episodeNumber = episodeNumber,
                            downloaded = downloaded,
                            totalBytes = plan.totalBytes,
                            bytesDelta = downloaded - lastDownloadedBytes,
                            timeDelta = timeDelta,
                            progress = progress,
                        ),
                        onProgressUpdate = onProgressUpdate,
                    )
                    lastDbWriteTime = now
                    lastDownloadedBytes = downloaded
                    lastProgress = progress
                }
            }
            return downloaded
        }

        private data class HttpProgressSnapshot(
            val animeId: Int,
            val episodeNumber: Int,
            val downloaded: Long,
            val totalBytes: Long,
            val bytesDelta: Long,
            val timeDelta: Long,
            val progress: Float,
        )

        private suspend fun publishHttpProgress(
            snapshot: HttpProgressSnapshot,
            onProgressUpdate: ((progress: Float, speed: Long, eta: Long) -> Unit)?,
        ) {
            val speed = if (snapshot.timeDelta > 0) (snapshot.bytesDelta * 1000L) / snapshot.timeDelta else 0L
            val remainingBytes =
                if (snapshot.totalBytes > snapshot.downloaded) {
                    snapshot.totalBytes - snapshot.downloaded
                } else {
                    0L
                }
            val eta = if (speed > 0) remainingBytes / speed else 0L
            dao.updateDownloadProgress(
                mediaId = snapshot.animeId.toString(),
                episodeNumber = snapshot.episodeNumber,
                status = DownloadStatus.DOWNLOADING.name,
                progress = snapshot.progress,
                downloadedBytes = snapshot.downloaded,
                totalBytes = snapshot.totalBytes,
                speedBytesPerSecond = speed,
                etaSeconds = eta,
            )
            onProgressUpdate?.invoke(snapshot.progress, speed, eta)
        }

        private suspend fun markHttpDownloadComplete(
            animeId: Int,
            episodeNumber: Int,
            destFile: Path,
            downloaded: Long,
        ) {
            dao.updateDownloadProgress(
                mediaId = animeId.toString(),
                episodeNumber = episodeNumber,
                status = DownloadStatus.COMPLETED.name,
                progress = 1.0f,
                downloadedBytes = downloaded,
                totalBytes = downloaded,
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
