package com.ineedmypills.zenith.feature.search.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.feature.search.SearchFilters
import com.ineedmypills.zenith.feature.search.domain.KeyboardLayoutTranslator
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

internal sealed interface SearchMessage {
    data class SetCatalogMissing(val isCatalogMissing: Boolean,) : SearchMessage

    data class SetLoading(val isLoading: Boolean,) : SearchMessage

    data class SetSearchResults(val results: List<Anime>,) : SearchMessage

    data class SetFilters(val filters: SearchFilters,) : SearchMessage

    data class SetQuery(val query: String,) : SearchMessage

    data object ClearResolvedPosters : SearchMessage

    data class UpdateResolvedPosters(val posters: Map<Int, String>,) : SearchMessage

    data class SetMaxRating(val maxRating: String) : SearchMessage

    data class SetShowHentai(val showHentai: Boolean) : SearchMessage

    data class SetHasSearched(val hasSearched: Boolean,) : SearchMessage

    data class SetError(val error: String?,) : SearchMessage

    data class SetCatalogCapabilities(
        val filters: List<com.ineedmypills.zenith.provider.model.FilterGroup>,
        val policy: com.ineedmypills.zenith.provider.model.CatalogContentPolicy,
    ) : SearchMessage
}

internal class SearchStoreExecutor(
    private val repository: AnimeRepository,
    private val playerSettings: PlayerSettingsRepository,
    private val providerRegistry: com.ineedmypills.zenith.domain.repository.ProviderRegistry,
    private val appDispatchers: AppDispatchers,
    private val popularLoader: SearchPopularLoader =
        SearchPopularLoader(
            repository = repository,
            appDispatchers = appDispatchers,
        ),
) : CoroutineExecutor<SearchStore.Intent, Unit, SearchStore.State, SearchMessage, SearchStore.Label>(
        mainContext = appDispatchers.main,
    ) {
    private var searchJob: Job? = null
    private var prefetchJob: Job? = null

    override fun executeAction(action: Unit) {
        observeProviders()
        popularLoader.prefetchPopular(scope)
        executeSearch()
        observeSettings()
    }

    private fun observeProviders() {
        scope.launch {
            providerRegistry.providers.collect {
                val missing = providerRegistry.catalogProviders().isEmpty()
                dispatch(SearchMessage.SetCatalogMissing(missing))
                if (!missing && state().searchResults.isEmpty()) {
                    executeSearch()
                }
            }
        }
    }

    private fun observeSettings() {
        scope.launch {
            loadCatalogCapabilities()
        }
        scope.launch {
            playerSettings.maxRating.collect { rating ->
                dispatch(SearchMessage.SetMaxRating(rating))
            }
        }
        scope.launch {
            playerSettings.showHentai.collect { show ->
                dispatch(SearchMessage.SetShowHentai(show))
            }
        }
        scope.launch {
            playerSettings.metadataProvider
                .drop(1)
                .collect {
                    loadCatalogCapabilities()
                    dispatch(SearchMessage.ClearResolvedPosters)
                    executeSearch(explicitSearch = state().hasSearched, forceRefresh = true)
                }
        }
        scope.launch {
            combine(
                playerSettings.activePosters,
                playerSettings.posterFallbackOrder,
            ) { active, fallback -> getActivePosterChain(active, fallback) }
                .drop(1)
                .collect { activeChain ->
                    dispatch(SearchMessage.ClearResolvedPosters)
                    prefetchPosters(state().searchResults, activeChain, force = true)
                }
        }
    }

    private suspend fun loadCatalogCapabilities() {
        val filters =
            try {
                withContext(appDispatchers.io) { repository.getCatalogFilters() }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                emptyList()
            }
        val policy =
            try {
                withContext(appDispatchers.io) { repository.getCatalogContentPolicy() }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                com.ineedmypills.zenith.provider.model
                    .CatalogContentPolicy()
            }
        dispatch(SearchMessage.SetCatalogCapabilities(filters = filters, policy = policy))
    }

    override fun executeIntent(intent: SearchStore.Intent) {
        when (intent) {
            is SearchStore.Intent.Search -> {
                dispatch(SearchMessage.SetQuery(intent.query))
                executeSearch(explicitSearch = true)
            }

            is SearchStore.Intent.ToggleGenre -> {
                val current = state().filters
                val genres = current.selectedGenres
                val next = if (genres.contains(intent.genreId)) genres - intent.genreId else genres + intent.genreId
                dispatch(SearchMessage.SetFilters(current.copy(selectedGenres = next.toImmutableSet())))
                executeSearch(explicitSearch = true)
            }

            is SearchStore.Intent.SetRating -> {
                dispatch(SearchMessage.SetFilters(state().filters.copy(rating = intent.rating)))
                executeSearch(explicitSearch = true)
            }

            is SearchStore.Intent.SetKind -> {
                dispatch(SearchMessage.SetFilters(state().filters.copy(kind = intent.kind)))
                executeSearch(explicitSearch = true)
            }

            is SearchStore.Intent.SetStatus -> {
                dispatch(SearchMessage.SetFilters(state().filters.copy(status = intent.status)))
                executeSearch(explicitSearch = true)
            }

            is SearchStore.Intent.SetOrder -> {
                dispatch(SearchMessage.SetFilters(state().filters.copy(order = intent.order)))
                executeSearch(explicitSearch = true)
            }

            is SearchStore.Intent.ResetFilters -> {
                dispatch(SearchMessage.SetFilters(SearchFilters()))
                executeSearch(explicitSearch = false)
            }
        }
    }

    private suspend fun performApiSearch(
        query: String,
        params: SearchQueryBuilder.QueryParams,
    ): List<Anime> =
        withContext(appDispatchers.io) {
            repository.searchAnimes(
                query = query,
                limit = 50,
                page = 1,
                order = params.order ?: "popularity",
                status = params.status,
                rating = params.rating,
                censored = params.censored,
                genre = params.genre,
                kind = params.kind,
            )
        }

    private fun executeSearch(
        explicitSearch: Boolean = false,
        forceRefresh: Boolean = false,
    ) {
        searchJob?.cancel()
        prefetchJob?.cancel()
        if (explicitSearch) dispatch(SearchMessage.SetHasSearched(true))
        dispatch(SearchMessage.SetError(null))
        if (providerRegistry.catalogProviders().isEmpty()) {
            dispatch(SearchMessage.SetCatalogMissing(true))
            dispatch(SearchMessage.SetLoading(false))
            return
        }
        val request =
            SearchRequestConfig(
                query = state().query,
                filters = state().filters,
                maxRating = playerSettings.maxRating.value,
                showHentai = playerSettings.showHentai.value,
                forceRefresh = forceRefresh,
                activeChain = getActivePosterChain(),
            )
        searchJob = scope.launch { executeSearchRequestConfig(request) }
    }

    private suspend fun executeSearchRequestConfig(request: SearchRequestConfig) {
        if (request.query.isNotBlank()) delay(500.milliseconds)
        val cacheKey = buildSearchCacheKey(playerSettings.metadataProvider.value, request)
        val cached = if (request.forceRefresh) {
            null
        } else {
            withContext(appDispatchers.io) {
            repository.getSearchCache(cacheKey)
        }
        }
        if (cached != null) {
            dispatch(SearchMessage.SetSearchResults(cached))
            prefetchPosters(cached, request.activeChain)
            return
        }
        dispatch(SearchMessage.SetLoading(true))
        try {
            val sortedList = runSearchPipeline(request, cacheKey)
            dispatch(SearchMessage.SetSearchResults(sortedList))
            prefetchPosters(sortedList, request.activeChain)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            handleSearchFailure(request.query, e)
        } catch (e: IllegalStateException) {
            handleSearchFailure(request.query, e)
        } catch (e: IllegalArgumentException) {
            handleSearchFailure(request.query, e)
        } finally {
            dispatch(SearchMessage.SetLoading(false))
        }
    }

    private suspend fun runSearchPipeline(
        request: SearchRequestConfig,
        cacheKey: String,
    ): List<Anime> =
        coroutineScope {
            val queries = SearchQueryBuilder.buildQueries(request.query)
            val params = SearchQueryBuilder.buildQueryParams(request.filters, request.maxRating, request.showHentai)
            val localDeferred = async(appDispatchers.io) { loadLocalCandidates() }
            val remoteResults = fetchRemoteResults(request, params)
            val filteredLocal =
                SearchQueryBuilder.filterLocalCandidates(
                    localCandidates = localDeferred.await(),
                    query = request.query,
                    queries = queries,
                    activeFilters = request.filters,
                    ratingParam = params.rating,
                )
            val sortedList = SearchQueryBuilder.combineAndSort(remoteResults, filteredLocal, request.query, queries)
            withContext(appDispatchers.io) {
                sortedList.forEach { repository.preCacheDetails(it) }
                repository.setSearchCache(cacheKey, sortedList)
            }
            sortedList
        }

    private suspend fun loadLocalCandidates(): List<Anime> =
        try {
            val bookmarks = repository.bookmarksFlow.value.values
                .map { it.anime }
            val trending = repository.getTrendingCache().orEmpty()
            val seasonal = repository.getSeasonalCache().orEmpty()
            val popular = repository.getPopularCache().orEmpty()
            (bookmarks + trending + seasonal + popular).distinctBy { it.id }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

    private suspend fun fetchRemoteResults(
        request: SearchRequestConfig,
        params: SearchQueryBuilder.QueryParams,
    ): List<Anime> {
        if (request.query.isNotBlank()) {
            val primary = performApiSearch(request.query, params)
            if (primary.isNotEmpty()) return primary
            val swapped = KeyboardLayoutTranslator.translate(request.query)
            return if (swapped.isNotBlank() && swapped != request.query) performApiSearch(swapped, params) else primary
        }
        val popularCache = if (request.forceRefresh) {
            null
        } else {
            withContext(appDispatchers.io) {
            repository.getPopularCache()
        }
        }
        return if (!popularCache.isNullOrEmpty() && request.filters == SearchFilters()) {
            popularCache
        } else {
            performApiSearch("", params)
        }
    }

    private fun handleSearchFailure(
        query: String,
        error: Throwable,
    ) {
        co.touchlab.kermit.Logger
            .withTag("SearchStore")
            .w(error) { "Search failed for query: $query" }
        dispatch(SearchMessage.SetError(error.message ?: error.localizedMessage ?: "Search failed"))
    }

    private fun getActivePosterChain(
        activePosters: Set<String> = playerSettings.activePosters.value,
        fallbackOrder: List<String> = playerSettings.posterFallbackOrder.value,
    ): List<String> =
        fallbackOrder.filter { activePosters.contains(it) } +
            activePosters.filter { !fallbackOrder.contains(it) }

    private fun prefetchPosters(
        animes: List<Anime>,
        chain: List<String>,
        force: Boolean = false,
    ) {
        prefetchJob?.cancel()
        if (animes.isEmpty()) return

        val currentPosters = state().resolvedPosters
        val toResolve = if (force) animes else animes.filter { !currentPosters.containsKey(it.id) }
        if (toResolve.isEmpty()) return

        if (chain.isEmpty()) {
            dispatch(SearchMessage.UpdateResolvedPosters(toResolve.associate { it.id to it.displayPoster.orEmpty() }))
            return
        }

        prefetchJob =
            scope.launch {
                val semaphore = Semaphore(3)
                toResolve.forEach { anime ->
                    launch { resolveSinglePoster(anime, chain, semaphore) }
                }
            }
    }

    private suspend fun resolveSinglePoster(
        anime: Anime,
        chain: List<String>,
        semaphore: Semaphore,
    ) {
        val poster =
            withContext(appDispatchers.io) {
                semaphore.withPermit {
                    withTimeoutOrNull(3000L) {
                        try {
                            repository.resolvePoster(anime, chain)
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }
        val resolvedUrl = (poster ?: anime.displayPoster).orEmpty()
        dispatch(SearchMessage.UpdateResolvedPosters(mapOf(anime.id to resolvedUrl)))
    }
}

internal object SearchStoreReducer : Reducer<SearchStore.State, SearchMessage> {
    override fun SearchStore.State.reduce(msg: SearchMessage): SearchStore.State =
        when (msg) {
            is SearchMessage.SetCatalogMissing -> copy(isCatalogMissing = msg.isCatalogMissing)

            is SearchMessage.SetLoading -> copy(isLoading = msg.isLoading)

            is SearchMessage.SetSearchResults -> copy(searchResults = msg.results.toImmutableList())

            is SearchMessage.SetFilters -> copy(filters = msg.filters)

            is SearchMessage.SetQuery -> copy(query = msg.query)

            is SearchMessage.ClearResolvedPosters -> copy(resolvedPosters = kotlinx.collections.immutable.persistentMapOf())

            is SearchMessage.UpdateResolvedPosters -> copy(resolvedPosters = (resolvedPosters + msg.posters).toImmutableMap())

            is SearchMessage.SetMaxRating -> copy(maxRating = msg.maxRating)

            is SearchMessage.SetShowHentai -> copy(showHentai = msg.showHentai)

            is SearchMessage.SetHasSearched -> copy(hasSearched = msg.hasSearched)

            is SearchMessage.SetError -> copy(error = msg.error)

            is SearchMessage.SetCatalogCapabilities -> copy(
                catalogFilters = msg.filters.toImmutableList(),
                catalogContentPolicy = msg.policy,
            )
        }
}

private data class SearchRequestConfig(
    val query: String,
    val filters: SearchFilters,
    val maxRating: String,
    val showHentai: Boolean,
    val forceRefresh: Boolean,
    val activeChain: List<String>,
)

private fun buildSearchCacheKey(
    providerKey: String,
    request: SearchRequestConfig,
): String {
    val genres = request.filters.selectedGenres
        .sorted()
        .joinToString(",")
    return "$providerKey|${request.query}|${request.maxRating}|${request.showHentai}|$genres|" +
        "${request.filters.rating.orEmpty()}|${request.filters.kind.orEmpty()}|${request.filters.status.orEmpty()}|${request.filters.order}"
}
