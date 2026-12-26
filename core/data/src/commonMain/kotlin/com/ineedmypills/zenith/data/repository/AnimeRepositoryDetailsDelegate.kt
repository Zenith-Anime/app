package com.ineedmypills.zenith.data.repository

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.PlayerSettingsManager
import com.ineedmypills.zenith.data.local.dao.ZenithBookmarkDao
import com.ineedmypills.zenith.data.torrent.TorrentResult
import com.ineedmypills.zenith.data.torrent.TorrentSearcher
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.RelatedAnime
import com.ineedmypills.zenith.domain.model.SourceFetchResult
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.MediaSourceProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderVideoSource
import io.github.reactivecircus.cache4k.Cache
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.IOException

private val detailsLogger = Logger.withTag("AnimeRepository")

internal data class AnimeDetailsDelegateDeps(
    val cacheManager: InMemoryAnimeCache,
    val bookmarkDao: ZenithBookmarkDao,
    val json: Json,
    val applicationScope: CoroutineScope,
    val appDispatchers: AppDispatchers,
)

internal suspend fun getAnimeDetailsDelegate(
    animeId: Int,
    catalogs: List<CatalogProvider>,
    deps: AnimeDetailsDelegateDeps,
): Anime {
    val activeCatalogId = catalogs
        .firstOrNull()
        ?.manifest
        ?.id
        ?.value
    val cachedResult = deps.cacheManager.getAnimeDetailsForProvider(animeId, activeCatalogId)
    if (cachedResult != null) {
        val (cachedAnime, isStale) = cachedResult
        if (isStale) {
            refreshStaleDetailsInBackground(animeId, catalogs, deps.cacheManager, deps.applicationScope, deps.appDispatchers)
        }
        return cachedAnime
    }

    fetchDetailsFromCatalogs(animeId, catalogs)?.let { (details, providerId) ->
        deps.cacheManager.setAnimeDetailsForProvider(details, providerId)
        return details
    }

    detailsLogger.w { "Failed to fetch details for $animeId from catalogs, checking local cache" }
    return fallbackBookmarkDetails(animeId, activeCatalogId, deps.bookmarkDao, deps.json)
        ?: Anime(id = animeId, mediaRef = MediaRef(MediaId(animeId.toString())))
}

