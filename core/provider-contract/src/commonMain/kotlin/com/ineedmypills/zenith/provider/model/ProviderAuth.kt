package com.ineedmypills.zenith.provider.model

import kotlinx.serialization.Serializable

@Serializable
public enum class AuthMethod {
    WEB_OAUTH,
    WEBVIEW_COOKIES,
    LOGIN_PASSWORD,
    COOKIES,
    API_TOKEN,
}

@Serializable
public data class ProviderAuthSpec(
    val methods: List<AuthMethod> = emptyList(),
    val oauthUrl: String? = null,
    val webViewUrl: String? = null,
    val tokenUrl: String? = null,
    val cookieHint: String? = null,
    val requiredForSearch: Boolean = false,
)

@Serializable
public data class ProviderAuthPayload(
    val login: String? = null,
    val password: String? = null,
    val cookies: String? = null,
    val token: String? = null,
    val code: String? = null,
    val params: Map<String, String> = emptyMap(),
)

@Serializable
public data class ProviderAccountProfile(
    val isAuthenticated: Boolean = false,
    val username: String? = null,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val statusText: String? = null,
    val method: AuthMethod? = null,
    val profileUrl: String? = null,
)
