package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.model.ResolutionResult
import com.ineedmypills.zenith.domain.model.StreamProbeResult
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.ProviderId
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@AppScope
@Inject
public open class DiagnosticSourcesProber(
    private val resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
    private val headlessMediaProbeEngine: HeadlessMediaProbeEngine,
) {
    public suspend fun probeSources(
        parserName: String,
        animeId: Int,
        fetchSources: suspend () -> List<VideoSource>,
        providerId: ProviderId,
        results: MutableList<DiagnosticItemResult>,
    ) {
        val start = Clock.System.now().toEpochMilliseconds()
        try {
            val sources = fetchSources()
            val fetchLatency = Clock.System.now().toEpochMilliseconds() - start
            results.add(buildParserSummary(parserName, sources, fetchLatency))
            if (sources.isEmpty()) return
            for (source in sources.distinctBy { it.translationName }.take(3)) {
                probeSourceEpisode(parserName, animeId, source)?.let(results::add)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            results.add(parserFailureResult(parserName, start, e))
        } catch (e: ResponseException) {
            results.add(parserFailureResult(parserName, start, e))
        } catch (e: SerializationException) {
            results.add(parserFailureResult(parserName, start, e))
        } catch (e: IllegalStateException) {
            results.add(parserFailureResult(parserName, start, e))
        } catch (e: IllegalArgumentException) {
            results.add(parserFailureResult(parserName, start, e))
        }
    }

    private fun buildParserSummary(
        parserName: String,
        sources: List<VideoSource>,
        fetchLatency: Long,
    ): DiagnosticItemResult {
        val totalEpisodes = sources.maxOfOrNull { it.episodes.size } ?: 0
        return DiagnosticItemResult(
            id = "${parserName.lowercase()}_parser",
            name = "$parserName Parser",
            category = DiagnosticCategory.PARSER,
            playbackStatus = if (sources.isNotEmpty()) PlaybackStatus.PLAYING else PlaybackStatus.FAILED_NOT_FOUND,
            latencyMs = fetchLatency,
            endpointOrUrl = "api/parser/$parserName",
            details =
                if (sources.isNotEmpty()) {
                    "Найдено озвучек: ${sources.size} (эпизодов: $totalEpisodes)"
                } else {
                    "Озвучки и релизы не найдены"
                },
        )
    }

    private suspend fun probeSourceEpisode(
        parserName: String,
        animeId: Int,
        source: VideoSource,
    ): DiagnosticItemResult? {
        val ep = source.episodes.firstOrNull() ?: return null
        val epStart = Clock.System.now().toEpochMilliseconds()
        val resolution =
            try {
                resolveEpisodeUrlUseCase(MediaId(animeId.toString()), ep.url, ep.number, source.providerId)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }
        if (resolution !is ResolutionResult.Success) {
            return buildStreamErrorResult(parserName, source.translationName, ep.number, ep.url, epStart, resolution)
        }
        val probe = headlessMediaProbeEngine.probeStream(
            resolution.url, resolution.headers,
            resolution.resolution ?: "auto"
        )
        return buildStreamSuccessResult(parserName, source.translationName, ep.number, resolution.headers, probe)
    }

    private fun buildStreamErrorResult(
        parserName: String,
        translationName: String,
        episodeNumber: Int,
        episodeUrl: String,
        epStart: Long,
        resolution: ResolutionResult?,
    ): DiagnosticItemResult =
        DiagnosticItemResult(
            id = "${parserName.lowercase()}_${translationName}_ep${episodeNumber}_err",
            name = parserName,
            category = DiagnosticCategory.STREAM_RESOLVER,
            translationName = translationName,
            episodeNumber = episodeNumber,
            playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = Clock.System.now().toEpochMilliseconds() - epStart,
            endpointOrUrl = episodeUrl,
            details = "Сбой резолвера потока",
            errorExplanation =
                (resolution as? ResolutionResult.Error)?.message ?: "Не удалось разрешить URL видеопотока",
        )

    private fun buildStreamSuccessResult(
        parserName: String,
        translationName: String,
        episodeNumber: Int,
        requestHeaders: Map<String, String>,
        probe: StreamProbeResult,
    ): DiagnosticItemResult =
        DiagnosticItemResult(
            id = "${parserName.lowercase()}_${translationName}_ep$episodeNumber",
            name = parserName,
            category = DiagnosticCategory.STREAM_RESOLVER,
            translationName = translationName,
            episodeNumber = episodeNumber,
            playbackStatus = if (probe.isPlayable) PlaybackStatus.PLAYING else PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = probe.latencyMs,
            endpointOrUrl = probe.url,
            details =
                if (probe.isPlayable) {
                    "${probe.format} [${probe.resolution}], HTTP ${probe.httpStatus ?: 200}"
                } else {
                    "Поток не отвечает"
                },
            errorExplanation = probe.errorExplanation,
            httpStatus = probe.httpStatus,
            headers = probe.headers,
            requestHeaders = requestHeaders,
            format = probe.format,
            resolution = probe.resolution,
        )

    private fun parserFailureResult(
        parserName: String,
        start: Long,
        error: Throwable,
    ): DiagnosticItemResult =
        DiagnosticItemResult(
            id = "${parserName.lowercase()}_err",
            name = "$parserName Parser",
            category = DiagnosticCategory.PARSER,
            playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = Clock.System.now().toEpochMilliseconds() - start,
            endpointOrUrl = "parser/$parserName",
            details = "Ошибка выполнения парсера",
            errorExplanation = NetworkErrorExplainer.explain(error),
        )
}
