package com.ineedmypills.zenith.data.quickjs

import co.touchlab.kermit.Logger
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.QuickJsInterruptedException
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import com.ineedmypills.zenith.data.loader.DefaultProviderWorkerBroker
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.provider.ImportInstructionStep
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.ipc.PROVIDER_WORKER_MAX_HTTP_BODY_BYTES
import com.ineedmypills.zenith.provider.ipc.ProviderBrokerOperation
import com.ineedmypills.zenith.provider.ipc.ProviderBrokerResult
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerAdapter
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerBlob
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerClient
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerFailureCode
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerMessage
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerOperation
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerResult
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.localizedString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.ByteString.Companion.toByteString
import okio.IOException
import kotlin.random.Random
import kotlin.time.Clock

public class QuickJsProviderClient(
    private val manifest: PluginManifest,
    private val jsCode: String,
    private val pool: QuickJsRuntimePool,
    private val broker: DefaultProviderWorkerBroker,
    private val defaultLocale: String = "en",
) : ProviderWorkerClient {
    private val logger = Logger.withTag("QuickJsProvider[${manifest.id.value}]")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val polymorphicKindJson = Json {
        ignoreUnknownKeys = false
        isLenient = false
        encodeDefaults = true
        classDiscriminator = "kind"
    }

    private val hostBindings =
        QuickJsHostBindings(
            manifest = manifest,
            broker = broker,
            json = json,
            logger = logger,
            defaultLocale = defaultLocale,
        )

    override var ready: ProviderWorkerMessage.Ready =
        ProviderWorkerMessage.Ready(
            manifest = manifest,
            importExtensions =
                manifest.importExtensions
                    .map { it.removePrefix(".").trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .distinct(),
            importInstructions = emptyList(),
            streamExtractorNames =
                manifest.streamExtractors.ifEmpty {
                    if (ProviderCapability.STREAM_EXTRACTOR in manifest.capabilities) {
                        listOf(manifest.id.value)
                    } else {
                        emptyList()
                    }
                },
        )
        private set

    override suspend fun invoke(operation: ProviderWorkerOperation): ProviderWorkerResult =
        executeInRuntime { lease ->
            dispatchRawOperation(lease, polymorphicKindJson.encodeToString(ProviderWorkerOperation.serializer(), operation))
        }

    override suspend fun importBackup(data: ByteArray): ProviderWorkerResult {
        if (data.size > MAX_IMPORT_BACKUP_BYTES) {
            return ProviderWorkerResult.Failed(
                code = ProviderWorkerFailureCode.RESOURCE_LIMIT,
                message = "Import backup exceeds ${MAX_IMPORT_BACKUP_BYTES}-byte limit",
            )
        }
        val transferId = "import_${Clock.System.now().toEpochMilliseconds()}_${Random.nextInt(100000, 999999)}"
        val sha256 = data.toByteString().sha256().hex()
        val op = ProviderWorkerOperation.ImportBackup(ProviderWorkerBlob(transferId, data.size.toLong(), sha256))
        val opJson = polymorphicKindJson.encodeToString(ProviderWorkerOperation.serializer(), op)
        hostBindings.registerBlob(transferId, data)
        return try {
            executeInRuntime { lease -> dispatchRawOperation(lease, opJson) }
        } finally {
            hostBindings.releaseBlob(transferId)
        }
    }

    private suspend fun executeInRuntime(
        action: suspend (QuickJsRuntimeLease) -> ProviderWorkerResult,
    ): ProviderWorkerResult {
        val key = manifest.id.value
        return try {
            pool.withRuntime(key) { lease ->
                ensureInitialized(lease)
                action(lease)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: QuickJsInterruptedException) {
            logger.w(e) { "Provider execution interrupted / timed out" }
            ProviderWorkerResult.Failed(ProviderWorkerFailureCode.PROVIDER_FAILURE, "Provider execution timed out: ${e.message.orEmpty()}")
        } catch (e: QuickJsException) {
            handleQuickJsException(key, e)
        } catch (e: SerializationException) {
            unexpectedFailure(e)
        } catch (e: IOException) {
            unexpectedFailure(e)
        } catch (e: IllegalStateException) {
            unexpectedFailure(e)
        } catch (e: IllegalArgumentException) {
            unexpectedFailure(e)
        }
    }

    private suspend fun handleQuickJsException(
        key: String,
        e: QuickJsException,
    ): ProviderWorkerResult.Failed =
        if (e.message?.contains("out of memory", ignoreCase = true) == true) {
            logger.e(e) { "Provider exceeded QuickJS memory limit, evicting runtime" }
            try {
                pool.evict(key)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Best-effort eviction after OOM.
            }
            ProviderWorkerResult.Failed(ProviderWorkerFailureCode.RESOURCE_LIMIT, "Provider exceeded memory ceiling: ${e.message.orEmpty()}")
        } else {
            logger.e(e) { "QuickJS evaluation error" }
            ProviderWorkerResult.Failed(ProviderWorkerFailureCode.PROVIDER_FAILURE, "Provider execution error: ${e.message.orEmpty()}")
        }

    private fun unexpectedFailure(e: Throwable): ProviderWorkerResult.Failed {
        logger.e(e) { "Unexpected provider failure" }
        return ProviderWorkerResult.Failed(ProviderWorkerFailureCode.PROVIDER_FAILURE, "Unexpected provider failure: ${e.message.orEmpty()}")
    }

    @kotlin.concurrent.Volatile
    private var hasEvaluatedRuntime: Boolean = false

    override suspend fun dispose() {
        dispatchDisposeHook()
        try {
            pool.evict(manifest.id.value)
        } catch (ce: CancellationException) {
            throw ce
        } catch (ignored: Exception) {
            logger.w(ignored) { "Failed to evict QuickJS runtime for ${manifest.id.value}" }
        }
        runCatching { broker.close() }.onFailure { e ->
            logger.w(e) { "Failed to close broker for ${manifest.id.value}" }
        }
    }

    private suspend fun dispatchDisposeHook() {
        if (!hasEvaluatedRuntime) return
        try {
            pool.withRuntime(manifest.id.value) { lease ->
                val shouldCallDispose = lease.runConfined { qjs -> hasProviderLifecycleHook(qjs, "dispose") }
                if (shouldCallDispose) {
                    dispatchRawOperation(lease, """{"kind":"Dispose"}""")
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ignored: Exception) {
            logger.w(ignored) { "Failed to invoke provider dispose() for ${manifest.id.value}" }
        }
        hasEvaluatedRuntime = false
    }

    private suspend fun ensureInitialized(lease: QuickJsRuntimeLease) {
        var didEval = false
        var shouldCallInit = false
        lease.runConfined { qjs ->
            val isInitialized =
                try {
                    qjs.evaluate<Boolean>("typeof globalThis.__zenith_dispatch === 'function'")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    false
                }
            if (!isInitialized) {
                hostBindings.setup(qjs)
                qjs.evaluate<Any?>("globalThis.__zenith_provider_id = ${json.encodeToString(manifest.id.value)};")
                qjs.evaluate<Any?>("globalThis.__zenith_host_locale = ${json.encodeToString(defaultLocale)};")
                qjs.evaluate<Any?>(code = jsCode, filename = "${manifest.id.value}.bundle.js")
                queryImporterMetadata(qjs)
                shouldCallInit = hasProviderLifecycleHook(qjs, "initialize")
                didEval = true
            }
        }
        if (didEval) {
            hasEvaluatedRuntime = true
            if (shouldCallInit) dispatchInitializeHook(lease)
        }
    }

    private suspend fun hasProviderLifecycleHook(
        qjs: QuickJs,
        hookName: String,
    ): Boolean =
        try {
            qjs.evaluate<Boolean>(
                "Boolean(globalThis.__zenith_provider && typeof globalThis.__zenith_provider.$hookName === 'function' && typeof globalThis.__zenith_dispatch === 'function')",
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            false
        }

    private suspend fun dispatchInitializeHook(lease: QuickJsRuntimeLease) {
        try {
            val initOpJson =
                buildJsonObject {
                    put("kind", JsonPrimitive("Initialize"))
                    put("manifest", json.encodeToJsonElement(PluginManifest.serializer(), manifest))
                }.toString()
            dispatchRawOperation(lease, initOpJson)
        } catch (ce: CancellationException) {
            throw ce
        } catch (ignored: Exception) {
            logger.w(ignored) { "Failed to invoke provider initialize() for ${manifest.id.value}" }
        }
    }

    private suspend fun queryImporterMetadata(qjs: QuickJs) {
        if (ProviderCapability.IMPORT !in manifest.capabilities) return
        val script =
            "(function() { var i = globalThis.__zenith_bookmark_importer; return i ? JSON.stringify({ extensions: i.supportedExtensions || [], instructions: i.instructions || [] }) : null; })()"
        val importerJson =
            try {
                qjs.evaluate<String?>(script)
            } catch (ce: CancellationException) {
                throw ce
            } catch (ignored: Exception) {
                logger.w(ignored) { "Failed to query BookmarkImporter metadata from QuickJS" }
                null
            } ?: return

        runCatching {
            val element = json.parseToJsonElement(importerJson).jsonObject
            val extensions =
                element["extensions"]?.let { exts ->
                    json
                        .decodeFromJsonElement<List<String>>(exts)
                        .map { it.removePrefix(".").trim().lowercase() }
                        .filter { it.isNotBlank() }
                        .distinct()
                }.orEmpty()
            val instructions =
                element["instructions"]?.let { instrs ->
                    json.decodeFromJsonElement<List<ImportInstructionStep>>(instrs)
                }.orEmpty()
            ready =
                ready.copy(
                    importExtensions = extensions.ifEmpty { ready.importExtensions },
                    importInstructions = instructions.ifEmpty { ready.importInstructions },
                )
        }.onFailure { logger.w(it) { "Failed to decode BookmarkImporter metadata: $importerJson" } }
    }

    private suspend fun dispatchRawOperation(
        lease: QuickJsRuntimeLease,
        opJson: String,
    ): ProviderWorkerResult {
        val deferred = CompletableDeferred<String>()
        val callbackId = "${Clock.System.now().toEpochMilliseconds()}_${Random.nextInt(100000, 999999)}"
        val onResultName = "__zenith_res_$callbackId"
        val onErrorName = "__zenith_err_$callbackId"

        lease.runConfined { qjs ->
            qjs.function(onResultName) { args -> deferred.complete(args.firstOrNull()?.toString().orEmpty()) }
            qjs.function(onErrorName) { args ->
                deferred.completeExceptionally(IllegalStateException(args.firstOrNull()?.toString() ?: "Unknown error"))
            }
            val dispatchScript =
                """
                __zenith_dispatch(${Json.encodeToString(kotlinx.serialization.serializer(), opJson)})
                    .then(function(r) { $onResultName(r); })
                    .catch(function(e) { $onErrorName(String(e)); });
                """.trimIndent()
            qjs.evaluate<Any?>(dispatchScript)
        }

        val resultRaw =
            try {
                deferred.await()
            } finally {
                cleanupDispatchCallbacks(lease, onResultName, onErrorName)
            }
        return polymorphicKindJson.decodeFromString(ProviderWorkerResult.serializer(), resultRaw)
    }

    private suspend fun cleanupDispatchCallbacks(
        lease: QuickJsRuntimeLease,
        onResultName: String,
        onErrorName: String,
    ) {
        lease.runConfined { qjs ->
            try {
                qjs.evaluate<Any?>("delete globalThis.$onResultName; delete globalThis.$onErrorName;")
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Best-effort callback cleanup.
            }
        }
    }

    public companion object {
        private const val MAX_IMPORT_BACKUP_BYTES: Int = 16 * 1024 * 1024

        public fun create(
            manifest: PluginManifest,
            jsCode: String,
            pool: QuickJsRuntimePool,
            broker: DefaultProviderWorkerBroker,
            defaultLocale: String = "en",
        ): ZenithProvider {
            val client = QuickJsProviderClient(manifest, jsCode, pool, broker, defaultLocale)
            return ProviderWorkerAdapter(client, manifest)
        }
    }
}

private class QuickJsHostBindings(
    private val manifest: PluginManifest,
    private val broker: DefaultProviderWorkerBroker,
    private val json: Json,
    private val logger: Logger,
    private val defaultLocale: String,
) {
    private val storageMutex = Mutex()
    private val cacheStorage = mutableMapOf<String, Pair<String, Long>>()
    private val blobMutex = Mutex()
    private val activeBlobs = mutableMapOf<String, ByteArray>()

    suspend fun registerBlob(
        transferId: String,
        bytes: ByteArray,
    ) {
        blobMutex.withLock { activeBlobs[transferId] = bytes }
    }

    suspend fun releaseBlob(transferId: String) {
        blobMutex.withLock { activeBlobs.remove(transferId) }
    }

    fun setup(qjs: QuickJs) {
        bindLoggingAndLocale(qjs)
        bindFetch(qjs)
        bindBrokerSettingsAndStreams(qjs)
        bindStorage(qjs)
        bindCache(qjs)
        bindBlobReader(qjs)
    }

    private fun bindBlobReader(qjs: QuickJs) {
        qjs.asyncFunction("__zenith_host_blob_read_chunk") { args ->
            val transferId = args.getOrNull(0)?.toString().orEmpty()
            val offset = args.getOrNull(1)?.toString()?.toIntOrNull() ?: 0
            val limit = (args.getOrNull(2)?.toString()?.toIntOrNull() ?: DEFAULT_BLOB_CHUNK_BYTES)
                .coerceIn(1, MAX_BLOB_CHUNK_BYTES)
            val expectedSha256 = args.getOrNull(3)?.toString()?.takeIf { it.isNotBlank() }
            readBlobChunkJson(transferId, offset, limit, expectedSha256)
        }
    }

    private suspend fun readBlobChunkJson(
        transferId: String,
        offset: Int,
        limit: Int,
        expectedSha256: String?,
    ): String {
        val bytes =
            blobMutex.withLock { activeBlobs[transferId] }
                ?: error("Unknown blob transferId: $transferId")
        require(offset in 0..bytes.size) { "Blob chunk offset out of bounds: $offset" }
        if (offset == 0 && expectedSha256 != null) {
            val actualSha256 = bytes.toByteString().sha256().hex()
            require(actualSha256.equals(expectedSha256, ignoreCase = true)) {
                "Blob sha256 mismatch for transferId=$transferId"
            }
        }
        var end = minOf(bytes.size, offset + limit)
        while (end > offset && end < bytes.size && (bytes[end].toInt() and 0xC0) == 0x80) {
            end--
        }
        val sliceText = if (end > offset) bytes.copyOfRange(offset, end).decodeToString() else ""
        return buildJsonObject {
            put("text", JsonPrimitive(sliceText))
            put("nextOffset", JsonPrimitive(end))
            put("eof", JsonPrimitive(end >= bytes.size))
            put("totalBytes", JsonPrimitive(bytes.size))
        }.toString()
    }

    private fun bindLoggingAndLocale(qjs: QuickJs) {
        qjs.function("__zenith_host_log") { args ->
            val level = args.getOrNull(0)?.toString().orEmpty()
            val message = args.getOrNull(1)?.toString().orEmpty()
            when (level.lowercase()) {
                "debug" -> logger.d { message }
                "warn", "warning" -> logger.w { message }
                "error" -> logger.e { message }
                else -> logger.i { message }
            }
        }
        qjs.function("__zenith_host_t") { args ->
            val key = args.firstOrNull()?.toString().orEmpty()
            val fallback = args.getOrNull(1)?.toString()
            val locale = args.getOrNull(2)?.toString().takeUnless { it.isNullOrBlank() } ?: defaultLocale
            manifest.localizedString(key, locale = locale, fallback = fallback)
        }
    }

    private fun bindFetch(qjs: QuickJs) {
        qjs.asyncFunction("__zenith_host_fetch") { args ->
            val requestJson = args.firstOrNull() as? String ?: error("Missing requestJson in __zenith_host_fetch")
            executeHostFetch(requestJson)
        }
    }

    private suspend fun executeHostFetch(requestJson: String): String {
        val req = json.parseToJsonElement(requestJson).jsonObject
        val url = req["url"]?.jsonPrimitive?.content.orEmpty()
        val method = req["method"]?.jsonPrimitive?.content ?: "GET"
        val headersMap =
            req["headers"]?.jsonObject?.mapValues { (_, v) -> listOf(v.jsonPrimitive.content) }.orEmpty()
        val followRedirects = req["followRedirects"]?.jsonPrimitive?.booleanOrNull ?: true
        val responseType = req["responseType"]?.jsonPrimitive?.contentOrNull ?: "text"
        val timeoutMillis = req["timeoutMillis"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
        val bodyBytes = extractRequestBodyBytes(method, req["body"], req["bodyBase64"])
        if (bodyBytes != null && bodyBytes.size > PROVIDER_WORKER_MAX_HTTP_BODY_BYTES) {
            return jsonError("Request body exceeds limit", 413)
        }
        val blob = bodyBytes?.let { ProviderWorkerBlob("req", it.size.toLong(), it.toByteString().sha256().hex()) }
        val brokerResponse =
            broker.handle(
                ProviderBrokerOperation.HttpRequest(url, method, headersMap, blob, followRedirects, timeoutMillis),
                bodyBytes,
            )
        return formatBrokerFetchResponse(brokerResponse.result, brokerResponse.responseBody, responseType)
    }

    private fun extractRequestBodyBytes(
        method: String,
        bodyElement: kotlinx.serialization.json.JsonElement?,
        bodyBase64Element: kotlinx.serialization.json.JsonElement? = null,
    ): ByteArray? {
        val isBodyless = method.equals("GET", ignoreCase = true) || method.equals("HEAD", ignoreCase = true)
        if (isBodyless) return null
        val base64 =
            bodyBase64Element
                ?.takeUnless { it is JsonNull }
                ?.jsonPrimitive
                ?.contentOrNull
        if (!base64.isNullOrEmpty()) {
            return okio.ByteString.run { base64.decodeBase64()?.toByteArray() }
        }
        if (bodyElement == null || bodyElement is JsonNull) return null
        return bodyElement.jsonPrimitive.contentOrNull?.encodeToByteArray()
    }

    private fun formatBrokerFetchResponse(
        brokerResult: ProviderBrokerResult,
        responseBody: ByteArray?,
        responseType: String = "text",
    ): String =
        when (brokerResult) {
            is ProviderBrokerResult.HttpResponse -> {
                val headersObj = buildJsonObject {
                    brokerResult.headers.forEach { (k, v) -> put(k, JsonPrimitive(v.joinToString(", "))) }
                }
                val setCookies =
                    brokerResult.headers.entries
                        .filter { it.key.equals("set-cookie", ignoreCase = true) }
                        .flatMap { it.value }
                val isBase64 = responseType.equals("base64", ignoreCase = true)
                buildJsonObject {
                    put("statusCode", JsonPrimitive(brokerResult.statusCode))
                    put("headers", headersObj)
                    if (setCookies.isNotEmpty()) {
                        put(
                            "setCookies",
                            kotlinx.serialization.json.buildJsonArray {
                                setCookies.forEach { add(JsonPrimitive(it)) }
                            },
                        )
                    }
                    put("body", JsonPrimitive(if (isBase64) "" else responseBody?.decodeToString().orEmpty()))
                    if (isBase64) {
                        put("bodyBase64", JsonPrimitive(responseBody?.toByteString()?.base64().orEmpty()))
                    }
                }.toString()
            }

            is ProviderBrokerResult.Failed -> formatBrokerFailure(brokerResult)

            is ProviderBrokerResult.Setting,
            is ProviderBrokerResult.Mirror,
            is ProviderBrokerResult.Streams,
            ProviderBrokerResult.UnitResult,
            -> jsonError("Unexpected broker result")
        }

    private fun formatBrokerFailure(brokerResult: ProviderBrokerResult.Failed): String {
        val lastError = broker.lastDomainError.value
        val statusCode =
            if (brokerResult.code == ProviderWorkerFailureCode.RESOURCE_LIMIT) {
                429
            } else if (lastError is DomainError.ProviderAntiBotChallenge) {
                403
            } else {
                500
            }
        val retryAfterSec =
            (lastError as? DomainError.ProviderRateLimited)?.retryAfterMs?.let { ((it + 999) / 1000).toString() }
        val errorHeaders = buildMap {
            put("x-zenith-broker-error", "true")
            put("x-zenith-error-code", brokerResult.code.name)
            if (retryAfterSec != null) put("retry-after", retryAfterSec)
        }
        return jsonError(brokerResult.message, statusCode, errorHeaders, brokerError = true)
    }

    private fun bindBrokerSettingsAndStreams(qjs: QuickJs) {
        qjs.asyncFunction("__zenith_host_get_setting") { args ->
            val key = args.firstOrNull()?.toString().orEmpty()
            val resp = broker.handle(ProviderBrokerOperation.GetSetting(key), null)
            (resp.result as? ProviderBrokerResult.Setting)?.value
        }
        qjs.asyncFunction("__zenith_host_set_setting") { args ->
            val key = args.firstOrNull()?.toString().orEmpty()
            val value = args.getOrNull(1)?.toString()
            broker.handle(ProviderBrokerOperation.SetSetting(key, value), null)
        }
        qjs.asyncFunction("__zenith_host_get_mirror") {
            val resp = broker.handle(ProviderBrokerOperation.GetEffectiveMirror, null)
            (resp.result as? ProviderBrokerResult.Mirror)?.url.orEmpty()
        }
        qjs.asyncFunction("__zenith_host_resolve_stream") { args ->
            val extractorName =
                if (args.size >= 2) args.getOrNull(0)?.toString()?.takeIf { it.isNotBlank() } else null
            val url =
                if (args.size >= 2) args.getOrNull(1)?.toString().orEmpty() else args.getOrNull(0)?.toString().orEmpty()
            val resp =
                broker.handle(
                    ProviderBrokerOperation.ResolveStream(url = url, referer = null, extractorName = extractorName),
                    null,
                )
            json.encodeToString((resp.result as? ProviderBrokerResult.Streams)?.values.orEmpty())
        }
    }

    private fun bindStorage(qjs: QuickJs) {
        qjs.asyncFunction("__zenith_host_storage_get") { args ->
            broker.storageGet(args.firstOrNull()?.toString().orEmpty())
        }
        qjs.asyncFunction("__zenith_host_storage_set") { args ->
            broker.storageSet(args.firstOrNull()?.toString().orEmpty(), args.getOrNull(1)?.toString().orEmpty())
        }
        qjs.asyncFunction("__zenith_host_storage_del") { args ->
            broker.storageDelete(args.firstOrNull()?.toString().orEmpty())
        }
        qjs.asyncFunction("__zenith_host_storage_clear") { broker.storageClear() }
    }

    private fun bindCache(qjs: QuickJs) {
        qjs.asyncFunction("__zenith_host_cache_get") { args ->
            val now = Clock.System.now().toEpochMilliseconds()
            val key = args.firstOrNull()?.toString().orEmpty()
            storageMutex.withLock {
                val entry = cacheStorage[key]
                if (entry != null && entry.second > now) {
                    entry.first
                } else {
                    cacheStorage.remove(key)
                    null
                }
            }
        }
        qjs.asyncFunction("__zenith_host_cache_set") { args ->
            val ttlMs = args.getOrNull(2)?.toString()?.toLongOrNull() ?: 300_000L
            val expire = Clock.System.now().toEpochMilliseconds() + ttlMs
            storageMutex.withLock {
                cacheStorage[args.firstOrNull()?.toString().orEmpty()] =
                args.getOrNull(1)?.toString().orEmpty() to expire
            }
        }
        qjs.asyncFunction("__zenith_host_cache_del") { args ->
            storageMutex.withLock { cacheStorage.remove(args.firstOrNull()?.toString().orEmpty()) }
        }
        qjs.asyncFunction("__zenith_host_cache_clear") { storageMutex.withLock { cacheStorage.clear() } }
    }

    private fun jsonError(
        msg: String,
        code: Int = 500,
        headers: Map<String, String> = emptyMap(),
        brokerError: Boolean = false,
    ): String =
        buildJsonObject {
            put("statusCode", JsonPrimitive(code))
            put("brokerError", JsonPrimitive(brokerError))
            put("headers", buildJsonObject { headers.forEach { (k, v) -> put(k, JsonPrimitive(v)) } })
            put("body", JsonPrimitive(msg))
        }.toString()

    private companion object {
        const val DEFAULT_BLOB_CHUNK_BYTES = 16 * 1024
        const val MAX_BLOB_CHUNK_BYTES = 64 * 1024
    }
}
