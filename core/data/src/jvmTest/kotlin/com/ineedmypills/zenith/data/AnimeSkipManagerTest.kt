package com.ineedmypills.zenith.data

import com.ineedmypills.zenith.data.repository.DefaultProviderRegistry
import com.ineedmypills.zenith.domain.model.AniSkipResult
import com.ineedmypills.zenith.domain.testing.FakePlayerSettingsRepository
import com.ineedmypills.zenith.provider.SkipTimingsProvider
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.SkipInterval
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AnimeSkipManagerTest {
    private lateinit var playerSettingsManager: FakePlayerSettingsRepository

    @Before
    fun setup() {
        playerSettingsManager = FakePlayerSettingsRepository()
    }

    @Test
    fun getSkipTimes_registeredProviderReturnsSkips_mapsCorrectly() =
        runTest {
            val fakeSkipProvider =
                object : SkipTimingsProvider {
                    override val manifest =
                        PluginManifest(
                            id = ProviderId("skip_provider_a"),
                            name = "SkipProviderA",
                            version = "1.0",
                            capabilities = setOf(ProviderCapability.SKIP_TIMINGS),
                        )

                    override suspend fun getSkipTimes(
                        mediaRef: com.ineedmypills.zenith.provider.model.MediaRef,
                        episodeNumber: Int,
                        episodeLength: Double?,
                        translationName: String?
                    ): ProviderResult<List<SkipInterval>> =
                        ProviderResult.Success(
                            listOf(
                                SkipInterval(
                                    startTime = 10.0,
                                    endTime = 95.0,
                                    skipType = "op",
                                    episodeLength = 1440.0,
                                ),
                            ),
                        )

                    override suspend fun dispose() {}
                }

            val registry = DefaultProviderRegistry(listOf(fakeSkipProvider))
                .also {
                    playerSettingsManager.setActiveSkipProviders(setOf("skip_provider_a"))
                    playerSettingsManager.setSkipFallbackOrder(listOf("skip_provider_a"))
                }
            val manager = AnimeSkipManager(playerSettingsManager, registry)

            val results = manager.getSkipTimes(malId = 54856, episodeNumber = 1)

            assertEquals(1, results.size)
            assertEquals(10.0, results[0].interval?.startTime ?: 0.0, 0.001)
            assertEquals(95.0, results[0].interval?.endTime ?: 0.0, 0.001)
            assertEquals("op", results[0].skipType)
        }

    @Test
    fun getSkipTimes_firstProviderEmpty_fallsBackToSecondProvider() =
        runTest {
            val emptyProvider =
                object : SkipTimingsProvider {
                    override val manifest =
                        PluginManifest(
                            id = ProviderId("skip_provider_a"),
                            name = "SkipProviderA",
                            version = "1.0",
                            capabilities = setOf(ProviderCapability.SKIP_TIMINGS),
                        )

                    override suspend fun getSkipTimes(
                        mediaRef: com.ineedmypills.zenith.provider.model.MediaRef,
                        episodeNumber: Int,
                        episodeLength: Double?,
                        translationName: String?
                    ): ProviderResult<List<SkipInterval>> = ProviderResult.Success(emptyList())

                    override suspend fun dispose() {}
                }

            val fallbackProvider =
                object : SkipTimingsProvider {
                    override val manifest =
                        PluginManifest(
                            id = ProviderId("skip_provider_c"),
                            name = "SkipProviderC",
                            version = "1.0",
                            capabilities = setOf(ProviderCapability.SKIP_TIMINGS),
                        )

                    override suspend fun getSkipTimes(
                        mediaRef: com.ineedmypills.zenith.provider.model.MediaRef,
                        episodeNumber: Int,
                        episodeLength: Double?,
                        translationName: String?
                    ): ProviderResult<List<SkipInterval>> =
                        ProviderResult.Success(
                            listOf(
                                SkipInterval(
                                    startTime = 1200.0,
                                    endTime = 1290.0,
                                    skipType = "ed",
                                    episodeLength = 1440.0,
                                ),
                            ),
                        )

                    override suspend fun dispose() {}
                }

            playerSettingsManager.setActiveSkipProviders(setOf("skip_provider_a", "skip_provider_c"))
            playerSettingsManager.setSkipFallbackOrder(listOf("skip_provider_a", "skip_provider_c"))
            val registry = DefaultProviderRegistry(listOf(emptyProvider, fallbackProvider))
            val manager = AnimeSkipManager(playerSettingsManager, registry)

            val results = manager.getSkipTimes(malId = 54856, episodeNumber = 1)

            assertEquals(1, results.size)
            assertEquals(1200.0, results[0].interval?.startTime ?: 0.0, 0.001)
            assertEquals(1290.0, results[0].interval?.endTime ?: 0.0, 0.001)
            assertEquals("ed", results[0].skipType)
        }

    @Test
    fun getSkipTimes_withoutConfiguredProviders_doesNotInvokeRegisteredProviders() =
        runTest {
            var providerCalled = false
            val provider =
                object : SkipTimingsProvider {
                    override val manifest =
                        PluginManifest(
                            id = ProviderId("skip_provider_a"),
                            name = "SkipProviderA",
                            version = "0.1.0",
                            capabilities = setOf(ProviderCapability.SKIP_TIMINGS),
                        )

                    override suspend fun getSkipTimes(
                        mediaRef: com.ineedmypills.zenith.provider.model.MediaRef,
                        episodeNumber: Int,
                        episodeLength: Double?,
                        translationName: String?,
                    ): ProviderResult<List<SkipInterval>> {
                        providerCalled = true
                        return ProviderResult.Success(emptyList())
                    }

                    override suspend fun dispose() {}
                }
            val manager = AnimeSkipManager(playerSettingsManager, DefaultProviderRegistry(listOf(provider)))

            val results = manager.getSkipTimes(malId = 54856, episodeNumber = 1)

            assertEquals(emptyList<AniSkipResult>(), results)
            assertEquals(false, providerCalled)
        }
}
