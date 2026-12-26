package com.ineedmypills.zenith.data.model

import com.ineedmypills.zenith.domain.model.AnimeImage
import com.ineedmypills.zenith.domain.model.Person
import com.ineedmypills.zenith.domain.model.PersonVoiceRole
import com.ineedmypills.zenith.domain.model.PersonWork
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
public data class PersonDto(
    val id: Int = 0,
    val name: String = "",
    val russian: String? = null,
    val image: AnimeImage? = null,
    val url: String? = null,
    val japanese: String? = null,
    @SerialName("job_title") val jobTitle: String? = null,
    @SerialName("birth_on") val birthOn: PersonBirthDateDto? = null,
    val roles: List<PersonRoleItemDto> = emptyList(),
    val works: List<PersonWorkItemDto> = emptyList(),
)

@Serializable
public data class PersonBirthDateDto(val year: Int? = null, val month: Int? = null, val day: Int? = null,)

@Serializable
public data class PersonRoleItemDto(
    val characters: List<CharacterPersonDto> = emptyList(),
    val animes: List<CharacterAnimeDto> = emptyList(),
)

@Serializable
public data class PersonWorkItemDto(val anime: CharacterAnimeDto? = null, val role: String? = null,)

public fun PersonDto.toDomain(): Person =
    Person(
        id = id,
        name = name,
        russian = russian,
        imageUrl = image.resolveHttpUrl(),
        japanese = japanese,
        jobTitle = jobTitle,
        birthDate = birthOn?.formatBirthDate(),
        voiceRoles = roles.toVoiceRoles(),
        works = works.toPersonWorks(),
    )

private fun AnimeImage?.resolveHttpUrl(): String? = (this?.original ?: this?.preview)?.takeIf { it.startsWith("http") }

private fun PersonBirthDateDto.formatBirthDate(): String? =
    if (year != null && month != null && day != null) {
        "${day.toString().padStart(2, '0')}.${month.toString().padStart(2, '0')}.$year"
    } else {
        null
    }

private fun List<PersonRoleItemDto>.toVoiceRoles() =
    mapNotNull { r ->
        val character = r.characters.firstOrNull()
        val anime = r.animes.firstOrNull()
        if (character != null && anime != null) {
            PersonVoiceRole(
                characterId = character.id,
                characterName = character.name,
                characterRussian = character.russian,
                characterImageUrl = character.image.resolveHttpUrl(),
                animeId = anime.id,
                animeName = anime.name,
                animeRussian = anime.russian,
                animePosterUrl = anime.image.resolveHttpUrl(),
            )
        } else {
            null
        }
    }.toImmutableList()

private fun List<PersonWorkItemDto>.toPersonWorks() =
    mapNotNull { w ->
        w.anime?.let { a ->
            PersonWork(
                animeId = a.id,
                animeName = a.name,
                animeRussian = a.russian,
                animePosterUrl = a.image.resolveHttpUrl(),
                role = w.role,
            )
        }
    }.toImmutableList()
