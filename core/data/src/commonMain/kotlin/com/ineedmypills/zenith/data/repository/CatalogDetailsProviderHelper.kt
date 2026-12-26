package com.ineedmypills.zenith.data.repository

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.ineedmypills.zenith.domain.model.Character
import com.ineedmypills.zenith.domain.model.CharacterAnimeRole
import com.ineedmypills.zenith.domain.model.CharacterSeiyuu
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.Manga
import com.ineedmypills.zenith.domain.model.Person
import com.ineedmypills.zenith.domain.model.PersonVoiceRole
import com.ineedmypills.zenith.domain.model.PersonWork
import com.ineedmypills.zenith.domain.model.RelatedAnime
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.CatalogCharacterDetails
import com.ineedmypills.zenith.provider.CatalogEntitiesProvider
import com.ineedmypills.zenith.provider.CatalogMangaDetails
import com.ineedmypills.zenith.provider.CatalogPersonDetails
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.plugins.ResponseException
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.serialization.SerializationException
import okio.IOException

internal fun resolveOrderedCatalogEntitiesProviders(
    providerRegistry: ProviderRegistry?,
    playerSettingsManager: PlayerSettingsRepository?,
): List<CatalogEntitiesProvider> {
    if (providerRegistry == null) return emptyList()
    val selectedId = playerSettingsManager?.metadataProvider?.value.orEmpty()
    val selected = selectedId.takeIf(String::isNotBlank)?.let {
        providerRegistry.getCatalogEntitiesProvider(ProviderId(it))
    }
    if (selected != null) return listOf(selected)
    return providerRegistry.catalogEntitiesProviders()
}

internal suspend fun <T> queryCatalogEntitiesProviders(
    providerRegistry: ProviderRegistry?,
    playerSettingsManager: PlayerSettingsRepository?,
    fetch: suspend (CatalogEntitiesProvider) -> ProviderResult<T>,
): T? {
    for (provider in resolveOrderedCatalogEntitiesProviders(providerRegistry, playerSettingsManager)) {
        val result = fetch(provider)
        if (result is ProviderResult.Success) {
            return result.data
        }
    }
    return null
}

internal suspend fun <T> runCatalogNetworkCall(
    fallbackMessage: String,
    block: suspend () -> T,
): Either<DomainError, T> {
    fun failure(
        e: Throwable
    ): Either<DomainError, T> = DomainError.Network(message = e.message ?: fallbackMessage, cause = e).left()

    return try {
        block().right()
    } catch (e: TimeoutCancellationException) {
        failure(e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        failure(e)
    } catch (e: SerializationException) {
        failure(e)
    } catch (e: ResponseException) {
        failure(e)
    } catch (e: NoTransformationFoundException) {
        failure(e)
    } catch (e: IllegalArgumentException) {
        failure(e)
    } catch (e: IllegalStateException) {
        failure(e)
    }
}

internal fun String.toStableIntId(): Int = toIntOrNull() ?: hashCode()

internal fun CatalogCharacterDetails.toDomain(): Character =
    Character(
        id = id.toStableIntId(),
        name = name,
        russian = russian,
        imageUrl = imageUrl,
        altName = altName,
        japanese = japanese,
        description = description,
        animes = animes
            .map { role ->
                CharacterAnimeRole(
                    id = role.id.toStableIntId(),
                    name = role.name,
                    russian = role.russian,
                    posterUrl = role.posterUrl,
                    role = role.role,
                )
            }.toImmutableList(),
        seiyuu = seiyuu
            .map { actor ->
                CharacterSeiyuu(
                    id = actor.id.toStableIntId(),
                    name = actor.name,
                    russian = actor.russian,
                    imageUrl = actor.imageUrl,
                )
            }.toImmutableList(),
    )

internal fun CatalogPersonDetails.toDomain(): Person =
    Person(
        id = id.toStableIntId(),
        name = name,
        russian = russian,
        imageUrl = imageUrl,
        japanese = japanese,
        jobTitle = jobTitle,
        birthDate = birthDate,
        voiceRoles = voiceRoles
            .map { role ->
                PersonVoiceRole(
                    characterId = role.characterId.toStableIntId(),
                    characterName = role.characterName,
                    characterRussian = role.characterRussian,
                    characterImageUrl = role.characterImageUrl,
                    animeId = role.animeId.toStableIntId(),
                    animeName = role.animeName,
                    animeRussian = role.animeRussian,
                    animePosterUrl = role.animePosterUrl,
                )
            }.toImmutableList(),
        works = works
            .map { work ->
                PersonWork(
                    animeId = work.animeId.toStableIntId(),
                    animeName = work.animeName,
                    animeRussian = work.animeRussian,
                    animePosterUrl = work.animePosterUrl,
                    role = work.role,
                )
            }.toImmutableList(),
    )

internal fun CatalogMangaDetails.toDomain(sourceProviderId: ProviderId? = null): Manga =
    Manga(
        id = id.toStableIntId(),
        name = name,
        russian = russian,
        imageUrl = imageUrl,
        kind = kind,
        status = status,
        volumes = volumes,
        chapters = chapters,
        score = score,
        description = description,
        externalUrl = externalUrl,
        relatedAnime = relatedAnime
            .mapNotNull { rel ->
                val anime = rel.anime?.toAnime(sourceProviderId) ?: return@mapNotNull null
                RelatedAnime(
                    relation = rel.relation.orEmpty(),
                    relationRussian = rel.relation.orEmpty(),
                    anime = anime,
                )
            }.toImmutableList(),
    )
