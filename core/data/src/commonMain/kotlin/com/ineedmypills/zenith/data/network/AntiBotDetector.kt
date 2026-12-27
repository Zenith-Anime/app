package com.ineedmypills.zenith.data.network

import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode

public object AntiBotDetector {
    private val challengeBodySignatures =
        listOf(
            "just a moment...",
            "attention required! | cloudflare",
            "challenges.cloudflare.com",
            "cf-browser-verification",
            "ddos-guard",
            "checking your browser before accessing",
            "anubis_challenge",
            "anubis_base_prefix",
            "techaro.lol-anubis",
            "/.within.website/x/xess",
        )

    /**
     * Determines whether an HTTP response indicates an anti-bot challenge (such as Cloudflare Turnstile,
     * Cloudflare Managed Challenge, DDoS-Guard verification, Anubis PoW, or captcha walls).
     */
    public fun isChallenge(
        statusCode: HttpStatusCode,
        headers: Headers,
        bodyPreview: String? = null,
    ): Boolean =
        hasChallengeHeaders(headers) ||
            isChallengeStatusResponse(statusCode, headers) ||
            hasChallengeBodySignature(bodyPreview)

    private fun hasChallengeHeaders(headers: Headers): Boolean =
        headers["cf-mitigated"] != null ||
            headers["cf-chl-bypass"] != null ||
            headers["x-ddos-guard"] != null ||
            headers["ddos-guard"] != null ||
            headers.getAll(HttpHeaders.SetCookie)?.any { it.contains("techaro.lol-anubis", ignoreCase = true) } == true

    private fun isChallengeStatusResponse(
        statusCode: HttpStatusCode,
        headers: Headers,
    ): Boolean {
        if (statusCode != HttpStatusCode.Forbidden && statusCode != HttpStatusCode.ServiceUnavailable) {
            return false
        }
        val server = headers[HttpHeaders.Server]?.lowercase().orEmpty()
        return (server.contains("cloudflare") && headers["cf-ray"] != null) || server.contains("ddos-guard")
    }

    private fun hasChallengeBodySignature(bodyPreview: String?): Boolean {
        if (bodyPreview.isNullOrBlank()) return false
        val lower = bodyPreview.lowercase()
        return challengeBodySignatures.any { lower.contains(it) }
    }
}
