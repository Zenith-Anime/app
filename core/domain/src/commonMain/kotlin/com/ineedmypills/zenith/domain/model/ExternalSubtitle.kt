package com.ineedmypills.zenith.domain.model

public data class ExternalSubtitle(
    val fileId: String = "",
    val language: String,
    val releaseName: String,
    val isHearingImpaired: Boolean = false,
    val isAiTranslated: Boolean = false,
    val downloadCount: Int = 0,
    val directUrl: String? = null,
    val provider: String = "External",
    val headers: Map<String, String> = emptyMap(),
    val inlineContent: String? = null,
    val format: String? = null,
)
