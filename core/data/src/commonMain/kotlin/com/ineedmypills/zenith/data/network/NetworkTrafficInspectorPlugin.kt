package com.ineedmypills.zenith.data.network

import co.touchlab.kermit.Logger
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.api.ClientPlugin
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import okio.IOException
import kotlin.time.Clock

public data class NetworkTrafficEntry(
    val timestampMs: Long,
    val method: String,
    val url: String,
    val statusCode: Int?,
    val durationMs: Long,
    val curlSnippet: String,
    val errorMessage: String? = null,
)

public class NetworkTrafficInspectorConfig {
    public var tag: String = "NetworkInspector"
    public var maxPayloadBytes: Int = 2048
    public var clock: Clock = Clock.System
    public var isPayloadLoggingEnabled: Boolean = true
    public var onTrafficLogged: ((NetworkTrafficEntry) -> Unit)? = null
}

public val NetworkTrafficInspectorPlugin: ClientPlugin<NetworkTrafficInspectorConfig> =
    createClientPlugin("NetworkTrafficInspectorPlugin", ::NetworkTrafficInspectorConfig) {
        val logger = Logger.withTag(pluginConfig.tag)
        val maxPayloadBytes = pluginConfig.maxPayloadBytes
        val clock = pluginConfig.clock
        val onTrafficLogged = pluginConfig.onTrafficLogged

        on(Send) { request ->
            val method = request.method.value
            val url = redactUrlForLog(request.url.buildString())
            val startMs = clock.now().toEpochMilliseconds()
            val curlSnippet = buildCurlSnippet(
                method = method,
                url = url,
                headers = request.headers.build(),
                body = request.body,
                maxPayloadBytes = maxPayloadBytes,
            )

            try {
                val call = proceed(request)
                val durationMs = clock.now().toEpochMilliseconds() - startMs
                val status = call.response.status
                val statusLine = "${status.value} ${status.description}"

                logger.i {
                    "[HTTP] $method $url -> $statusLine (${durationMs}ms)\n$curlSnippet"
                }

                val entry = NetworkTrafficEntry(
                    timestampMs = startMs,
                    method = method,
                    url = url,
                    statusCode = status.value,
                    durationMs = durationMs,
                    curlSnippet = curlSnippet,
                )
                onTrafficLogged?.invoke(entry)

                call
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpRequestTimeoutException) {
                logFailedHttpRequest(logger, clock, onTrafficLogged, FailedHttpRequestLog(startMs, method, url, curlSnippet, e))
                throw e
            } catch (e: IOException) {
                logFailedHttpRequest(logger, clock, onTrafficLogged, FailedHttpRequestLog(startMs, method, url, curlSnippet, e))
                throw e
            } catch (e: ResponseException) {
                logFailedHttpRequest(logger, clock, onTrafficLogged, FailedHttpRequestLog(startMs, method, url, curlSnippet, e))
                throw e
            } catch (e: SerializationException) {
                logFailedHttpRequest(logger, clock, onTrafficLogged, FailedHttpRequestLog(startMs, method, url, curlSnippet, e))
                throw e
            } catch (e: IllegalStateException) {
                logFailedHttpRequest(logger, clock, onTrafficLogged, FailedHttpRequestLog(startMs, method, url, curlSnippet, e))
                throw e
            } catch (e: IllegalArgumentException) {
                logFailedHttpRequest(logger, clock, onTrafficLogged, FailedHttpRequestLog(startMs, method, url, curlSnippet, e))
                throw e
            }
        }
    }

private data class FailedHttpRequestLog(
    val startMs: Long,
    val method: String,
    val url: String,
    val curlSnippet: String,
    val error: Throwable,
)

