package com.ineedmypills.zenith.data.usecase.player

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.data.player.DynamicStreamProxy
import com.ineedmypills.zenith.domain.model.ResolutionResult
import com.ineedmypills.zenith.domain.model.parseQualityRank
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.TorrentClient
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.provider.StreamExtractorRegistry
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.ProviderEpisode
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderMediaStream
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import kotlin.time.Clock

private const val CACHE_TTL_MS = 1_200_000L
private const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
private val DIRECT_MEDIA_FORMATS = setOf("mp4", "hls", "dash", "webm", "mkv")

private data class CachedResolution(val result: ResolutionResult.Success, val expiresAtMs: Long,)

private data class ExtractCandidate(val url: String, val referer: String?,)

@Inject
public class DefaultResolveEpisodeUrlUseCase(
    private val repository: AnimeRepository,
    private val torrentEngine: TorrentClient,
    private val appDispatchers: AppDispatchers,
    private val httpClient: HttpClient,
    private val providerRegistry: ProviderRegistry? = null,
    private val streamExtractorRegistry: StreamExtractorRegistry? = null,
    private val dynamicStreamProxy: DynamicStreamProxy? = null,
) : ResolveEpisodeUrlUseCase {
    private val logger = Logger.withTag("ZenithResolver")
    private val cacheMutex = Mutex()
    private val cacheMap = mutableMapOf<String, CachedResolution>()

    override suspend operator fun invoke(
        mediaId: MediaId,
        url: String,
        episodeNumber: Int,
        providerId: ProviderId,
    ): ResolutionResult =
        withContext(appDispatchers.io) {
            val cacheKey = "${providerId.value}:$episodeNumber:$url"
            val now = Clock.System.now().toEpochMilliseconds()
            getCachedResolution(cacheKey, now)?.let { return@withContext it }
            resolveLocalFileIfPresent(url)?.let { return@withContext it }

            val (providerResolved, candidate) = resolveViaMediaProvider(providerId, episodeNumber, url, cacheKey, now)
            if (providerResolved != null) return@withContext providerResolved

            resolveCandidateFallback(providerId, episodeNumber, url, candidate, cacheKey, now)
        }

    private suspend fun getCachedResolution(
        cacheKey: String,
        now: Long,
    ): ResolutionResult.Success? =
        cacheMutex.withLock {
            val entry = cacheMap[cacheKey]
            if (entry != null && now < entry.expiresAtMs) entry.result else null
        }

    private suspend fun storeInCache(
        cacheKey: String,
        now: Long,
        res: ResolutionResult.Success,
    ): ResolutionResult.Success {
        cacheMutex.withLock {
            cacheMap[cacheKey] = CachedResolution(res, now + CACHE_TTL_MS)
        }
        return res
    }

    private fun resolveLocalFileIfPresent(url: String): ResolutionResult.Success? {
        if (!url.startsWith("file://")) return null
        val cleanLocalPath = url.removePrefix("file://")
        val fileExists = runCatching { FileSystem.SYSTEM.exists(cleanLocalPath.toPath()) }.getOrDefault(false)
        return if (fileExists) ResolutionResult.Success(url = url, qualities = mapOf("Auto" to url)) else null
    }

    private suspend fun resolveViaMediaProvider(
        providerId: ProviderId,
        episodeNumber: Int,
        url: String,
        cacheKey: String,
        now: Long,
    ): Pair<ResolutionResult?, ExtractCandidate> {
        val defaultCandidate = ExtractCandidate(url, null)
        if (providerId == ProviderId("torrent") || providerRegistry == null) return null to defaultCandidate
        val mediaProvider = providerRegistry.getMediaProvider(providerId) ?: return null to defaultCandidate

        val streamRes = fetchProviderStreams(mediaProvider, providerId, episodeNumber, url)
        if (streamRes !is ProviderResult.Success || streamRes.data.isEmpty()) return null to defaultCandidate

        val sortedStreams = streamRes.data.sortedByDescending { parseQualityRank(it.quality) }
        val bestStream = sortedStreams.first()
        if (isDirectMediaStream(bestStream)) {
            return buildDirectStreamResult(sortedStreams, bestStream, cacheKey, now) to defaultCandidate
        }
        val nextCandidate =
            if (bestStream.url.isNotBlank()) {
                ExtractCandidate(bestStream.url, bestStream.headers["Referer"] ?: bestStream.headers["referer"])
            } else {
                defaultCandidate
            }
        return null to nextCandidate
    }

    private suspend fun fetchProviderStreams(
        mediaProvider: com.ineedmypills.zenith.provider.MediaSourceProvider,
        providerId: ProviderId,
        episodeNumber: Int,
        url: String,
    ): ProviderResult<List<ProviderMediaStream>> =
        try {
            mediaProvider.resolveStream(ProviderEpisode(number = episodeNumber, url = url, providerId = providerId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            logProviderResolveError(providerId, episodeNumber, e)
        } catch (e: IOException) {
            logProviderResolveError(providerId, episodeNumber, e)
        } catch (e: ResponseException) {
            logProviderResolveError(providerId, episodeNumber, e)
        } catch (e: SerializationException) {
            logProviderResolveError(providerId, episodeNumber, e)
        } catch (e: IllegalStateException) {
            logProviderResolveError(providerId, episodeNumber, e)
        } catch (e: IllegalArgumentException) {
            logProviderResolveError(providerId, episodeNumber, e)
        }

    private fun logProviderResolveError(
        providerId: ProviderId,
        episodeNumber: Int,
        error: Throwable,
    ): ProviderResult.Failure {
        logger.w(error) { "Provider $providerId threw error during resolveStream for episode $episodeNumber" }
        return ProviderResult.Failure(error.message ?: "Failed to resolve stream")
    }

    private fun isDirectMediaStream(stream: ProviderMediaStream): Boolean =
        stream.isHls ||
            stream.format?.lowercase() in DIRECT_MEDIA_FORMATS ||
            stream.session != null ||
            stream.url.contains(".m3u8") ||
            stream.url.contains(".mp4") ||
            stream.url.contains(".mpd") ||
            stream.url.startsWith("file://") ||
            isDataHlsUrl(stream.url)

    private fun isDataHlsUrl(url: String): Boolean =
        url.startsWith("data:application/vnd.apple.mpegurl;base64,", ignoreCase = true) ||
            url.startsWith("data:application/x-mpegurl;base64,", ignoreCase = true)

    private suspend fun buildDirectStreamResult(
        sortedStreams: List<ProviderMediaStream>,
        bestStream: ProviderMediaStream,
        cacheKey: String,
        now: Long,
    ): ResolutionResult.Success {
        val session = bestStream.session
        val isInline = isDataHlsUrl(bestStream.url) || !session?.inlineManifest.isNullOrBlank()
        val needsProxy =
            isInline || (session != null && (session.useLocalProxy || !session.wsUrl.isNullOrBlank()))
        if (needsProxy && dynamicStreamProxy != null) {
            val proxiedUrl =
                dynamicStreamProxy.start(
                    bestStream.url,
                    bestStream.headers,
                    session ?: com.ineedmypills.zenith.provider.model.StreamSessionConfig(useLocalProxy = true),
                )
            return ResolutionResult.Success(
                url = proxiedUrl,
                qualities = mapOf((bestStream.quality ?: "Auto") to proxiedUrl),
                headers = emptyMap(),
                resolution = bestStream.quality,
            )
        }
        dynamicStreamProxy?.stop()
        val qualitiesMap =
            sortedStreams
                .mapNotNull { s -> s.quality?.let { q -> q to s.url } }
                .toMap()
                .ifEmpty { mapOf((bestStream.quality ?: "Auto") to bestStream.url) }
        return storeInCache(
            cacheKey,
            now,
            ResolutionResult.Success(
                url = bestStream.url,
                qualities = qualitiesMap,
                headers = bestStream.headers,
                resolution = bestStream.quality,
            ),
        )
    }

    private fun isTorrentStreamUri(url: String): Boolean =
        url.startsWith("magnet:", ignoreCase = true) ||
            url.startsWith("data:application/x-bittorrent;base64,", ignoreCase = true) ||
            url.contains(".torrent", ignoreCase = true)

    private suspend fun resolveCandidateFallback(
        providerId: ProviderId,
        episodeNumber: Int,
        originalUrl: String,
        candidate: ExtractCandidate,
        cacheKey: String,
        now: Long,
    ): ResolutionResult =
        try {
            if (isTorrentStreamUri(candidate.url)) {
                torrentEngine.start(candidate.url, episodeNumber)
                return ResolutionResult.TorrentStarted
            }
            resolveViaExtractor(candidate, episodeNumber, cacheKey, now)?.let { return it }
            resolveDirectMediaUrl(candidate.url, cacheKey, now)?.let { return it }
            logger.w { "Failed resolving web media for $providerId at $originalUrl" }
            ResolutionResult.Error("Failed to extract video stream from $providerId ($originalUrl)")
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (ignored: Exception) {
            val explanation = NetworkErrorExplainer.explain(ignored)
            logger.w(ignored) { "Failed resolving episode for $providerId ($originalUrl): $explanation" }
            ResolutionResult.Error("Failed to resolve video stream ($providerId): $explanation")
        }

    private suspend fun resolveViaExtractor(
        candidate: ExtractCandidate,
        episodeNumber: Int,
        cacheKey: String,
        now: Long,
    ): ResolutionResult? {
        val registry = streamExtractorRegistry ?: return null
        val extracted = registry.extract(candidate.url, referer = candidate.referer)
        if (extracted !is ProviderResult.Success<List<ProviderMediaStream>> || extracted.data.isEmpty()) return null
        val firstStream = extracted.data.first()
        if (isTorrentStreamUri(firstStream.url)) {
            torrentEngine.start(firstStream.url, episodeNumber)
            return ResolutionResult.TorrentStarted
        }
        val sortedExtracted = extracted.data.sortedByDescending { parseQualityRank(it.quality) }
        return buildDirectStreamResult(sortedExtracted, sortedExtracted.first(), cacheKey, now)
    }

    private suspend fun resolveDirectMediaUrl(
        candidateUrl: String,
        cacheKey: String,
        now: Long,
    ): ResolutionResult.Success? {
        val isDirectUrl =
            candidateUrl.contains(".m3u8") || candidateUrl.contains(".mp4") || candidateUrl.contains(".mpd")
        if (!isDirectUrl) return null
        val defaultReferer =
            runCatching {
                val parsed = Url(candidateUrl)
                if (parsed.host.isNotBlank()) "${parsed.protocol.name}://${parsed.host}/" else null
            }.getOrNull()
        val headers =
            buildMap {
                if (defaultReferer != null) put("Referer", defaultReferer)
                put("User-Agent", DEFAULT_USER_AGENT)
            }
        return storeInCache(
            cacheKey,
            now,
            ResolutionResult.Success(
                url = candidateUrl,
                qualities = mapOf("auto" to candidateUrl),
                headers = headers,
            ),
        )
    }
}
