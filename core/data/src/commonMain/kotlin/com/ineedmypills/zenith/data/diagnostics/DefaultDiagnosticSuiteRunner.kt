package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.data.repository.toVideoSource
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.DiagnosticSuiteProgress
import com.ineedmypills.zenith.domain.model.DiagnosticSuiteReport
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.model.ResolutionResult
import com.ineedmypills.zenith.domain.model.StreamProbeResult
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DiagnosticSuiteRunner
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderId
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@Inject
public data class DiagnosticProbers(
    val metadata: DiagnosticMetadataProber,
    val posters: DiagnosticPostersProber,
    val timecodes: DiagnosticTimecodesProber,
    val subtitles: DiagnosticSubtitlesProber,
    val torrents: DiagnosticTorrentsProber,
    val sources: DiagnosticSourcesProber,
    val player: DiagnosticPlayerProber,
)

private data class DiagnosticRunContext(
    val categories: Set<DiagnosticCategory>,
    val animeId: Int,
    val animeTitleEn: String,
    val animeTitleRu: String,
    val results: MutableList<DiagnosticItemResult>,
    val resultsMutex: Mutex,
)

@Inject
public open class DefaultDiagnosticSuiteRunner(
    private val probers: DiagnosticProbers,
    private val resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
    private val headlessMediaProbeEngine: HeadlessMediaProbeEngine,
    private val appDispatchers: AppDispatchers,
    private val providerRegistry: ProviderRegistry? = null,
    private val providersProber: DiagnosticProvidersProber? = null,
    private val platformInfoProvider: com.ineedmypills.zenith.domain.model.PlatformInfoProvider? = null,
) : DiagnosticSuiteRunner {
    override fun runDiagnostics(
        targetGroup: com.ineedmypills.zenith.domain.model.DiagnosticGroup,
        animeId: Int,
        animeTitleEn: String,
        animeTitleRu: String,
    ): Flow<DiagnosticSuiteProgress> =
        flow {
            val results = mutableListOf<DiagnosticItemResult>()
            val resultsMutex = Mutex()
            val categoriesToRun = targetGroup.categories

            emit(DiagnosticSuiteProgress.Running("Запуск диагностики [${targetGroup.displayName}]...", 0, 10, emptyList()))

            coroutineScope {
                val context =
                    DiagnosticRunContext(
                        categories = categoriesToRun,
                        animeId = animeId,
                        animeTitleEn = animeTitleEn,
                        animeTitleRu = animeTitleRu,
                        results = results,
                        resultsMutex = resultsMutex,
                    )
                val tasks = buildDiagnosticTasks(context)
                tasks.awaitAll()
            }

            val filteredResults = results.filter { categoriesToRun.contains(it.category) }
            val report =
                DiagnosticSuiteReport(
                    timestamp = Clock.System.now().toEpochMilliseconds(),
                    platform = platformInfoProvider?.getRunningPlatformName() ?: "Zenith",
                    canonicalTitle = animeTitleRu,
                    canonicalId = animeId,
                    totalCount = filteredResults.size,
                    onlineCount = filteredResults.count { it.playbackStatus == PlaybackStatus.PLAYING },
                    errorCount = filteredResults.count { it.playbackStatus != PlaybackStatus.PLAYING },
                    items = filteredResults,
                )

            emit(DiagnosticSuiteProgress.Completed(report))
        }.flowOn(appDispatchers.io)

    private fun CoroutineScope.buildDiagnosticTasks(
        context: DiagnosticRunContext,
    ): List<Deferred<Unit>> {
        val tasks = mutableListOf<Deferred<Unit>>()
        addCoreProberTasks(tasks, context)
        addMediaSourceTasks(tasks, context)
        addSystemProberTasks(tasks, context)
        return tasks
    }

    private fun CoroutineScope.addCoreProberTasks(
        tasks: MutableList<Deferred<Unit>>,
        context: DiagnosticRunContext,
    ) {
        if (DiagnosticCategory.METADATA_API in context.categories) {
            tasks.add(
                launchBatchTask(context.results, context.resultsMutex) {
                    probers.metadata.probeMetadata(context.animeId, context.animeTitleEn, context.animeTitleRu, it)
                },
            )
        }
        if (DiagnosticCategory.POSTERS in context.categories) {
            tasks.add(
                launchBatchTask(context.results, context.resultsMutex) {
                    probers.posters.probePosters(context.animeId, context.animeTitleEn, context.animeTitleRu, it)
                },
            )
        }
        if (DiagnosticCategory.TIMECODES in context.categories) {
            tasks.add(
                launchBatchTask(context.results, context.resultsMutex) {
                    probers.timecodes.probeTimecodes(context.animeId, it)
                },
            )
        }
        if (DiagnosticCategory.SUBTITLES in context.categories) {
            tasks.add(
                launchBatchTask(context.results, context.resultsMutex) {
                    probers.subtitles.probeSubtitles(context.animeTitleEn, context.animeTitleRu, it)
                },
            )
        }
        if (DiagnosticCategory.TORRENT in context.categories) {
            tasks.add(
                launchBatchTask(context.results, context.resultsMutex) {
                    probers.torrents.probeTorrents(context.animeTitleEn, context.animeTitleRu, it)
                },
            )
        }
    }

    private fun CoroutineScope.addMediaSourceTasks(
        tasks: MutableList<Deferred<Unit>>,
        context: DiagnosticRunContext,
    ) {
        val hasMediaCategory =
            DiagnosticCategory.PARSER in context.categories ||
                DiagnosticCategory.STREAM_RESOLVER in context.categories ||
                DiagnosticCategory.MEDIA_SOURCES in context.categories
        if (!hasMediaCategory) return
        val mediaProviders = providerRegistry?.mediaSourceProviders().orEmpty()
        for (provider in mediaProviders) {
            tasks.add(
                launchBatchTask(context.results, context.resultsMutex) { batch ->
                    probers.sources.probeSources(
                        provider.manifest.name,
                        context.animeId,
                        {
                            provider
                                .getSources(
                                    MediaRef(
                                        id = MediaId(context.animeId.toString()),
                                        title = context.animeTitleEn,
                                        alternateTitles = listOf(context.animeTitleRu),
                                    ),
                                ).getOrNull()
                                .orEmpty()
                                .map { it.toVideoSource(provider.manifest.id) }
                        },
                        provider.manifest.id,
                        batch,
                    )
                },
            )
        }
    }

    private fun CoroutineScope.addSystemProberTasks(
        tasks: MutableList<Deferred<Unit>>,
        context: DiagnosticRunContext,
    ) {
        if (
            DiagnosticCategory.PLAYER_ENGINE in context.categories ||
            DiagnosticCategory.SHADERS in context.categories
        ) {
            tasks.add(
                async<Unit> {
                    val batch = probers.player.probePlayerEngine()
                    context.resultsMutex.withLock { context.results.addAll(batch) }
                },
            )
        }
        if (DiagnosticCategory.PROVIDERS in context.categories && providersProber != null) {
            tasks.add(launchBatchTask(context.results, context.resultsMutex) { providersProber.probeAllProviders(it) })
        }
    }

    private fun CoroutineScope.launchBatchTask(
        results: MutableList<DiagnosticItemResult>,
        resultsMutex: Mutex,
        block: suspend (MutableList<DiagnosticItemResult>) -> Unit,
    ): Deferred<Unit> =
        async {
            val batch = mutableListOf<DiagnosticItemResult>()
            block(batch)
            resultsMutex.withLock { results.addAll(batch) }
        }

    override fun runFullDiagnostics(
        animeId: Int,
        animeTitleEn: String,
        animeTitleRu: String,
    ): Flow<DiagnosticSuiteProgress> =
        runDiagnostics(
            targetGroup = com.ineedmypills.zenith.domain.model.DiagnosticGroup.ALL,
            animeId = animeId,
            animeTitleEn = animeTitleEn,
            animeTitleRu = animeTitleRu,
        )

    override suspend fun probeSpecificEpisode(
        animeId: Int,
        sourceName: String,
        translationName: String?,
        episodeNumber: Int,
        customUrl: String?,
    ): DiagnosticItemResult {
        val startTime = Clock.System.now().toEpochMilliseconds()
        return try {
            val resolved =
                resolveCustomEpisodeTarget(animeId, sourceName, translationName, episodeNumber, customUrl, startTime)
            if (resolved is EpisodeProbeTarget.Error) return resolved.result
            val target = resolved as EpisodeProbeTarget.Ready
            buildProbeSuccessResult(
                sourceName = sourceName,
                translationName = translationName,
                episodeNumber = episodeNumber,
                headers = target.headers,
                probe = headlessMediaProbeEngine.probeStream(target.url, target.headers, "auto"),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            buildEpisodeProbeError(sourceName, translationName, episodeNumber, customUrl.orEmpty(), startTime, e)
        } catch (e: ResponseException) {
            buildEpisodeProbeError(sourceName, translationName, episodeNumber, customUrl.orEmpty(), startTime, e)
        } catch (e: SerializationException) {
            buildEpisodeProbeError(sourceName, translationName, episodeNumber, customUrl.orEmpty(), startTime, e)
        } catch (e: IllegalStateException) {
            buildEpisodeProbeError(sourceName, translationName, episodeNumber, customUrl.orEmpty(), startTime, e)
        } catch (e: IllegalArgumentException) {
            buildEpisodeProbeError(sourceName, translationName, episodeNumber, customUrl.orEmpty(), startTime, e)
        }
    }

    private suspend fun resolveCustomEpisodeTarget(
        animeId: Int,
        sourceName: String,
        translationName: String?,
        episodeNumber: Int,
        customUrl: String?,
        startTime: Long,
    ): EpisodeProbeTarget {
        if (customUrl == null) return EpisodeProbeTarget.Ready("", emptyMap())
        val resolved =
            resolveEpisodeUrlUseCase(
                mediaId = MediaId(animeId.toString()),
                url = customUrl,
                episodeNumber = episodeNumber,
                providerId = ProviderId(sourceName.lowercase().ifBlank { "default" }),
            )
        return if (resolved is ResolutionResult.Success) {
            EpisodeProbeTarget.Ready(resolved.url, resolved.headers)
        } else {
            EpisodeProbeTarget.Error(
                DiagnosticItemResult(
                    id = "custom_probe_err",
                    name = sourceName,
                    category = DiagnosticCategory.STREAM_RESOLVER,
                    translationName = translationName,
                    episodeNumber = episodeNumber,
                    playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
                    latencyMs = Clock.System.now().toEpochMilliseconds() - startTime,
                    endpointOrUrl = customUrl,
                    details = "Не удалось разрешить URL видеопотока",
                    errorExplanation = (resolved as? ResolutionResult.Error)?.message,
                ),
            )
        }
    }
}

private fun buildProbeSuccessResult(
    sourceName: String,
    translationName: String?,
    episodeNumber: Int,
    headers: Map<String, String>,
    probe: StreamProbeResult,
): DiagnosticItemResult =
    DiagnosticItemResult(
        id = "custom_probe_${sourceName.lowercase()}_ep$episodeNumber",
        name = sourceName,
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
        requestHeaders = headers,
        format = probe.format,
        resolution = probe.resolution,
    )

private fun buildEpisodeProbeError(
    sourceName: String,
    translationName: String?,
    episodeNumber: Int,
    endpointOrUrl: String,
    startTime: Long,
    error: Throwable,
): DiagnosticItemResult =
    DiagnosticItemResult(
        id = "custom_probe_err",
        name = sourceName,
        category = DiagnosticCategory.STREAM_RESOLVER,
        translationName = translationName,
        episodeNumber = episodeNumber,
        playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
        latencyMs = Clock.System.now().toEpochMilliseconds() - startTime,
        endpointOrUrl = endpointOrUrl,
        details = "Ошибка тестирования плеера",
        errorExplanation = NetworkErrorExplainer.explain(error),
    )

private sealed interface EpisodeProbeTarget {
    data class Ready(val url: String, val headers: Map<String, String>,) : EpisodeProbeTarget

    data class Error(val result: DiagnosticItemResult,) : EpisodeProbeTarget
}
