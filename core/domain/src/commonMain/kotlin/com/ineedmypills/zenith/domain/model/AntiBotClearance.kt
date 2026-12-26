package com.ineedmypills.zenith.domain.model

import kotlinx.serialization.Serializable

@Serializable
public data class AntiBotClearance(val host: String, val cookies: String, val userAgent: String,)

public data class AntiBotChallengeRequest(val providerId: String, val host: String, val url: String,)