private fun logFailedHttpRequest(
    logger: Logger,
    clock: Clock,
    onTrafficLogged: ((NetworkTrafficEntry) -> Unit)?,
    request: FailedHttpRequestLog,
) {
    val durationMs = clock.now().toEpochMilliseconds() - request.startMs
    val errorLabel = request.error.message?.takeIf { it.isNotBlank() }
        ?: request.error::class.simpleName
        ?: "Network error"
    logger.w(request.error) {
        "[HTTP] ${request.method} ${request.url} -> FAILED (${durationMs}ms): $errorLabel\n${request.curlSnippet}"
    }
    onTrafficLogged?.invoke(
        NetworkTrafficEntry(
            timestampMs = request.startMs,
            method = request.method,
            url = request.url,
            statusCode = null,
            durationMs = durationMs,
            curlSnippet = request.curlSnippet,
            errorMessage = errorLabel,
        ),
    )
}

private val SENSITIVE_QUERY_PARAM_REGEX =
    Regex("""([?&](?:token|api_key|apikey|key|secret|password|client_id))=[^&#]*""", RegexOption.IGNORE_CASE)

internal fun redactUrlForLog(rawUrl: String): String =
    SENSITIVE_QUERY_PARAM_REGEX.replace(rawUrl) { match ->
        "${match.groupValues[1]}=[REDACTED]"
    }

public fun buildCurlSnippet(
    method: String,
    url: String,
    headers: Headers,
    body: Any?,
    maxPayloadBytes: Int = 2048,
): String {
    val builder = StringBuilder("curl -X ")
        .append(method)
        .append(" \"")
        .append(url)
        .append("\"")
    appendCurlHeaders(builder, headers)
    appendCurlBody(builder, body, maxPayloadBytes)
    return builder.toString()
}

private fun appendCurlHeaders(
    builder: StringBuilder,
    headers: Headers,
) {
    headers.forEach { name, values ->
        if (!name.equals(HttpHeaders.ContentLength, ignoreCase = true)) {
            for (value in values) {
                builder
                    .append(" -H \"")
                    .append(name)
                    .append(": ")
                    .append(formatHeaderValue(name, value))
                    .append("\"")
            }
        }
    }
}

private fun formatHeaderValue(
    name: String,
    value: String,
): String {
    val isSensitive =
        name.equals(HttpHeaders.Authorization, ignoreCase = true) ||
            name.equals("Proxy-Authorization", ignoreCase = true) ||
            name.equals("Cookie", ignoreCase = true)
    return when {
        !isSensitive -> value.replace("\"", "\\\"")

        name.equals(HttpHeaders.Authorization, ignoreCase = true) && value.startsWith("Bearer ", ignoreCase = true) ->
            "Bearer [REDACTED]"

        else -> "[REDACTED]"
    }
}

private fun appendCurlBody(
    builder: StringBuilder,
    body: Any?,
    maxPayloadBytes: Int,
) {
    when (body) {
        is TextContent -> appendTextPayload(builder, body.text, maxPayloadBytes)
        is OutgoingContent.ByteArrayContent -> appendByteArrayPayload(builder, body.bytes(), maxPayloadBytes)
        is String -> appendTextPayload(builder, body, maxPayloadBytes)
        else -> Unit
    }
}

private fun appendByteArrayPayload(
    builder: StringBuilder,
    bytes: ByteArray,
    maxPayloadBytes: Int,
) {
    if (bytes.isEmpty()) return
    val text = runCatching { bytes.decodeToString() }.getOrNull()
    if (text != null && text.all { !it.isISOControl() || it == '\n' || it == '\r' || it == '\t' }) {
        appendTextPayload(builder, text, maxPayloadBytes)
    } else {
        builder.append(" --data-binary \"[binary ${bytes.size} bytes]\"")
    }
}

private fun appendTextPayload(
    builder: StringBuilder,
    text: String,
    maxPayloadBytes: Int,
) {
    if (text.isBlank()) return
    val preview = if (text.length > maxPayloadBytes) text.take(maxPayloadBytes) + "..." else text
    val sanitized = preview.replace("\"", "\\\"")
    builder.append(" --data \"").append(sanitized).append("\"")
}
