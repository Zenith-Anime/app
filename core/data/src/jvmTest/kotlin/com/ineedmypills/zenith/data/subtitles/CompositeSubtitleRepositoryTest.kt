package com.ineedmypills.zenith.data.subtitles

import com.ineedmypills.zenith.data.repository.DefaultProviderRegistry
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.testing.FakePlayerSettingsRepository
import com.ineedmypills.zenith.provider.BaseZenithProvider
import com.ineedmypills.zenith.provider.SubtitleSourceProvider
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderSubtitle
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CompositeSubtitleRepositoryTest {
    private val playerSettingsManager = FakePlayerSettingsRepository()

    private val testDispatchers =
        object : AppDispatchers {
            override val main: CoroutineDispatcher = Dispatchers.Unconfined
            override val io: CoroutineDispatcher = Dispatchers.Unconfined
            override val default: CoroutineDispatcher = Dispatchers.Unconfined
            override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
        }

    private lateinit var fakeLiftProvider: FakeSubtitleProvider
    private lateinit var fakeSubProviderProvider: FakeSubtitleProvider
    private lateinit var providerRegistry: ProviderRegistry
    private lateinit var repository: CompositeSubtitleRepository

    private class FakeSubtitleProvider(
        name: String,
        private val subtitles: List<ProviderSubtitle> = emptyList(),
        var shouldFail: Boolean = false,
        private val downloadUrl: String? = null,
    ) : BaseZenithProvider(),
        SubtitleSourceProvider {
        override val manifest: PluginManifest =
            PluginManifest(
                id = ProviderId(name.lowercase()),
                name = name,
                version = "1.0.0",
                capabilities = setOf(ProviderCapability.SUBTITLES),
            )

        override suspend fun searchSubtitles(
            query: String,
            languages: String,
            episodeNumber: Int?,
            seasonNumber: Int?,
        ): ProviderResult<List<ProviderSubtitle>> {
            if (shouldFail) return ProviderResult.Failure("Fake failure")
            return ProviderResult.Success(subtitles)
        }

        override suspend fun getDownloadLink(fileId: String): ProviderResult<String?> {
            if (shouldFail) return ProviderResult.Failure("Fake failure")
            val matching = subtitles.firstOrNull { it.fileId == fileId }
            return if (matching != null) {
                ProviderResult.Success(matching.directUrl ?: downloadUrl ?: "https://example.com/dl/$fileId")
            } else if (fileId == "99999" && manifest.name == "SubProvider") {
                ProviderResult.Success(downloadUrl ?: "https://example.com/dl/$fileId.srt")
            } else {
                ProviderResult.Success(null)
            }
        }
    }

    @Before
    fun setup() {
        playerSettingsManager.setActiveSubtitleProviders(setOf("Lift", "SubProvider"))
        playerSettingsManager.setSubtitleFallbackOrder(listOf("Lift", "SubProvider"))

        val liftSub =
            ProviderSubtitle(
                fileId = "lift:horimiya_01.vtt",
                language = "ru",
                releaseName = "Lift: Русские",
                directUrl = "https://example.com/subs/horimiya_01.vtt",
                provider = "Lift",
            )
        val openSub =
            ProviderSubtitle(
                fileId = "99999",
                language = "ru",
                releaseName = "SubProvider: Horimiya.Piece.E01",
                directUrl = "https://example.com/dl/99999.srt",
                provider = "SubProvider",
            )

        fakeLiftProvider =
            FakeSubtitleProvider("Lift", listOf(liftSub), downloadUrl = "https://example.com/subs/horimiya_01.vtt")
        fakeSubProviderProvider =
            FakeSubtitleProvider("SubProvider", listOf(openSub), downloadUrl = "https://example.com/dl/99999.srt")

        providerRegistry = DefaultProviderRegistry(listOf(fakeLiftProvider, fakeSubProviderProvider))

        repository =
            CompositeSubtitleRepository(
                providerRegistry = providerRegistry,
                playerSettingsManager = playerSettingsManager,
                appDispatchers = testDispatchers,
            )
    }

    @Test
    fun searchSubtitles_bothProvidersEnabled_ordersByFallbackOrder() =
        runBlocking {
            playerSettingsManager.setActiveSubtitleProviders(setOf("Lift", "SubProvider"))
            playerSettingsManager.setSubtitleFallbackOrder(listOf("Lift", "SubProvider"))

            val results = repository.searchSubtitles("Horimiya: Piece", "ru", 1, 1)

            assertEquals(2, results.size)
            assertEquals("Lift", results[0].provider)
            assertEquals("SubProvider", results[1].provider)
        }

    @Test
    fun searchSubtitles_reorderedFallback_ordersByReorderedFallback() =
        runBlocking {
            playerSettingsManager.setActiveSubtitleProviders(setOf("Lift", "SubProvider"))
            playerSettingsManager.setSubtitleFallbackOrder(listOf("SubProvider", "Lift"))

            val results = repository.searchSubtitles("Horimiya: Piece", "ru", 1, 1)

            assertEquals(2, results.size)
            assertEquals("SubProvider", results[0].provider)
            assertEquals("Lift", results[1].provider)
        }

    @Test
    fun searchSubtitles_oneProviderDisabled_returnsOnlyActive() =
        runBlocking {
            playerSettingsManager.setActiveSubtitleProviders(setOf("Lift"))
            playerSettingsManager.setSubtitleFallbackOrder(listOf("Lift", "SubProvider"))

            val results = repository.searchSubtitles("Horimiya: Piece", "ru", 1, 1)

            assertEquals(1, results.size)
            assertEquals("Lift", results[0].provider)
        }

    @Test
    fun searchSubtitles_providerFails_gracefullyReturnsRemaining() =
        runBlocking {
            playerSettingsManager.setActiveSubtitleProviders(setOf("Lift", "SubProvider"))
            playerSettingsManager.setSubtitleFallbackOrder(listOf("Lift", "SubProvider"))

            fakeLiftProvider.shouldFail = true

            val results = repository.searchSubtitles("Horimiya: Piece", "ru", 1, 1)

            assertEquals(1, results.size)
            assertEquals("SubProvider", results[0].provider)
        }

    @Test
    fun getDownloadLink_liftDirectLinkCached_returnsDirectUrl() =
        runBlocking {
            playerSettingsManager.setActiveSubtitleProviders(setOf("Lift"))
            playerSettingsManager.setSubtitleFallbackOrder(listOf("Lift"))

            val subs = repository.searchSubtitles("Horimiya: Piece", "ru", 1, 1)
            val sub = subs.first()

            val link = repository.getDownloadLink(sub.fileId)

            assertEquals("https://example.com/subs/horimiya_01.vtt", link)
        }

    @Test
    fun getDownloadLink_subProvider_requestsDownload() =
        runBlocking {
            val link = repository.getDownloadLink("99999")

            assertEquals("https://example.com/dl/99999.srt", link)
        }

    @Test
    fun resolveSubtitleTrack_materializesInlineAndDataUriSubtitles() =
        runBlocking {
            val inlineSub =
                com.ineedmypills.zenith.domain.model.ExternalSubtitle(
                    fileId = "inline-1",
                    language = "ru",
                    releaseName = "Inline ASS",
                    inlineContent = "[Script Info]\nTitle: Test",
                    format = "ass",
                )
            val inlinePath = repository.resolveSubtitleTrack(inlineSub)
            assertEquals(true, inlinePath?.endsWith(".ass"))
            val inlineText = okio.FileSystem.SYSTEM.read(inlinePath!!.toPath()) { readUtf8() }
            assertEquals("[Script Info]\nTitle: Test", inlineText)

            val vttPayload = "WEBVTT\n\n00:00:00.000 --> 00:00:01.000\nHi\n"
            val encoded = java.util.Base64
                .getEncoder()
                .encodeToString(vttPayload.encodeToByteArray())
            val dataSub =
                com.ineedmypills.zenith.domain.model.ExternalSubtitle(
                    fileId = "data-1",
                    language = "en",
                    releaseName = "Data VTT",
                    directUrl = "data:text/vtt;base64,$encoded",
                )
            val dataPath = repository.resolveSubtitleTrack(dataSub)
            assertEquals(true, dataPath?.endsWith(".vtt"))
            val dataText = okio.FileSystem.SYSTEM.read(dataPath!!.toPath()) { readUtf8() }
            assertEquals(vttPayload, dataText)
        }
}
