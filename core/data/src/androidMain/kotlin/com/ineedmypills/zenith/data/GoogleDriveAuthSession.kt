package com.ineedmypills.zenith.data

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.http.encodeURLParameter
import me.tatarka.inject.annotations.Inject

@AppScope
public class AndroidGoogleDriveAuthSession
    @Inject
    constructor(
        context: PlatformContext,
        httpClient: HttpClient,
        authManager: AuthManager,
        appDispatchers: AppDispatchers,
    ) : BaseGoogleDriveAuthSession(httpClient, authManager, appDispatchers) {
        private companion object {
            private const val REDIRECT_PATH = "/oauth2redirect"
            private const val SCOPES =
                "https://www.googleapis.com/auth/drive.appdata https://www.googleapis.com/auth/userinfo.profile"
        }

        override val clientId: String get() = Secrets.GOOGLE_DRIVE_ANDROID_CLIENT_ID
        override val redirectUri: String
            get() {
                val scheme = clientId.trim().split('.').reversed().joinToString(".")
                return "$scheme:$REDIRECT_PATH"
            }

        override fun getAuthorizationRequestUrl(): String? {
            val effectiveClientId = clientId.trim()
            if (effectiveClientId.isEmpty()) {
                Logger.withTag("GoogleDriveAuth").e {
                    "Google Drive Android client_id is missing. Set GOOGLE_DRIVE_ANDROID_CLIENT_ID at build time."
                }
                return null
            }
            val encodedScopes = SCOPES.encodeURLParameter()
            val encodedRedirect = redirectUri.encodeURLParameter()
            return "https://accounts.google.com/o/oauth2/v2/auth?" +
                "client_id=${effectiveClientId.encodeURLParameter()}" +
                "&response_type=code" +
                "&scope=$encodedScopes" +
                "&redirect_uri=$encodedRedirect" +
                "&access_type=offline" +
                "&prompt=consent"
        }
    }
