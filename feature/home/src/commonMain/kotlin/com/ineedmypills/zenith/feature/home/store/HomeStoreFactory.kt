package com.ineedmypills.zenith.feature.home.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.ui.theme.PaletteCache
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.tatarka.inject.annotations.Inject
import java.io.IOException

public class HomeStoreFactory
    @Inject
    constructor(
        private val storeFactory: StoreFactory,
        private val repository: AnimeRepository,
        private val playerSettingsManager: PlayerSettingsRepository,
        private val providerRegistry: com.ineedmypills.zenith.domain.repository.ProviderRegistry,
        private val paletteCache: PaletteCache,
        private val appDispatchers: com.ineedmypills.zenith.domain.repository.AppDispatchers,
    ) {
        public fun create(): HomeStore =
            object :
                HomeStore,
                Store<HomeStore.Intent, HomeStore.State, HomeStore.Label> by storeFactory.create(
                    name = "HomeStore",
                    initialState = HomeStore.State(),
                    bootstrapper = SimpleBootstrapper(Unit),
                    executorFactory = ::ExecutorImpl,
                    reducer = ReducerImpl,
                ) {}

        private sealed class Message {
            data class SetCatalogMissing(val isCatalogMissing: Boolean,) : Message()

            data class SetLoading(val isLoading: Boolean,) : Message()

            data class SetLoadingMore(val isLoadingMore: Boolean,) : Message()

            data class SetInitialData(val trending: List<Anime>, val seasonal: List<Anime>, val hero: Anime?,) :
                Message()

            data class SetPopularData(val popular: List<Anime>, val page: Int, val canLoadMore: Boolean,) : Message()

            data class SetError(val error: String?,) : Message()

            data class SetHeroColor(val color: Long?,) : Message()

            data class SetHeroDetails(val hero: Anime,) : Message()

            data object ClearResolvedPosters : Message()

            data class UpdateResolvedPosters(val posters: Map<Int, String>,) : Message()
        }

        private inner class ExecutorImpl :
            CoroutineExecutor<HomeStore.Intent, Unit, HomeStore.State, Message, HomeStore.Label>(
                mainContext = appDispatchers.main,
            ) {
            private var prefetchJob: Job? = null
            private var loadHomeJob: Job? = null
            private var heroDetailsJob: Job? = null

            override fun executeAction(action: Unit) {
                observeProviders()
                loadInitialHomeData()
                observeSettings()
            }

            private fun observeProviders() {
                scope.launch {
                    providerRegistry.providers.collect {
                        val preferred = playerSettingsManager.metadataProvider.value
                            .takeIf(String::isNotBlank)
                            ?.let { providerId -> ProviderId(providerId) }
                        val hasCatalog = if (preferred != null) {
                            providerRegistry.getCatalogProvider(preferred) != null
                        } else {
                            providerRegistry.catalogProviders().isNotEmpty()
                        }
                        dispatch(Message.SetCatalogMissing(!hasCatalog))
                        if (hasCatalog && state().trendingAnime.isEmpty() && state().seasonalAnime.isEmpty()) {
                            loadInitialHomeData()
                        }
                    }
                }
            }

            override fun executeIntent(intent: HomeStore.Intent) {
                when (intent) {
                    is HomeStore.Intent.LoadInitialData -> loadInitialHomeData(forceRefresh = true)

                    is HomeStore.Intent.LoadMore -> loadPopularAnime(reset = false)

                    is HomeStore.Intent.UpdateHeroColor -> {
                        paletteCache.setColor(intent.posterUrl, intent.color)
                        if (state().heroColor == null) {
                            dispatch(Message.SetHeroColor(intent.color))
                        }
                    }
                }
            }

            private fun observeSettings() {
                scope.launch {
                    playerSettingsManager.metadataProvider
                        .drop(1)
                        .collect {
                            dispatch(Message.ClearResolvedPosters)
                            loadInitialHomeData(forceRefresh = true)
                        }
                }
                scope.launch {
                    combine(
                        playerSettingsManager.maxRating,
                        playerSettingsManager.showHentai,
                    ) { rating, hentai -> rating to hentai }
                        .drop(1)
                        .collect {
                            loadInitialHomeData(forceRefresh = true)
                        }
                }
                scope.launch {
                    combine(
                        playerSettingsManager.activePosters,
                        playerSettingsManager.posterFallbackOrder,
                    ) { active, fallback -> active to fallback }
                        .drop(1)
                        .collect {
                            val state = state()
                            val animes = state.trendingAnime + state.seasonalAnime
                            dispatch(Message.ClearResolvedPosters)
                            state.heroAnime?.let { hero -> extractHeroColor(hero) }
                            prefetchPosters(animes, force = true)
                        }
                }
            }

            private fun loadInitialHomeData(forceRefresh: Boolean = false) {
                val state = state()
                if (!forceRefresh && state.isLoading) return
                if (providerRegistry.catalogProviders().isEmpty()) {
                    dispatch(Message.SetCatalogMissing(true))
                    dispatch(Message.SetLoading(false))
                    return
                }
                loadHomeJob?.cancel()
                if (forceRefresh) {
                    prefetchJob?.cancel()
                }
                dispatch(Message.SetLoading(true))
                loadHomeJob =
                    scope.launch {
                        try {
                            fetchAndDispatchInitialHomeData(forceRefresh)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: IOException) {
                            dispatch(Message.SetError(e.localizedMessage))
                        } catch (e: IllegalStateException) {
                            dispatch(Message.SetError(e.localizedMessage))
                        } catch (e: IllegalArgumentException) {
                            dispatch(Message.SetError(e.localizedMessage))
                        }
                    }
            }

            private suspend fun fetchAndDispatchInitialHomeData(forceRefresh: Boolean) {
                val result =
                    withContext(appDispatchers.io) {
                        repository.getHomeData(
                            maxRating = playerSettingsManager.maxRating.value,
                            showHentai = playerSettingsManager.showHentai.value,
                            forceRefresh = forceRefresh,
                        )
                    }
                dispatch(
                    Message.SetInitialData(
                        trending = result.trending,
                        seasonal = result.seasonal,
                        hero = result.trending.firstOrNull(),
                    ),
                )
                result.trending.firstOrNull()?.let { hero ->
                    extractHeroColor(hero)
                    enrichHeroDetails(hero)
                }
                prefetchPosters(result.trending + result.seasonal, force = forceRefresh)
            }

            private fun enrichHeroDetails(hero: Anime) {
                if (!hero.description.isNullOrBlank() && !hero.genres.isNullOrEmpty()) return
                heroDetailsJob?.cancel()
                heroDetailsJob =
                    scope.launch {
                        val detailed =
                            try {
                                withContext(appDispatchers.io) {
                                    repository.getAnimeDetails(hero.id)
                                }
                            } catch (ce: kotlinx.coroutines.CancellationException) {
                                throw ce
                            } catch (_: Exception) {
                                return@launch
                            }
                        val merged =
                            hero.copy(
                                name = detailed.name.ifBlank { hero.name },
                                russian = detailed.russian ?: hero.russian,
                                kind = detailed.kind ?: hero.kind,
                                status = detailed.status ?: hero.status,
                                score = detailed.score ?: hero.score,
                                episodes = if (detailed.episodes > 0) detailed.episodes else hero.episodes,
                                episodesAired = detailed.episodesAired ?: hero.episodesAired,
                                description = detailed.description ?: hero.description,
                                genres = detailed.genres?.takeIf { it.isNotEmpty() } ?: hero.genres,
                                studios = detailed.studios?.takeIf { it.isNotEmpty() } ?: hero.studios,
                            )
                        if (state().heroAnime?.id == hero.id) {
                            dispatch(Message.SetHeroDetails(merged))
                        }
                    }
            }

            private fun getActivePosterChain(): List<String> {
                val activePosters = playerSettingsManager.activePosters.value
                val fallbackOrder = playerSettingsManager.posterFallbackOrder.value
                return fallbackOrder.filter { activePosters.contains(it) } +
                    activePosters.filter { !fallbackOrder.contains(it) }
            }

            private fun extractHeroColor(anime: Anime) {
                val activeChain = getActivePosterChain()

                scope.launch {
                    val resolved =
                        withContext(appDispatchers.io) {
                            repository.resolvePosterWithProvider(anime, activeChain)
                        }

                    if (resolved != null) {
                        val cached = paletteCache.getColorArgb(resolved.provider, resolved.url)
                        if (cached != null) {
                            dispatch(Message.SetHeroColor(cached))
                        } else {
                            val calculated = paletteCache.getOrCalculateColorArgb(resolved.provider, resolved.url)
                            if (calculated != null) {
                                dispatch(Message.SetHeroColor(calculated))
                            }
                        }
                    }
                }
            }

            private fun prefetchPosters(
                animes: List<Anime>,
                force: Boolean = false,
            ) {
                if (animes.isEmpty()) return
                val activeChain = getActivePosterChain()
                val currentPosters = state().resolvedPosters
                val toResolve = if (force) animes else animes.filter { !currentPosters.containsKey(it.id) }
                if (toResolve.isEmpty()) return

                if (activeChain.isEmpty()) {
                    dispatch(Message.UpdateResolvedPosters(toResolve.associate { it.id to it.displayPoster.orEmpty() }))
                    return
                }

                if (force) prefetchJob?.cancel()
                prefetchJob =
                    scope.launch {
                        val semaphore = Semaphore(3)
                        toResolve.forEach { anime ->
                            launch { resolveAndCachePoster(anime, activeChain, semaphore) }
                        }
                    }
            }

            private suspend fun resolveAndCachePoster(
                anime: Anime,
                activeChain: List<String>,
                semaphore: Semaphore,
            ) {
                val resolved =
                    withContext(appDispatchers.io) {
                        semaphore.withPermit {
                            withTimeoutOrNull(3000L) {
                                try {
                                    repository.resolvePosterWithProvider(anime, activeChain)
                                } catch (ce: kotlinx.coroutines.CancellationException) {
                                    throw ce
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        }
                    }
                val posterUrl = (resolved?.url ?: anime.displayPoster).orEmpty()
                dispatch(Message.UpdateResolvedPosters(mapOf(anime.id to posterUrl)))
                resolved?.let { paletteCache.precalculate(it.provider, it.url, scope) }
            }

            private fun loadPopularAnime(reset: Boolean) {
                val currentState = state()
                if ((!reset && !currentState.canLoadMore) || currentState.isLoadingMore) return

                scope.launch {
                    dispatch(if (reset) Message.SetLoading(true) else Message.SetLoadingMore(true))
                    runPopularAnimeLoad(if (reset) 1 else currentState.currentPage + 1)
                }
            }

            private suspend fun runPopularAnimeLoad(page: Int) {
                try {
                    fetchAndDispatchPopular(page)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    dispatch(Message.SetError(e.localizedMessage))
                } catch (e: IllegalStateException) {
                    dispatch(Message.SetError(e.localizedMessage))
                } catch (e: IllegalArgumentException) {
                    dispatch(Message.SetError(e.localizedMessage))
                }
            }

            private suspend fun fetchAndDispatchPopular(page: Int) {
                val results =
                    withContext(appDispatchers.io) {
                        repository.getPopularAnime(
                            page = page,
                            limit = 20,
                            maxRating = playerSettingsManager.maxRating.value,
                            showHentai = playerSettingsManager.showHentai.value,
                        )
                    }
                dispatch(
                    Message.SetPopularData(
                        popular = results,
                        page = page,
                        canLoadMore = results.size >= 20,
                    ),
                )
                prefetchPosters(results)
            }
        }

        private object ReducerImpl : Reducer<HomeStore.State, Message> {
            override fun HomeStore.State.reduce(msg: Message): HomeStore.State =
                when (msg) {
                    is Message.SetCatalogMissing -> copy(isCatalogMissing = msg.isCatalogMissing)

                    is Message.SetLoading -> copy(isLoading = msg.isLoading, error = null)

                    is Message.SetLoadingMore -> copy(isLoadingMore = msg.isLoadingMore, error = null)

                    is Message.SetInitialData ->
                        copy(
                            trendingAnime = msg.trending.toImmutableList(),
                            seasonalAnime = msg.seasonal.toImmutableList(),
                            heroAnime = msg.hero,
                            isLoading = false,
                            currentPage = 1,
                            canLoadMore = true,
                            heroColor = null, // Reset hero color for new initial data
                        )

                    is Message.SetPopularData ->
                        copy(
                            seasonalAnime =
                                if (currentPage ==
                                    1
                                ) {
                                    msg.popular.toImmutableList()
                                } else {
                                    (seasonalAnime + msg.popular).toImmutableList()
                                },
                            isLoading = false,
                            isLoadingMore = false,
                            currentPage = msg.page,
                            canLoadMore = msg.canLoadMore,
                        )

                    is Message.SetError -> copy(isLoading = false, isLoadingMore = false, error = msg.error)

                    is Message.SetHeroColor -> copy(heroColor = msg.color)

                    is Message.SetHeroDetails -> copy(heroAnime = msg.hero)

                    is Message.ClearResolvedPosters -> copy(resolvedPosters = persistentMapOf(), heroColor = null)

                    is Message.UpdateResolvedPosters -> copy(resolvedPosters = (resolvedPosters + msg.posters).toImmutableMap())
                }
        }
    }
