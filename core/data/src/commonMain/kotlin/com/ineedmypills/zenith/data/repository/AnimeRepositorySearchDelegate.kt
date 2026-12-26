package com.ineedmypills.zenith.data.repository

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.local.AnimeFtsEntity
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeFtsDao
import com.ineedmypills.zenith.data.local.dao.safeSearchMediaIds
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import okio.IOException

private val logger = Logger.withTag("AnimeRepositorySearchDelegate")

internal suspend fun fetchPopularAnimeDelegate(
    catalogs: List<CatalogProvider>,
    cacheManager: InMemoryAnimeCache,
    page: Int,
    limit: Int,
): List<Anime> {
    if (catalogs.isEmpty()) {
        logger.w { "No catalog providers available for getPopularAnime" }
        return emptyList()
    }
    for (catalog in catalogs) {
        val list = queryCatalogSearch(catalog, query = "", page = page, limit = limit, filters = emptyMap())
        if (!list.isNullOrEmpty()) {
            list.forEach { cacheManager.preCacheDetails(it) }
            return list
        }
    }
    return emptyList()
}

internal data class AnimeSearchRequest(
    val query: String,
    val limit: Int,
    val page: Int,
    val filters: Map<String, String> = emptyMap(),
)

internal data class AnimeSearchDelegateDeps(
    val catalogs: List<CatalogProvider>,
    val activeCatalogId: String,
    val cacheManager: InMemoryAnimeCache,
    val animeFtsDao: ZenithAnimeFtsDao,
    val applicationScope: CoroutineScope,
    val appDispatchers: AppDispatchers,
)

internal suspend fun searchAnimesDelegate(
    request: AnimeSearchRequest,
    deps: AnimeSearchDelegateDeps,
): List<Anime> {
    if (deps.catalogs.isEmpty()) {
        logger.w { "No catalog providers available for searchAnimes('${request.query}')" }
        return emptyList()
    }
    for (catalog in deps.catalogs) {
        val list =
            queryCatalogSearch(catalog, query = request.query, page = request.page, limit = request.limit, filters = request.filters)
        if (!list.isNullOrEmpty()) {
            list.forEach { deps.cacheManager.preCacheDetails(it) }
            indexSearchResults(deps.animeFtsDao, deps.applicationScope, deps.appDispatchers, list)
            return list
        }
    }
    return searchLocalFtsFallback(deps.animeFtsDao, deps.cacheManager, deps.activeCatalogId, request.query)
}

private suspend fun queryCatalogSearch(
    catalog: CatalogProvider,
    query: String,
    page: Int,
    limit: Int,
    filters: Map<String, String>,
): List<Anime>? =
    try {
        when (val result = catalog.search(query = query, page = page, pageSize = limit, filters = filters)) {
            is ProviderResult.Success -> {
                if (result.data.items.isNotEmpty()) {
                    result.data.items.map { it.toAnime(catalog.manifest.id) }
                } else {
                    logger.d { "Catalog ${catalog.manifest.id.value} returned 0 search items for '$query'" }
                    null
                }
            }

            is ProviderResult.Failure -> {
                logger.w {
                    "Catalog ${catalog.manifest.id.value} returned search failure for '$query': ${result.message}"
                }
                null
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        logger.w(e) { "Catalog ${catalog.manifest.id.value} failed search '$query', trying fallback" }
        null
    } catch (e: SerializationException) {
        logger.w(e) { "Catalog ${catalog.manifest.id.value} failed search '$query', trying fallback" }
        null
    } catch (e: ResponseException) {
        logger.w(e) { "Catalog ${catalog.manifest.id.value} failed search '$query', trying fallback" }
        null
    } catch (e: IllegalArgumentException) {
        logger.w(e) { "Catalog ${catalog.manifest.id.value} failed search '$query', trying fallback" }
        null
    } catch (e: IllegalStateException) {
        logger.w(e) { "Catalog ${catalog.manifest.id.value} failed search '$query', trying fallback" }
        null
    }

private fun indexSearchResults(
    animeFtsDao: ZenithAnimeFtsDao,
    applicationScope: CoroutineScope,
    appDispatchers: AppDispatchers,
    list: List<Anime>,
) {
    applicationScope.launch(appDispatchers.io) {
        animeFtsDao.insertAll(
            list.map { anime ->
                AnimeFtsEntity(
                    rowId = 0,
                    mediaId = anime.mediaId.value,
                    russian = anime.russian.orEmpty(),
                    english = anime.name,
                    romaji = "",
                    synonyms = anime.mediaRef.alternateTitles.joinToString(" "),
                    synopsis = anime.description.orEmpty(),
                )
            },
        )
    }
}

private suspend fun searchLocalFtsFallback(
    animeFtsDao: ZenithAnimeFtsDao,
    cacheManager: InMemoryAnimeCache,
    activeCatalogId: String,
    query: String,
): List<Anime> {
    val ftsMatches = animeFtsDao.safeSearchMediaIds(query)
    if (ftsMatches.isEmpty()) return emptyList()
    return ftsMatches.mapNotNull { mediaId ->
        mediaId.toIntOrNull()?.let { id ->
            cacheManager.getAnimeDetailsForProvider(id, activeCatalogId)?.first
                ?: cacheManager.detailCache.get(id)?.takeIf { cached ->
                    val source = cached.sourceCatalogProviderId()
                    source == null || source.equals(activeCatalogId, ignoreCase = true)
                }
        }
    }
}
