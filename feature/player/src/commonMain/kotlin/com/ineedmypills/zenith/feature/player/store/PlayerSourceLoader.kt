package com.ineedmypills.zenith.feature.player.store

import com.ineedmypills.zenith.domain.model.DownloadStatus
import com.ineedmypills.zenith.domain.model.EpisodeSource
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.TranslationGroup
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AuthRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.usecase.player.GroupSourcesUseCase
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okio.IOException

internal class PlayerSourceLoader(
    private val repository: AnimeRepository,
    private val authManager: AuthRepository,
    private val playerSettingsManager: PlayerSettingsRepository,
    private val groupSourcesUseCase: GroupSourcesUseCase,
    resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
    private val downloadRepository: com.ineedmypills.zenith.domain.repository.DownloadRepository,
    private val ioDispatcher: CoroutineDispatcher,
    torrentHandler: PlayerTorrentHandler,
) {
    private val resolverDelegate =
        PlayerEpisodeResolverDelegate(
            resolveEpisodeUrlUseCase = resolveEpisodeUrlUseCase,
            ioDispatcher = ioDispatcher,
            torrentHandler = torrentHandler,
        )
    internal val selectionHandler: PlayerSelectionHandler =
        PlayerSelectionHandler(
            authManager = authManager,
            playerSettingsManager = playerSettingsManager,
            ioDispatcher = ioDispatcher,
            resolverDelegate = resolverDelegate,
        )
    private var loadJob: Job? = null

    internal fun cancelAll() {
        loadJob?.cancel()
        resolverDelegate.cancel()
    }

    internal fun selectTranslation(
        translation: TranslationGroup,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
        currentPositionMs: Long = 0L,
    ) {
        selectionHandler.selectTranslation(translation, scope, state, dispatch, publish, currentPositionMs)
    }

    internal fun selectPlayer(
        player: VideoSource,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
        currentPositionMs: Long = 0L,
    ) {
        selectionHandler.selectPlayer(player, scope, state, dispatch, publish, currentPositionMs)
    }

    internal fun preloadEpisode(
        episodeNumber: Int,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
    ) {
        selectionHandler.preloadEpisode(episodeNumber, scope, state, dispatch)
    }

    internal fun selectEpisode(
        episodeNumber: Int,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
    ) {
        selectionHandler.selectEpisode(episodeNumber, scope, state, dispatch, publish)
    }

    internal fun resolveEpisodeUrl(
        target: EpisodeResolutionTarget,
        callbacks: PlayerStoreCallbacks,
    ) {
        resolverDelegate.resolveEpisodeUrl(target, callbacks)
    }

    internal fun loadSources(
        intent: PlayerStore.Intent.LoadSources,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
    ) {
        loadJob?.cancel()
        val callbacks = PlayerStoreCallbacks(scope, state, dispatch, publish)
        loadJob =
            scope.launch {
                val directVideoUrl = intent.videoUrl?.trim()?.takeIf { it.isNotEmpty() }
                val safeInitialEpisode = if (intent.initialEpisode > 0) intent.initialEpisode else 1
                dispatchInitialLoadState(intent, directVideoUrl, safeInitialEpisode, dispatch)
                if (directVideoUrl != null) {
                    loadDirectVideoUrl(intent, directVideoUrl, safeInitialEpisode, callbacks)
                    return@launch
                }
                loadRemoteOrOfflineSources(intent, callbacks)
            }
    }

    private suspend fun loadRemoteOrOfflineSources(
        intent: PlayerStore.Intent.LoadSources,
        callbacks: PlayerStoreCallbacks,
    ) {
        try {
            val loaded = fetchAndGroupSources(intent, callbacks.dispatch) ?: return
            val (targetEpisode, targetStartPosition) = resolveInitialEpisodeAndPosition(intent)
            if (loaded.playbackMode == PlaybackMode.STREAMING) {
                selectInitialStreamingSource(intent.animeId, loaded, targetEpisode, targetStartPosition, callbacks)
            } else {
                selectInitialTorrentSource(intent.animeId, loaded.torrentSources, targetEpisode, targetStartPosition, callbacks)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            callbacks.dispatch(PlayerMessage.SetError(e.message, false))
        } catch (e: SerializationException) {
            callbacks.dispatch(PlayerMessage.SetError(e.message, false))
        } catch (e: IllegalStateException) {
            callbacks.dispatch(PlayerMessage.SetError(e.message, false))
        } catch (e: IllegalArgumentException) {
            callbacks.dispatch(PlayerMessage.SetError(e.message, false))
        }
    }

    private fun loadDirectVideoUrl(
        intent: PlayerStore.Intent.LoadSources,
        directVideoUrl: String,
        safeInitialEpisode: Int,
        callbacks: PlayerStoreCallbacks,
    ) {
        val (directGroup, directPlayer) = buildDirectSource(directVideoUrl, safeInitialEpisode)
        callbacks.dispatch(PlayerMessage.SetSources(PlaybackMode.STREAMING, listOf(directGroup), emptyList(), isLoading = false))
        callbacks.dispatch(PlayerMessage.SetSelectedSource(directGroup, directPlayer, directPlayer.episodes, safeInitialEpisode))
        if (directVideoUrl.startsWith("magnet:") || directVideoUrl.contains(".torrent")) {
            resolverDelegate.resolveEpisodeUrl(
                EpisodeResolutionTarget(directVideoUrl, safeInitialEpisode, directPlayer.providerId),
                callbacks,
            )
        } else {
            callbacks.dispatch(
                PlayerMessage.SetResolvedUrl(
                    resolvedUrl = directVideoUrl,
                    resolvedQualities = mapOf("Auto" to directVideoUrl),
                    resolvedResolution = null,
                    resolvedHeaders = emptyMap(),
                    error = null,
                    isResolving = false,
                    startPositionMs = 0L,
                ),
            )
            callbacks.publish(PlayerStore.Label.PlayUrl(directVideoUrl, intent.animeId, safeInitialEpisode))
        }
    }

    private suspend fun fetchAndGroupSources(
        intent: PlayerStore.Intent.LoadSources,
        dispatch: (PlayerMessage) -> Unit,
    ): LoadedSourcesState? {
        val isOffline = withContext(ioDispatcher) { playerSettingsManager.isOfflineMode.value }
        val downloadedEpisodes = fetchCompletedDownloads(intent.animeId)
        val fetchResult = if (!isOffline) fetchRemoteSources(intent, dispatch) else null
        val playbackMode = withContext(ioDispatcher) { playerSettingsManager.playbackMode.value }
        val torrentSources = fetchResult?.sources?.filter { it.isTorrent }.orEmpty()
        val translationSources = fetchResult?.sources?.filter { !it.isTorrent }.orEmpty()
        val remoteTranslations =
            if (!isOffline) {
                withContext(ioDispatcher) {
                    groupSourcesUseCase(translationSources, intent.kind, intent.status, intent.totalEpisodes, intent.episodesAired)
                }
            } else {
                emptyList()
            }
        val groupedTranslations = prependOfflineGroupIfPresent(downloadedEpisodes, remoteTranslations)
        dispatch(PlayerMessage.SetSources(playbackMode, groupedTranslations, torrentSources, isLoading = false))
        val error = validateLoadedSources(playbackMode, isOffline, groupedTranslations, torrentSources)
        if (error != null) {
            dispatch(PlayerMessage.SetError(error, false))
            return null
        }
        return LoadedSourcesState(isOffline, downloadedEpisodes.isNotEmpty(), playbackMode, groupedTranslations, torrentSources)
    }

    private suspend fun fetchCompletedDownloads(animeId: Int): List<com.ineedmypills.zenith.domain.model.DownloadItem> =
        withContext(ioDispatcher) {
            downloadRepository.getDownloadsForAnime(MediaId(animeId.toString()))
        }.filter { it.status == DownloadStatus.COMPLETED && !it.localPath.isNullOrBlank() }

    private suspend fun fetchRemoteSources(
        intent: PlayerStore.Intent.LoadSources,
        dispatch: (PlayerMessage) -> Unit,
    ): com.ineedmypills.zenith.domain.model.SourceFetchResult {
        withContext(ioDispatcher) { repository.getMalId(intent.animeId, intent.animeName, intent.russianName) }
            ?.let { dispatch(PlayerMessage.SetMalId(it)) }
        return withContext(ioDispatcher) { repository.getSources(intent.animeId, intent.animeName, intent.russianName) }
    }

    private suspend fun resolveInitialEpisodeAndPosition(intent: PlayerStore.Intent.LoadSources): Pair<Int, Long> {
        val lastWatchedEp = withContext(ioDispatcher) { playerSettingsManager.getLastWatchedEpisode(intent.animeId) }
        val defaultEp = if (intent.initialEpisode > 0) intent.initialEpisode else 1
        if (intent.initialEpisode > 1 || lastWatchedEp == null) return defaultEp to 0L
        val pos = withContext(ioDispatcher) { playerSettingsManager.getPosition(intent.animeId, lastWatchedEp) }
        val dur = withContext(ioDispatcher) { playerSettingsManager.getDuration(intent.animeId, lastWatchedEp) }
        val isCompleted = dur > 0L && (pos >= dur - 15000L || pos >= (dur * 0.9).toLong())
        return (if (isCompleted) lastWatchedEp + 1 else lastWatchedEp) to (if (isCompleted) 0L else pos)
    }

    private suspend fun selectInitialStreamingSource(
        animeId: Int,
        loaded: LoadedSourcesState,
        targetEpisode: Int,
        targetStartPosition: Long,
        callbacks: PlayerStoreCallbacks,
    ) {
        val lastVoiceover = withContext(ioDispatcher) { authManager.getLastVoiceover(animeId) }
        val lastPlayer = withContext(ioDispatcher) { authManager.getLastPlayer(animeId) }
        val preferredTranslation = pickPreferredTranslation(loaded, lastVoiceover) ?: return
        val preferredPlayer =
            preferredTranslation.players.find { it.name == lastPlayer } ?: preferredTranslation.players.firstOrNull()
        val availableEpisode =
            preferredPlayer?.episodes?.find { it.number == targetEpisode } ?: preferredPlayer?.episodes?.lastOrNull()
        val actualEpisodeNumber = availableEpisode?.number ?: targetEpisode
        val actualStartPos = if (actualEpisodeNumber == targetEpisode) targetStartPosition else 0L

        callbacks.dispatch(
            PlayerMessage.SetSelectedSource(
                preferredTranslation,
                preferredPlayer,
                preferredPlayer?.episodes.orEmpty(),
                actualEpisodeNumber,
            ),
        )
        if (preferredTranslation.name != "Оффлайн") {
            withContext(ioDispatcher) {
                authManager.saveLastVoiceover(animeId, preferredTranslation.name)
                preferredPlayer?.let { authManager.saveLastPlayer(animeId, it.name) }
            }
        }
        if (availableEpisode != null && preferredPlayer != null) {
            resolverDelegate.resolveEpisodeUrl(
                EpisodeResolutionTarget(availableEpisode.url, availableEpisode.number, preferredPlayer.providerId, actualStartPos),
                callbacks,
            )
        }
    }

    private suspend fun selectInitialTorrentSource(
        animeId: Int,
        torrentSources: List<VideoSource>,
        targetEpisode: Int,
        targetStartPosition: Long,
        callbacks: PlayerStoreCallbacks,
    ) {
        val lastPlayer = withContext(ioDispatcher) { authManager.getLastPlayer(animeId) }
        val preferredTorrent =
            lastPlayer?.let { name -> torrentSources.find { it.name == name } } ?: torrentSources.firstOrNull()
        val availableEpisode =
            preferredTorrent?.episodes?.find { it.number == targetEpisode } ?: preferredTorrent?.episodes?.firstOrNull()
        val actualEpisodeNumber = availableEpisode?.number ?: targetEpisode
        val actualStartPos = if (actualEpisodeNumber == targetEpisode) targetStartPosition else 0L

        callbacks.dispatch(PlayerMessage.SetSelectedSource(null, preferredTorrent, preferredTorrent?.episodes.orEmpty(), actualEpisodeNumber))
        preferredTorrent?.let { torrent ->
            withContext(ioDispatcher) { authManager.saveLastPlayer(animeId, torrent.name) }
        }
        if (availableEpisode != null && preferredTorrent != null) {
            resolverDelegate.resolveEpisodeUrl(
                EpisodeResolutionTarget(availableEpisode.url, availableEpisode.number, preferredTorrent.providerId, actualStartPos),
                callbacks,
            )
        }
    }
}

private data class LoadedSourcesState(
    val isOffline: Boolean,
    val hasDownloads: Boolean,
    val playbackMode: PlaybackMode,
    val groupedTranslations: List<TranslationGroup>,
    val torrentSources: List<VideoSource>,
)

private fun dispatchInitialLoadState(
    intent: PlayerStore.Intent.LoadSources,
    directVideoUrl: String?,
    safeInitialEpisode: Int,
    dispatch: (PlayerMessage) -> Unit,
) {
    dispatch(
        PlayerMessage.SetMetadata(
            animeId = intent.animeId,
            animeName = intent.animeName,
            russianName = intent.russianName,
            kind = intent.kind,
            status = intent.status,
            totalEpisodes = intent.totalEpisodes,
            episodesAired = intent.episodesAired,
            isTestMode = intent.isTestMode,
            videoUrl = directVideoUrl,
        ),
    )
    dispatch(PlayerMessage.SetLoading(true))
    dispatch(PlayerMessage.SetSelectedSource(null, null, emptyList(), safeInitialEpisode))
    dispatch(PlayerMessage.SetResolvedUrl(null, emptyMap(), null, emptyMap(), error = null, isResolving = false))
}

private fun buildDirectSource(
    directVideoUrl: String,
    safeInitialEpisode: Int,
): Pair<TranslationGroup, VideoSource> {
    val directEpisode = EpisodeSource(number = safeInitialEpisode, url = directVideoUrl)
    val directPlayer =
        VideoSource(
            name = "Direct Stream",
            translationName = "Direct",
            translationType = TranslationType.VO,
            providerId = ProviderId("direct"),
            episodes = listOf(directEpisode),
        )
    return TranslationGroup(name = "Direct", type = TranslationType.VO, players = listOf(directPlayer)) to directPlayer
}

private fun prependOfflineGroupIfPresent(
    downloadedEpisodes: List<com.ineedmypills.zenith.domain.model.DownloadItem>,
    remoteTranslations: List<TranslationGroup>,
): List<TranslationGroup> {
    if (downloadedEpisodes.isEmpty()) return remoteTranslations
    val localEpisodes =
        downloadedEpisodes
            .map { dl -> EpisodeSource(number = dl.episodeNumber, url = "file://${dl.localPath.orEmpty()}") }
            .sortedBy { it.number }
    val localPlayer = VideoSource("Скачанные", "Оффлайн", TranslationType.VO, ProviderId("local"), localEpisodes)
    val localGroup = TranslationGroup("Оффлайн", TranslationType.VO, listOf(localPlayer))
    return listOf(localGroup) + remoteTranslations
}

private fun validateLoadedSources(
    playbackMode: PlaybackMode,
    isOffline: Boolean,
    groupedTranslations: List<TranslationGroup>,
    torrentSources: List<VideoSource>,
): String? =
    when {
        playbackMode == PlaybackMode.STREAMING && groupedTranslations.isEmpty() ->
            if (isOffline) "Нет скачанных серий в оффлайн режиме." else "Источники не найдены. попробуйте другую озвучку или обновите страницу."

        playbackMode == PlaybackMode.TORRENTS && torrentSources.isEmpty() ->
            if (isOffline) "Торренты недоступны в оффлайн режиме." else "Торренты не найдены. проверьте настройки трекеров."

        else -> null
    }

private fun pickPreferredTranslation(
    loaded: LoadedSourcesState,
    lastVoiceover: String?,
): TranslationGroup? =
    when {
        loaded.isOffline && loaded.hasDownloads -> loaded.groupedTranslations.firstOrNull()

        lastVoiceover != null -> loaded.groupedTranslations.find { it.name == lastVoiceover }
            ?: loaded.groupedTranslations.firstOrNull()

        else -> loaded.groupedTranslations.firstOrNull()
    }
