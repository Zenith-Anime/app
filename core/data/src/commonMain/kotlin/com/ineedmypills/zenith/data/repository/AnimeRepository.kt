package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.PlayerSettingsManager
import com.ineedmypills.zenith.data.local.PosterCacheEntity
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeCacheDao
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeFtsDao
import com.ineedmypills.zenith.data.local.dao.ZenithBookmarkDao
import com.ineedmypills.zenith.data.torrent.TorrentSearcher
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.BookmarkItem
import com.ineedmypills.zenith.domain.model.HomeDataResult
import com.ineedmypills.zenith.domain.model.RelatedAnime
import com.ineedmypills.zenith.domain.model.ResolvedPoster
import com.ineedmypills.zenith.domain.model.SourceFetchResult
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.model.ProviderId
import io.github.reactivecircus.cache4k.Cache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

@Inject
public data class AnimeRepositoryDaos(
    val bookmarkDao: ZenithBookmarkDao,
    val animeCacheDao: ZenithAnimeCacheDao,
    val animeFtsDao: ZenithAnimeFtsDao,
)

@Inject
public data class AnimeRepositoryServices(
    val sourceResolver: AnimeSourceResolver,
    val providerRegistry: ProviderRegistry,
    val playerSettingsManager: PlayerSettingsManager,
    val torrentSearcher: TorrentSearcher,
    val cacheManager: InMemoryAnimeCache,
    val posterResolver: AnimePosterResolver,
)

