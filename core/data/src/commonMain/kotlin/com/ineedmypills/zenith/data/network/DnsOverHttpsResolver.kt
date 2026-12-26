package com.ineedmypills.zenith.data.network

import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.IOException

@Serializable
public data class DohResponse(
    @SerialName("Status") val status: Int,
    @SerialName("Answer") val answer: List<DohAnswer>? = null,
)

@Serializable
public data class DohAnswer(
    @SerialName("name") val name: String,
    @SerialName("type") val type: Int,
    @SerialName("TTL") val ttl: Int,
    @SerialName("data") val data: String,
)

public class DnsOverHttpsResolver(
    private val httpClient: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val dohEndpoint: String = "https://cloudflare-dns.com/dns-query",
) {
    private val logger = Logger.withTag("DoH")

    public suspend fun resolveIps(host: String): List<String> {
        val cleanHost = host
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
        return try {
            val response = httpClient.get(dohEndpoint) {
                parameter("name", cleanHost)
                parameter("type", "A")
                header("Accept", "application/dns-json")
            }
            if (response.status != HttpStatusCode.OK) return emptyList()

            val text = response.bodyAsText()
            val parsed: DohResponse = json.decodeFromString(text)
            parsed.answer
                ?.filter { it.type == 1 }
                ?.map { it.data }
                .orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            logger.w(e) { "Failed to resolve $cleanHost via DoH ($dohEndpoint)" }
            emptyList()
        } catch (e: IOException) {
            logger.w(e) { "Failed to resolve $cleanHost via DoH ($dohEndpoint)" }
            emptyList()
        } catch (e: ResponseException) {
            logger.w(e) { "Failed to resolve $cleanHost via DoH ($dohEndpoint)" }
            emptyList()
        } catch (e: SerializationException) {
            logger.w(e) { "Failed to resolve $cleanHost via DoH ($dohEndpoint)" }
            emptyList()
        } catch (e: IllegalArgumentException) {
            logger.w(e) { "Failed to resolve $cleanHost via DoH ($dohEndpoint)" }
            emptyList()
        }
    }
}
