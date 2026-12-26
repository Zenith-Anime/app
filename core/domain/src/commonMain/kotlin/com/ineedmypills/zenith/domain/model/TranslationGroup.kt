package com.ineedmypills.zenith.domain.model
import kotlinx.serialization.Serializable

@Serializable
public data class TranslationGroup(
    val name: String,
    val type: TranslationType,
    val players: List<VideoSource>,
    val studios: List<DubbingStudio> = emptyList(),
)