@AppScope
public open class AnimeRepository
    @Inject
    constructor(
        private val daos: AnimeRepositoryDaos,
        private val services: AnimeRepositoryServices,
        private val json: Json,
        private val applicationScope: CoroutineScope,
        private val appDispatchers: AppDispatchers,
    ) : AnimeRepository {
        private val relatedCache: Cache<Pair<String, Int>, List<RelatedAnime>> =
            Cache
                .Builder<Pair<String, Int>, List<RelatedAnime>>()
                .maximumCacheSize(200)
                .expireAfterAccess(1.hours)
                .build()
        private val sourceCache: Cache<String, List<VideoSource>> =
            Cache
                .Builder<String, List<VideoSource>>()
                .maximumCacheSize(200)
                .expireAfterAccess(1.hours)
                .build()

        override val bookmarksFlow: StateFlow<Map<Int, BookmarkItem>> =
            daos.bookmarkDao
                .getAllBookmarks()
                .map { list ->
                    list.mapNotNull { it.toBookmarkItem(json) }.toMap()
                }.stateIn(applicationScope, SharingStarted.Eagerly, emptyMap())

        private fun getOrderedCatalogProviders(): List<CatalogProvider> {
            val selectedId = services.playerSettingsManager.metadataProvider.value
            val selected = selectedId.takeIf(String::isNotBlank)?.let {
                services.providerRegistry.getCatalogProvider(ProviderId(it))
            }
            if (selected != null) return listOf(selected)
            val all = services.providerRegistry.catalogProviders()
            if (all.isEmpty()) {
                co.touchlab.kermit.Logger
                    .withTag("AnimeRepository")
                    .w { "No catalog providers registered in ProviderRegistry (preferred: '$selectedId')" }
            }
            return all
        }

        private fun activeCatalogCacheKey(): String =
            getOrderedCatalogProviders()
                .firstOrNull()
                ?.manifest
                ?.id
                ?.value
                ?: services.playerSettingsManager.metadataProvider.value.takeIf(String::isNotBlank)
                ?: "default"

        override suspend fun getAnimeDetails(animeId: Int): Anime =
            getAnimeDetailsDelegate(
                animeId = animeId,
                catalogs = getOrderedCatalogProviders(),
                deps = AnimeDetailsDelegateDeps(
                    cacheManager = services.cacheManager,
                    bookmarkDao = daos.bookmarkDao,
                    json = json,
                    applicationScope = applicationScope,
                    appDispatchers = appDispatchers,
                ),
            )

        override suspend fun getRelatedAnimes(animeId: Int): List<RelatedAnime> =
            getRelatedAnimesDelegate(
                animeId = animeId,
                catalogs = getOrderedCatalogProviders(),
                relatedCache = relatedCache,
            )

        override suspend fun getHomeData(
            maxRating: String?,
            showHentai: Boolean,
            forceRefresh: Boolean,
        ): HomeDataResult =
            fetchHomeDataDelegate(
                providerRegistry = services.providerRegistry,
                preferredCatalogId = services.playerSettingsManager.metadataProvider.value,
                cacheManager = services.cacheManager,
                forceRefresh = forceRefresh,
            )

        override suspend fun getPopularAnime(
            page: Int,
            limit: Int,
            maxRating: String?,
            showHentai: Boolean,
        ): List<Anime> =
            fetchPopularAnimeDelegate(
                catalogs = getOrderedCatalogProviders(),
                cacheManager = services.cacheManager,
                page = page,
                limit = limit,
            )

        override suspend fun getMalId(
            animeId: Int,
            name: String,
            russianName: String?,
        ): Int? {
            services.cacheManager
                .getAnimeDetailsForProvider(animeId, activeCatalogCacheKey())
                ?.first
                ?.malId
                ?.let { return it }
            return try {
                getAnimeDetails(animeId).malId
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }
        }

        override suspend fun getSources(
            animeId: Int,
            animeName: String,
            russianName: String?,
        ): SourceFetchResult =
            getSourcesDelegate(
                query = AnimeSourcesQuery(
                    animeId = animeId,
                    animeName = animeName,
                    russianName = russianName,
                ),
                deps = AnimeSourcesDelegateDeps(
                    playerSettingsManager = services.playerSettingsManager,
                    sourceResolver = services.sourceResolver,
                    torrentSearcher = services.torrentSearcher,
                    sourceCache = sourceCache,
                ),
            )

        override suspend fun getPoster(
            animeId: Int,
            name: String,
            provider: String,
        ): String? {
            val poster = services.posterResolver.getPoster(animeId, name, provider)
            if (poster !=
                null
            ) {
                    daos.animeCacheDao.insertPosterCache(PosterCacheEntity(animeId.toString(), poster, provider, Clock.System.now().toEpochMilliseconds()))
                }
            return poster
        }

        override suspend fun resolvePoster(
            anime: Anime,
            chain: List<String>,
        ): String? = services.posterResolver.resolvePosterChain(anime, chain)

        override suspend fun resolvePosterWithProvider(
            anime: Anime,
            chain: List<String>,
        ): ResolvedPoster? = services.posterResolver.resolvePosterChainWithProvider(anime, chain)

        public open suspend fun prefetchPosters(
            animes: List<Anime>,
            provider: String,
        ) {
            coroutineScope {
                val existing = daos.animeCacheDao.getAnimeCacheByType(provider).map { it.id }.toSet()
                animes.filterNot { existing.contains(it.id) }.forEach { anime ->
                    launch { getPoster(anime.id, anime.name, provider) }
                }
            }
        }

        override suspend fun getPopularCache(): List<Anime>? = services.cacheManager.getCache("popular_${activeCatalogCacheKey()}", 86400000)

        override suspend fun setPopularCache(list: List<Anime>) {
            services.cacheManager.setCache("popular_${activeCatalogCacheKey()}", list)
        }

        override suspend fun getSearchCache(query: String): List<Anime>? = services.cacheManager.getSearchCache("${activeCatalogCacheKey()}|$query")

        override suspend fun setSearchCache(
            query: String,
            list: List<Anime>,
        ) {
            services.cacheManager.setSearchCache("${activeCatalogCacheKey()}|$query", list)
        }

        override fun preCacheDetails(anime: Anime) {
            services.cacheManager.preCacheDetails(anime)
        }

        override suspend fun getTrendingCache(): List<Anime>? = services.cacheManager.getCache("trending_${activeCatalogCacheKey()}", 3600000)

        override suspend fun getSeasonalCache(): List<Anime>? = services.cacheManager.getCache("seasonal_${activeCatalogCacheKey()}", 3600000)

        override suspend fun searchAnimes(
            query: String,
            limit: Int,
            page: Int,
            order: String,
            status: String?,
            rating: String?,
            censored: Boolean?,
            genre: String?,
            kind: String?,
        ): List<Anime> =
            searchAnimesDelegate(
                request = AnimeSearchRequest(
                    query = query,
                    limit = limit,
                    page = page,
                    filters = buildMap {
                        if (order.isNotBlank()) {
                            put("order", order)
                            put("sort", order)
                        }
                        if (!status.isNullOrBlank()) put("status", status)
                        if (!rating.isNullOrBlank()) {
                            put("rating", rating)
                            put("maxRating", rating)
                        }
                        if (censored != null) {
                            put("censored", censored.toString())
                            put("allowAdult", (!censored).toString())
                        }
                        if (!genre.isNullOrBlank()) put("genre", genre)
                        if (!kind.isNullOrBlank()) {
                            put("kind", kind)
                            put("format", kind)
                        }
                    },
                ),
                deps = AnimeSearchDelegateDeps(
                    catalogs = getOrderedCatalogProviders(),
                    activeCatalogId = activeCatalogCacheKey(),
                    cacheManager = services.cacheManager,
                    animeFtsDao = daos.animeFtsDao,
                    applicationScope = applicationScope,
                    appDispatchers = appDispatchers,
                ),
            )

        override suspend fun getCatalogFilters(): List<com.ineedmypills.zenith.provider.model.FilterGroup> {
            val catalog = getOrderedCatalogProviders().firstOrNull() ?: return emptyList()
            return when (val result = catalog.getFilters()) {
                is com.ineedmypills.zenith.provider.model.ProviderResult.Success -> result.data
                is com.ineedmypills.zenith.provider.model.ProviderResult.Failure -> emptyList()
            }
        }

        override suspend fun getCatalogContentPolicy(): com.ineedmypills.zenith.provider.model.CatalogContentPolicy {
            val catalog = getOrderedCatalogProviders().firstOrNull()
                ?: return com.ineedmypills.zenith.provider.model
                    .CatalogContentPolicy()
            return when (val result = catalog.getContentPolicy()) {
                is com.ineedmypills.zenith.provider.model.ProviderResult.Success -> result.data

                is com.ineedmypills.zenith.provider.model.ProviderResult.Failure ->
                    com.ineedmypills.zenith.provider.model
                        .CatalogContentPolicy()
            }
        }

        public open fun clearCache() {
            val activeCatalogId = activeCatalogCacheKey()
            sourceCache.invalidateAll()
            relatedCache.invalidateAll()
            services.cacheManager.clearMemoryCache()
            applicationScope.launch(appDispatchers.io) {
                daos.animeCacheDao.clearAnimeCacheByType("details")
                daos.animeCacheDao.clearAnimeCacheByType("details_$activeCatalogId")
            }
        }
    }
