package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.CatalogContentPolicy
import com.ineedmypills.zenith.provider.model.FilterGroup
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import kotlinx.serialization.Serializable

public interface CatalogProvider : ZenithProvider {
    public suspend fun search(
        query: String,
        page: Int = 1,
        pageSize: Int = 20,
        filters: Map<String, String> = emptyMap(),
    ): ProviderResult<CatalogSearchResult>

    public suspend fun getDetails(
        mediaRef: MediaRef,
    ): ProviderResult<CatalogMediaDetails>

    public suspend fun getHomeSections(): ProviderResult<List<CatalogSection>>

    public suspend fun getRelated(
        mediaRef: MediaRef,
    ): ProviderResult<List<CatalogMediaItem>> = ProviderResult.Success(emptyList())

    public suspend fun getFilters(): ProviderResult<List<FilterGroup>> = ProviderResult.Success(emptyList())

    public suspend fun getContentPolicy(): ProviderResult<CatalogContentPolicy> = ProviderResult.Success(CatalogContentPolicy())
}

@Serializable
public data class CatalogSearchResult(
    val items: List<CatalogMediaItem> = emptyList(),
    val hasNextPage: Boolean = false,
)

@Serializable
public data class CatalogMediaItem(
    val mediaRef: MediaRef,
    val title: String,
    val originalTitle: String? = null,
    val posterUrl: String? = null,
    val score: Double? = null,
    val year: Int? = null,
    val totalEpisodes: Int? = null,
)

@Serializable
public data class CatalogMediaDetails(
    val mediaRef: MediaRef,
    val title: String,
    val originalTitle: String? = null,
    val description: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val score: Double? = null,
    val year: Int? = null,
    val episodesCount: Int? = null,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val status: String? = null,
)

@Serializable
public data class CatalogSection(val title: String, val items: List<CatalogMediaItem> = emptyList(),)
