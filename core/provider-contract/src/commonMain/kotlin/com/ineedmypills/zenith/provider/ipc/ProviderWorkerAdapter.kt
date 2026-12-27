package com.ineedmypills.zenith.provider.ipc

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.provider.BalancerProvider
import com.ineedmypills.zenith.provider.CatalogCharacterDetails
import com.ineedmypills.zenith.provider.CatalogEntitiesProvider
import com.ineedmypills.zenith.provider.CatalogMangaDetails
import com.ineedmypills.zenith.provider.CatalogMediaDetails
import com.ineedmypills.zenith.provider.CatalogMediaItem
import com.ineedmypills.zenith.provider.CatalogPersonDetails
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.CatalogSearchResult
import com.ineedmypills.zenith.provider.CatalogSection
import com.ineedmypills.zenith.provider.ImportBatch
import com.ineedmypills.zenith.provider.ImportInstructionStep
import com.ineedmypills.zenith.provider.ImportProvider
import com.ineedmypills.zenith.provider.MediaSourceProvider
import com.ineedmypills.zenith.provider.PosterSourceProvider
import com.ineedmypills.zenith.provider.SkipTimingsProvider
import com.ineedmypills.zenith.provider.StreamExtractor
import com.ineedmypills.zenith.provider.StreamExtractorProvider
import com.ineedmypills.zenith.provider.SubtitleSourceProvider
import com.ineedmypills.zenith.provider.TorrentSourceProvider
import com.ineedmypills.zenith.provider.TrackerProvider
import com.ineedmypills.zenith.provider.UserLibraryPage
import com.ineedmypills.zenith.provider.UserMediaEntry
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.context.ProviderContext
import com.ineedmypills.zenith.provider.model.AuthMethod
import com.ineedmypills.zenith.provider.model.BalancedTranslation
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderAccountProfile
import com.ineedmypills.zenith.provider.model.ProviderAuthPayload
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderEpisode
import com.ineedmypills.zenith.provider.model.ProviderMediaStream
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderStatusInfo
import com.ineedmypills.zenith.provider.model.ProviderSubtitle
import com.ineedmypills.zenith.provider.model.ProviderTestResult
import com.ineedmypills.zenith.provider.model.ProviderTorrentSource
import com.ineedmypills.zenith.provider.model.ProviderVideoSource
import com.ineedmypills.zenith.provider.model.SkipInterval
import com.ineedmypills.zenith.provider.model.UserMediaStatus
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.withTag("ProviderWorkerAdapter")

/**
 * Platform IPC session. Implementations must complete broker callbacks before returning from [invoke],
 * transfer backup data through bounded blob frames, and terminate the worker when [dispose] returns.
 */
public interface ProviderWorkerClient {
    /** A Ready frame accepted only after protocol and host-supplied manifest validation. */
    public val ready: ProviderWorkerMessage.Ready

    public suspend fun invoke(operation: ProviderWorkerOperation): ProviderWorkerResult

    public suspend fun importBackup(data: ByteArray): ProviderWorkerResult

    public suspend fun dispose()
}

