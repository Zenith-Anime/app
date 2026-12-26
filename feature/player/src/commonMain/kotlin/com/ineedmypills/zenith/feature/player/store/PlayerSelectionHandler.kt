package com.ineedmypills.zenith.feature.player.store

import com.ineedmypills.zenith.domain.model.TranslationGroup
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.repository.AuthRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class PlayerSelectionHandler(
    private val authManager: AuthRepository,
    private val playerSettingsManager: PlayerSettingsRepository,
    private val ioDispatcher: CoroutineDispatcher,
    private val resolverDelegate: PlayerEpisodeResolverDelegate,
) {
    internal fun selectTranslation(
        translation: TranslationGroup,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
        currentPositionMs: Long = 0L,
    ) {
        val currentEp = state().currentEpisodeNumber
        val preferredPlayer = findPreferredPlayer(translation.players, state().selectedPlayer?.providerId, currentEp)
        val targetEp =
            preferredPlayer?.episodes?.find { it.number == currentEp } ?: preferredPlayer?.episodes?.lastOrNull()
        if (preferredPlayer == null || targetEp == null) {
            dispatch(PlayerMessage.SetError("Серия $currentEp ещё не вышла в озвучке «${translation.name}»", false))
            return
        }

        resolverDelegate.cancel()
        scope.launch {
            withContext(ioDispatcher + NonCancellable) {
                authManager.saveLastVoiceover(state().animeId, translation.name)
                authManager.saveLastPlayer(state().animeId, preferredPlayer.name)
            }
            applySourceAndResolve(
                translation = translation,
                player = preferredPlayer,
                target =
                    EpisodeResolutionTarget(
                        url = targetEp.url,
                        episodeNumber = targetEp.number,
                        providerId = preferredPlayer.providerId,
                        startPositionMs = currentPositionMs,
                    ),
                callbacks = PlayerStoreCallbacks(scope, state, dispatch, publish),
            )
        }
    }

    internal fun selectPlayer(
        player: VideoSource,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
        currentPositionMs: Long = 0L,
    ) {
        val currentEp = state().currentEpisodeNumber
        val targetEp = player.episodes.find { it.number == currentEp } ?: player.episodes.lastOrNull()
        if (targetEp == null) {
            dispatch(PlayerMessage.SetError("Серия $currentEp недоступна в плеере «${player.name}»", false))
            return
        }
        resolverDelegate.cancel()
        scope.launch {
            withContext(ioDispatcher + NonCancellable) {
                authManager.saveLastPlayer(state().animeId, player.name)
            }
            applySourceAndResolve(
                translation = state().selectedTranslation,
                player = player,
                target =
                    EpisodeResolutionTarget(
                        url = targetEp.url,
                        episodeNumber = targetEp.number,
                        providerId = player.providerId,
                        startPositionMs = currentPositionMs,
                    ),
                callbacks = PlayerStoreCallbacks(scope, state, dispatch, publish),
            )
        }
    }

    internal fun preloadEpisode(
        episodeNumber: Int,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
    ) {
        resolverDelegate.preloadEpisode(episodeNumber, scope, state, dispatch)
    }

    internal fun selectEpisode(
        episodeNumber: Int,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
    ) {
        val player = state().selectedPlayer ?: return
        val ep = player.episodes.find { it.number == episodeNumber } ?: return
        resolverDelegate.cancel()
        dispatch(
            PlayerMessage.SetSelectedSource(
                translation = state().selectedTranslation,
                player = state().selectedPlayer,
                episodes = state().episodes,
                currentEpisodeNumber = episodeNumber,
            ),
        )
        scope.launch {
            val startPos = resolveStartPosition(state().animeId, episodeNumber)
            val cached = state().resolvedUrlsCache[episodeNumber]
            if (cached != null) {
                dispatchCachedEpisode(cached, startPos, state().animeId, episodeNumber, dispatch, publish)
            } else {
                dispatch(emptyResolvedUrlMessage(isResolving = false, startPositionMs = startPos))
                resolverDelegate.resolveEpisodeUrl(
                    target =
                        EpisodeResolutionTarget(
                            url = ep.url,
                            episodeNumber = ep.number,
                            providerId = player.providerId,
                            startPositionMs = startPos,
                        ),
                    callbacks = PlayerStoreCallbacks(scope, state, dispatch, publish),
                )
            }
        }
    }

    private fun findPreferredPlayer(
        players: List<VideoSource>,
        currentProviderId: com.ineedmypills.zenith.provider.model.ProviderId?,
        currentEp: Int,
    ): VideoSource? =
        players.find { it.providerId == currentProviderId && it.episodes.any { ep -> ep.number == currentEp } }
            ?: players.find { it.episodes.any { ep -> ep.number == currentEp } }
            ?: players.firstOrNull()

    private fun applySourceAndResolve(
        translation: TranslationGroup?,
        player: VideoSource,
        target: EpisodeResolutionTarget,
        callbacks: PlayerStoreCallbacks,
    ) {
        callbacks.dispatch(
            PlayerMessage.SetSelectedSource(
                translation = translation,
                player = player,
                episodes = player.episodes,
                currentEpisodeNumber = target.episodeNumber,
            ),
        )
        callbacks.dispatch(emptyResolvedUrlMessage(isResolving = true, startPositionMs = target.startPositionMs))
        resolverDelegate.resolveEpisodeUrl(
            target = target,
            callbacks = callbacks,
        )
    }

    private suspend fun resolveStartPosition(
        animeId: Int,
        episodeNumber: Int,
    ): Long {
        val pos = withContext(ioDispatcher) { playerSettingsManager.getPosition(animeId, episodeNumber) }
        val dur = withContext(ioDispatcher) { playerSettingsManager.getDuration(animeId, episodeNumber) }
        val isCompleted = dur > 0L && (pos >= dur - 15000L || pos >= (dur * 0.9).toLong())
        return if (isCompleted) 0L else pos
    }

    private fun dispatchCachedEpisode(
        cached: PreloadedUrl,
        startPos: Long,
        animeId: Int,
        episodeNumber: Int,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
    ) {
        dispatch(
            PlayerMessage.SetResolvedUrl(
                resolvedUrl = cached.url,
                resolvedQualities = cached.qualities,
                resolvedResolution = cached.resolution,
                resolvedHeaders = cached.headers,
                error = null,
                isResolving = false,
                startPositionMs = startPos,
            ),
        )
        publish(PlayerStore.Label.PlayUrl(cached.url, animeId, episodeNumber))
    }

    private fun emptyResolvedUrlMessage(
        isResolving: Boolean,
        startPositionMs: Long,
    ): PlayerMessage.SetResolvedUrl =
        PlayerMessage.SetResolvedUrl(
            resolvedUrl = null,
            resolvedQualities = emptyMap(),
            resolvedResolution = null,
            resolvedHeaders = emptyMap(),
            error = null,
            isResolving = isResolving,
            startPositionMs = startPositionMs,
        )
}
