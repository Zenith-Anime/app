package com.ineedmypills.zenith.data.quickjs

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerResult
import com.ineedmypills.zenith.provider.ipc.ProviderWorkerValue
import com.ineedmypills.zenith.provider.model.PACKAGE_FORMAT
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderTestResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class QuickJsProviderIntegrationTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val polymorphicKindJson = Json {
        ignoreUnknownKeys = false
        isLenient = false
        classDiscriminator = "kind"
    }

    @Test
    fun testGoldenManifestFormatV2() {
        val manifestStream = javaClass.getResourceAsStream("/quickjs/manifest_golden.json")
            ?: error("manifest_golden.json not found in test resources")
        val manifestContent = manifestStream.bufferedReader().use { it.readText() }
        val manifest = json.decodeFromString(PluginManifest.serializer(), manifestContent)

        assertEquals(ProviderId("sample-catalog"), manifest.id)
        assertEquals("Sample Catalog", manifest.name)
        assertEquals("1.0.0", manifest.version)
        assertEquals(PACKAGE_FORMAT, manifest.packageFormat)
        assertEquals("1.0.0", manifest.moduleApiVersion)
        assertEquals("index.js", manifest.entrypoint)
        assertTrue(manifest.capabilities.contains(ProviderCapability.CATALOG))
        assertTrue(manifest.capabilities.contains(ProviderCapability.TRACKER))
        assertEquals("Тестовый каталог", manifest.i18n["ru"]?.name)
    }

    @Test
    fun testProviderExecutionWithHostBrokerAndInBundleCheerio() =
        runTest {
            val dispatcher = Dispatchers.Default.limitedParallelism(1)
            val quickJs = QuickJs.create(dispatcher)

            try {
                // Enforce 64 MiB memory limit and 10s evaluation timeout
                quickJs.memoryLimit = 64L * 1024L * 1024L
                quickJs.evaluationTimeoutMillis = 10_000L

                // Load bundle containing @zenith/sdk/provider, @zenith/sdk/dom (Cheerio), and dispatcher
                val bundleStream = javaClass.getResourceAsStream("/quickjs/sample-provider.bundle.js")
                    ?: error("sample-provider.bundle.js not found in test resources")
                val bundleCode = bundleStream.bufferedReader().use { it.readText() }

                // Bind Host Broker fetch simulating Zenith Ktor client with host allowlist
                quickJs.asyncFunction("__zenith_host_fetch") { args ->
                    val requestJson = args.firstOrNull() as? String
                        ?: error("Missing requestJson in __zenith_host_fetch")
                    val req = json.parseToJsonElement(requestJson).jsonObject
                    val url = req["url"]?.jsonPrimitive?.content.orEmpty()

                    // Host allowlist check: only allow api.example.com
                    val host = url.substringAfter("://").substringBefore("/")
                    if (host != "api.example.com") {
                        """{"statusCode": 403, "body": "Forbidden by host allowlist"}"""
                    } else {
                        val syntheticHtml =
                            """
                            <div class="results">
                                <div class="item" data-id="101">
                                    <span class="title">Frieren: Beyond Journey's End</span>
                                </div>
                            </div>
                            """.trimIndent()
                        """{"statusCode": 200, "headers": {"content-type": "text/html"}, "body": ${Json.encodeToString(kotlinx.serialization.serializer(), syntheticHtml)}}"""
                    }
                }

                // Evaluate provider bundle
                quickJs.evaluate<Unit>(bundleCode)

                // 1. Test "Test" operation
                val testOp = """{"kind": "Test"}"""
                val testResultRaw = dispatchOperation(quickJs, testOp)
                val testRes = json.parseToJsonElement(testResultRaw).jsonObject
                assertEquals("Success", testRes["kind"]?.jsonPrimitive?.content)
                val testVal = testRes["value"]?.jsonObject
                assertEquals("Test", testVal?.get("kind")?.jsonPrimitive?.content)
                val testInner = testVal?.get("result")?.jsonObject
                assertEquals("Success", testInner?.get("kind")?.jsonPrimitive?.content)
                assertEquals("QuickJS Pilot Provider is operational", testInner?.get("message")?.jsonPrimitive?.content)

                // Polymorphic deserialization check
                val parsedResult =
                    polymorphicKindJson.decodeFromString(ProviderWorkerResult.serializer(), testResultRaw)
                val successResult = assertIs<ProviderWorkerResult.Success>(parsedResult)
                val testValue = assertIs<ProviderWorkerValue.Test>(successResult.value)
                val testResult = assertIs<ProviderTestResult.Success>(testValue.result)
                assertEquals("QuickJS Pilot Provider is operational", testResult.message)

                // 2. Test "CatalogSearch" operation: exercises host broker fetch + in-bundle Cheerio DOM parsing
                val searchOp = """{"kind": "CatalogSearch", "query": "Frieren", "page": 1, "pageSize": 20}"""
                val searchResultRaw = dispatchOperation(quickJs, searchOp)
                val searchRes = json.parseToJsonElement(searchResultRaw).jsonObject

                assertEquals("Success", searchRes["kind"]?.jsonPrimitive?.content)
                val searchVal = searchRes["value"]?.jsonObject
                assertEquals("CatalogSearch", searchVal?.get("kind")?.jsonPrimitive?.content)

                val resultObj = searchVal?.get("result")?.jsonObject
                assertNotNull(resultObj)
                assertFalse(resultObj["hasNextPage"]?.jsonPrimitive?.content?.toBoolean() ?: true)

                val items = resultObj["items"]
                assertNotNull(items)
                assertTrue(items.toString().contains("Frieren: Beyond Journey's End"))
                assertTrue(items.toString().contains("101"))
                assertTrue(items.toString().contains("9.14"))

                // 3. Test "ResolveEpisode" operation
                val resolveOp = """{"kind": "ResolveEpisode", "episode": {"url": "https://stream.example.com/frieren/ep1.m3u8"}}"""
                val resolveResultRaw = dispatchOperation(quickJs, resolveOp)
                val resolveRes = json.parseToJsonElement(resolveResultRaw).jsonObject
                assertEquals("Success", resolveRes["kind"]?.jsonPrimitive?.content)
                val resolveStreams = resolveRes["value"]?.jsonObject?.get("result")?.toString().orEmpty()
                assertTrue(resolveStreams.contains("https://stream.example.com/frieren/ep1.m3u8"))
                assertTrue(resolveStreams.contains("1080p"))

                // 4. Test "TorrentSearch" operation
                val torrentOp = """{"kind": "TorrentSearch", "mediaRef": {"id": "101", "title": "Frieren"}}"""
                val torrentResultRaw = dispatchOperation(quickJs, torrentOp)
                val torrentRes = json.parseToJsonElement(torrentResultRaw).jsonObject
                assertEquals("Success", torrentRes["kind"]?.jsonPrimitive?.content)
                val torrents = torrentRes["value"]?.jsonObject?.get("result")?.toString().orEmpty()
                assertTrue(torrents.contains("Frieren [1080p Web-DL]"))
                assertTrue(torrents.contains("magnet:?xt=urn:btih:0123456789abcdef"))

                // 5. Test "SkipTimes" operation
                val skipOp = """{"kind": "SkipTimes", "mediaRef": {"id": "101", "title": "Frieren"}, "episodeNumber": 1}"""
                val skipResultRaw = dispatchOperation(quickJs, skipOp)
                val skipRes = json.parseToJsonElement(skipResultRaw).jsonObject
                assertEquals("Success", skipRes["kind"]?.jsonPrimitive?.content)
                val skipIntervals = skipRes["value"]?.jsonObject?.get("result")?.toString().orEmpty()
                assertTrue(skipIntervals.contains("op"))
                assertTrue(skipIntervals.contains("90"))
                assertTrue(skipIntervals.contains("180"))

                // 6. Test graceful failure handling on unsupported or invalid operation
                val invalidOp = """{"kind": "UnsupportedSpecialOp"}"""
                val invalidResultRaw = dispatchOperation(quickJs, invalidOp)
                val invalidRes = json.parseToJsonElement(invalidResultRaw).jsonObject
                assertEquals("Failed", invalidRes["kind"]?.jsonPrimitive?.content)
                assertEquals("PROVIDER_FAILURE", invalidRes["code"]?.jsonPrimitive?.content)
                assertTrue(invalidRes["message"]?.jsonPrimitive?.content?.contains("Unsupported operation type") == true)

                // Verify QuickJS heap remained safely under the 64 MiB ceiling
                val memUsage = quickJs.memoryUsage
                assertTrue(memUsage.memoryUsedSize < 64L * 1024L * 1024L)
            } finally {
                quickJs.close()
                assertTrue(quickJs.isClosed)
            }
        }

    @Test
    fun testCrossLanguageStrictContractAllOperations() =
        runTest {
            val dispatcher = Dispatchers.Default.limitedParallelism(1)
            val quickJs = QuickJs.create(dispatcher)
            val strictJson = Json {
                ignoreUnknownKeys = false
                isLenient = false
                classDiscriminator = "kind"
            }
            try {
                val bundleStream = javaClass.getResourceAsStream("/quickjs/sample-provider.bundle.js")
                    ?: error("sample-provider.bundle.js not found in test resources")
                val bundleCode = bundleStream.bufferedReader().use { it.readText() }
                quickJs.asyncFunction("__zenith_host_fetch") {
                    """{"statusCode":200,"headers":{"content-type":"text/html"},"body":"<div class=\"item\" data-id=\"1\"><span class=\"title\">Frieren</span></div>"}"""
                }
                quickJs.evaluate<Unit>(bundleCode)

                val operations =
                    listOf(
                        """{"kind":"Initialize"}""",
                        """{"kind":"Test"}""",
                        """{"kind":"ProbeStatus"}""",
                        """{"kind":"ExecuteAction","actionId":"ping"}""",
                        """{"kind":"OAuthCallback","params":{"code":"abc"}}""",
                        """{"kind":"CatalogSearch","query":"Frieren","page":1,"pageSize":10}""",
                        """{"kind":"CatalogFilters"}""",
                        """{"kind":"CatalogContentPolicy"}""",
                        """{"kind":"CatalogDetails","mediaRef":{"id":"1","title":"Frieren"}}""",
                        """{"kind":"CatalogHomeSections"}""",
                        """{"kind":"CatalogRelated","mediaRef":{"id":"1","title":"Frieren"}}""",
                        """{"kind":"CatalogCharacter","id":"frieren-slug"}""",
                        """{"kind":"CatalogPerson","id":"tanezaki-slug"}""",
                        """{"kind":"CatalogManga","id":"frieren-manga-slug"}""",
                        """{"kind":"MediaSources","mediaRef":{"id":"1","title":"Frieren"}}""",
                        """{"kind":"ResolveEpisode","episode":{"number":1,"url":"https://stream.example.com/1.m3u8"}}""",
                        """{"kind":"TorrentSearch","mediaRef":{"id":"1","title":"Frieren"}}""",
                        """{"kind":"SubtitleSearch","query":"Frieren","languages":"ru,en"}""",
                        """{"kind":"SubtitleDownloadLink","fileId":"sub-1"}""",
                        """{"kind":"SkipTimes","mediaRef":{"id":"1"},"episodeNumber":1}""",
                        """{"kind":"Poster","mediaRef":{"id":"1"}}""",
                        """{"kind":"StreamCanExtract","extractorName":"sample","url":"https://embed.example.com/1"}""",
                        """{"kind":"StreamExtract","extractorName":"sample","url":"https://embed.example.com/1"}""",
                        """{"kind":"ResolveTranslations","rawNames":["AniLibria"]}""",
                        """{"kind":"EpisodeWatched","mediaRef":{"id":"1"},"episode":1}""",
                        """{"kind":"SyncStatus","mediaRef":{"id":"1"},"status":"WATCHING"}""",
                        """{"kind":"GetUserMediaStatus","mediaRef":{"id":"1"}}""",
                        """{"kind":"UpdateUserMediaEntry","mediaRef":{"id":"1"},"entry":{"status":"COMPLETED","progress":28,"score":10}}""",
                        """{"kind":"PullUserLibrary","status":"WATCHING","page":1}""",
                        """{"kind":"ImportPreview","sampleLines":["title,progress","Frieren,5"]}""",
                        """{"kind":"ImportReadBatch","lines":["title,progress","Frieren,5"]}""",
                        """{"kind":"Dispose"}""",
                    )

                for (opJson in operations) {
                    val raw = dispatchOperation(quickJs, opJson)
                    val decoded = strictJson.decodeFromString(ProviderWorkerResult.serializer(), raw)
                    assertIs<ProviderWorkerResult.Success>(decoded, "Expected Success for $opJson, got: $raw")
                }

                val failedRaw = dispatchOperation(quickJs, """{"kind":"UnknownOperationXYZ"}""")
                val failedDecoded = strictJson.decodeFromString(ProviderWorkerResult.serializer(), failedRaw)
                assertIs<ProviderWorkerResult.Failed>(failedDecoded)
            } finally {
                quickJs.close()
            }
        }

    private suspend fun dispatchOperation(
        quickJs: QuickJs,
        opJson: String
    ): String {
        val deferred = CompletableDeferred<String>()
        quickJs.function("__zenith_on_result") { args ->
            deferred.complete(args.firstOrNull()?.toString().orEmpty())
        }
        quickJs.function("__zenith_on_error") { args ->
            deferred.completeExceptionally(RuntimeException(args.firstOrNull()?.toString() ?: "Unknown error"))
        }

        val code =
            """
            __zenith_dispatch(${Json.encodeToString(kotlinx.serialization.serializer(), opJson)})
                .then(r => __zenith_on_result(r))
                .catch(e => __zenith_on_error(String(e)));
            """.trimIndent()

        quickJs.evaluate<Any?>(code)
        return deferred.await()
    }
}
