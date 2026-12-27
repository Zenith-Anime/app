package com.ineedmypills.zenith.data.network

import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AntiBotDetectorTest {
    @Test
    fun testDetectCloudflareMitigatedHeader() {
        val headers = headersOf("cf-mitigated", "challenge")
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.Forbidden, headers))
    }

    @Test
    fun testDetectCloudflareBypassHeader() {
        val headers = headersOf("cf-chl-bypass", "1")
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.Forbidden, headers))
    }

    @Test
    fun testDetectDDoSGuardHeader() {
        val headers = headersOf("x-ddos-guard", "captcha")
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.Forbidden, headers))
    }

    @Test
    fun testDetectCloudflareForbiddenWithRay() {
        val headers = headersOf(
            HttpHeaders.Server to listOf("cloudflare"),
            "cf-ray" to listOf("8abc1234def"),
        )
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.Forbidden, headers))
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.ServiceUnavailable, headers))
    }

    @Test
    fun testDetectBodyTurnstileAndChallenges() {
        val headers = Headers.Empty
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.Forbidden, headers, "<html><title>Just a moment...</title></html>"))
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.Forbidden, headers, "Please solve challenges.cloudflare.com/turnstile"))
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.Forbidden, headers, "Protected by ddos-guard"))
    }

    @Test
    fun testDetectAnubisChallengeBodyAndCookie() {
        val cookieHeaders = headersOf(HttpHeaders.SetCookie, "techaro.lol-anubis-cookie-verification-abc=123; Path=/")
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.OK, cookieHeaders))

        val body = """<html><link rel="stylesheet" href="/.within.website/x/xess/xess.min.css"></html>"""
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.OK, Headers.Empty, body))
        assertTrue(AntiBotDetector.isChallenge(HttpStatusCode.OK, Headers.Empty, "<script id='anubis_challenge'>{}</script>"))
    }

    @Test
    fun testNormalResponseReturnsFalse() {
        val headers = headersOf(HttpHeaders.Server to listOf("nginx"))
        assertFalse(AntiBotDetector.isChallenge(HttpStatusCode.OK, headers))
        assertFalse(AntiBotDetector.isChallenge(HttpStatusCode.NotFound, headers))
        assertFalse(AntiBotDetector.isChallenge(HttpStatusCode.TooManyRequests, headers))
    }
}
