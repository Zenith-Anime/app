package com.ineedmypills.zenith.feature.player.store

import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class PlayerExecutor(private val deps: PlayerStoreDependencies) :
    CoroutineExecutor<PlayerStore.Intent, Unit, PlayerStore.State, PlayerMessage, PlayerStore.Label>(
        mainContext = deps.appDispatchers.main,
    ) {
    private val torrentHandler = PlayerTorrentHandler(deps.torrentEngine, deps.appDispatchers.io)
    private val sourceLoader =
        PlayerSourceLoader(
            repository = deps.repository,
            authManager = deps.authManager,
            playerSettingsManager = deps.playerSettingsManager,
            groupSourcesUseCase = deps.groupSourcesUseCase,
            resolveEpisodeUrlUseCase = deps.resolveEpisodeUrlUseCase,
            downloadRepository = deps.downloadRepository,
            ioDispatcher = deps.appDispatchers.io,
            torrentHandler = torrentHandler,
        )

    private val positionHandler =
        PlayerPositionHandler(
            playerSettingsManager = deps.playerSettingsManager,
            ioDispatcher = deps.appDispatchers.io,
            sourceLoader = sourceLoader,
        )

    private val activeAnimeIdFlow = MutableStateFlow<Int?>(null)

    private fun storeCallbacks(): PlayerStoreCallbacks =
        PlayerStoreCallbacks(
            scope = scope,
            state = ::state,
            dispatch = ::dispatch,
            publish = ::publish,
        )

    override fun executeAction(action: Unit) {
        torrentHandler.observeTorrentMetrics(scope, ::dispatch)
        deps.providerRegistry?.let { registry ->
            scope.launch {
                registry.availability.collect { avail ->
                    dispatch(
                        PlayerMessage.SetProviderAvailability(
                            hasSubtitles = avail.hasSubtitles,
                            hasSkipTimings = avail.hasSkipTimings,
                        ),
                    )
                }
            }
        }
        scope.launch {
            activeAnimeIdFlow
                .filterNotNull()
                .distinctUntilChanged()
                .collectLatest { animeId ->
                    combine(
                        deps.playerSettingsManager.getAllWatchedPositions(animeId),
                        deps.playerSettingsManager.getAllEpisodeDurations(animeId),
                    ) { positions, durations ->
                        PlayerMessage.SetWatchedProgress(positions, durations)
                    }.collect { msg ->
                        dispatch(msg)
                    }
                }
        }
    }

    override fun executeIntent(intent: PlayerStore.Intent) {
        when (intent) {
            is PlayerStore.Intent.PreloadEpisode ->
                sourceLoader.preloadEpisode(intent.episodeNumber, scope, ::state, ::dispatch)

            is PlayerStore.Intent.LoadSources -> {
                observeWatchProgress(intent.animeId)
                sourceLoader.loadSources(intent, scope, ::state, ::dispatch, ::publish)
            }

            is PlayerStore.Intent.SelectTranslation ->
                sourceLoader.selectTranslation(intent.translation, scope, ::state, ::dispatch, ::publish, intent.currentPositionMs)

            is PlayerStore.Intent.SelectPlayer ->
                sourceLoader.selectPlayer(intent.player, scope, ::state, ::dispatch, ::publish, intent.currentPositionMs)

            is PlayerStore.Intent.SelectEpisode -> {
                dispatch(PlayerMessage.SetAnimeCompleted(false))
                sourceLoader.selectEpisode(intent.episodeNumber, scope, ::state, ::dispatch, ::publish)
            }

            is PlayerStore.Intent.SelectTorrent ->
                sourceLoader.selectPlayer(intent.source, scope, ::state, ::dispatch, ::publish)

            is PlayerStore.Intent.ChangeQuality -> changeQuality(intent.resolution, intent.url, intent.currentPositionMs)

            is PlayerStore.Intent.ReplayCurrentEpisode -> replayCurrentEpisode()

            is PlayerStore.Intent.DismissCompletionOverlay -> dispatch(PlayerMessage.SetAnimeCompleted(false))

            is PlayerStore.Intent.CompleteAnime -> dispatch(PlayerMessage.SetAnimeCompleted(true))

            is PlayerStore.Intent.OnUrlHandled -> handleUrlHandled()

            is PlayerStore.Intent.OnError -> dispatch(PlayerMessage.SetError(intent.message, false))

            is PlayerStore.Intent.Retry -> retryLastResolution()

            is PlayerStore.Intent.DismissError -> dispatch(PlayerMessage.SetError(null, state().isResolving))

            is PlayerStore.Intent.FetchSkipTimes -> fetchSkipTimes(intent.durationMs)

            is PlayerStore.Intent.UpdatePosition -> positionHandler.updatePosition(intent, scope, ::state, ::dispatch, ::publish)

            is PlayerStore.Intent.UpdateAnime4kConfig -> dispatch(PlayerMessage.SetAnime4kConfig(intent.config))

            is PlayerStore.Intent.SaveWatchedPosition ->
                positionHandler.saveWatchedPosition(intent.animeId, intent.episodeNumber, intent.position, intent.duration, scope)

            is PlayerStore.Intent.SearchExternalSubtitles -> searchExternalSubtitles(intent.query, intent.languages)

            is PlayerStore.Intent.LoadExternalSubtitle -> loadExternalSubtitle(intent.fileId, intent.releaseName)
        }
    }

    private fun handleUrlHandled() {
        dispatch(
            PlayerMessage.SetResolvedUrl(
                resolvedUrl = null,
                resolvedQualities = state().resolvedQualities,
                resolvedResolution = state().resolvedResolution,
                resolvedHeaders = state().resolvedHeaders,
                error = state().error,
                isResolving = state().isResolving,
                startPositionMs = 0L,
            ),
        )
    }

    private fun fetchSkipTimes(durationMs: Long) {
        val malId = state().malId ?: 0
        val animeId = state().animeId
        if (animeId <= 0) return
        val ep = state().currentEpisodeNumber
        scope.launch {
            val skipTimes =
                withContext(deps.appDispatchers.io) {
                    deps.animeSkipManager.getSkipTimes(
                        malId = malId,
                        episodeNumber = ep,
                        episodeLength = durationMs / 1000.0,
                        animeId = animeId,
                        translationName = state().selectedTranslation?.name,
                    )
                }
            dispatch(PlayerMessage.SetSkipTimes(skipTimes))
        }
    }

    private fun changeQuality(
        resolution: String,
        url: String,
        currentPositionMs: Long,
    ) {
        val targetPos = if (currentPositionMs > 0L) currentPositionMs else state().startPositionMs
        dispatch(
            PlayerMessage.SetResolvedUrl(
                resolvedUrl = url,
                resolvedQualities = state().resolvedQualities,
                resolvedResolution = resolution,
                resolvedHeaders = state().resolvedHeaders,
                error = state().error,
                isResolving = state().isResolving,
                startPositionMs = targetPos,
            ),
        )
        publish(PlayerStore.Label.PlayUrl(url, state().animeId, state().currentEpisodeNumber))
    }

    private fun replayCurrentEpisode() {
        val currentUrl = state().resolvedUrl ?: return
        dispatch(
            PlayerMessage.SetResolvedUrl(
                resolvedUrl = currentUrl,
                resolvedQualities = state().resolvedQualities,
                resolvedResolution = state().resolvedResolution,
                resolvedHeaders = state().resolvedHeaders,
                error = state().error,
                isResolving = false,
                startPositionMs = 0L,
            ),
        )
    }

    private fun observeWatchProgress(animeId: Int) {
        activeAnimeIdFlow.value = animeId
    }

    private fun retryLastResolution() {
        val st = state()
        val player = st.selectedPlayer
        if (player == null || !st.videoUrl.isNullOrBlank()) {
            reloadSourcesFromState(st)
            return
        }
        val episode = player.episodes.find { it.number == st.currentEpisodeNumber } ?: return
        dispatch(
            PlayerMessage.SetResolvedUrl(
                resolvedUrl = null,
                resolvedQualities = st.resolvedQualities,
                resolvedResolution = st.resolvedResolution,
                resolvedHeaders = st.resolvedHeaders,
                error = null,
                isResolving = st.isResolving,
            ),
        )
        sourceLoader.resolveEpisodeUrl(
            target =
                EpisodeResolutionTarget(
                    url = episode.url,
                    episodeNumber = episode.number,
                    providerId = player.providerId,
                ),
            callbacks = storeCallbacks(),
        )
    }

    private fun reloadSourcesFromState(st: PlayerStore.State) {
        sourceLoader.loadSources(
            PlayerStore.Intent.LoadSources(
                animeId = st.animeId,
                animeName = st.animeName,
                russianName = st.russianName,
                initialEpisode = st.currentEpisodeNumber,
                kind = st.kind,
                status = st.status,
                totalEpisodes = st.totalEpisodes,
                episodesAired = st.episodesAired,
                isTestMode = st.isTestMode,
                videoUrl = st.videoUrl,
            ),
            scope = scope,
            state = ::state,
            dispatch = ::dispatch,
            publish = ::publish,
        )
    }

    private fun searchExternalSubtitles(
        query: String?,
        languages: String
    ) {
        val subRepo = deps.subtitleRepository ?: return
        val effectiveQuery = query ?: state().animeName.ifBlank { state().russianName.orEmpty() }
        if (effectiveQuery.isBlank()) return
        val ep = state().currentEpisodeNumber
        dispatch(PlayerMessage.SetExternalSubtitles(emptyList(), isSearching = true))
        scope.launch {
            val results = withContext(deps.appDispatchers.io) {
                subRepo.searchSubtitles(
                    query = effectiveQuery,
                    languages = languages,
                    episodeNumber = ep,
                )
            }
            dispatch(PlayerMessage.SetExternalSubtitles(results, isSearching = false))
        }
    }

    private fun loadExternalSubtitle(
        fileId: String,
        releaseName: String,
    ) {
        val subRepo = deps.subtitleRepository ?: return
        dispatch(PlayerMessage.SetLoadingExternalSubtitle(fileId))
        scope.launch {
            val matched = state().externalSubtitles.firstOrNull { it.fileId == fileId }
            val link =
                withContext(deps.appDispatchers.io) {
                    if (matched != null) subRepo.resolveSubtitleTrack(matched) else subRepo.getDownloadLink(fileId)
                }
            dispatch(PlayerMessage.SetLoadingExternalSubtitle(null))
            if (link != null) {
                publish(PlayerStore.Label.AddExternalSubtitle(url = link, title = releaseName))
            }
        }
    }

    override fun dispose() {
        sourceLoader.cancelAll()
        super.dispose()
    }
}
