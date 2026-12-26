package com.ineedmypills.zenith.feature.player.store

import com.ineedmypills.zenith.domain.model.ResolutionResult
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okio.IOException

internal data class PlayerStoreCallbacks(
    val scope: CoroutineScope,
    val state: () -> PlayerStore.State,
    val dispatch: (PlayerMessage) -> Unit,
    val publish: (PlayerStore.Label) -> Unit,
)

internal data class EpisodeResolutionTarget(
    val url: String,
    val episodeNumber: Int,
    val providerId: ProviderId,
    val startPositionMs: Long = 0L,
)

internal class PlayerEpisodeResolverDelegate(
    private val resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
    private val ioDispatcher: CoroutineDispatcher,
    private val torrentHandler: PlayerTorrentHandler,
) {
    private var resolveJob: Job? = null

    internal fun cancel() {
        resolveJob?.cancel()
    }

    internal fun preloadEpisode(
        episodeNumber: Int,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
    ) {
        val currentState = state()
        val player = currentState.selectedPlayer ?: return
        val ep = player.episodes.find { it.number == episodeNumber } ?: return
        if (shouldSkipPreload(currentState, episodeNumber)) return
        dispatch(PlayerMessage.SetPreloading(episodeNumber, true))
        scope.launch {
            executePreload(currentState.animeId, ep.url, ep.number, player.providerId, dispatch)
        }
    }

    private fun shouldSkipPreload(
        state: PlayerStore.State,
        episodeNumber: Int,
    ): Boolean =
        state.resolvedUrlsCache.containsKey(episodeNumber) ||
            state.preloadingEpisodes.contains(episodeNumber) ||
            state.failedPreloads.contains(episodeNumber)

    private suspend fun executePreload(
        animeId: Int,
        episodeUrl: String,
        episodeNumber: Int,
        providerId: ProviderId,
        dispatch: (PlayerMessage) -> Unit,
    ) {
        try {
            val result =
                withContext(ioDispatcher) {
                    resolveEpisodeUrlUseCase(MediaId(animeId.toString()), episodeUrl, episodeNumber, providerId)
                }
            dispatchPreloadResult(episodeNumber, result, dispatch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            handlePreloadFailure(episodeNumber, e, dispatch)
        } catch (e: SerializationException) {
            handlePreloadFailure(episodeNumber, e, dispatch)
        } catch (e: IllegalStateException) {
            handlePreloadFailure(episodeNumber, e, dispatch)
        } catch (e: IllegalArgumentException) {
            handlePreloadFailure(episodeNumber, e, dispatch)
        } finally {
            dispatch(PlayerMessage.SetPreloading(episodeNumber, false))
        }
    }

    private fun dispatchPreloadResult(
        episodeNumber: Int,
        result: ResolutionResult,
        dispatch: (PlayerMessage) -> Unit,
    ) {
        if (result is ResolutionResult.Success) {
            dispatch(
                PlayerMessage.AddResolvedUrlToCache(
                    episodeNumber = episodeNumber,
                    preloadedUrl =
                        PreloadedUrl(
                            url = result.url,
                            qualities = result.qualities.toImmutableMap(),
                            headers = result.headers.toImmutableMap(),
                            resolution = result.resolution,
                        ),
                ),
            )
        } else {
            dispatch(PlayerMessage.AddPreloadFailure(episodeNumber))
        }
    }

    private fun handlePreloadFailure(
        episodeNumber: Int,
        error: Throwable,
        dispatch: (PlayerMessage) -> Unit,
    ) {
        co.touchlab.kermit.Logger
            .withTag("PlayerPreload")
            .e(error) { "Failed to preload episode $episodeNumber" }
        dispatch(PlayerMessage.AddPreloadFailure(episodeNumber))
    }

    internal fun resolveEpisodeUrl(
        target: EpisodeResolutionTarget,
        callbacks: PlayerStoreCallbacks,
    ) {
        resolveJob?.cancel()
        resolveJob =
            callbacks.scope.launch {
                callbacks.dispatch(PlayerMessage.SetResolving(true))
                try {
                    val result =
                        withContext(ioDispatcher) {
                            resolveEpisodeUrlUseCase(
                                MediaId(callbacks.state().animeId.toString()),
                                target.url,
                                target.episodeNumber,
                                target.providerId,
                            )
                        }
                    handleResolutionResult(result, target.episodeNumber, target.startPositionMs, callbacks.state, callbacks.dispatch, callbacks.publish)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    handleResolutionFailure(e, callbacks.dispatch)
                } catch (e: SerializationException) {
                    handleResolutionFailure(e, callbacks.dispatch)
                } catch (e: IllegalStateException) {
                    handleResolutionFailure(e, callbacks.dispatch)
                } catch (e: IllegalArgumentException) {
                    handleResolutionFailure(e, callbacks.dispatch)
                }
            }
    }

    private suspend fun handleResolutionResult(
        result: ResolutionResult,
        episodeNumber: Int,
        startPositionMs: Long,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
    ) {
        when (result) {
            is ResolutionResult.Success -> {
                val qualities =
                    result.qualities.ifEmpty {
                        state().episodes.find { it.number == episodeNumber }?.quality.orEmpty()
                    }
                dispatch(
                    PlayerMessage.SetResolvedUrl(
                        resolvedUrl = result.url,
                        resolvedQualities = qualities.toImmutableMap(),
                        resolvedResolution = result.resolution,
                        resolvedHeaders = result.headers,
                        error = null,
                        isResolving = false,
                        startPositionMs = startPositionMs,
                    ),
                )
                publish(PlayerStore.Label.PlayUrl(result.url, state().animeId, episodeNumber))
            }

            is ResolutionResult.Error -> dispatch(PlayerMessage.SetError(result.message, false))

            is ResolutionResult.Torrent,
            ResolutionResult.TorrentStarted -> {
                torrentHandler.handleTorrentStarted(
                    dispatch = dispatch,
                    publish = publish,
                    animeId = state().animeId,
                    episodeNumber = episodeNumber,
                )
            }
        }
    }

    private fun handleResolutionFailure(
        error: Throwable,
        dispatch: (PlayerMessage) -> Unit,
    ) {
        co.touchlab.kermit.Logger
            .withTag("PlayerResolver")
            .e(error) { "Failed to resolve episode URL" }
        dispatch(PlayerMessage.SetError(error.message ?: "Failed to resolve episode", false))
    }
}
