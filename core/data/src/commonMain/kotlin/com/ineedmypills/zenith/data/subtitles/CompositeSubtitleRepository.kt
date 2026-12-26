package com.ineedmypills.zenith.data.subtitles

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.repository.toExternalSubtitle
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.di.BootstrapHttpClient
import com.ineedmypills.zenith.domain.model.ExternalSubtitle
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.SubtitleRepository
import com.ineedmypills.zenith.provider.SubtitleSourceProvider
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.IOException
import okio.Path
import java.util.Base64

@AppScope
public open class CompositeSubtitleRepository
    @Inject
    constructor(
        private val providerRegistry: ProviderRegistry,
        private val playerSettingsManager: PlayerSettingsRepository,
        private val appDispatchers: AppDispatchers,
        private val httpClient: BootstrapHttpClient? = null,
    ) : SubtitleRepository {
        private val logger = Logger.withTag("CompositeSubtitleRepository")

        override suspend fun searchSubtitles(
            query: String,
            languages: String,
            episodeNumber: Int?,
            seasonNumber: Int?,
        ): List<ExternalSubtitle> =
            withContext(appDispatchers.io) {
                val activeProviders = playerSettingsManager.activeSubtitleProviders.value
                val fallbackOrder = playerSettingsManager.subtitleFallbackOrder.value
                logger.d { "Searching subtitles for '$query' (active: $activeProviders, order: $fallbackOrder)" }
                coroutineScope {
                    val enabledProviders =
                        providerRegistry.subtitleProviders().filter { provider ->
                            provider.manifest.name in activeProviders || provider.manifest.id.value in activeProviders
                        }
                    val deferredMap =
                        enabledProviders.associate { provider ->
                            val key = if (provider.manifest.name in
                                activeProviders
                            ) {
                                    provider.manifest.name
                                } else {
                                    provider.manifest.id.value
                                }
                            key to
                                async { searchSingleProvider(provider, query, languages, episodeNumber, seasonNumber) }
                        }
                    orderSearchResults(deferredMap.mapValues { it.value.await() }, activeProviders, fallbackOrder)
                }
            }

        private suspend fun searchSingleProvider(
            provider: SubtitleSourceProvider,
            query: String,
            languages: String,
            episodeNumber: Int?,
            seasonNumber: Int?,
        ): List<ExternalSubtitle> =
            try {
                val res = provider.searchSubtitles(query, languages, episodeNumber, seasonNumber)
                if (res is ProviderResult.Success) res.data.map { it.toExternalSubtitle() } else emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpRequestTimeoutException) {
                logger.w(e) { "Failed to search subtitles for provider ${provider.manifest.name}" }
                emptyList()
            } catch (e: IOException) {
                logger.w(e) { "Failed to search subtitles for provider ${provider.manifest.name}" }
                emptyList()
            } catch (e: ResponseException) {
                logger.w(e) { "Failed to search subtitles for provider ${provider.manifest.name}" }
                emptyList()
            } catch (e: SerializationException) {
                logger.w(e) { "Failed to search subtitles for provider ${provider.manifest.name}" }
                emptyList()
            } catch (e: IllegalStateException) {
                logger.w(e) { "Failed to search subtitles for provider ${provider.manifest.name}" }
                emptyList()
            }

        private fun orderSearchResults(
            providerMap: Map<String, List<ExternalSubtitle>>,
            activeProviders: Set<String>,
            fallbackOrder: List<String>,
        ): List<ExternalSubtitle> {
            val sortedList = mutableListOf<ExternalSubtitle>()
            fallbackOrder
                .filter { it in activeProviders }
                .forEach { key -> providerMap[key]?.let(sortedList::addAll) }
            providerMap.forEach { (key, subs) ->
                if (key !in fallbackOrder && key in activeProviders) {
                    sortedList.addAll(subs)
                }
            }
            return sortedList
        }

        override suspend fun getDownloadLink(fileId: String): String? =
            withContext(appDispatchers.io) {
                val orderedProviders = resolveOrderedProviders()
                for (provider in orderedProviders) {
                    val link = fetchDownloadLink(provider, fileId)
                    if (!link.isNullOrBlank()) {
                        return@withContext if (link.startsWith("data:", ignoreCase = true)) {
                            materializeDataSubtitle(link, format = null)
                        } else {
                            link
                        }
                    }
                }
                null
            }

        override suspend fun resolveSubtitleTrack(subtitle: ExternalSubtitle): String? =
            withContext(appDispatchers.io) {
                val inline = subtitle.inlineContent
                if (!inline.isNullOrBlank()) {
                    val ext = inferSubtitleExtension(subtitle.format, inline, subtitle.directUrl)
                    return@withContext writeTempSubtitle(inline.encodeToByteArray(), ext)
                }
                val rawLink =
                    subtitle.directUrl?.takeIf { it.isNotBlank() }
                        ?: getDownloadLink(subtitle.fileId)
                        ?: return@withContext null
                if (rawLink.startsWith("data:", ignoreCase = true)) {
                    return@withContext materializeDataSubtitle(rawLink, subtitle.format)
                }
                val client = httpClient
                val isHttp =
                    rawLink.startsWith("http://", ignoreCase = true) ||
                        rawLink.startsWith("https://", ignoreCase = true)
                if (subtitle.headers.isNotEmpty() && client != null && isHttp) {
                    return@withContext fetchSubtitleWithHeaders(client, rawLink, subtitle.headers, subtitle.format)
                }
                rawLink
            }

        private suspend fun fetchSubtitleWithHeaders(
            client: BootstrapHttpClient,
            url: String,
            headers: Map<String, String>,
            format: String?,
        ): String? =
            try {
                val bytes =
                    client
                        .get(url) {
                            headers.forEach { (key, value) -> header(key, value) }
                        }.readRawBytes()
                val ext = inferSubtitleExtension(format, bytes.decodeToString(), url)
                writeTempSubtitle(bytes, ext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                logger.w(e) { "Failed to download subtitle with custom headers from $url" }
                null
            } catch (e: ResponseException) {
                logger.w(e) { "Failed to download subtitle with custom headers from $url" }
                null
            }

        private fun materializeDataSubtitle(
            dataUri: String,
            format: String?,
        ): String? {
            val commaIndex = dataUri.indexOf(',')
            if (commaIndex <= 0) return null
            val header = dataUri.substring(5, commaIndex)
            val payload = dataUri.substring(commaIndex + 1).trim()
            val bytes =
                if (header.contains(";base64", ignoreCase = true)) {
                    runCatching { Base64.getDecoder().decode(payload) }.getOrNull() ?: return null
                } else {
                    payload.encodeToByteArray()
                }
            val ext = inferSubtitleExtension(format, bytes.decodeToString(), null)
            return writeTempSubtitle(bytes, ext)
        }

        private fun writeTempSubtitle(
            bytes: ByteArray,
            extension: String,
        ): String {
            val dir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "zenith-subs"
            if (!FileSystem.SYSTEM.exists(dir)) {
                FileSystem.SYSTEM.createDirectories(dir)
            }
            val hash =
                bytes
                    .toByteString()
                    .sha256()
                    .hex()
                    .take(16)
            val target = dir / "sub_$hash.$extension"
            FileSystem.SYSTEM.write(target) { write(bytes) }
            return target.toString()
        }

        private fun inferSubtitleExtension(
            format: String?,
            textPreview: String?,
            urlHint: String?,
        ): String {
            val cleanFormat = format?.trim()?.lowercase()?.removePrefix(".")
            if (cleanFormat in setOf("ass", "ssa", "vtt", "srt")) return cleanFormat.orEmpty()
            val urlExt = urlHint?.substringBefore('?')?.substringAfterLast('.', "")?.lowercase()
            if (urlExt in setOf("ass", "ssa", "vtt", "srt")) return urlExt.orEmpty()
            val trimmed = textPreview?.trimStart().orEmpty()
            return when {
                trimmed.startsWith("[Script Info]", ignoreCase = true) -> "ass"
                trimmed.startsWith("WEBVTT", ignoreCase = true) -> "vtt"
                else -> "srt"
            }
        }

        private fun resolveOrderedProviders(): List<SubtitleSourceProvider> {
            val activeProviders = playerSettingsManager.activeSubtitleProviders.value
            val fallbackOrder = playerSettingsManager.subtitleFallbackOrder.value
            val providers = providerRegistry.subtitleProviders()
            val prioritized =
                fallbackOrder.mapNotNull { key ->
                    providers.firstOrNull { it.manifest.name == key || it.manifest.id.value == key }
                }
            val remaining =
                providers.filter { provider ->
                    val name = provider.manifest.name
                    val id = provider.manifest.id.value
                    name !in fallbackOrder && id !in fallbackOrder && (name in activeProviders || id in activeProviders)
                }
            return prioritized + remaining
        }

        private suspend fun fetchDownloadLink(
            provider: SubtitleSourceProvider,
            fileId: String,
        ): String? =
            try {
                val res = provider.getDownloadLink(fileId)
                (res as? ProviderResult.Success)?.data
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpRequestTimeoutException) {
                logger.w(e) { "Error downloading subtitle link from ${provider.manifest.name}" }
                null
            } catch (e: IOException) {
                logger.w(e) { "Error downloading subtitle link from ${provider.manifest.name}" }
                null
            } catch (e: ResponseException) {
                logger.w(e) { "Error downloading subtitle link from ${provider.manifest.name}" }
                null
            } catch (e: SerializationException) {
                logger.w(e) { "Error downloading subtitle link from ${provider.manifest.name}" }
                null
            } catch (e: IllegalStateException) {
                logger.w(e) { "Error downloading subtitle link from ${provider.manifest.name}" }
                null
            }
    }
