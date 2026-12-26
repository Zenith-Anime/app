package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.domain.model.StreamProbeResult
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

private data class StreamResponseMeta(
    val url: String,
    val expectedResolution: String,
    val latencyMs: Long,
    val statusCode: Int,
    val contentType: String,
    val responseHeaders: Map<String, String>,
)

@Inject
public open class HeadlessMediaProbeEngine(private val httpClient: HttpClient,) {
    private companion object {
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private val REDIRECT_STATUSES =
            setOf(
                HttpStatusCode.MovedPermanently,
                HttpStatusCode.Found,
                HttpStatusCode.SeeOther,
                HttpStatusCode.TemporaryRedirect,
                HttpStatusCode.PermanentRedirect,
            )
    }

    public suspend fun probeStream(
        url: String,
        headers: Map<String, String> = emptyMap(),
        expectedResolution: String = "auto",
    ): StreamProbeResult {
        val startTime = Clock.System.now().toEpochMilliseconds()
        return try {
            val response = fetchWithSingleRedirect(url, headers)
            evaluateResponse(url, headers, expectedResolution, startTime, response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            streamErrorResult(url, headers, expectedResolution, startTime, e)
        } catch (e: IOException) {
            streamErrorResult(url, headers, expectedResolution, startTime, e)
        } catch (e: ResponseException) {
            streamErrorResult(url, headers, expectedResolution, startTime, e)
        } catch (e: IllegalArgumentException) {
            streamErrorResult(url, headers, expectedResolution, startTime, e)
        } catch (e: IllegalStateException) {
            streamErrorResult(url, headers, expectedResolution, startTime, e)
        }
    }

    private suspend fun fetchWithSingleRedirect(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse {
        val first = performProbeGet(url, headers)
        val location = first.headers[HttpHeaders.Location]
        return if (first.status in REDIRECT_STATUSES && !location.isNullOrBlank()) {
            performProbeGet(location, headers)
        } else {
            first
        }
    }

    private suspend fun performProbeGet(
        targetUrl: String,
        headers: Map<String, String>,
    ): HttpResponse =
        httpClient.get(targetUrl) {
            timeout {
                requestTimeoutMillis = 15000L
                connectTimeoutMillis = 10000L
                socketTimeoutMillis = 15000L
            }
            this.headers {
                headers.forEach { (k, v) -> set(k, v) }
                if (!headers.containsKey(HttpHeaders.UserAgent)) {
                    set(HttpHeaders.UserAgent, DEFAULT_USER_AGENT)
                }
                if (targetUrl.contains(".mp4") || targetUrl.contains(".mkv")) {
                    set(HttpHeaders.Range, "bytes=0-4096")
                }
            }
        }

    private suspend fun evaluateResponse(
        url: String,
        headers: Map<String, String>,
        expectedResolution: String,
        startTime: Long,
        response: HttpResponse,
    ): StreamProbeResult {
        val latency = Clock.System.now().toEpochMilliseconds() - startTime
        val statusCode = response.status.value
        val contentType = response.headers[HttpHeaders.ContentType].orEmpty()
        val responseHeaders = response.headers.entries().associate { it.key to it.value.joinToString(", ") }
        if (statusCode !in 200..299 && statusCode != 206) {
            return StreamProbeResult(
                url = url,
                format = detectFormat(url, contentType),
                resolution = expectedResolution,
                latencyMs = latency,
                isPlayable = false,
                httpStatus = statusCode,
                mimeType = contentType,
                headers = responseHeaders,
                errorExplanation = NetworkErrorExplainer.explainHttpStatus(statusCode),
            )
        }
        val bodySnippet = response.bodyAsText().take(2000)
        val isHls =
            url.contains(".m3u8") || contentType.contains("mpegurl", ignoreCase = true) ||
                bodySnippet.contains("#EXTM3U")
        val meta = StreamResponseMeta(url, expectedResolution, latency, statusCode, contentType, responseHeaders)
        return when {
            isHls && bodySnippet.contains("#EXTM3U") ->
                playableResult(meta, "HLS (m3u8)")

            isHls ->
                probeHlsSegments(meta, bodySnippet, headers)

            else ->
                playableResult(meta, "MP4 Direct")
        }
    }

    private fun playableResult(
        meta: StreamResponseMeta,
        format: String,
    ): StreamProbeResult =
        StreamProbeResult(
            url = meta.url,
            format = format,
            resolution = meta.expectedResolution,
            latencyMs = meta.latencyMs,
            isPlayable = true,
            httpStatus = meta.statusCode,
            mimeType = meta.contentType,
            headers = meta.responseHeaders,
            errorExplanation = null,
        )

    private fun streamErrorResult(
        url: String,
        headers: Map<String, String>,
        expectedResolution: String,
        startTime: Long,
        error: Throwable,
    ): StreamProbeResult =
        StreamProbeResult(
            url = url,
            format = if (url.contains(".m3u8")) "HLS (m3u8)" else "Direct Video",
            resolution = expectedResolution,
            latencyMs = Clock.System.now().toEpochMilliseconds() - startTime,
            isPlayable = false,
            httpStatus = null,
            mimeType = null,
            headers = headers,
            errorExplanation = NetworkErrorExplainer.explain(error),
        )

    private suspend fun probeHlsSegments(
        meta: StreamResponseMeta,
        manifest: String,
        headers: Map<String, String>,
    ): StreamProbeResult {
        val segmentUri = manifest.lines().map(String::trim).firstOrNull { it.isNotBlank() && !it.startsWith("#") }
            ?: return playableResult(meta, "HLS (m3u8)")
        val resolvedUri = resolveRelativeUrl(meta.url, segmentUri)
        val segmentStart = Clock.System.now().toEpochMilliseconds()
        return try {
            val chunkResponse = fetchHlsSegmentChunk(resolvedUri, headers)
            val totalLatency = meta.latencyMs + (Clock.System.now().toEpochMilliseconds() - segmentStart)
            buildHlsSegmentResult(meta, totalLatency, chunkResponse.status.value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            hlsSegmentError(meta, e)
        } catch (e: IOException) {
            hlsSegmentError(meta, e)
        } catch (e: ResponseException) {
            hlsSegmentError(meta, e)
        } catch (e: IllegalArgumentException) {
            hlsSegmentError(meta, e)
        } catch (e: IllegalStateException) {
            hlsSegmentError(meta, e)
        }
    }

    private suspend fun fetchHlsSegmentChunk(
        resolvedUri: String,
        headers: Map<String, String>,
    ): HttpResponse =
        httpClient.get(resolvedUri) {
            this.headers {
                headers.forEach { (k, v) -> set(k, v) }
                if (!headers.containsKey(HttpHeaders.UserAgent)) {
                    set(HttpHeaders.UserAgent, DEFAULT_USER_AGENT)
                }
                set(HttpHeaders.Range, "bytes=0-2048")
            }
        }

    private fun buildHlsSegmentResult(
        meta: StreamResponseMeta,
        totalLatency: Long,
        chunkStatus: Int,
    ): StreamProbeResult {
        val isOk = chunkStatus in 200..299 || chunkStatus == 206
        return StreamProbeResult(
            url = meta.url,
            format = "HLS (m3u8)",
            resolution = meta.expectedResolution,
            latencyMs = totalLatency,
            isPlayable = isOk,
            httpStatus = chunkStatus,
            mimeType = meta.contentType,
            headers = meta.responseHeaders,
            errorExplanation =
                if (isOk) {
                    null
                } else {
                    "Сегмент плейлиста недоступен (${NetworkErrorExplainer.explainHttpStatus(chunkStatus)})"
                },
        )
    }

    private fun hlsSegmentError(
        meta: StreamResponseMeta,
        error: Throwable,
    ): StreamProbeResult =
        StreamProbeResult(
            url = meta.url,
            format = "HLS (m3u8)",
            resolution = meta.expectedResolution,
            latencyMs = meta.latencyMs,
            isPlayable = false,
            httpStatus = meta.statusCode,
            mimeType = meta.contentType,
            headers = meta.responseHeaders,
            errorExplanation = "Ошибка загрузки сегментов: ${NetworkErrorExplainer.explain(error)}",
        )

    private fun detectFormat(
        url: String,
        contentType: String
    ): String =
        when {
            url.contains(".m3u8") || contentType.contains("mpegurl", ignoreCase = true) -> "HLS (m3u8)"
            url.contains(".mp4") || contentType.contains("mp4", ignoreCase = true) -> "MP4 Direct"
            url.contains(".mkv") || contentType.contains("matroska", ignoreCase = true) -> "MKV Direct"
            else -> "Media Stream"
        }

    private fun resolveRelativeUrl(
        baseUrl: String,
        relative: String
    ): String =
        when {
            relative.startsWith("http://") || relative.startsWith("https://") -> relative

            relative.startsWith("//") -> "https:$relative"

            relative.startsWith("/") -> {
                val protocol = baseUrl.substringBefore("://", "https")
                val host = baseUrl.substringAfter("://").substringBefore("/")
                "$protocol://$host$relative"
            }

            else -> {
                val baseWithoutFile = baseUrl.substringBeforeLast("/")
                "$baseWithoutFile/$relative"
            }
        }
}
