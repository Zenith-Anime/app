package com.ineedmypills.zenith.navigation

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.ineedmypills.zenith.domain.model.AntiBotChallengeRequest
import com.ineedmypills.zenith.domain.model.AntiBotClearance
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private val CLEARANCE_COOKIE_MARKERS = listOf("cf_clearance=", "ddg2=", "__ddg1_=", "techaro.lol-anubis-auth-")

private fun hasClearanceCookie(cookies: String): Boolean =
    cookies.split(";").any { part ->
        val trimmed = part.trim()
        val eqIndex = trimmed.indexOf('=')
        if (eqIndex <= 0) return@any false
        val value = trimmed.substring(eqIndex + 1).trim()
        value.isNotEmpty() && CLEARANCE_COOKIE_MARKERS.any { trimmed.startsWith(it, ignoreCase = true) }
    }

@Composable
internal actual fun PlatformAntiBotChallengeBody(
    request: AntiBotChallengeRequest,
    onVerify: (AntiBotClearance) -> Unit,
    onCancel: () -> Unit,
) {
    val currentOnVerify by rememberUpdatedState(onVerify)
    var webView: WebView? by remember { mutableStateOf(null) }

    LaunchedEffect(webView, request.host) {
        val view = webView ?: return@LaunchedEffect
        val cookieManager = CookieManager.getInstance()
        while (true) {
            val currentUrl = view.url
            val cookies = currentUrl?.let { cookieManager.getCookie(it) }
            if (!cookies.isNullOrBlank() && hasClearanceCookie(cookies)) {
                cookieManager.flush()
                currentOnVerify(
                    AntiBotClearance(
                        host = request.host,
                        cookies = cookies,
                        userAgent = view.settings.userAgentString,
                    ),
                )
                return@LaunchedEffect
            }
            delay(500.milliseconds)
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                @android.annotation.SuppressLint("SetJavaScriptEnabled")
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        req: WebResourceRequest?,
                    ): Boolean = !isSafeWebUrl(req?.url?.toString())
                }
                if (isSafeWebUrl(request.url)) {
                    loadUrl(request.url)
                }
                webView = this
            }
        },
    )
}
