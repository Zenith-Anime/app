package com.ineedmypills.zenith.domain.model

import kotlinx.serialization.Serializable

/**
 * Related anime connection representation.
 */
@Serializable
public data class RelatedAnime(
    /** Relation type. */
    val relation: String = "",
    /** Relation description in Russian. */
    @kotlinx.serialization.SerialName("relationRu") val relationRussian: String = "",
    /** The target anime item. */
    val anime: Anime? = null,
)