private fun refreshStaleDetailsInBackground(
    animeId: Int,
    catalogs: List<CatalogProvider>,
    cacheManager: InMemoryAnimeCache,
    applicationScope: CoroutineScope,
    appDispatchers: AppDispatchers,
) {
    applicationScope.launch(appDispatchers.io) {
        try {
            for (catalog in catalogs) {
                val detailsResult = catalog.getDetails(MediaRef(MediaId(animeId.toString())))
                if (detailsResult is ProviderResult.Success) {
                    cacheManager.setAnimeDetailsForProvider(
                        detailsResult.data.toAnime(catalog.manifest.id),
                        catalog.manifest.id.value,
                    )
                    break
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Logger.withTag("AnimeRepository").w(e) { "Background stale details refresh failed for $animeId" }
        } catch (e: ResponseException) {
            Logger.withTag("AnimeRepository").w(e) { "Background stale details refresh failed for $animeId" }
        } catch (e: SerializationException) {
            Logger.withTag("AnimeRepository").w(e) { "Background stale details refresh failed for $animeId" }
        } catch (e: IllegalStateException) {
            Logger.withTag("AnimeRepository").w(e) { "Background stale details refresh failed for $animeId" }
        }
    }
}

private suspend fun fetchDetailsFromCatalogs(
    animeId: Int,
    catalogs: List<CatalogProvider>,
): Pair<Anime, String>? {
    for (catalog in catalogs) {
        fetchDetailsFromSingleCatalog(animeId, catalog)?.let { return it }
    }
    return null
}

private suspend fun fetchDetailsFromSingleCatalog(
    animeId: Int,
    catalog: CatalogProvider,
): Pair<Anime, String>? =
    try {
        when (val detailsResult = catalog.getDetails(MediaRef(MediaId(animeId.toString())))) {
            is ProviderResult.Success ->
                detailsResult.data.toAnime(catalog.manifest.id) to catalog.manifest.id.value

            is ProviderResult.Failure -> {
                detailsLogger.w {
                    "Catalog ${catalog.manifest.id.value} getDetails($animeId) returned failure: ${detailsResult.message}"
                }
                null
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getDetails($animeId)" }
        null
    } catch (e: SerializationException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getDetails($animeId)" }
        null
    } catch (e: ResponseException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getDetails($animeId)" }
        null
    } catch (e: IllegalArgumentException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getDetails($animeId)" }
        null
    } catch (e: IllegalStateException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getDetails($animeId)" }
        null
    }

private suspend fun fallbackBookmarkDetails(
    animeId: Int,
    activeCatalogId: String?,
    bookmarkDao: ZenithBookmarkDao,
    json: Json,
): Anime? {
    val bookmarkAnime =
        bookmarkDao.getBookmarkById(animeId.toString())?.let {
            runCatching { json.decodeFromString<Anime>(it.animeJson) }.getOrNull()
        } ?: return null
    val bookmarkSource = bookmarkAnime.sourceCatalogProviderId()
    val matchesActive =
        bookmarkSource == null || activeCatalogId == null || bookmarkSource.equals(activeCatalogId, ignoreCase = true)
    return if (matchesActive) bookmarkAnime else null
}

internal suspend fun getRelatedAnimesDelegate(
    animeId: Int,
    catalogs: List<CatalogProvider>,
    relatedCache: Cache<Pair<String, Int>, List<RelatedAnime>>,
): List<RelatedAnime> {
    val activeCatalogId = catalogs
        .firstOrNull()
        ?.manifest
        ?.id
        ?.value ?: "default"
    relatedCache.get(activeCatalogId to animeId)?.let { return it }
    for (catalog in catalogs) {
        val related = fetchRelatedFromCatalog(animeId, catalog)
        if (related.isNotEmpty()) {
            relatedCache.put(catalog.manifest.id.value to animeId, related)
            return related
        }
    }
    return emptyList()
}

private suspend fun fetchRelatedFromCatalog(
    animeId: Int,
    catalog: CatalogProvider,
): List<RelatedAnime> =
    try {
        when (val result = catalog.getRelated(MediaRef(MediaId(animeId.toString())))) {
            is ProviderResult.Success ->
                result.data
                    .map { item ->
                        RelatedAnime(
                            relation = "related",
                            relationRussian = "Связанное",
                            anime = item.toAnime(catalog.manifest.id),
                        )
                    }.filterValidRelated()

            is ProviderResult.Failure -> {
                detailsLogger.w {
                    "Catalog ${catalog.manifest.id.value} getRelated($animeId) returned failure: ${result.message}"
                }
                emptyList()
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getRelated" }
        emptyList()
    } catch (e: SerializationException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getRelated" }
        emptyList()
    } catch (e: ResponseException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getRelated" }
        emptyList()
    } catch (e: IllegalArgumentException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getRelated" }
        emptyList()
    } catch (e: IllegalStateException) {
        detailsLogger.w(e) { "Catalog ${catalog.manifest.id.value} threw exception in getRelated" }
        emptyList()
    }

internal data class AnimeSourcesQuery(val animeId: Int, val animeName: String, val russianName: String?)

internal data class AnimeSourcesDelegateDeps(
    val playerSettingsManager: PlayerSettingsManager,
    val sourceResolver: AnimeSourceResolver,
    val torrentSearcher: TorrentSearcher,
    val sourceCache: Cache<String, List<VideoSource>>,
)

internal suspend fun getSourcesDelegate(
    query: AnimeSourcesQuery,
    deps: AnimeSourcesDelegateDeps,
): SourceFetchResult {
    val mode = deps.playerSettingsManager.playbackMode.value
    val enabledProviders = if (mode ==
        PlaybackMode.STREAMING
    ) {
            deps.sourceResolver.getEnabledMediaProviders()
        } else {
            emptyList()
        }
    val activeTrackers = if (mode ==
        PlaybackMode.TORRENTS
    ) {
            deps.playerSettingsManager.activeTorrentSources.value
        } else {
            emptySet()
        }
    if (hasNoActiveSources(mode, enabledProviders, activeTrackers)) {
        return SourceFetchResult(emptyList(), false)
    }

    val activeSig =
        if (mode == PlaybackMode.STREAMING) {
            enabledProviders.joinToString(",") { it.manifest.id.value }
        } else {
            activeTrackers.sorted().joinToString(",")
        }
    val cacheKey = "${query.animeId}:$mode:$activeSig"
    deps.sourceCache.get(cacheKey)?.let { return SourceFetchResult(it, false) }

    val fetchResult =
        if (mode == PlaybackMode.STREAMING) {
            val mediaRef = Anime(id = query.animeId, name = query.animeName, russian = query.russianName).mediaRef
            val results = fetchStreamingProviderSources(enabledProviders, mediaRef)
            deps.sourceResolver.combineAndMapSources(results, emptyList(), false)
        } else {
            val (torrents, torrentFailure) = fetchTorrentSources(deps.torrentSearcher, query.animeName, query.russianName)
            deps.sourceResolver.combineAndMapSources(emptyList(), torrents, torrentFailure)
        }

    if (fetchResult.sources.isNotEmpty()) {
        deps.sourceCache.put(cacheKey, fetchResult.sources)
    }
    return fetchResult
}

private fun hasNoActiveSources(
    mode: PlaybackMode,
    enabledProviders: List<MediaSourceProvider>,
    activeTrackers: Set<String>,
): Boolean =
    (mode == PlaybackMode.STREAMING && enabledProviders.isEmpty()) ||
        (mode == PlaybackMode.TORRENTS && activeTrackers.isEmpty())

private suspend fun fetchStreamingProviderSources(
    enabledProviders: List<MediaSourceProvider>,
    mediaRef: MediaRef,
): List<Pair<MediaSourceProvider, ProviderResult<List<ProviderVideoSource>>?>> =
    supervisorScope {
        enabledProviders
            .map { provider ->
                async { fetchSingleProviderSources(provider, mediaRef) }
            }.awaitAll()
    }

private suspend fun fetchSingleProviderSources(
    provider: MediaSourceProvider,
    mediaRef: MediaRef,
): Pair<MediaSourceProvider, ProviderResult<List<ProviderVideoSource>>?> =
    try {
        provider to provider.getSources(mediaRef)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        detailsLogger.w(e) { "Failed to fetch sources from ${provider.manifest.id.value}" }
        provider to null
    } catch (e: SerializationException) {
        detailsLogger.w(e) { "Failed to fetch sources from ${provider.manifest.id.value}" }
        provider to null
    } catch (e: ResponseException) {
        detailsLogger.w(e) { "Failed to fetch sources from ${provider.manifest.id.value}" }
        provider to null
    } catch (e: IllegalArgumentException) {
        detailsLogger.w(e) { "Failed to fetch sources from ${provider.manifest.id.value}" }
        provider to null
    } catch (e: IllegalStateException) {
        detailsLogger.w(e) { "Failed to fetch sources from ${provider.manifest.id.value}" }
        provider to null
    }

private suspend fun fetchTorrentSources(
    torrentSearcher: TorrentSearcher,
    animeName: String,
    russianName: String?,
): Pair<List<TorrentResult>, Boolean> =
    try {
        torrentSearcher.searchAll(animeName, russianName) to false
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        detailsLogger.w(e) { "Failed to search torrents for $animeName" }
        emptyList<TorrentResult>() to true
    } catch (e: SerializationException) {
        detailsLogger.w(e) { "Failed to search torrents for $animeName" }
        emptyList<TorrentResult>() to true
    } catch (e: ResponseException) {
        detailsLogger.w(e) { "Failed to search torrents for $animeName" }
        emptyList<TorrentResult>() to true
    } catch (e: IllegalArgumentException) {
        detailsLogger.w(e) { "Failed to search torrents for $animeName" }
        emptyList<TorrentResult>() to true
    } catch (e: IllegalStateException) {
        detailsLogger.w(e) { "Failed to search torrents for $animeName" }
        emptyList<TorrentResult>() to true
    }
