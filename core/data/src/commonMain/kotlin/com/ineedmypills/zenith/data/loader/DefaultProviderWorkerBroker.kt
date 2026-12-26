package com.ineedmypills.zenith.data.loader

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import arrow.resilience.CircuitBreaker
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.context.DefaultProviderContext
import com.ineedmypills.zenith.data.network.AntiBotChallengeException
import com.ineedmypills.zenith.data.network.ProviderResilienceConfig
import com.ineedmypills.zenith.data.network.RateLimitExceededException
import com.ineedmypills.zenith.data.network.TokenBucketRateLimiter
import com.ineedmypills.zenith.domain.model.AntiBotChallengeRequest
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.repository.AntiBotChallengeCoordinator
import com.ineedmypills.zenith.domain.repository.MirrorRepository
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.StreamExtractorRegistry
import com.ineedmypills.zenith.provider.ipc.ProviderBrokerOperation
import com.ineedmypills.zenith.provider.ipc.ProviderBrokerResult
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerBroker
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerBrokerResponse
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerFailureCode
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderMediaStream
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.SettingType
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.IOException
import kotlin.time.Duration.Companion.seconds

public class DefaultProviderWorkerBroker(
    private val manifest: PluginManifest,
    engine: HttpClientEngine,
    private val settingsRepository: ProviderSettingsRepository,
    private val mirrorRepository: MirrorRepository? = null,
    private val streamExtractorRegistry: StreamExtractorRegistry? = null,
    private val circuitBreaker: CircuitBreaker = CircuitBreaker(
        openingStrategy = CircuitBreaker.OpeningStrategy.Count(maxFailures = 5),
        resetTimeout = 10.seconds,
        exponentialBackoffFactor = 2.0,
        maxResetTimeout = 60.seconds,
    ),
    private val rateLimiter: TokenBucketRateLimiter? = manifest.rateLimit?.let { limit ->
        TokenBucketRateLimiter(
            maxRequests = limit.maxRequests,
            windowMs = limit.windowMs,
        )
    },
    resilienceConfig: (ProviderResilienceConfig.() -> Unit)? = null,
    private val antiBotCoordinator: AntiBotChallengeCoordinator? = null,
) : ProviderWorkerBroker {
    private val logger = Logger.withTag("DefaultProviderWorkerBroker")
    private val _lastDomainError = MutableStateFlow<DomainError?>(null)
    public val lastDomainError: StateFlow<DomainError?> = _lastDomainError.asStateFlow()
    private val _rateLimitCountdownMs = MutableStateFlow<Long?>(null)
    public val rateLimitCountdownMs: StateFlow<Long?> = _rateLimitCountdownMs.asStateFlow()
    private val storageMutex = Mutex()
    private val storageJson = Json { ignoreUnknownKeys = true }

    private val transportClient = HttpClient(engine) {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = HTTP_CONNECT_TIMEOUT_MILLIS
            socketTimeoutMillis = HTTP_SOCKET_TIMEOUT_MILLIS
        }
        install(com.ineedmypills.zenith.data.network.NetworkTrafficInspectorPlugin)
    }
    private val context = DefaultProviderContext(
        providerId = manifest.id,
        rawHttpClient = transportClient,
        settingsRepository = settingsRepository,
        mirrorRepository = mirrorRepository,
        streamExtractorRegistry = streamExtractorRegistry,
        allowedHosts = manifest.hosts,
        resilienceConfig = resilienceConfig,
    )
    private val httpExchange = ProviderBrokerHttpExchange(
        client = context.httpClient,
        manifest = manifest,
        clearanceProvider = { host -> antiBotCoordinator?.getClearance(manifest.id, host) },
    )
    private val validator = ProviderBrokerValidator(manifest, httpExchange)

    internal fun settingsSnapshot(): Map<String, String> {
        val values = linkedMapOf<String, String>()
        var totalBytes = 0
        if (manifest.supportedModes.isNotEmpty()) {
            val defaultMode = manifest.supportedModes.firstOrNull() ?: "API"
            val storedMode = settingsRepository.getSetting(manifest.id, "providerMode", defaultMode) ?: defaultMode
            val mode = if (storedMode in manifest.supportedModes) storedMode else defaultMode
            values["providerMode"] = mode
            totalBytes += "providerMode".encodeToByteArray().size + mode.encodeToByteArray().size
        }
        manifest.settingsSchema.forEach { spec ->
            if (spec.type == SettingType.ACTION) return@forEach
            val value = settingsRepository.getSetting(manifest.id, spec.key, spec.defaultValue) ?: return@forEach
            validator.validateSettingValueBounds(spec.key, value)
            totalBytes += spec.key.encodeToByteArray().size + value.encodeToByteArray().size
            require(totalBytes <= MAX_SETTINGS_SNAPSHOT_BYTES) {
                "Provider settings exceed the worker initialization limit"
            }
            values[spec.key] = value
        }
        return values
    }

    public suspend fun execute(
        operation: ProviderBrokerOperation,
        requestBody: ByteArray? = null,
    ): Either<DomainError, ProviderWorkerBrokerResponse> =
        try {
            val timeoutMs = effectiveTimeoutMillis(operation)
            val response = withTimeoutOrNull(timeoutMs) { dispatchOperation(operation, requestBody) }
            if (response == null) {
                recordDomainError(DomainError.ProviderExecutionTimeout(manifest.id.value, timeoutMs))
            } else {
                _rateLimitCountdownMs.value = null
                _lastDomainError.value = null
                response.right()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (rejected: CircuitBreaker.ExecutionRejected) {
            handleCircuitRejected(rejected)
        } catch (rateLimitEx: RateLimitExceededException) {
            handleRateLimited(rateLimitEx)
        } catch (antiBotEx: AntiBotChallengeException) {
            retryAfterAntiBotOrFail(antiBotEx, operation, requestBody)
        } catch (ioError: IOException) {
            logger.w(ioError) {
                "[${manifest.id.value}] Provider broker network I/O error handling ${operation::class.simpleName ?: "unknown"}: ${ioError.message.orEmpty()}"
            }
            recordDomainError(DomainError.Network(ioError.message ?: "Provider network I/O error", cause = ioError))
        } catch (error: SerializationException) {
            handleUnexpectedError(operation, error)
        } catch (error: IllegalArgumentException) {
            handleUnexpectedError(operation, error)
        } catch (error: IllegalStateException) {
            handleUnexpectedError(operation, error)
        }

    private suspend fun retryAfterAntiBotOrFail(
        antiBotEx: AntiBotChallengeException,
        operation: ProviderBrokerOperation,
        requestBody: ByteArray?,
    ): Either<DomainError, ProviderWorkerBrokerResponse> {
        val coordinator = antiBotCoordinator
        if (coordinator == null || operation !is ProviderBrokerOperation.HttpRequest) {
            return handleAntiBot(antiBotEx)
        }
        coordinator.clearClearance(manifest.id, antiBotEx.host)
        val request = AntiBotChallengeRequest(manifest.id.value, antiBotEx.host, antiBotEx.url)
        coordinator.requestUserVerification(request) ?: return handleAntiBot(antiBotEx)
        val timeoutMs = effectiveTimeoutMillis(operation)
        val retried =
            withTimeoutOrNull(timeoutMs) {
                dispatchOperation(operation, requestBody)
            }
        return if (retried == null) {
            recordDomainError(DomainError.ProviderExecutionTimeout(manifest.id.value, timeoutMs))
        } else {
            _rateLimitCountdownMs.value = null
            _lastDomainError.value = null
            retried.right()
        }
    }

    private suspend fun dispatchOperation(
        operation: ProviderBrokerOperation,
        requestBody: ByteArray?,
    ): ProviderWorkerBrokerResponse =
        when (operation) {
            is ProviderBrokerOperation.HttpRequest -> executeHttpRequest(operation, requestBody)
            is ProviderBrokerOperation.GetSetting -> executeGetSetting(operation)
            is ProviderBrokerOperation.SetSetting -> executeSetSetting(operation)
            ProviderBrokerOperation.GetEffectiveMirror -> executeGetMirror()
            is ProviderBrokerOperation.ResolveStream -> executeResolveStream(operation)
        }

    private suspend fun executeHttpRequest(
        operation: ProviderBrokerOperation.HttpRequest,
        requestBody: ByteArray?,
    ): ProviderWorkerBrokerResponse {
        val host = runCatching { Url(operation.url).host.trim().lowercase() }.getOrNull()
        if (rateLimiter != null && !host.isNullOrBlank()) {
            rateLimiter.acquire(host)
        }
        return circuitBreaker.protectOrThrow { httpExchange.handle(operation, requestBody) }
    }

    private fun executeGetSetting(operation: ProviderBrokerOperation.GetSetting): ProviderWorkerBrokerResponse {
        validator.validateSettingKey(operation.key)
        val defaultVal =
            if (operation.key == "providerMode" && manifest.supportedModes.isNotEmpty()) {
                manifest.supportedModes.firstOrNull() ?: "API"
            } else {
                null
            }
        var value = settingsRepository.getSetting(manifest.id, operation.key, defaultVal) ?: defaultVal
        if (operation.key == "providerMode" && manifest.supportedModes.isNotEmpty() &&
            (value == null || value !in manifest.supportedModes)
        ) {
            value = defaultVal
        }
        value?.let { validator.validateSettingValueBounds(operation.key, it) }
        return ProviderWorkerBrokerResponse(ProviderBrokerResult.Setting(value))
    }

    private fun executeSetSetting(operation: ProviderBrokerOperation.SetSetting): ProviderWorkerBrokerResponse {
        validator.validateSettingKey(operation.key)
        operation.value?.let { validator.validateSettingValueBounds(operation.key, it) }
        settingsRepository.setSetting(manifest.id, operation.key, operation.value)
        return ProviderWorkerBrokerResponse(ProviderBrokerResult.UnitResult)
    }

    private suspend fun executeGetMirror(): ProviderWorkerBrokerResponse {
        val mirror = mirrorRepository?.getEffectiveMirror(manifest.id.value).orEmpty()
        require(mirror.length <= MAX_URL_LENGTH) { "Provider mirror URL exceeds the size limit" }
        if (mirror.isNotEmpty()) httpExchange.validateUrl(mirror)
        return ProviderWorkerBrokerResponse(ProviderBrokerResult.Mirror(mirror))
    }

    private suspend fun executeResolveStream(operation: ProviderBrokerOperation.ResolveStream): ProviderWorkerBrokerResponse {
        validator.validateExternalHttpUrl(operation.url)
        operation.referer?.let(validator::validateExternalHttpUrl)
        return when (val result = context.resolveStream(operation.url, operation.referer, operation.extractorName)) {
            is ProviderResult.Success -> ProviderWorkerBrokerResponse(ProviderBrokerResult.Streams(validator.validateStreams(result.data)))
            is ProviderResult.Failure -> failed(ProviderWorkerFailureCode.BROKER_FAILURE, result.message)
        }
    }

    internal suspend fun storageGet(key: String): String? =
        storageMutex.withLock {
            if (!isValidStorageKey(key)) return@withLock null
            settingsRepository.getSetting(manifest.id, STORAGE_KEY_PREFIX + key)
        }

    private fun effectiveTimeoutMillis(operation: ProviderBrokerOperation): Long {
        val custom = (operation as? ProviderBrokerOperation.HttpRequest)?.timeoutMillis ?: return REQUEST_TIMEOUT_MILLIS
        return custom.coerceIn(MIN_HTTP_TIMEOUT_MILLIS, MAX_HTTP_TIMEOUT_MILLIS) + HTTP_TIMEOUT_GRACE_MILLIS
    }

    internal suspend fun storageSet(
        key: String,
        value: String,
    ) {
        storageMutex.withLock {
            require(isValidStorageKey(key)) { "Invalid provider storage key" }
            require(value.length <= MAX_STORAGE_VALUE_LENGTH) { "Provider storage value exceeds the size limit" }
            val keys = readStorageKeys().toMutableSet()
            require(key in keys || keys.size < MAX_STORAGE_ENTRIES) { "Provider storage entry limit exceeded" }
            val existingBytes = keys.sumOf { existingKey ->
                if (existingKey == key) {
                    0L
                } else {
                    settingsRepository.getSetting(manifest.id, STORAGE_KEY_PREFIX + existingKey)?.encodeToByteArray()?.size?.toLong()
                        ?: 0L
                }
            }
            require(existingBytes + value.encodeToByteArray().size <= MAX_TOTAL_STORAGE_BYTES) {
                "Provider storage total size limit exceeded"
            }
            settingsRepository.setSetting(manifest.id, STORAGE_KEY_PREFIX + key, value)
            if (keys.add(key)) {
                writeStorageKeys(keys)
            }
        }
    }

    internal suspend fun storageDelete(key: String) {
        storageMutex.withLock {
            if (!isValidStorageKey(key)) return@withLock
            settingsRepository.setSetting(manifest.id, STORAGE_KEY_PREFIX + key, null)
            val keys = readStorageKeys().toMutableSet()
            if (keys.remove(key)) {
                writeStorageKeys(keys)
            }
        }
    }

    internal suspend fun storageClear() {
        storageMutex.withLock {
            readStorageKeys().forEach { key ->
                settingsRepository.setSetting(manifest.id, STORAGE_KEY_PREFIX + key, null)
            }
            settingsRepository.setSetting(manifest.id, STORAGE_INDEX_KEY, null)
        }
    }

    private fun isValidStorageKey(key: String): Boolean = key.isNotEmpty() && key.length <= MAX_STORAGE_KEY_LENGTH

    private fun readStorageKeys(): List<String> {
        val raw = settingsRepository.getSetting(manifest.id, STORAGE_INDEX_KEY) ?: return emptyList()
        return runCatching { storageJson.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun writeStorageKeys(keys: Set<String>) {
        val encoded = storageJson.encodeToString(keys.toList())
        settingsRepository.setSetting(manifest.id, STORAGE_INDEX_KEY, encoded)
    }

    private fun handleCircuitRejected(rejected: CircuitBreaker.ExecutionRejected): Either<DomainError, ProviderWorkerBrokerResponse> {
        logger.w(rejected) { "[${manifest.id.value}] Circuit breaker open: ${rejected.reason}" }
        val resetTimeoutMs = (rejected.state as? CircuitBreaker.State.Open)?.resetTimeout?.inWholeMilliseconds
        _rateLimitCountdownMs.value = resetTimeoutMs
        return recordDomainError(
            DomainError.CircuitOpen(
                message = "Provider '${manifest.id.value}' circuit breaker is open: ${rejected.reason}",
                provider = manifest.id.value,
                resetTimeoutMs = resetTimeoutMs,
                cause = rejected,
            ),
        )
    }

    private fun handleRateLimited(rateLimitEx: RateLimitExceededException): Either<DomainError, ProviderWorkerBrokerResponse> {
        logger.w(rateLimitEx) { "[${manifest.id.value}] Provider rate-limited: ${rateLimitEx.message.orEmpty()}" }
        _rateLimitCountdownMs.value = rateLimitEx.retryAfterMs
        return recordDomainError(
            DomainError.ProviderRateLimited(
                providerId = manifest.id.value,
                host = rateLimitEx.host,
                retryAfterMs = rateLimitEx.retryAfterMs,
                cause = rateLimitEx,
            ),
        )
    }

    private fun handleAntiBot(antiBotEx: AntiBotChallengeException): Either<DomainError, ProviderWorkerBrokerResponse> {
        logger.w(antiBotEx) { "[${manifest.id.value}] Provider anti-bot challenge: ${antiBotEx.message.orEmpty()}" }
        return recordDomainError(
            DomainError.ProviderAntiBotChallenge(
                providerId = manifest.id.value,
                host = antiBotEx.host,
                details = antiBotEx.details,
                url = antiBotEx.url,
                cause = antiBotEx,
            ),
        )
    }

    private fun handleUnexpectedError(
        operation: ProviderBrokerOperation,
        error: Throwable,
    ): Either<DomainError, ProviderWorkerBrokerResponse> {
        logger.e(error) {
            "[${manifest.id.value}] Provider broker request failed handling ${operation::class.simpleName ?: "unknown"}"
        }
        return recordDomainError(DomainError.Unknown(error.message ?: "Provider broker request failed", cause = error))
    }

    private fun recordDomainError(error: DomainError): Either<DomainError, ProviderWorkerBrokerResponse> {
        _lastDomainError.value = error
        return error.left()
    }

    override suspend fun handle(
        operation: ProviderBrokerOperation,
        requestBody: ByteArray?,
    ): ProviderWorkerBrokerResponse =
        when (val result = execute(operation, requestBody)) {
            is Either.Right -> result.value

            is Either.Left -> {
                val error = result.value
                val code =
                    if (error is DomainError.ProviderRateLimited) {
                        ProviderWorkerFailureCode.RESOURCE_LIMIT
                    } else {
                        ProviderWorkerFailureCode.BROKER_FAILURE
                    }
                failed(code, error.message)
            }
        }

    public fun close() {
        val firstFailure = runCatching { context.httpClient.close() }.exceptionOrNull()
        val secondFailure = runCatching { transportClient.close() }.exceptionOrNull()
        if (firstFailure != null) {
            if (secondFailure != null) firstFailure.addSuppressed(secondFailure)
            throw firstFailure
        }
        if (secondFailure != null) throw secondFailure
    }

    private fun failed(
        code: ProviderWorkerFailureCode,
        message: String,
    ): ProviderWorkerBrokerResponse {
        logger.w { "[${manifest.id.value}] Provider broker operation failed ($code): $message" }
        return ProviderWorkerBrokerResponse(ProviderBrokerResult.Failed(code, message.take(MAX_ERROR_MESSAGE_LENGTH)))
    }

    private companion object {
        const val REQUEST_TIMEOUT_MILLIS = 20_000L
        const val MIN_HTTP_TIMEOUT_MILLIS = 500L
        const val MAX_HTTP_TIMEOUT_MILLIS = 60_000L
        const val HTTP_TIMEOUT_GRACE_MILLIS = 2_000L
        const val HTTP_CONNECT_TIMEOUT_MILLIS = 6_000L
        const val HTTP_SOCKET_TIMEOUT_MILLIS = 10_000L
        const val MAX_URL_LENGTH = 4_096
        const val MAX_SETTINGS_SNAPSHOT_BYTES = 32 * 1024
        const val MAX_ERROR_MESSAGE_LENGTH = 1_024
        const val MAX_STORAGE_ENTRIES = 512
        const val MAX_STORAGE_KEY_LENGTH = 128
        const val MAX_STORAGE_VALUE_LENGTH = 512 * 1024
        const val MAX_TOTAL_STORAGE_BYTES = 4 * 1024 * 1024
        const val STORAGE_KEY_PREFIX = "__storage__:"
        const val STORAGE_INDEX_KEY = "__storage_index__"
    }
}

private class ProviderBrokerValidator(
    private val manifest: PluginManifest,
    private val httpExchange: ProviderBrokerHttpExchange,
) {
    private val allowedSettingKeys = buildSet {
        manifest.settingsSchema.filterNot { it.type == SettingType.ACTION }.forEach { add(it.key) }
        if (manifest.mirrors.isNotEmpty()) {
            add("base_url")
            add("mirror")
        }
        if (manifest.supportedModes.isNotEmpty()) add("providerMode")
    }

    fun validateSettingKey(key: String) {
        require(
            key.length <= MAX_SETTING_KEY_LENGTH &&
                (
                    key in allowedSettingKeys || key == "mirror" || key == "base_url" || key == "providerMode" ||
                    key.startsWith("cookies_")
                ),
        ) {
            "Provider setting is not declared in the package manifest: $key"
        }
    }

    fun validateSettingValueBounds(
        key: String,
        value: String,
    ) {
        require(value.length <= MAX_SETTING_VALUE_LENGTH) { "Provider setting value exceeds the size limit" }
        if (key == "providerMode") {
            require(manifest.supportedModes.isEmpty() || value in manifest.supportedModes) {
                "Provider mode setting has an undeclared value: $value"
            }
            return
        }
        val spec = manifest.settingsSchema.firstOrNull { it.key == key } ?: return
        when (spec.type) {
            SettingType.BOOLEAN -> requireNotNull(value.toBooleanStrictOrNull()) {
                "Provider boolean setting has an invalid value"
            }

            SettingType.SELECT -> require(value in spec.options) { "Provider choice setting has an undeclared value" }

            SettingType.URL -> httpExchange.validateUrl(value)

            SettingType.MIRROR_LIST -> {
                require(spec.allowCustom || value in spec.defaultMirrors) {
                    "Provider mirror setting has an undeclared value"
                }
                httpExchange.validateUrl(value)
            }

            SettingType.ACTION -> error("Provider action is not a setting")

            SettingType.INFO -> error("Provider info block is not a setting")

            SettingType.AUTH_FORM, SettingType.STRING, SettingType.PASSWORD -> Unit
        }
    }

    fun validateStreams(streams: List<ProviderMediaStream>): List<ProviderMediaStream> {
        require(streams.size <= MAX_STREAM_COUNT) { "Provider returned too many media streams" }
        var totalMetadataLength = 0
        streams.forEach { stream ->
            val isInlineData = isDataHlsUrl(stream.url) || isDataTorrentUrl(stream.url)
            val maxUrlLen = if (isInlineData) MAX_INLINE_MANIFEST_LENGTH else MAX_URL_LENGTH
            require(stream.url.length <= maxUrlLen) { "Provider stream URL exceeds the size limit" }
            validateStreamUrl(stream.url)
            val inlineManifest = stream.session?.inlineManifest
            if (inlineManifest != null) {
                require(inlineManifest.length <= MAX_INLINE_MANIFEST_LENGTH) {
                    "Provider inline manifest exceeds the size limit"
                }
            }
            val quality = stream.quality
            require(quality == null || quality.length <= MAX_STREAM_METADATA_LENGTH) {
                "Provider stream quality exceeds the size limit"
            }
            require(stream.headers.size <= MAX_STREAM_HEADER_COUNT) { "Provider stream has too many headers" }
            stream.headers.forEach { (name, value) ->
                require(name.length <= MAX_HEADER_NAME_LENGTH && value.length <= MAX_HEADER_VALUE_LENGTH) {
                    "Provider stream header exceeds the size limit"
                }
                require(name.none { it.code < 0x20 || it.code == 0x7f }) { "Provider stream header name is invalid" }
                require(value.none { it == '\r' || it == '\n' }) { "Provider stream header is invalid" }
                totalMetadataLength += name.length + value.length
            }
            if (!isInlineData) {
                totalMetadataLength += stream.url.length
            }
            totalMetadataLength += quality?.length ?: 0
        }
        require(totalMetadataLength <= MAX_RESPONSE_METADATA_LENGTH) { "Provider stream results exceed the size limit" }
        return streams
    }

    fun validateExternalHttpUrl(value: String) {
        require(value.length <= MAX_URL_LENGTH) { "Provider URL exceeds the size limit" }
        val url = Url(value)
        require(url.protocol.name == "http" || url.protocol.name == "https") {
            "Provider broker only permits HTTP and HTTPS URLs"
        }
        require(url.user == null && url.password == null) { "Provider URL cannot include credentials" }
        require(url.host.isNotBlank() && value.none { it.code < 0x20 || it.code == 0x7f }) {
            "Provider URL is invalid"
        }
    }

    private fun validateStreamUrl(value: String) {
        if (value.startsWith("magnet:", ignoreCase = true) || isDataTorrentUrl(value)) {
            require(ProviderCapability.TORRENT_SOURCE in manifest.capabilities) {
                "Provider returned a torrent URL without declaring torrent capability"
            }
            require(value.none { it.code < 0x20 || it.code == 0x7f }) { "Provider torrent URL is invalid" }
        } else if (isDataHlsUrl(value)) {
            require(value.none { it.code < 0x20 || it.code == 0x7f }) { "Provider data HLS URL is invalid" }
        } else {
            validateExternalHttpUrl(value)
        }
    }

    private fun isDataHlsUrl(value: String): Boolean =
        value.startsWith("data:application/vnd.apple.mpegurl;base64,", ignoreCase = true) ||
            value.startsWith("data:application/x-mpegurl;base64,", ignoreCase = true)

    private fun isDataTorrentUrl(value: String): Boolean =
        value.startsWith("data:application/x-bittorrent;base64,", ignoreCase = true)

    private companion object {
        const val MAX_URL_LENGTH = 4_096
        const val MAX_INLINE_MANIFEST_LENGTH = 512 * 1024
        const val MAX_SETTING_KEY_LENGTH = 128
        const val MAX_SETTING_VALUE_LENGTH = 4_096
        const val MAX_STREAM_COUNT = 32
        const val MAX_STREAM_METADATA_LENGTH = 256
        const val MAX_STREAM_HEADER_COUNT = 16
        const val MAX_HEADER_NAME_LENGTH = 128
        const val MAX_HEADER_VALUE_LENGTH = 8 * 1024
        const val MAX_RESPONSE_METADATA_LENGTH = 32 * 1024
    }
}