public class ProviderWorkerAdapter(private val client: ProviderWorkerClient, override val manifest: PluginManifest,) :
    ZenithProvider,
    CatalogProvider,
    CatalogEntitiesProvider,
    ImportProvider,
    MediaSourceProvider,
    PosterSourceProvider,
    SkipTimingsProvider,
    SubtitleSourceProvider,
    TorrentSourceProvider,
    TrackerProvider,
    StreamExtractorProvider,
    BalancerProvider {
    init {
        require(client.ready.manifest == manifest) {
            "Provider worker returned a manifest different from the installed package"
        }
    }

    override val supportedExtensions: List<String>
        get() = client.ready.importExtensions

    override val instructions: List<ImportInstructionStep>
        get() = client.ready.importInstructions

    override suspend fun initialize(context: ProviderContext) {}

    override suspend fun dispose() {
        client.dispose()
    }

    override suspend fun test(context: ProviderContext): ProviderTestResult =
        when (
            val result = request(
                operation = ProviderWorkerOperation.Test(),
                capability = null,
                decode = { (it as? ProviderWorkerValue.Test)?.let { value -> ProviderResult.Success(value.result) } },
            )
        ) {
            is ProviderResult.Success -> result.data
            is ProviderResult.Failure -> ProviderTestResult.Failure(result.message)
        }

    override suspend fun onOAuthCallback(
        params: Map<String, String>,
        context: ProviderContext,
    ): ProviderResult<String> =
        request(
            operation = ProviderWorkerOperation.OAuthCallback(params),
            capability = null,
            decode = {
                (it as? ProviderWorkerValue.ActionResult)?.let { value -> ProviderResult.Success(value.result) }
            },
        )

    override suspend fun getAccountProfile(context: ProviderContext): ProviderResult<ProviderAccountProfile> =
        request(
            operation = ProviderWorkerOperation.GetAccountProfile,
            capability = null,
            decode = {
                (it as? ProviderWorkerValue.AccountProfileResult)?.let { value -> ProviderResult.Success(value.result) }
            },
        )

    override suspend fun authenticate(
        method: AuthMethod,
        payload: ProviderAuthPayload,
        context: ProviderContext,
    ): ProviderResult<ProviderAccountProfile> =
        request(
            operation = ProviderWorkerOperation.Authenticate(method, payload),
            capability = null,
            decode = {
                (it as? ProviderWorkerValue.AccountProfileResult)?.let { value -> ProviderResult.Success(value.result) }
            },
        )

    override suspend fun logout(context: ProviderContext): ProviderResult<Unit> =
        request(
            operation = ProviderWorkerOperation.Logout,
            capability = null,
            decode = {
                (it as? ProviderWorkerValue.UnitResult)?.let { ProviderResult.Success(Unit) }
            },
        )

    override suspend fun probeStatus(context: ProviderContext): ProviderResult<ProviderStatusInfo> =
        request(
            operation = ProviderWorkerOperation.ProbeStatus,
            capability = null,
            decode = { (it as? ProviderWorkerValue.Status)?.let { value -> ProviderResult.Success(value.result) } },
        )

    override suspend fun executeAction(
        actionId: String,
        context: ProviderContext,
    ): ProviderResult<String> =
        request(
            operation = ProviderWorkerOperation.ExecuteAction(actionId),
            capability = null,
            decode = {
                (it as? ProviderWorkerValue.ActionResult)?.let { value -> ProviderResult.Success(value.result) }
            },
        )

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int,
        filters: Map<String, String>,
    ): ProviderResult<CatalogSearchResult> =
        request(
            ProviderWorkerOperation.CatalogSearch(query, page, pageSize, filters),
            ProviderCapability.CATALOG,
        ) { (it as? ProviderWorkerValue.CatalogSearch)?.let { value -> ProviderResult.Success(value.result) } }

    override suspend fun getFilters(): ProviderResult<List<com.ineedmypills.zenith.provider.model.FilterGroup>> =
        request(
            ProviderWorkerOperation.CatalogFilters,
            ProviderCapability.CATALOG,
        ) { (it as? ProviderWorkerValue.CatalogFilterList)?.let { value -> ProviderResult.Success(value.groups) } }

    override suspend fun getContentPolicy(): ProviderResult<com.ineedmypills.zenith.provider.model.CatalogContentPolicy> =
        request(
            ProviderWorkerOperation.CatalogContentPolicy,
            ProviderCapability.CATALOG,
        ) {
            (it as? ProviderWorkerValue.CatalogContentPolicy)?.let { value -> ProviderResult.Success(value.toModel()) }
        }

    override suspend fun getDetails(mediaRef: MediaRef): ProviderResult<CatalogMediaDetails> =
        request(ProviderWorkerOperation.CatalogDetails(mediaRef), ProviderCapability.CATALOG) {
            (it as? ProviderWorkerValue.CatalogDetails)?.let { value -> ProviderResult.Success(value.result) }
        }

    override suspend fun getHomeSections(): ProviderResult<List<CatalogSection>> =
        request(ProviderWorkerOperation.CatalogHomeSections, ProviderCapability.CATALOG) {
            (it as? ProviderWorkerValue.CatalogSections)?.let { value -> ProviderResult.Success(value.result) }
        }

    override suspend fun getRelated(mediaRef: MediaRef): ProviderResult<List<CatalogMediaItem>> =
        request(ProviderWorkerOperation.CatalogRelated(mediaRef), ProviderCapability.CATALOG) {
            (it as? ProviderWorkerValue.CatalogItems)?.let { value -> ProviderResult.Success(value.result) }
        }

    override suspend fun parseBackup(data: ByteArray): ProviderResult<ImportBatch> {
        if (ProviderCapability.IMPORT !in manifest.capabilities) {
            return unsupportedCapability(ProviderCapability.IMPORT)
        }
        return when (val result = importWorkerBackup(client, data)) {
            is ProviderWorkerResult.Success ->
                (result.value as? ProviderWorkerValue.ImportData)?.let { ProviderResult.Success(it.result) }
                    ?: invalidResponse(ProviderCapability.IMPORT)

            is ProviderWorkerResult.Failed -> workerFailure(result)
        }
    }

    override suspend fun getSources(mediaRef: MediaRef): ProviderResult<List<ProviderVideoSource>> =
        request(ProviderWorkerOperation.MediaSources(mediaRef), ProviderCapability.MEDIA_SOURCE) {
            (it as? ProviderWorkerValue.VideoSources)?.let { value -> ProviderResult.Success(value.result) }
        }

    override suspend fun resolveStream(episode: ProviderEpisode): ProviderResult<List<ProviderMediaStream>> =
        request(ProviderWorkerOperation.ResolveEpisode(episode), ProviderCapability.MEDIA_SOURCE) {
            (it as? ProviderWorkerValue.MediaStreams)?.let { value -> ProviderResult.Success(value.result) }
        }

    override suspend fun getPoster(mediaRef: MediaRef): ProviderResult<String?> =
        request(ProviderWorkerOperation.Poster(mediaRef), ProviderCapability.POSTER_SOURCE) {
            (it as? ProviderWorkerValue.Poster)?.let { value -> ProviderResult.Success(value.url) }
        }

    override suspend fun getSkipTimes(
        mediaRef: MediaRef,
        episodeNumber: Int,
        episodeLength: Double?,
        translationName: String?,
    ): ProviderResult<List<SkipInterval>> =
        request(
            ProviderWorkerOperation.SkipTimes(mediaRef, episodeNumber, episodeLength, translationName),
            ProviderCapability.SKIP_TIMINGS,
        ) { (it as? ProviderWorkerValue.SkipTimes)?.let { value -> ProviderResult.Success(value.result) } }

    override suspend fun searchSubtitles(
        query: String,
        languages: String,
        episodeNumber: Int?,
        seasonNumber: Int?,
    ): ProviderResult<List<ProviderSubtitle>> =
        request(
            ProviderWorkerOperation.SubtitleSearch(query, languages, episodeNumber, seasonNumber),
            ProviderCapability.SUBTITLES,
        ) { (it as? ProviderWorkerValue.Subtitles)?.let { value -> ProviderResult.Success(value.result) } }

    override suspend fun getDownloadLink(fileId: String): ProviderResult<String?> =
        request(ProviderWorkerOperation.SubtitleDownloadLink(fileId), ProviderCapability.SUBTITLES) {
            (it as? ProviderWorkerValue.DownloadLink)?.let { value -> ProviderResult.Success(value.url) }
        }

    override suspend fun search(mediaRef: MediaRef): ProviderResult<List<ProviderTorrentSource>> =
        request(ProviderWorkerOperation.TorrentSearch(mediaRef), ProviderCapability.TORRENT_SOURCE) {
            (it as? ProviderWorkerValue.TorrentSources)?.let { value -> ProviderResult.Success(value.result) }
        }

    override suspend fun onEpisodeWatched(
        mediaRef: MediaRef,
        episode: Int
    ): ProviderResult<Unit> =
        request(ProviderWorkerOperation.EpisodeWatched(mediaRef, episode), ProviderCapability.TRACKER) {
            (it as? ProviderWorkerValue.UnitResult)?.let { ProviderResult.Success(Unit) }
        }

    override suspend fun syncStatus(
        mediaRef: MediaRef,
        status: UserMediaStatus
    ): ProviderResult<Unit> =
        request(ProviderWorkerOperation.SyncStatus(mediaRef, status), ProviderCapability.TRACKER) {
            (it as? ProviderWorkerValue.UnitResult)?.let { ProviderResult.Success(Unit) }
        }

    override suspend fun getUserMediaStatus(
        mediaRef: MediaRef,
    ): ProviderResult<UserMediaEntry?> =
        request(ProviderWorkerOperation.GetUserMediaStatus(mediaRef), ProviderCapability.TRACKER) {
            (it as? ProviderWorkerValue.UserMediaStatusResult)?.let { value -> ProviderResult.Success(value.entry) }
        }

    override suspend fun updateUserMediaEntry(
        mediaRef: MediaRef,
        entry: UserMediaEntry,
    ): ProviderResult<Unit> =
        request(ProviderWorkerOperation.UpdateUserMediaEntry(mediaRef, entry), ProviderCapability.TRACKER) {
            (it as? ProviderWorkerValue.UnitResult)?.let { ProviderResult.Success(Unit) }
        }

    override suspend fun pullUserLibrary(
        status: UserMediaStatus?,
        page: Int,
    ): ProviderResult<UserLibraryPage> =
        request(ProviderWorkerOperation.PullUserLibrary(status, page), ProviderCapability.TRACKER) {
            (it as? ProviderWorkerValue.UserLibraryResult)?.let { value -> ProviderResult.Success(value.result) }
        }

    override fun streamExtractors(): List<StreamExtractor> =
        if (ProviderCapability.STREAM_EXTRACTOR in manifest.capabilities) {
            client.ready.streamExtractorNames.map { name -> ProviderWorkerStreamExtractor(client, name) }
        } else {
            emptyList()
        }

    private suspend fun <T> request(
        operation: ProviderWorkerOperation,
        capability: ProviderCapability?,
        decode: (ProviderWorkerValue) -> ProviderResult<T>?,
    ): ProviderResult<T> {
        if (capability != null && capability !in manifest.capabilities) {
            return unsupportedCapability(capability)
        }
        return when (val result = invokeWorker(client, operation)) {
            is ProviderWorkerResult.Success -> {
                val decoded = decode(result.value)
                if (decoded == null) {
                    logger.w {
                        "[${manifest.id.value}] Failed to decode worker result for ${operation::class.simpleName ?: "unknown"}: got ${result.value}"
                    }
                    invalidResponse(capability)
                } else {
                    decoded
                }
            }

            is ProviderWorkerResult.Failed -> workerFailure(result)
        }
    }

    private fun <T> unsupportedCapability(capability: ProviderCapability): ProviderResult<T> = ProviderResult.Failure("Provider does not declare the $capability capability")

    override suspend fun resolveTranslations(
        rawNames: List<String>,
    ): ProviderResult<Map<String, BalancedTranslation>> =
        request(
            ProviderWorkerOperation.ResolveTranslations(rawNames),
            ProviderCapability.BALANCER,
        ) { result ->
            (result as? ProviderWorkerValue.BalancedTranslations)?.let { value ->
                ProviderResult.Success(value.translations)
            }
        }

    override suspend fun getCharacter(id: String): ProviderResult<CatalogCharacterDetails> =
        request(
            ProviderWorkerOperation.CatalogCharacter(id),
            ProviderCapability.CATALOG_ENTITIES,
        ) { (it as? ProviderWorkerValue.CatalogCharacterResult)?.let { value -> ProviderResult.Success(value.result) } }

    override suspend fun getPerson(id: String): ProviderResult<CatalogPersonDetails> =
        request(
            ProviderWorkerOperation.CatalogPerson(id),
            ProviderCapability.CATALOG_ENTITIES,
        ) { (it as? ProviderWorkerValue.CatalogPersonResult)?.let { value -> ProviderResult.Success(value.result) } }

    override suspend fun getManga(id: String): ProviderResult<CatalogMangaDetails> =
        request(
            ProviderWorkerOperation.CatalogManga(id),
            ProviderCapability.CATALOG_ENTITIES,
        ) { (it as? ProviderWorkerValue.CatalogMangaResult)?.let { value -> ProviderResult.Success(value.result) } }

    private fun <T> invalidResponse(capability: ProviderCapability?): ProviderResult<T> {
        logger.w { "[${manifest.id.value}] Worker returned invalid response for ${capability ?: "provider"}" }
        return ProviderResult.Failure("Worker returned an invalid response for ${capability ?: "provider"}")
    }

    private fun <T> workerFailure(result: ProviderWorkerResult.Failed): ProviderResult<T> {
        logger.w { "[${manifest.id.value}] Worker operation failed (${result.code}): ${result.message}" }
        return ProviderResult.Failure("Worker ${result.code}: ${result.message}")
    }
}

