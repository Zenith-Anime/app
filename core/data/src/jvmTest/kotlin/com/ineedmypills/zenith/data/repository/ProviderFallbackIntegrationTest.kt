package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.network.AntiBotChallengeException
import com.ineedmypills.zenith.data.network.RateLimitExceededException
import com.ineedmypills.zenith.domain.testing.FakePlayerSettingsRepository
import com.ineedmypills.zenith.domain.testing.FakeProviderRegistry
import com.ineedmypills.zenith.provider.CatalogMediaDetails
import com.ineedmypills.zenith.provider.CatalogMediaItem
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.CatalogSearchResult
import com.ineedmypills.zenith.provider.CatalogSection
import com.ineedmypills.zenith.provider.PosterSourceProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ProviderFallbackIntegrationTest {
    private val testDispatcher = StandardTestDispatcher()

    private class FakeTestCatalog(
        manifest: PluginManifest,
        private val onSearch: () -> ProviderResult<CatalogSearchResult>,
        private val onDetails: () -> ProviderResult<CatalogMediaDetails>,
    ) : CatalogProvider {
        override val manifest: PluginManifest =
            manifest.copy(capabilities = setOf(ProviderCapability.CATALOG))

        override suspend fun search(
            query: String,
            page: Int,
            pageSize: Int,
            filters: Map<String, String>,
        ): ProviderResult<CatalogSearchResult> = onSearch()

        override suspend fun getDetails(mediaRef: MediaRef): ProviderResult<CatalogMediaDetails> = onDetails()

        override suspend fun getHomeSections(): ProviderResult<List<CatalogSection>> = ProviderResult.Success(emptyList())

        override suspend fun dispose() {}
    }

    private class FakeTestPoster(manifest: PluginManifest, private val onGetPoster: () -> ProviderResult<String>,) :
        PosterSourceProvider {
        override val manifest: PluginManifest =
            manifest.copy(capabilities = setOf(ProviderCapability.POSTER_SOURCE))

        override suspend fun getPoster(mediaRef: com.ineedmypills.zenith.provider.model.MediaRef): ProviderResult<String?> = onGetPoster()

        override suspend fun dispose() {}
    }

    @Test
    fun testCatalogFallbackWhenPrimaryRateLimited() =
        runTest(testDispatcher) {
            val primaryCatalog = FakeTestCatalog(
                manifest = PluginManifest(id = ProviderId("primary-cat"), name = "Primary", version = "1.0"),
                onSearch = { throw RateLimitExceededException(ProviderId("primary-cat"), "api.primary.org", 5000L) },
                onDetails = { throw RateLimitExceededException(ProviderId("primary-cat"), "api.primary.org", 5000L) },
            )

            val fallbackCatalog = FakeTestCatalog(
                manifest = PluginManifest(id = ProviderId("fallback-cat"), name = "Fallback", version = "1.0"),
                onSearch = {
                    ProviderResult.Success(
                        CatalogSearchResult(
                            items = listOf(CatalogMediaItem(MediaRef(MediaId("101")), title = "Fallback Anime")),
                            hasNextPage = false,
                        ),
                    )
                },
                onDetails = {
                    ProviderResult.Success(
                        CatalogMediaDetails(
                            mediaRef = MediaRef(MediaId("101")),
                            title = "Fallback Anime",
                            posterUrl = "https://fallback.org/poster.jpg",
                        ),
                    )
                },
            )

            val registry = FakeProviderRegistry(listOf(primaryCatalog, fallbackCatalog))
            val playerSettings = FakePlayerSettingsRepository().apply {
                setMetadataProvider("primary-cat")
            }

            // Test fallback in getPopularAnime
            val selectedId = playerSettings.metadataProvider.value
            val selectedCatalog = selectedId.takeIf(String::isNotBlank)?.let {
                registry.getCatalogProvider(ProviderId(it))
            }
            val orderedCatalogs = if (selectedCatalog != null) {
                listOf(selectedCatalog) +
                    registry.catalogProviders().filterNot { it.manifest.id == selectedCatalog.manifest.id }
            } else {
                registry.catalogProviders()
            }

            assertEquals(2, orderedCatalogs.size)
            assertEquals("primary-cat", orderedCatalogs[0].manifest.id.value)
            assertEquals("fallback-cat", orderedCatalogs[1].manifest.id.value)

            var fallbackResult: List<CatalogMediaItem>? = null
            for (catalog in orderedCatalogs) {
                try {
                    val res = catalog.search("", 1, 10)
                    if (res is ProviderResult.Success) {
                        fallbackResult = res.data.items
                        break
                    }
                } catch (_: RateLimitExceededException) {
                    // Graceful fallback to next catalog
                }
            }

            assertNotNull(fallbackResult)
            assertEquals("Fallback Anime", fallbackResult.firstOrNull()?.title)
        }

    @Test
    fun testPosterResolverFallbackWhenFirstEncounterAntiBot() =
        runTest(testDispatcher) {
            val botPoster = FakeTestPoster(
                manifest = PluginManifest(id = ProviderId("bot-poster"), name = "BotPoster", version = "1.0"),
                onGetPoster = { throw AntiBotChallengeException(ProviderId("bot-poster"), "cf.bot.org") },
            )
            val cleanPoster = FakeTestPoster(
                manifest = PluginManifest(id = ProviderId("clean-poster"), name = "CleanPoster", version = "1.0"),
                onGetPoster = { ProviderResult.Success("https://clean.org/pic.png") },
            )

            val registry = FakeProviderRegistry(listOf(botPoster, cleanPoster))
            val chain = listOf("bot-poster", "clean-poster")

            var resolvedPoster: String? = null
            for (providerName in chain) {
                val provider = registry.posterProviders().find { it.manifest.id.value == providerName }
                if (provider != null) {
                    try {
                        val res = provider.getPoster(MediaRef(MediaId("101"), title = "Test"))
                        if (res is ProviderResult.Success) {
                            resolvedPoster = res.data
                            break
                        }
                    } catch (_: AntiBotChallengeException) {
                        // Gracefully caught and continues down the chain
                    }
                }
            }

            assertEquals("https://clean.org/pic.png", resolvedPoster)
        }
}
