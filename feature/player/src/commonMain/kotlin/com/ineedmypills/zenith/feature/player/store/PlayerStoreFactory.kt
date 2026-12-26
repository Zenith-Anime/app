package com.ineedmypills.zenith.feature.player.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AnimeSkipManager
import com.ineedmypills.zenith.domain.repository.AuthRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.TorrentClient
import com.ineedmypills.zenith.domain.usecase.player.GroupSourcesUseCase
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import me.tatarka.inject.annotations.Inject

public data class PlayerStoreDependencies
    @Inject
    constructor(
        public val repository: AnimeRepository,
        public val authManager: AuthRepository,
        public val playerSettingsManager: PlayerSettingsRepository,
        public val torrentEngine: TorrentClient,
        public val groupSourcesUseCase: GroupSourcesUseCase,
        public val resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
        public val animeSkipManager: AnimeSkipManager,
        public val downloadRepository: com.ineedmypills.zenith.domain.repository.DownloadRepository,
        public val appDispatchers: com.ineedmypills.zenith.domain.repository.AppDispatchers,
        public val subtitleRepository: com.ineedmypills.zenith.domain.repository.SubtitleRepository? = null,
        public val providerRegistry: com.ineedmypills.zenith.domain.repository.ProviderRegistry? = null,
    )

public class PlayerStoreFactory
    @Inject
    constructor(
        private val storeFactory: StoreFactory,
        private val dependencies: PlayerStoreDependencies,
    ) {
        public fun create(): PlayerStore =
            object :
                PlayerStore,
                Store<PlayerStore.Intent, PlayerStore.State, PlayerStore.Label> by storeFactory.create(
                    name = "PlayerStore",
                    initialState = PlayerStore.State(),
                    bootstrapper = SimpleBootstrapper(Unit),
                    executorFactory = { PlayerExecutor(dependencies) },
                    reducer = ReducerImpl,
                ) {}

        private object ReducerImpl : Reducer<PlayerStore.State, PlayerMessage> {
            override fun PlayerStore.State.reduce(msg: PlayerMessage): PlayerStore.State =
                when (msg) {
                    is PlayerMessage.SetMetadata -> applyMetadata(msg)

                    is PlayerMessage.SetLoading -> copy(isLoading = msg.isLoading)

                    is PlayerMessage.SetMalId -> copy(malId = msg.malId)

                    is PlayerMessage.SetSources -> applySources(msg)

                    is PlayerMessage.SetTorrentMetrics -> applyTorrentMetrics(msg)

                    is PlayerMessage.SetSelectedSource -> applySelectedSource(msg)

                    is PlayerMessage.SetResolvedUrl -> applyResolvedUrl(msg)

                    is PlayerMessage.SetResolving -> copy(isResolving = msg.isResolving)

                    is PlayerMessage.SetError -> copy(error = msg.error, isResolving = msg.isResolving)

                    is PlayerMessage.SetSkipTimes -> copy(skipTimes = msg.skipTimes.toImmutableList())

                    is PlayerMessage.SetPreloading -> applyPreloading(msg)

                    is PlayerMessage.AddResolvedUrlToCache ->
                        copy(resolvedUrlsCache = (resolvedUrlsCache + (msg.episodeNumber to msg.preloadedUrl)).toImmutableMap())

                    is PlayerMessage.AddPreloadFailure ->
                        copy(failedPreloads = (failedPreloads + msg.episodeNumber).toImmutableSet())

                    is PlayerMessage.SetExternalSubtitles ->
                        copy(externalSubtitles = msg.subtitles.toImmutableList(), isSearchingSubtitles = msg.isSearching)

                    is PlayerMessage.SetLoadingExternalSubtitle -> copy(loadingSubtitleFileId = msg.fileId)

                    is PlayerMessage.SetWatchedProgress ->
                        copy(
                            watchedPositions = msg.watchedPositions.toImmutableMap(),
                            episodeDurations = msg.episodeDurations.toImmutableMap(),
                        )

                    is PlayerMessage.SetAnimeCompleted -> copy(isAnimeCompleted = msg.isCompleted)

                    is PlayerMessage.SetAnime4kConfig -> copy(anime4kConfig = msg.config)

                    is PlayerMessage.SetProviderAvailability ->
                        copy(hasSubtitleProvider = msg.hasSubtitles, hasSkipTimingsProvider = msg.hasSkipTimings)
                }

            private fun PlayerStore.State.applyMetadata(msg: PlayerMessage.SetMetadata): PlayerStore.State =
                copy(
                    animeId = msg.animeId,
                    animeName = msg.animeName,
                    russianName = msg.russianName,
                    kind = msg.kind,
                    status = msg.status,
                    totalEpisodes = msg.totalEpisodes,
                    episodesAired = msg.episodesAired,
                    isTestMode = msg.isTestMode,
                    videoUrl = msg.videoUrl,
                )

            private fun PlayerStore.State.applySources(msg: PlayerMessage.SetSources): PlayerStore.State =
                copy(
                    playbackMode = msg.playbackMode,
                    translationGroups = msg.translationGroups.toImmutableList(),
                    torrentSources = msg.torrentSources.toImmutableList(),
                    isLoading = msg.isLoading,
                )

            private fun PlayerStore.State.applyTorrentMetrics(msg: PlayerMessage.SetTorrentMetrics): PlayerStore.State =
                copy(
                    torrentPhase = msg.phase,
                    torrentProgress = msg.progress,
                    torrentDownloadSpeed = msg.downloadSpeed,
                    torrentActivePeers = msg.activePeers,
                    torrentPieceMap = msg.pieceMap.toImmutableMap(),
                )

            private fun PlayerStore.State.applySelectedSource(msg: PlayerMessage.SetSelectedSource): PlayerStore.State {
                val clearCache = msg.translation != selectedTranslation || msg.player != selectedPlayer
                return copy(
                    selectedTranslation = msg.translation,
                    selectedPlayer = msg.player,
                    episodes = msg.episodes.toImmutableList(),
                    currentEpisodeNumber = msg.currentEpisodeNumber,
                    resolvedUrlsCache = if (clearCache) persistentMapOf() else resolvedUrlsCache,
                    preloadingEpisodes = if (clearCache) persistentSetOf() else preloadingEpisodes,
                    failedPreloads = if (clearCache) persistentSetOf() else failedPreloads,
                )
            }

            private fun PlayerStore.State.applyResolvedUrl(msg: PlayerMessage.SetResolvedUrl): PlayerStore.State =
                copy(
                    resolvedUrl = msg.resolvedUrl,
                    resolvedQualities = msg.resolvedQualities.toImmutableMap(),
                    resolvedResolution = msg.resolvedResolution,
                    resolvedHeaders = msg.resolvedHeaders.toImmutableMap(),
                    error = msg.error,
                    isResolving = msg.isResolving,
                    startPositionMs = msg.startPositionMs,
                )

            private fun PlayerStore.State.applyPreloading(msg: PlayerMessage.SetPreloading): PlayerStore.State =
                copy(
                    preloadingEpisodes =
                        if (msg.isPreloading) {
                            (preloadingEpisodes + msg.episodeNumber).toImmutableSet()
                        } else {
                            (preloadingEpisodes - msg.episodeNumber).toImmutableSet()
                        },
                )
        }
    }
