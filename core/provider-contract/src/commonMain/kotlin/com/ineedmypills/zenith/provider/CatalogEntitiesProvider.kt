package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.ProviderResult
import kotlinx.serialization.Serializable

public interface CatalogEntitiesProvider : ZenithProvider {
    public suspend fun getCharacter(id: String): ProviderResult<CatalogCharacterDetails> =
        ProviderResult.Failure("Character details not supported by this provider")

    public suspend fun getPerson(id: String): ProviderResult<CatalogPersonDetails> =
        ProviderResult.Failure("Person details not supported by this provider")

    public suspend fun getManga(id: String): ProviderResult<CatalogMangaDetails> =
        ProviderResult.Failure("Manga details not supported by this provider")
}

@Serializable
public data class CatalogCharacterAnimeRole(
    val id: String,
    val name: String,
    val russian: String? = null,
    val posterUrl: String? = null,
    val role: String? = null,
)

@Serializable
public data class CatalogCharacterSeiyuu(
    val id: String,
    val name: String,
    val russian: String? = null,
    val imageUrl: String? = null,
)

@Serializable
public data class CatalogCharacterDetails(
    val id: String,
    val name: String,
    val russian: String? = null,
    val imageUrl: String? = null,
    val altName: String? = null,
    val japanese: String? = null,
    val description: String? = null,
    val animes: List<CatalogCharacterAnimeRole> = emptyList(),
    val seiyuu: List<CatalogCharacterSeiyuu> = emptyList(),
)

@Serializable
public data class CatalogPersonVoiceRole(
    val characterId: String,
    val characterName: String,
    val characterRussian: String? = null,
    val characterImageUrl: String? = null,
    val animeId: String,
    val animeName: String,
    val animeRussian: String? = null,
    val animePosterUrl: String? = null,
)

@Serializable
public data class CatalogPersonWork(
    val animeId: String,
    val animeName: String,
    val animeRussian: String? = null,
    val animePosterUrl: String? = null,
    val role: String? = null,
)

@Serializable
public data class CatalogPersonDetails(
    val id: String,
    val name: String,
    val russian: String? = null,
    val imageUrl: String? = null,
    val japanese: String? = null,
    val jobTitle: String? = null,
    val birthDate: String? = null,
    val voiceRoles: List<CatalogPersonVoiceRole> = emptyList(),
    val works: List<CatalogPersonWork> = emptyList(),
)

@Serializable
public data class CatalogMangaRelatedAnime(val relation: String? = null, val anime: CatalogMediaItem? = null,)

@Serializable
public data class CatalogMangaDetails(
    val id: String,
    val name: String,
    val russian: String? = null,
    val imageUrl: String? = null,
    val kind: String? = null,
    val status: String? = null,
    val volumes: Int? = null,
    val chapters: Int? = null,
    val score: Double? = null,
    val description: String? = null,
    val externalUrl: String = "",
    val relatedAnime: List<CatalogMangaRelatedAnime> = emptyList(),
)
