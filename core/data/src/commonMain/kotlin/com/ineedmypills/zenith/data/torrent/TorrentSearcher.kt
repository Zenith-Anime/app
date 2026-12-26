package com.ineedmypills.zenith.data.torrent

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.TorrentSourceProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException

@AppScope
public class TorrentSearcher
    @Inject
    constructor(
        private val settings: PlayerSettingsRepository,
        private val providerRegistry: ProviderRegistry? = null,
    ) {
        public suspend fun searchAll(
            query: String,
            russianName: String? = null,
        ): List<TorrentResult> =
            coroutineScope {
                val enabledTrackers = settings.activeTorrentSources.value
                val allTrackers: List<TorrentSourceProvider> = providerRegistry?.torrentProviders().orEmpty()

                val targetTrackers =
                    allTrackers.filter { tracker ->
                        enabledTrackers.contains(tracker.manifest.name) ||
                            enabledTrackers.contains(tracker.manifest.id.value)
                    }

                targetTrackers
                    .map { tracker ->
                        async {
                            searchTracker(tracker, query, russianName)
                        }
                    }.awaitAll()
                    .flatten()
                    .sortedWith(
                        compareByDescending<TorrentResult> { result ->
                            com.ineedmypills.zenith.domain.model.TorrentTitleParser
                                .qualityScore(result.quality)
                        }.thenByDescending { it.seeders },
                    )
            }

        private suspend fun searchTracker(
            tracker: TorrentSourceProvider,
            query: String,
            russianName: String?,
        ): List<TorrentResult> =
            try {
                val res =
                    tracker.search(
                        MediaRef(
                            id = MediaId(query),
                            title = query,
                            alternateTitles = listOfNotNull(russianName),
                        ),
                    )
                if (res is ProviderResult.Success) res.data.map { it.toTorrentResult() } else emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpRequestTimeoutException) {
                Logger.withTag("TorrentSearcher").e(e) {
                    "Error searching in ${tracker.manifest.name}: ${e.message.orEmpty()}"
                }
                emptyList()
            } catch (e: IOException) {
                Logger.withTag("TorrentSearcher").e(e) {
                    "Error searching in ${tracker.manifest.name}: ${e.message.orEmpty()}"
                }
                emptyList()
            } catch (e: ResponseException) {
                Logger.withTag("TorrentSearcher").e(e) {
                    "Error searching in ${tracker.manifest.name}: ${e.message.orEmpty()}"
                }
                emptyList()
            } catch (e: SerializationException) {
                Logger.withTag("TorrentSearcher").e(e) {
                    "Error searching in ${tracker.manifest.name}: ${e.message.orEmpty()}"
                }
                emptyList()
            } catch (e: IllegalStateException) {
                Logger.withTag("TorrentSearcher").e(e) {
                    "Error searching in ${tracker.manifest.name}: ${e.message.orEmpty()}"
                }
                emptyList()
            }
    }
