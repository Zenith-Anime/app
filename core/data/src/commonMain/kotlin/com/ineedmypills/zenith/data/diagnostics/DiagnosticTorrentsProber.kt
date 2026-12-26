package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.TorrentSourceProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@AppScope
@Inject
public open class DiagnosticTorrentsProber(
    private val playerSettingsRepository: PlayerSettingsRepository? = null,
    private val providerRegistry: ProviderRegistry? = null,
) {
    public suspend fun probeTorrents(
        titleEn: String,
        titleRu: String?,
        results: MutableList<DiagnosticItemResult>,
    ) {
        val torrentProviders = providerRegistry?.torrentProviders().orEmpty()
        for (tracker in torrentProviders) {
            results.add(probeTracker(tracker, titleEn, titleRu))
        }
    }

    private suspend fun probeTracker(
        tracker: TorrentSourceProvider,
        titleEn: String,
        titleRu: String?,
    ): DiagnosticItemResult {
        val start = Clock.System.now().toEpochMilliseconds()
        val trackerName = tracker.manifest.name
        val trackerId = tracker.manifest.id.value
        return try {
            val res =
                tracker.search(
                    MediaRef(
                        id = MediaId(titleEn),
                        title = titleEn,
                        alternateTitles = listOfNotNull(titleRu),
                    ),
                )
            val latency = Clock.System.now().toEpochMilliseconds() - start
            val count = if (res is ProviderResult.Success) res.data.size else 0
            DiagnosticItemResult(
                id = "${trackerId}_tracker",
                name = "$trackerName Tracker",
                category = DiagnosticCategory.TORRENT,
                playbackStatus = if (count > 0) PlaybackStatus.PLAYING else PlaybackStatus.FAILED_NOT_FOUND,
                latencyMs = latency,
                endpointOrUrl = tracker.manifest.homepage ?: trackerId,
                details = if (count > 0) "Найдено раздач: $count" else "Раздачи не найдены в поиске",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            trackerErrorResult(tracker, start, e)
        } catch (e: ResponseException) {
            trackerErrorResult(tracker, start, e)
        } catch (e: SerializationException) {
            trackerErrorResult(tracker, start, e)
        } catch (e: IllegalStateException) {
            trackerErrorResult(tracker, start, e)
        } catch (e: IllegalArgumentException) {
            trackerErrorResult(tracker, start, e)
        }
    }

    private fun trackerErrorResult(
        tracker: TorrentSourceProvider,
        start: Long,
        error: Throwable,
    ): DiagnosticItemResult {
        val trackerId = tracker.manifest.id.value
        return DiagnosticItemResult(
            id = "${trackerId}_tracker",
            name = "${tracker.manifest.name} Tracker",
            category = DiagnosticCategory.TORRENT,
            playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = Clock.System.now().toEpochMilliseconds() - start,
            endpointOrUrl = tracker.manifest.homepage ?: trackerId,
            details = "Ошибка поиска на ${tracker.manifest.name}",
            errorExplanation = NetworkErrorExplainer.explain(error),
        )
    }
}