private class ProviderWorkerStreamExtractor(private val client: ProviderWorkerClient, override val name: String,) :
    StreamExtractor {
    override suspend fun canExtract(url: String): ProviderResult<Boolean> =
        request(ProviderWorkerOperation.StreamCanExtract(name, url)) {
            (it as? ProviderWorkerValue.BooleanResult)?.let { value -> ProviderResult.Success(value.value) }
        }

    override suspend fun extract(
        url: String,
        referer: String?,
        context: ProviderContext?,
    ): ProviderResult<List<ProviderMediaStream>> =
        request(ProviderWorkerOperation.StreamExtract(name, url, referer)) {
            (it as? ProviderWorkerValue.MediaStreams)?.let { value -> ProviderResult.Success(value.result) }
        }

    private suspend fun <T> request(
        operation: ProviderWorkerOperation,
        decode: (ProviderWorkerValue) -> ProviderResult<T>?,
    ): ProviderResult<T> =
        when (val result = invokeWorker(client, operation)) {
            is ProviderWorkerResult.Success -> {
                val decoded = decode(result.value)
                if (decoded == null) {
                    logger.w {
                        "Failed to decode worker stream extractor result for ${operation::class.simpleName ?: "unknown"}: got ${result.value}"
                    }
                    ProviderResult.Failure("Worker returned an invalid stream-extractor response")
                } else {
                    decoded
                }
            }

            is ProviderWorkerResult.Failed -> {
                logger.w { "Worker stream extractor operation failed (${result.code}): ${result.message}" }
                ProviderResult.Failure("Worker ${result.code}: ${result.message}")
            }
        }
}

private suspend fun invokeWorker(
    client: ProviderWorkerClient,
    operation: ProviderWorkerOperation,
): ProviderWorkerResult =
    try {
        client.invoke(operation)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (rpcException: Throwable) {
        logger.e(rpcException) { "Worker client crashed invoking ${operation::class.simpleName ?: "unknown"}" }
        ProviderWorkerResult.Failed(
            ProviderWorkerFailureCode.WORKER_CRASHED,
            rpcException.message ?: "Provider worker invocation failed",
        )
    }

private suspend fun importWorkerBackup(
    client: ProviderWorkerClient,
    data: ByteArray,
): ProviderWorkerResult =
    try {
        client.importBackup(data)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (rpcException: Throwable) {
        ProviderWorkerResult.Failed(
            ProviderWorkerFailureCode.WORKER_CRASHED,
            rpcException.message ?: "Provider worker import failed",
        )
    }
