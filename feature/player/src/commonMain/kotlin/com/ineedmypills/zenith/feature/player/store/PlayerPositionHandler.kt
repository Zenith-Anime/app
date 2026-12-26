package com.ineedmypills.zenith.feature.player.store

import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal class PlayerPositionHandler(
    private val playerSettingsManager: PlayerSettingsRepository,
    private val ioDispatcher: CoroutineDispatcher,
    private val sourceLoader: PlayerSourceLoader,
) {
    private var lastSavedMark = TimeSource.Monotonic.markNow() - 10.seconds

    internal fun saveWatchedPosition(
        animeId: Int,
        episodeNumber: Int,
        position: Long,
        duration: Long,
        scope: CoroutineScope,
    ) {
        if (animeId <= 0) return
        scope.launch {
            withContext(ioDispatcher) {
                playerSettingsManager.savePosition(animeId, episodeNumber, position)
                if (duration > 0) {
                    playerSettingsManager.saveDuration(animeId, episodeNumber, duration)
                }
            }
        }
    }

    internal fun updatePosition(
        intent: PlayerStore.Intent.UpdatePosition,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
    ) {
        val st = state()
        persistPositionIfNeeded(st, intent, scope)
        preloadNextEpisodeIfNeeded(st, intent, scope, state, dispatch)
        handleAutoNextIfEnded(st, intent, scope, state, dispatch, publish)
    }

    private fun persistPositionIfNeeded(
        st: PlayerStore.State,
        intent: PlayerStore.Intent.UpdatePosition,
        scope: CoroutineScope,
    ) {
        val elapsed = lastSavedMark.elapsedNow()
        if (st.animeId > 0 && (intent.isPausedOrEnded || elapsed >= 5.seconds)) {
            lastSavedMark = TimeSource.Monotonic.markNow()
            saveWatchedPosition(st.animeId, st.currentEpisodeNumber, intent.position, intent.duration, scope)
        }
    }

    private fun preloadNextEpisodeIfNeeded(
        st: PlayerStore.State,
        intent: PlayerStore.Intent.UpdatePosition,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
    ) {
        val shouldCheckPreload =
            playerSettingsManager.preloadNextEpisode.value &&
                intent.duration > 0L &&
                intent.position >= (intent.duration * 3L) / 4L
        if (!shouldCheckPreload) return
        val nextEp = st.episodes.find { it.number == st.currentEpisodeNumber + 1 } ?: return
        val alreadyHandled =
            st.resolvedUrlsCache.containsKey(nextEp.number) || st.preloadingEpisodes.contains(nextEp.number)
        if (!alreadyHandled) {
            sourceLoader.preloadEpisode(nextEp.number, scope, state, dispatch)
        }
    }

    private fun handleAutoNextIfEnded(
        st: PlayerStore.State,
        intent: PlayerStore.Intent.UpdatePosition,
        scope: CoroutineScope,
        state: () -> PlayerStore.State,
        dispatch: (PlayerMessage) -> Unit,
        publish: (PlayerStore.Label) -> Unit,
    ) {
        if (!intent.isPausedOrEnded || intent.duration <= 0 || intent.position <= 0) return
        if (!isAtRealEnd(st, intent)) return
        val nextEp = st.episodes.find { it.number == st.currentEpisodeNumber + 1 }
        if (nextEp != null) {
            dispatch(PlayerMessage.SetAnimeCompleted(false))
            sourceLoader.selectEpisode(nextEp.number, scope, state, dispatch, publish)
        } else {
            dispatch(PlayerMessage.SetAnimeCompleted(true))
        }
    }

    private fun isAtRealEnd(
        st: PlayerStore.State,
        intent: PlayerStore.Intent.UpdatePosition,
    ): Boolean {
        val isAutoSkipEnabled = playerSettingsManager.skipType.value == "smart"
        val endingSkip =
            if (isAutoSkipEnabled) {
                st.skipTimes.find { it.skipType == "ed" || it.skipType == "mixed-ed" }
            } else {
                null
            }
        val endingStartTimeMs = endingSkip?.interval?.startTime?.let { (it * 1000).toLong() } ?: 0L
        return if (endingStartTimeMs > 0) {
            intent.position >= endingStartTimeMs
        } else {
            intent.position >= (intent.duration - 15000L)
        }
    }
}
