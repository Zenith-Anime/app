package com.ineedmypills.zenith.data.repository

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.model.HomeDataResult
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult

private val logger = Logger.withTag("AnimeRepositoryHomeDelegate")
private const val HOME_CACHE_TTL_MILLIS = 6 * 3600 * 1000L

internal suspend fun fetchHomeDataDelegate(
    providerRegistry: ProviderRegistry,
    preferredCatalogId: String?,
    cacheManager: InMemoryAnimeCache,
    forceRefresh: Boolean,
): HomeDataResult {
    val catalog =
        resolveHomeCatalog(providerRegistry, preferredCatalogId) ?: return HomeDataResult(emptyList(), emptyList())
    val providerId = catalog.manifest.id
    val trendingCacheKey = "trending_${providerId.value}"
    val seasonalCacheKey = "seasonal_${providerId.value}"

    if (!forceRefresh) {
        getCachedHomeData(cacheManager, trendingCacheKey, seasonalCacheKey, providerId.value)?.let { return it }
    }

    val result = fetchSectionsFromCatalog(catalog)
    if (result.trending.isNotEmpty() || result.seasonal.isNotEmpty()) {
        (result.trending + result.seasonal).forEach { cacheManager.preCacheDetails(it) }
        cacheManager.setCache(trendingCacheKey, result.trending)
        cacheManager.setCache(seasonalCacheKey, result.seasonal)
    } else {
        logger.w { "Catalog '${providerId.value}' home data returned 0 trending and 0 seasonal items" }
    }
    return result
}

private fun resolveHomeCatalog(
    providerRegistry: ProviderRegistry,
    preferredCatalogId: String?,
): CatalogProvider? {
    val preferredId = preferredCatalogId?.takeIf(String::isNotBlank)?.let { ProviderId(it) }
    val catalog =
        if (preferredId != null) {
            providerRegistry.getCatalogProvider(preferredId)
        } else {
            providerRegistry.catalogProviders().firstOrNull()
        }
    if (catalog == null) {
        val available = providerRegistry.catalogProviders().map { it.manifest.id.value }
        logger.w {
            "No catalog provider found to fetch home data (preferredCatalogId=${preferredCatalogId.orEmpty()}, available=$available)"
        }
    }
    return catalog
}

private suspend fun getCachedHomeData(
    cacheManager: InMemoryAnimeCache,
    trendingCacheKey: String,
    seasonalCacheKey: String,
    providerIdValue: String,
): HomeDataResult? {
    val cachedTrending = cacheManager.getCache(trendingCacheKey, HOME_CACHE_TTL_MILLIS)
    val cachedSeasonal = cacheManager.getCache(seasonalCacheKey, HOME_CACHE_TTL_MILLIS)
    if (cachedTrending == null || cachedSeasonal == null) return null
    if (cachedTrending.isEmpty() && cachedSeasonal.isEmpty()) return null
    logger.d {
        "Returning cached home data for '$providerIdValue' (${cachedTrending.size} trending, ${cachedSeasonal.size} seasonal)"
    }
    return HomeDataResult(cachedTrending, cachedSeasonal)
}

private suspend fun fetchSectionsFromCatalog(catalog: CatalogProvider): HomeDataResult {
    val providerId = catalog.manifest.id
    logger.d { "Fetching home sections from catalog '${providerId.value}'" }
    val sections =
        when (val sectionsResult = catalog.getHomeSections()) {
            is ProviderResult.Success -> {
                logger.d { "Catalog '${providerId.value}' returned ${sectionsResult.data.size} home sections" }
                sectionsResult.data
            }

            is ProviderResult.Failure -> {
                logger.e { "Failed to get home sections from catalog '${providerId.value}': ${sectionsResult.message}" }
                emptyList()
            }
        }
    val trending = sections
        .firstOrNull()
        ?.items
        ?.map { it.toAnime(providerId) }
        .orEmpty()
    val seasonal = sections
        .getOrNull(1)
        ?.items
        ?.map { it.toAnime(providerId) }
        .orEmpty()
    return HomeDataResult(trending, seasonal)
}
