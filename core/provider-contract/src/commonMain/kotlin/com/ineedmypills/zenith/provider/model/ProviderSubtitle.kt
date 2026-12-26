package com.ineedmypills.zenith.provider.model

import kotlinx.serialization.Serializable

@Serializable
public data class ProviderSubtitle(
    val fileId: String = "",
    val language: String,
    val releaseName: String,
    val isHearingImpaired: Boolean = false,
    val isAiTranslated: Boolean = false,
    val downloadCount: Int = 0,
    val directUrl: String? = null,
    val provider: String = "",
    val headers: Map<String, String> = emptyMap(),
    val inlineContent: String? = null,
    val format: String? = null,
)
