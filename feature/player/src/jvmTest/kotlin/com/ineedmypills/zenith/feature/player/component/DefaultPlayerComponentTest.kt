@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.ineedmypills.zenith.feature.player.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.ineedmypills.zenith.domain.model.CanonicalAnimeFixtures
import com.ineedmypills.zenith.domain.model.EpisodeSource
import com.ineedmypills.zenith.domain.model.ResolutionResult
import com.ineedmypills.zenith.domain.model.SourceFetchResult
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.testing.FakeAnimeRepository
import com.ineedmypills.zenith.domain.testing.FakeAnimeSkipManager
import com.ineedmypills.zenith.domain.testing.FakeAuthRepository
import com.ineedmypills.zenith.domain.testing.FakeDownloadRepository
import com.ineedmypills.zenith.domain.testing.FakePlayerSettingsRepository
import com.ineedmypills.zenith.domain.testing.FakeResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.domain.testing.FakeTorrentClient
import com.ineedmypills.zenith.domain.usecase.player.GroupSourcesUseCase
import com.ineedmypills.zenith.feature.player.player.FakeZenithPlayer
import com.ineedmypills.zenith.feature.player.session.NoopPlatformMediaSession
import com.ineedmypills.zenith.feature.player.store.PlayerStore
import com.ineedmypills.zenith.feature.player.store.PlayerStoreDependencies
import com.ineedmypills.zenith.feature.player.store.PlayerStoreFactory
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DefaultPlayerComponentTest {
    private val testDispatcher = StandardTestDispatcher()
    private val testAppDispatchers =
        object : AppDispatchers {
            override val main: CoroutineDispatcher = testDispatcher
            override val io: CoroutineDispatcher = testDispatcher
            override val default: CoroutineDispatcher = testDispatcher
            override val unconfined: CoroutineDispatcher = testDispatcher
        }

    private lateinit var animeRepository: FakeAnimeRepository
    private lateinit var authRepository: FakeAuthRepository
    private lateinit var playerSettingsRepository: FakePlayerSettingsRepository
    private lateinit var torrentClient: FakeTorrentClient
    private lateinit var animeSkipManager: FakeAnimeSkipManager
    private lateinit var downloadRepository: FakeDownloadRepository
    private lateinit var resolveEpisodeUrlUseCase: FakeResolveEpisodeUrlUseCase
    private lateinit var storeFactory: PlayerStoreFactory
    private lateinit var fakePlayer: FakeZenithPlayer
    private lateinit var lifecycle: LifecycleRegistry

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        lifecycle = LifecycleRegistry()
        animeRepository = FakeAnimeRepository()
        authRepository = FakeAuthRepository()
        playerSettingsRepository = FakePlayerSettingsRepository()
        torrentClient = FakeTorrentClient()
        animeSkipManager = FakeAnimeSkipManager()
        downloadRepository = FakeDownloadRepository()
        resolveEpisodeUrlUseCase = FakeResolveEpisodeUrlUseCase()
        fakePlayer = FakeZenithPlayer()

        storeFactory =
            PlayerStoreFactory(
                storeFactory = DefaultStoreFactory(),
                dependencies =
                    PlayerStoreDependencies(
                        repository = animeRepository,
                        authManager = authRepository,
                        playerSettingsManager = playerSettingsRepository,
                        torrentEngine = torrentClient,
                        groupSourcesUseCase = GroupSourcesUseCase(playerSettingsRepository, testAppDispatchers),
                        resolveEpisodeUrlUseCase = resolveEpisodeUrlUseCase,
                        animeSkipManager = animeSkipManager,
                        downloadRepository = downloadRepository,
                        appDispatchers = testAppDispatchers,
                    ),
            )
    }

    @AfterTest
    fun tearDown() {
        lifecycle.destroy()
        Dispatchers.resetMain()
    }

    private fun createComponent(): DefaultPlayerComponent {
        lifecycle.resume()
        return DefaultPlayerComponent(
            componentContext = DefaultComponentContext(lifecycle = lifecycle),
            storeFactory = storeFactory,
            playerSettingsManager = playerSettingsRepository,
            player = fakePlayer,
            appDispatchers = testAppDispatchers,
            platformMediaSession = NoopPlatformMediaSession,
        )
    }

    @Test
    fun `component initialisation synchronises initial settings to player`() {
        playerSettingsRepository.setSubtitleFontScale(1.3f)
        playerSettingsRepository.setSubtitleDelay(0.5)

        val component = createComponent()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1.3f, fakePlayer.subtitleScale.value)
        assertEquals(0.5, fakePlayer.subtitleDelay.value)
        assertEquals(component.playerSettingsManager, playerSettingsRepository)
        assertEquals(component.player, fakePlayer)
    }

    @Test
    fun `component forwards intents to store and reflects updated models`() {
        val anime = CanonicalAnimeFixtures.BOCCHI
        animeRepository.sourcesResult =
            SourceFetchResult(
                sources =
                    listOf(
                        VideoSource(
                            name = "ProviderC",
                            translationName = "ProviderC",
                            translationType = TranslationType.DUB,
                            providerId = ProviderId("provider_c"),
                            episodes = listOf(EpisodeSource(number = 1, url = "https://example.com/ep1")),
                        ),
                    ),
                hasFailures = false,
            )
        resolveEpisodeUrlUseCase.result =
            ResolutionResult.Success(
                url = "https://cdn.example.com/bocchi-ep1.mp4",
                qualities = mapOf("1080p" to "https://cdn.example.com/bocchi-ep1.mp4"),
                resolution = "1080p",
            )

        val component = createComponent()
        testDispatcher.scheduler.advanceUntilIdle()

        component.onIntent(
            PlayerStore.Intent.LoadSources(
                animeId = anime.id,
                animeName = anime.name,
                russianName = anime.russian,
                initialEpisode = 1,
            ),
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(anime.id, component.models.value.animeId)
        assertEquals(1, component.models.value.currentEpisodeNumber)
        assertEquals("https://cdn.example.com/bocchi-ep1.mp4", component.models.value.resolvedUrl)
        assertFalse(component.models.value.isLoading)
        assertNull(component.models.value.error)
    }

    @Test
    fun `component dismiss error intent updates store state`() {
        val component = createComponent()
        testDispatcher.scheduler.advanceUntilIdle()

        component.onIntent(PlayerStore.Intent.OnError("Network error"))
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("Network error", component.models.value.error)

        component.onIntent(PlayerStore.Intent.DismissError)
        testDispatcher.scheduler.advanceUntilIdle()
        assertNull(component.models.value.error)
    }

    @Test
    fun `live settings changes reactively propagate to player`() {
        createComponent()
        testDispatcher.scheduler.advanceUntilIdle()

        playerSettingsRepository.setSubtitleFontScale(1.8f)
        playerSettingsRepository.setSubtitleDelay(1.2)
        playerSettingsRepository.setKrigBilateralEnabled(true)
        playerSettingsRepository.setMpvHighQualityScaling(true)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1.8f, fakePlayer.subtitleScale.value)
        assertEquals(1.2, fakePlayer.subtitleDelay.value)
        assertEquals(Triple(false, false, false), fakePlayer.lastPostFilters)
        assertEquals(true, fakePlayer.lastHqScaling)
    }

    @Test
    fun `interpolation settings changes reactively propagate to player`() {
        createComponent()
        testDispatcher.scheduler.advanceUntilIdle()

        playerSettingsRepository.setInterpolationEngine(com.ineedmypills.zenith.domain.model.InterpolationEngine.MPV_TEMPORAL)
        val config = com.ineedmypills.zenith.domain.model.MpvTemporalConfig(
            tscale = com.ineedmypills.zenith.domain.model.MpvTemporalTscale.SPHINX,
            tscaleClamp = true,
            tscaleAntiring = 0.8f,
        )
        playerSettingsRepository.setMpvTemporalConfig(config)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(com.ineedmypills.zenith.domain.model.InterpolationEngine.MPV_TEMPORAL, fakePlayer.lastInterpolationEngine)
        assertEquals(config, fakePlayer.lastMpvTemporalConfig)
    }
}
