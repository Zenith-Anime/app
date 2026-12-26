package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.di.BootstrapHttpClient
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@AppScope
@Inject
public open class DiagnosticPostersProber(
    private val client: BootstrapHttpClient,
    private val providerRegistry: ProviderRegistry,
    private val playerSettingsRepository: PlayerSettingsRepository,
) {
    public suspend fun probePosters(
        animeId: Int,
        titleEn: String,
        titleRu: String?,
        results: MutableList<DiagnosticItemResult>,
    ) {
        val selectedId = playerSettingsRepository.metadataProvider.value
        val catalog = selectedId.takeIf(String::isNotBlank)?.let { providerRegistry.getCatalogProvider(ProviderId(it)) }
        val catalogName = catalog?.manifest?.name ?: "Catalog"

        probeSinglePoster(
            id = "poster_catalog",
            providerName = "$catalogName Poster",
            results = results,
            fetchUrl = {
                val details = catalog?.getDetails(MediaRef(MediaId(animeId.toString())))
                (details as? ProviderResult.Success)?.data?.posterUrl?.let { url ->
                    if (url.startsWith("//")) "https:$url" else url
                }
            },
        )
    }

    private suspend fun probeSinglePoster(
        id: String,
        providerName: String,
        results: MutableList<DiagnosticItemResult>,
        fetchUrl: suspend () -> String?,
    ) {
        val start = Clock.System.now().toEpochMilliseconds()
        val result =
            try {
                executePosterProbe(id, providerName, start, fetchUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                posterErrorResult(id, providerName, start, e)
            } catch (e: ResponseException) {
                posterErrorResult(id, providerName, start, e)
            } catch (e: SerializationException) {
                posterErrorResult(id, providerName, start, e)
            } catch (e: IllegalStateException) {
                posterErrorResult(id, providerName, start, e)
            } catch (e: IllegalArgumentException) {
                posterErrorResult(id, providerName, start, e)
            }
        results.add(result)
    }

    private suspend fun executePosterProbe(
        id: String,
        providerName: String,
        start: Long,
        fetchUrl: suspend () -> String?,
    ): DiagnosticItemResult {
        val url = fetchUrl()
        if (url.isNullOrBlank()) {
            return DiagnosticItemResult(
                id = id,
                name = providerName,
                category = DiagnosticCategory.POSTERS,
                playbackStatus = PlaybackStatus.FAILED_NOT_FOUND,
                latencyMs = Clock.System.now().toEpochMilliseconds() - start,
                endpointOrUrl = "N/A",
                details = "URL постера не найден",
            )
        }
        val headResponse =
            client.head(url) {
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            }
        val latency = Clock.System.now().toEpochMilliseconds() - start
        val isOk = headResponse.status == HttpStatusCode.OK
        return DiagnosticItemResult(
            id = id,
            name = providerName,
            category = DiagnosticCategory.POSTERS,
            playbackStatus = if (isOk) PlaybackStatus.PLAYING else PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = latency,
            endpointOrUrl = url,
            details = if (isOk) "Постер доступен (${latency}ms)" else "HTTP ${headResponse.status.value}",
        )
    }

    private fun posterErrorResult(
        id: String,
        providerName: String,
        start: Long,
        error: Throwable,
    ): DiagnosticItemResult =
        DiagnosticItemResult(
            id = id,
            name = providerName,
            category = DiagnosticCategory.POSTERS,
            playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = Clock.System.now().toEpochMilliseconds() - start,
            endpointOrUrl = "N/A",
            details = "Ошибка подключения к CDN",
            errorExplanation = NetworkErrorExplainer.explain(error),
        )
}
