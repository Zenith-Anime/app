package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@AppScope
@Inject
public open class DiagnosticMetadataProber(
    private val providerRegistry: ProviderRegistry,
    private val playerSettingsRepository: PlayerSettingsRepository,
) {
    public suspend fun probeMetadata(
        animeId: Int,
        titleEn: String,
        titleRu: String?,
        results: MutableList<DiagnosticItemResult>,
    ) {
        val selectedId = playerSettingsRepository.metadataProvider.value
        val catalog = selectedId.takeIf(String::isNotBlank)?.let { providerRegistry.getCatalogProvider(ProviderId(it)) }
        val catalogName = catalog?.manifest?.name ?: "Каталог"

        results.add(probeCatalogSearch(catalog, catalogName, titleEn))
        probeCatalogDetails(catalog, catalogName, animeId)?.let(results::add)
    }

    private suspend fun probeCatalogSearch(
        catalog: CatalogProvider?,
        catalogName: String,
        titleEn: String,
    ): DiagnosticItemResult {
        if (catalog == null) {
            return DiagnosticItemResult(
                id = "catalog_search",
                name = "Каталог не установлен",
                category = DiagnosticCategory.METADATA_API,
                playbackStatus = PlaybackStatus.FAILED_NOT_FOUND,
                latencyMs = 0,
                endpointOrUrl = "none",
                details = "Нет активного каталога",
            )
        }
        val start = Clock.System.now().toEpochMilliseconds()
        return runMetadataProbe("catalog_search", "$catalogName Search", catalog.manifest.id.value, start, "Сбой поиска в каталоге") {
            val searchResult = catalog.search(titleEn, 1, 1)
            val latency = Clock.System.now().toEpochMilliseconds() - start
            val firstItem = (searchResult as? ProviderResult.Success)?.data?.items?.firstOrNull()
            DiagnosticItemResult(
                id = "catalog_search",
                name = "$catalogName Search",
                category = DiagnosticCategory.METADATA_API,
                playbackStatus = if (firstItem != null) PlaybackStatus.PLAYING else PlaybackStatus.FAILED_NOT_FOUND,
                latencyMs = latency,
                endpointOrUrl = catalog.manifest.id.value,
                details =
                    if (firstItem != null) {
                        "Найдено: ${firstItem.title} (эпизодов: ${firstItem.totalEpisodes ?: 0})"
                    } else {
                        "Тайтл не найден в поиске"
                    },
            )
        }
    }

    private suspend fun probeCatalogDetails(
        catalog: CatalogProvider?,
        catalogName: String,
        animeId: Int,
    ): DiagnosticItemResult? {
        if (catalog == null) return null
        val start = Clock.System.now().toEpochMilliseconds()
        return runMetadataProbe("catalog_details", "$catalogName Details", catalog.manifest.id.value, start, "Сбой получения деталей в каталоге") {
            val detailsResult = catalog.getDetails(MediaRef(MediaId(animeId.toString())))
            val latency = Clock.System.now().toEpochMilliseconds() - start
            val data = (detailsResult as? ProviderResult.Success)?.data
            DiagnosticItemResult(
                id = "catalog_details",
                name = "$catalogName Details",
                category = DiagnosticCategory.METADATA_API,
                playbackStatus = if (data != null) PlaybackStatus.PLAYING else PlaybackStatus.FAILED_NOT_FOUND,
                latencyMs = latency,
                endpointOrUrl = catalog.manifest.id.value,
                details =
                    if (data != null) {
                        "Данные получены (рейтинг: ${data.score ?: "N/A"}, статус: ${data.status ?: "N/A"})"
                    } else {
                        "Детали тайтла не найдены"
                    },
            )
        }
    }

    private suspend fun runMetadataProbe(
        id: String,
        name: String,
        endpoint: String,
        start: Long,
        failureDetails: String,
        block: suspend () -> DiagnosticItemResult,
    ): DiagnosticItemResult =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            metadataFailure(id, name, endpoint, start, failureDetails, e)
        } catch (e: ResponseException) {
            metadataFailure(id, name, endpoint, start, failureDetails, e)
        } catch (e: SerializationException) {
            metadataFailure(id, name, endpoint, start, failureDetails, e)
        } catch (e: IllegalStateException) {
            metadataFailure(id, name, endpoint, start, failureDetails, e)
        } catch (e: IllegalArgumentException) {
            metadataFailure(id, name, endpoint, start, failureDetails, e)
        }

    private fun metadataFailure(
        id: String,
        name: String,
        endpoint: String,
        start: Long,
        details: String,
        error: Throwable,
    ): DiagnosticItemResult =
        DiagnosticItemResult(
            id = id,
            name = name,
            category = DiagnosticCategory.METADATA_API,
            playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = Clock.System.now().toEpochMilliseconds() - start,
            endpointOrUrl = endpoint,
            details = details,
            errorExplanation = NetworkErrorExplainer.explain(error),
        )
}
