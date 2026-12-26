package com.ineedmypills.zenith.data.torrent.proxy.impl

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.torrent.proxy.StreamProxy
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.encodeURLPathPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.autohead.AutoHeadResponse
import io.ktor.server.plugins.partialcontent.PartialContent
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import me.tatarka.inject.annotations.Inject
import okio.FileHandle
import okio.FileSystem
import okio.IOException
import okio.Path
import kotlin.jvm.Synchronized
import kotlin.jvm.Volatile
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds

private const val LOG_TAG = "StreamProxy"
private const val CHUNK_SIZE_256KB = 256 * 1024
private const val FILE_ALLOCATION_RETRIES = 120
private const val FILE_ALLOCATION_DELAY_MS = 500L
private const val POLLING_DELAY_MS = 50L
private const val UPDATE_THRESHOLD_BYTES = 2 * 1024 * 1024L

@AppScope
public class LocalStreamProxy
    @Inject
    constructor(
        private val appDispatchers: AppDispatchers,
        private val allocationRetries: Int = FILE_ALLOCATION_RETRIES,
        private val allocationDelayMs: Long = FILE_ALLOCATION_DELAY_MS,
    ) : StreamProxy {
        private var currentSession: ProxySession? = null

        private class ProxySession(
            val file: Path,
            val isRangeDownloaded: (Long, Long) -> Boolean,
            val onRangeRequested: (Long, Long) -> Unit,
            val scope: CoroutineScope,
            var server: EmbeddedServer<*, *>?,
        ) {
            @Volatile
            var isRunning: Boolean = true
        }

        @Synchronized
        override fun start(
            file: Path,
            isRangeDownloaded: (offset: Long, length: Long) -> Boolean,
            onRangeRequested: (offset: Long, length: Long) -> Unit,
        ): String {
            stop()
            val session =
                ProxySession(
                    file = file,
                    isRangeDownloaded = isRangeDownloaded,
                    onRangeRequested = onRangeRequested,
                    scope = CoroutineScope(SupervisorJob() + appDispatchers.io),
                    server = null,
                )
            currentSession = session
            val server = createEmbeddedServer(session).start(wait = false)
            session.server = server
            val port = runBlocking(appDispatchers.io) {
                server.engine
                    .resolvedConnectors()
                    .first()
                    .port
            }
            return "http://127.0.0.1:$port/${file.name.encodeURLPathPart()}"
        }

        private fun createEmbeddedServer(session: ProxySession): EmbeddedServer<*, *> =
            embeddedServer(factory = CIO, host = "127.0.0.1", port = 0) {
                install(AutoHeadResponse)
                install(PartialContent)
                routing {
                    get { serveStream(call, session) }
                    get("/{path...}") { serveStream(call, session) }
                }
            }

        private suspend fun serveStream(
            call: ApplicationCall,
            session: ProxySession,
        ) {
            val file = session.file
            var retries = 0
            var fileSize = 0L

            while (retries < allocationRetries && session.isRunning) {
                if (FileSystem.SYSTEM.exists(file)) {
                    fileSize = FileSystem.SYSTEM.metadataOrNull(file)?.size ?: 0L
                    if (fileSize > 0L) break
                }
                delay(allocationDelayMs.milliseconds)
                retries++
            }

            if (!FileSystem.SYSTEM.exists(file) || fileSize <= 0L || !session.isRunning) {
                call.respond(HttpStatusCode.NotFound, "File not allocated or empty")
                return
            }

            val contentType = resolveContentType(file.name)
            call.response.header(
                HttpHeaders.ContentDisposition,
                ContentDisposition.Inline
                    .withParameter(
                        ContentDisposition.Parameters.FileName,
                        file.name,
                    ).toString(),
            )

            val content =
                TorrentStreamContent(
                    file = file,
                    contentLength = fileSize,
                    contentType = contentType,
                    scope = session.scope,
                    dispatcher = appDispatchers.io,
                    isSessionRunning = { session.isRunning },
                    isRangeDownloaded = session.isRangeDownloaded,
                    onRangeRequested = session.onRangeRequested,
                )

            call.respond(content)
        }

        private fun resolveContentType(fileName: String): ContentType =
            when {
                fileName.endsWith(".mkv", ignoreCase = true) -> ContentType("video", "x-matroska")
                fileName.endsWith(".mp4", ignoreCase = true) -> ContentType.Video.MP4
                fileName.endsWith(".avi", ignoreCase = true) -> ContentType("video", "x-msvideo")
                fileName.endsWith(".webm", ignoreCase = true) -> ContentType("video", "webm")
                fileName.endsWith(".ts", ignoreCase = true) -> ContentType("video", "mp2t")
                fileName.endsWith(".mov", ignoreCase = true) -> ContentType.Video.QuickTime
                fileName.endsWith(".flv", ignoreCase = true) -> ContentType("video", "x-flv")
                else -> ContentType.Application.OctetStream
            }

        @Synchronized
        override fun stop() {
            val session = currentSession ?: return
            currentSession = null
            session.isRunning = false
            session.scope.cancel()
            runCatching {
                session.server?.stop(gracePeriodMillis = 100, timeoutMillis = 500)
            }.onFailure { e ->
                Logger.withTag(LOG_TAG).d { "Error stopping embedded server: ${e.message.orEmpty()}" }
            }
        }
    }

