package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.SkipTimingsProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.SkipInterval
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@AppScope
@Inject
public open class DiagnosticTimecodesProber(private val providerRegistry: ProviderRegistry? = null,) {
    public suspend fun probeTimecodes(
        animeId: Int,
        results: MutableList<DiagnosticItemResult>,
    ) {
        val skipProviders = providerRegistry?.skipProviders().orEmpty()
        for (provider in skipProviders) {
            results.add(probeSingleProvider(provider, animeId))
        }
    }

    private suspend fun probeSingleProvider(
        provider: SkipTimingsProvider,
        animeId: Int,
    ): DiagnosticItemResult {
        val start = Clock.System.now().toEpochMilliseconds()
        return try {
            val skipTimes =
                provider.getSkipTimes(
                    mediaRef =
                        MediaRef(
                            id = MediaId(animeId.toString()),
                            externalIds = mapOf(ProviderId("catalog") to animeId.toString()),
                        ),
                    episodeNumber = 1,
                    episodeLength = 1420.0,
                )
            val latency = Clock.System.now().toEpochMilliseconds() - start
            val intervals = if (skipTimes is ProviderResult.Success) skipTimes.data else emptyList()
            buildSuccessResult(provider, intervals, latency)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            timecodeErrorResult(provider, start, e)
        } catch (e: ResponseException) {
            timecodeErrorResult(provider, start, e)
        } catch (e: SerializationException) {
            timecodeErrorResult(provider, start, e)
        } catch (e: IllegalStateException) {
            timecodeErrorResult(provider, start, e)
        } catch (e: IllegalArgumentException) {
            timecodeErrorResult(provider, start, e)
        }
    }

    private fun buildSuccessResult(
        provider: SkipTimingsProvider,
        intervals: List<SkipInterval>,
        latency: Long,
    ): DiagnosticItemResult {
        val opResult = intervals.firstOrNull { it.skipType == "op" }
        val edResult = intervals.firstOrNull { it.skipType == "ed" }
        val details =
            when {
                opResult != null || edResult != null ->
                    listOfNotNull(
                        opResult?.let { "OP: ${it.startTime.toInt()}с-${it.endTime.toInt()}с" },
                        edResult?.let { "ED: ${it.startTime.toInt()}с-${it.endTime.toInt()}с" },
                    ).joinToString(", ")

                intervals.isNotEmpty() -> "Таймкоды получены (${intervals.size})"

                else -> "Таймкоды для серии отсутствуют"
            }
        val providerId = provider.manifest.id.value
        return DiagnosticItemResult(
            id = "${providerId}_api",
            name = "${provider.manifest.name} API",
            category = DiagnosticCategory.TIMECODES,
            playbackStatus = if (intervals.isNotEmpty()) PlaybackStatus.PLAYING else PlaybackStatus.FAILED_NOT_FOUND,
            latencyMs = latency,
            endpointOrUrl = provider.manifest.homepage ?: providerId,
            details = details,
        )
    }

    private fun timecodeErrorResult(
        provider: SkipTimingsProvider,
        start: Long,
        error: Throwable,
    ): DiagnosticItemResult {
        val providerId = provider.manifest.id.value
        return DiagnosticItemResult(
            id = "${providerId}_api",
            name = "${provider.manifest.name} API",
            category = DiagnosticCategory.TIMECODES,
            playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = Clock.System.now().toEpochMilliseconds() - start,
            endpointOrUrl = provider.manifest.homepage ?: providerId,
            details = "Ошибка получения таймкодов ${provider.manifest.name}",
            errorExplanation = NetworkErrorExplainer.explain(error),
        )
    }
}
