package com.ineedmypills.zenith.data

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okio.IOException
import kotlin.time.Clock

public abstract class BaseGoogleDriveAuthSession(
    protected val httpClient: HttpClient,
    protected val authManager: AuthManager,
    protected val appDispatchers: AppDispatchers,
) : GoogleDriveAuthSession {
    protected val mutableAuthState: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override val authState: Flow<Boolean> = mutableAuthState.asStateFlow()

    protected abstract val clientId: String
    protected open val clientSecret: String? get() = null
    protected abstract val redirectUri: String

    protected open fun consumeCodeVerifier(): String? = null

    override suspend fun fetchUserInfo(accessToken: String): Boolean =
        withContext(appDispatchers.io) {
            try {
                val response: GoogleUserInfoResponse =
                    httpClient
                        .get("https://www.googleapis.com/oauth2/v3/userinfo") {
                            header("Authorization", "Bearer $accessToken")
                        }.body()

                val name = response.name ?: response.givenName ?: response.email ?: "Google User"
                authManager.saveGoogleName(name)
                response.picture?.let { authManager.saveGoogleAvatar(it) }
                mutableAuthState.value = true
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Logger.withTag("GoogleDriveAuth").e(e) { "Failed to fetch user info" }
                false
            } catch (e: SerializationException) {
                Logger.withTag("GoogleDriveAuth").e(e) { "Failed to fetch user info" }
                false
            } catch (e: ResponseException) {
                Logger.withTag("GoogleDriveAuth").e(e) { "Failed to fetch user info" }
                false
            } catch (e: IllegalStateException) {
                Logger.withTag("GoogleDriveAuth").e(e) { "Failed to fetch user info" }
                false
            }
        }

    override suspend fun handleAuthorizationResponse(responseUrl: String): Boolean =
        withContext(appDispatchers.io) {
            val input = responseUrl.trim()
            if (input.isBlank()) return@withContext false

            val code =
                if (input.contains("code=")) {
                    input.substringAfter("code=").substringBefore("&")
                } else {
                    input
                }

            if (code.startsWith("ya29.")) {
                authManager.saveGoogleTokens(accessToken = code, refreshToken = null)
                return@withContext fetchUserInfo(code)
            }

            val formParameters = buildAuthCodeParameters(code)
            val response = requestToken(formParameters, errorLabel = "Token exchange")
            if (response == null) {
                mutableAuthState.value = false
                return@withContext false
            }

            saveTokenResponse(response, fallbackRefreshToken = authManager.getGoogleRefreshToken())
            fetchUserInfo(response.accessToken)
            mutableAuthState.value = true
            true
        }

    override suspend fun getValidAccessToken(): String? =
        withContext(appDispatchers.io) {
            val currentToken = authManager.getGoogleAccessToken()
            val expiration = authManager.getGoogleTokenExpiration()
            val now = Clock.System.now().toEpochMilliseconds()

            if (!currentToken.isNullOrBlank() && (expiration == 0L || expiration - now > 60_000L)) {
                return@withContext currentToken
            }

            val refreshToken = authManager.getGoogleRefreshToken()
            if (refreshToken.isNullOrBlank()) {
                return@withContext currentToken
            }

            val formParameters = buildRefreshParameters(refreshToken)
            val response = requestToken(formParameters, errorLabel = "Token refresh")
                ?: return@withContext currentToken

            saveTokenResponse(response, fallbackRefreshToken = refreshToken)
            mutableAuthState.value = true
            response.accessToken
        }

    private fun buildAuthCodeParameters(code: String): Parameters {
        val effectiveClientId = clientId
        val effectiveClientSecret = clientSecret
        val verifier = consumeCodeVerifier()
        return Parameters.build {
            append("code", code)
            append("client_id", effectiveClientId)
            effectiveClientSecret?.let { append("client_secret", it) }
            verifier?.let { append("code_verifier", it) }
            append("grant_type", "authorization_code")
            append("redirect_uri", redirectUri)
        }
    }

    private fun buildRefreshParameters(refreshToken: String): Parameters {
        val effectiveClientId = clientId
        val effectiveClientSecret = clientSecret
        return Parameters.build {
            append("client_id", effectiveClientId)
            effectiveClientSecret?.let { append("client_secret", it) }
            append("grant_type", "refresh_token")
            append("refresh_token", refreshToken)
        }
    }

    private suspend fun requestToken(
        formParameters: Parameters,
        errorLabel: String,
    ): GoogleTokenResponse? =
        try {
            val httpResponse =
                httpClient.submitForm(
                    url = "https://oauth2.googleapis.com/token",
                    formParameters = formParameters,
                )
            if (!httpResponse.status.isSuccess()) {
                val bodyText = httpResponse.bodyAsText()
                Logger.withTag("GoogleDriveAuth").e {
                    "$errorLabel failed: status=${httpResponse.status}, body=$bodyText"
                }
                null
            } else {
                httpResponse.body<GoogleTokenResponse>()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Logger.withTag("GoogleDriveAuth").e(e) { "$errorLabel failed" }
            null
        } catch (e: SerializationException) {
            Logger.withTag("GoogleDriveAuth").e(e) { "$errorLabel failed" }
            null
        } catch (e: ResponseException) {
            Logger.withTag("GoogleDriveAuth").e(e) { "$errorLabel failed" }
            null
        } catch (e: IllegalStateException) {
            Logger.withTag("GoogleDriveAuth").e(e) { "$errorLabel failed" }
            null
        }

    private suspend fun saveTokenResponse(
        response: GoogleTokenResponse,
        fallbackRefreshToken: String?,
    ) {
        val expiresAt = Clock.System.now().toEpochMilliseconds() + (response.expiresIn * 1000L)
        authManager.saveGoogleTokens(
            accessToken = response.accessToken,
            refreshToken = response.refreshToken ?: fallbackRefreshToken,
        )
        authManager.saveGoogleTokenExpiration(expiresAt)
    }
}