private class TorrentStreamContent(
    private val file: Path,
    override val contentLength: Long,
    override val contentType: ContentType,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val isSessionRunning: () -> Boolean,
    private val isRangeDownloaded: (offset: Long, length: Long) -> Boolean,
    private val onRangeRequested: (offset: Long, length: Long) -> Unit,
) : OutgoingContent.ReadChannelContent() {
    override fun readFrom(): ByteReadChannel = readFrom(0L until contentLength)

    override fun readFrom(range: LongRange): ByteReadChannel {
        val start = range.first
        val end = range.last
        onRangeRequested(start, end - start + 1)

        return scope
            .writer(dispatcher) {
                try {
                    FileSystem.SYSTEM.openReadOnly(file).use { handle ->
                        streamRange(handle, start, end, channel)
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (ignored: Exception) {
                    Logger.withTag(LOG_TAG).d { "Stream channel closed or completed: ${ignored.message.orEmpty()}" }
                }
                channel.flushAndClose()
            }.channel
    }

    private suspend fun streamRange(
        handle: FileHandle,
        start: Long,
        end: Long,
        channel: ByteWriteChannel,
    ) {
        var currentOffset = start
        val buffer = ByteArray(CHUNK_SIZE_256KB)
        while (currentOffset <= end && isSessionRunning() && !channel.isClosedForWrite) {
            val toRead = computeNextReadSize(handle.size(), currentOffset, end, buffer.size)
            if (toRead <= 0 || !isRangeDownloaded(currentOffset, toRead.toLong())) {
                delay(POLLING_DELAY_MS.milliseconds)
                continue
            }
            val readBytes = readChunkSafely(handle, currentOffset, buffer, toRead)
            if (readBytes <= 0) {
                delay(POLLING_DELAY_MS.milliseconds)
                continue
            }
            channel.writeFully(buffer, startIndex = 0, endIndex = readBytes)
            channel.flush()
            currentOffset = advanceOffsetAndNotify(currentOffset, readBytes, end)
        }
    }

    private fun computeNextReadSize(
        fileLength: Long,
        currentOffset: Long,
        end: Long,
        bufferSize: Int,
    ): Int {
        val maxAvailableToRead = fileLength - currentOffset
        val requestedToRead = min(bufferSize.toLong(), end - currentOffset + 1)
        return min(maxAvailableToRead, requestedToRead).toInt()
    }

    private fun readChunkSafely(
        handle: FileHandle,
        offset: Long,
        buffer: ByteArray,
        byteCount: Int,
    ): Int =
        try {
            handle.read(fileOffset = offset, array = buffer, arrayOffset = 0, byteCount = byteCount)
        } catch (e: IOException) {
            Logger.withTag(LOG_TAG).d { "Handle read interrupted: ${e.message.orEmpty()}" }
            -1
        } catch (e: IllegalStateException) {
            Logger.withTag(LOG_TAG).d { "Handle read interrupted: ${e.message.orEmpty()}" }
            -1
        }

    private fun advanceOffsetAndNotify(
        previousOffset: Long,
        readBytes: Int,
        end: Long,
    ): Long {
        val nextOffset = previousOffset + readBytes
        val lengthRemaining = end - nextOffset + 1
        if (lengthRemaining > 0 && nextOffset / UPDATE_THRESHOLD_BYTES != previousOffset / UPDATE_THRESHOLD_BYTES) {
            onRangeRequested(nextOffset, lengthRemaining)
        }
        return nextOffset
    }
}
