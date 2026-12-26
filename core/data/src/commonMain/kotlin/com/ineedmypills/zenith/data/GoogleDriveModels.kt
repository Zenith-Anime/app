package com.ineedmypills.zenith.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class DriveFile(val id: String, val name: String,)

@Serializable
internal data class FileListResponse(val files: List<DriveFile>,)

@Serializable
internal data class GoogleTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 3600L,
    @SerialName("token_type") val tokenType: String? = null,
)

@Serializable
internal data class GoogleUserInfoResponse(
    val sub: String? = null,
    val name: String? = null,
    @SerialName("given_name") val givenName: String? = null,
    val picture: String? = null,
    val email: String? = null,
)
