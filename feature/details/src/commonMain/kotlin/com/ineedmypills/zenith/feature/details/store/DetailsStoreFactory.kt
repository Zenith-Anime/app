package com.ineedmypills.zenith.feature.details.store

import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.RelatedAnime
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.AuthRepository
import com.ineedmypills.zenith.domain.repository.BookmarkRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.usecase.anime.FullDetailsResult
import com.ineedmypills.zenith.domain.usecase.anime.GetAnimeFullDetailsUseCase
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.ui.theme.PaletteCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import java.io.IOException

public data class DetailsStoreFactoryDeps
    @Inject
    constructor(
        val getAnimeFullDetailsUseCase: GetAnimeFullDetailsUseCase,
        val bookmarkRepository: BookmarkRepository,
        val providerRegistry: com.ineedmypills.zenith.domain.repository.ProviderRegistry? = null,
        val animeRepository: AnimeRepository? = null,
    )

public class DetailsStoreFactory
    @Inject
    constructor(
        private val storeFactory: StoreFactory,
        private val deps: DetailsStoreFactoryDeps,
        private val authRepository: AuthRepository,
        private val playerSettings: PlayerSettingsRepository,
        public val paletteCache: PaletteCache,
        private val appDispatchers: AppDispatchers,
    ) {
        public fun create(): DetailsStore =
            object :
                DetailsStore,
                Store<DetailsStore.Intent, DetailsStore.State, DetailsStore.Label> by storeFactory.create(
                    name = "DetailsStore",
                    initialState = DetailsStore.State(),
                    bootstrapper = SimpleBootstrapper(Unit),
                    executorFactory = ::ExecutorImpl,
                    reducer = DetailsReducer,
                ) {}

        private inner class ExecutorImpl :
            CoroutineExecutor<DetailsStore.Intent, Unit, DetailsStore.State, DetailsMessage, DetailsStore.Label>(
                mainContext = appDispatchers.main,
            ) {
            private var observeBookmarkJob: Job? = null
            private var observeSettingsJob: Job? = null
            private var observePlaybackModeJob: Job? = null
            private var loadDetailsJob: Job? = null
            private var loadTorrentsJob: Job? = null

            override fun executeAction(action: Unit) {
                deps.providerRegistry?.let { registry ->
                    scope.launch {
                        combine(registry.providers, playerSettings.playbackMode) { providers, mode ->
                            hasRequiredVideoCapability(providers, mode)
                        }.collect { hasVideo ->
                            dispatch(DetailsMessage.SetHasVideoProvider(hasVideo))
                        }
                    }
                }
                observePlaybackModeJob?.cancel()
                observePlaybackModeJob =
                    scope.launch {
                        playerSettings.playbackMode.collect { mode ->
                            dispatch(DetailsMessage.SetPlaybackMode(mode))
                            if (mode == PlaybackMode.TORRENTS) loadTorrentReleases()
                        }
                    }
            }

            override fun executeIntent(intent: DetailsStore.Intent) {
                when (intent) {
                    is DetailsStore.Intent.LoadDetails -> handleLoadDetailsIntent(intent)

                    is DetailsStore.Intent.UpdateImmersiveColor -> {
                        paletteCache.setColor(intent.posterUrl, intent.color)
                        if (state().immersiveColor == null) dispatch(DetailsMessage.SetImmersiveColor(intent.color))
                    }

                    is DetailsStore.Intent.UpdateBookmarkStatus -> updateBookmarkStatus(intent.anime, intent.status)

                    is DetailsStore.Intent.SelectTorrentRelease -> dispatch(DetailsMessage.SetSelectedTorrentRelease(intent.release))

                    is DetailsStore.Intent.PlayTorrentEpisode -> playTorrentEpisode(intent.anime, intent.episodeNumber, intent.release)

                    is DetailsStore.Intent.DismissFeedbackPrompt -> scope.launch(appDispatchers.io) {
                        playerSettings.recordFeedbackPromptDismissed()
                    }

                    is DetailsStore.Intent.PostponeFeedbackPrompt -> scope.launch(appDispatchers.io) {
                        playerSettings.postponeFeedback(intent.days)
                    }

                    is DetailsStore.Intent.DisableFeedbackPrompt -> scope.launch(appDispatchers.io) {
                        playerSettings.setFeedbackDisabled(true)
                    }
                }
            }

            private fun handleLoadDetailsIntent(intent: DetailsStore.Intent.LoadDetails) {
                val existingAnime = state().anime
                if (existingAnime != null && existingAnime.id != intent.animeId) {
                    dispatch(DetailsMessage.ResetForNewAnime)
                }
                if (intent.previewAnime != null) {
                    dispatch(DetailsMessage.SetAnime(intent.previewAnime))
                    if (playerSettings.playbackMode.value == PlaybackMode.TORRENTS) {
                        loadTorrentReleases(intent.previewAnime)
                    }
                }
                val initialPoster = intent.previewPoster ?: intent.previewAnime?.displayPoster
                if (!initialPoster.isNullOrBlank()) {
                    dispatch(DetailsMessage.SetResolvedPoster(initialPoster, null))
                    resolvePosterColor(provider = null, posterUrl = initialPoster)
                }
                loadDetails(intent.animeId, intent.previewAnime)
                startObservingBookmark(intent.animeId)
                startObservingSettings(intent.animeId)
            }

            private fun resolvePosterColor(
                provider: String?,
                posterUrl: String,
            ) {
                val cached = paletteCache.getColorArgb(provider, posterUrl)
                if (cached != null) {
                    dispatch(DetailsMessage.SetImmersiveColor(cached))
                    return
                }
                scope.launch {
                    val calculated = paletteCache.getOrCalculateColorArgb(provider, posterUrl)
                    if (calculated != null) dispatch(DetailsMessage.SetImmersiveColor(calculated))
                }
            }

            private fun playTorrentEpisode(
                anime: Anime,
                episodeNumber: Int,
                release: VideoSource,
            ) {
                scope.launch {
                    withContext(appDispatchers.io) { authRepository.saveLastPlayer(anime.id, release.name) }
                    publish(
                        DetailsStore.Label.PlayEpisode(
                            anime = anime,
                            episodeNumber = episodeNumber,
                            releaseName = release.name,
                        ),
                    )
                }
            }

            private fun startObservingBookmark(animeId: Int) {
                observeBookmarkJob?.cancel()
                observeBookmarkJob =
                    scope.launch {
                        try {
                            deps.bookmarkRepository.observeBookmarks().collect { bookmarks ->
                                val bookmark = bookmarks.find { it.anime.id == animeId }
                                dispatch(
                                    DetailsMessage.SetBookmarkData(
                                        isBookmarked = bookmark != null,
                                        status = bookmark?.status,
                                    ),
                                )
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            loadBookmarkStatusFallback(animeId)
                        }
                    }
            }

            private fun loadBookmarkStatusFallback(animeId: Int) {
                scope.launch {
                    try {
                        val bookmark = withContext(appDispatchers.io) {
                            deps.bookmarkRepository.getBookmark(MediaId(animeId.toString()))
                        }
                        dispatch(
                            DetailsMessage.SetBookmarkData(
                                isBookmarked = bookmark != null,
                                status = bookmark?.status,
                            ),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Ignore bookmark load errors in details screen
                    }
                }
            }

            private fun updateBookmarkStatus(
                anime: Anime,
                status: String?,
            ) {
                scope.launch {
                    try {
                        withContext(appDispatchers.io) {
                            deps.bookmarkRepository.updateBookmark(anime, status)
                        }
                        if (status != null) {
                            val shouldShow = withContext(appDispatchers.io) {
                                playerSettings.recordBookmarkAdded()
                                playerSettings.shouldShowDopamineFeedback()
                            }
                            if (shouldShow) {
                                publish(DetailsStore.Label.ShowFeedbackPrompt)
                                withContext(appDispatchers.io) {
                                    playerSettings.postponeFeedback(14)
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Ignore bookmark update errors
                    }
                }
            }

            private fun startObservingSettings(animeId: Int) {
                observeSettingsJob?.cancel()
                observeSettingsJob =
                    scope.launch {
                        combine(
                            playerSettings.activePosters,
                            playerSettings.posterFallbackOrder,
                        ) { active, fallback -> active to fallback }
                            .drop(1)
                            .collect {
                                loadDetails(animeId)
                            }
                    }
            }

            private fun loadDetails(
                animeId: Int,
                previewAnime: Anime? = null,
            ) {
                loadDetailsJob?.cancel()
                val activeChain =
                    resolveActivePosterChain(playerSettings.activePosters.value, playerSettings.posterFallbackOrder.value)
                val referenceAnime = previewAnime ?: state().anime?.takeIf { it.id == animeId }
                val referenceProviderId = sourceCatalogProviderId(referenceAnime)
                if (referenceAnime != null &&
                    hasProviderMismatch(referenceProviderId, playerSettings.metadataProvider.value)
                ) {
                    resolveCrossProviderPoster(referenceAnime, activeChain)
                    return
                }
                dispatch(DetailsMessage.SetLoading(true))
                loadDetailsJob =
                    scope.launch {
                        try {
                            deps
                                .getAnimeFullDetailsUseCase(animeId, activeChain)
                                .flowOn(appDispatchers.io)
                                .collect { result -> handleFullDetailsResult(result, referenceProviderId) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: IOException) {
                            dispatchDetailsLoadError(e)
                        } catch (e: SerializationException) {
                            dispatchDetailsLoadError(e)
                        } catch (e: IllegalStateException) {
                            dispatchDetailsLoadError(e)
                        } catch (e: IllegalArgumentException) {
                            dispatchDetailsLoadError(e)
                        }
                    }
            }

            private fun dispatchDetailsLoadError(error: Throwable) {
                dispatch(DetailsMessage.SetError(error.localizedMessage ?: "Failed to load details"))
                dispatch(DetailsMessage.SetLoading(false))
            }

            private fun resolveCrossProviderPoster(
                referenceAnime: Anime,
                activeChain: List<String>,
            ) {
                dispatch(DetailsMessage.SetLoading(false))
                val repo = deps.animeRepository ?: return
                if (activeChain.isEmpty()) return
                loadDetailsJob =
                    scope.launch {
                        val resolved =
                            withContext(appDispatchers.io) {
                                try {
                                    repo.resolvePosterWithProvider(referenceAnime, activeChain)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        val url = resolved?.url
                        if (!url.isNullOrBlank()) dispatch(DetailsMessage.SetResolvedPoster(url, resolved.provider))
                    }
            }

            private fun handleFullDetailsResult(
                result: FullDetailsResult,
                referenceProviderId: String?,
            ) {
                when (result) {
                    is FullDetailsResult.Details -> handleDetailsPayload(result.anime, referenceProviderId)

                    is FullDetailsResult.MainPoster -> {
                        val posterUrl = result.url
                        if (!posterUrl.isNullOrBlank()) {
                            dispatch(DetailsMessage.SetResolvedPoster(posterUrl, result.provider))
                            resolvePosterColor(result.provider, posterUrl)
                        }
                    }

                    is FullDetailsResult.Related -> dispatch(DetailsMessage.SetRelated(filterRelatedByProvider(result.items, referenceProviderId)))

                    is FullDetailsResult.RelatedPosters -> {
                        dispatch(DetailsMessage.SetRelatedPosters(result.posters))
                        result.posters.values.forEach { relUrl -> paletteCache.precalculate(null, relUrl, scope) }
                    }

                    is FullDetailsResult.Error -> {
                        dispatch(DetailsMessage.SetError(result.message))
                        dispatch(DetailsMessage.SetLoading(false))
                    }
                }
            }

            private fun handleDetailsPayload(
                anime: Anime,
                referenceProviderId: String?,
            ) {
                if (hasProviderMismatch(referenceProviderId, sourceCatalogProviderId(anime))) {
                    dispatch(DetailsMessage.SetLoading(false))
                    return
                }
                dispatch(DetailsMessage.SetAnime(anime))
                dispatch(DetailsMessage.SetLoading(false))
                if (playerSettings.playbackMode.value == PlaybackMode.TORRENTS) loadTorrentReleases(anime)
            }

            private fun loadTorrentReleases(targetAnime: Anime? = null) {
                val anime = targetAnime ?: state().anime ?: return
                val repo = deps.animeRepository ?: return
                loadTorrentsJob?.cancel()
                loadTorrentsJob =
                    scope.launch {
                        dispatch(DetailsMessage.SetTorrentReleases(emptyList(), isLoading = true))
                        try {
                            val result = withContext(appDispatchers.io) {
                                repo.getSources(anime.id, anime.name, anime.russian)
                            }
                            dispatch(DetailsMessage.SetTorrentReleases(result.sources.filter { it.isTorrent }, isLoading = false))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: IOException) {
                            dispatch(DetailsMessage.SetTorrentReleases(emptyList(), isLoading = false))
                        } catch (_: SerializationException) {
                            dispatch(DetailsMessage.SetTorrentReleases(emptyList(), isLoading = false))
                        } catch (_: IllegalStateException) {
                            dispatch(DetailsMessage.SetTorrentReleases(emptyList(), isLoading = false))
                        } catch (_: IllegalArgumentException) {
                            dispatch(DetailsMessage.SetTorrentReleases(emptyList(), isLoading = false))
                        }
                    }
            }
        }
    }

private const val SOURCE_CATALOG_PROVIDER_KEY = "zenith:source"

private fun sourceCatalogProviderId(anime: Anime?): String? =
    anime
        ?.mediaRef
        ?.externalIds
        ?.get(ProviderId(SOURCE_CATALOG_PROVIDER_KEY))
        ?.takeIf { it.isNotBlank() }

private fun resolveActivePosterChain(
    activePosters: Set<String>,
    fallbackOrder: List<String>,
): List<String> =
    fallbackOrder.filter { activePosters.contains(it) } +
        activePosters.filter { !fallbackOrder.contains(it) }

private fun hasProviderMismatch(
    referenceProviderId: String?,
    otherProviderId: String?,
): Boolean =
    !referenceProviderId.isNullOrBlank() &&
        !otherProviderId.isNullOrBlank() &&
        !referenceProviderId.equals(otherProviderId, ignoreCase = true)

private fun filterRelatedByProvider(
    items: List<RelatedAnime>,
    referenceProviderId: String?,
): List<RelatedAnime> {
    if (referenceProviderId == null) return items
    return items.filter { relatedItem ->
        val itemProvider = sourceCatalogProviderId(relatedItem.anime)
        itemProvider == null || itemProvider.equals(referenceProviderId, ignoreCase = true)
    }
}

private fun hasRequiredVideoCapability(
    providers: List<ZenithProvider>,
    mode: PlaybackMode,
): Boolean {
    val required =
        when (mode) {
            PlaybackMode.STREAMING -> ProviderCapability.MEDIA_SOURCE
            PlaybackMode.TORRENTS -> ProviderCapability.TORRENT_SOURCE
        }
    return providers.any { required in it.manifest.capabilities }
}
