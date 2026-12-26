package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.ineedmypills.zenith.feature.player.component.PlayerComponent
import com.ineedmypills.zenith.feature.player.model.SelectionMode
import com.ineedmypills.zenith.feature.player.store.PlayerStore

internal data class PlayerKeyState(
    val isPlaying: Boolean,
    val showControls: Boolean,
    val selectionMode: SelectionMode,
    val storeState: PlayerStore.State,
    val component: PlayerComponent,
    val hasFocusedControl: Boolean = false,
)

internal data class PlayerKeyCallbacks(
    val onTogglePlay: () -> Unit,
    val onTriggerSeek: (isForward: Boolean) -> Unit,
    val onShowControlsChange: (Boolean) -> Unit,
    val onSelectionModeChange: (SelectionMode) -> Unit,
    val onBack: () -> Unit,
    val onToggleFullscreen: (() -> Unit)? = null,
)

internal fun handlePlayerKeyEvent(
    event: KeyEvent,
    keyState: PlayerKeyState,
    callbacks: PlayerKeyCallbacks,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return handlePlayerKey(
        key = event.key,
        keyState = keyState,
        callbacks = callbacks,
    )
}

internal fun handlePlayerKey(
    key: Key,
    keyState: PlayerKeyState,
    callbacks: PlayerKeyCallbacks,
): Boolean =
    handlePlaybackKey(key, keyState, callbacks)
        ?: handleNavigationKey(key, keyState, callbacks)
        ?: handleOverlayKey(key, keyState, callbacks)
        ?: false

private fun handlePlaybackKey(
    key: Key,
    keyState: PlayerKeyState,
    callbacks: PlayerKeyCallbacks,
): Boolean? =
    when (key) {
        Key.Spacebar, Key.K, Key.MediaPlayPause -> {
            callbacks.onTogglePlay()
            callbacks.onShowControlsChange(true)
            true
        }

        Key.MediaPlay -> {
            if (!keyState.isPlaying) callbacks.onTogglePlay()
            callbacks.onShowControlsChange(true)
            true
        }

        Key.MediaPause -> {
            if (keyState.isPlaying) callbacks.onTogglePlay()
            callbacks.onShowControlsChange(true)
            true
        }

        Key.MediaRewind, Key.J -> {
            callbacks.onTriggerSeek(false)
            callbacks.onShowControlsChange(true)
            true
        }

        Key.MediaFastForward, Key.L -> {
            callbacks.onTriggerSeek(true)
            callbacks.onShowControlsChange(true)
            true
        }

        else -> null
    }

private fun handleNavigationKey(
    key: Key,
    keyState: PlayerKeyState,
    callbacks: PlayerKeyCallbacks,
): Boolean? =
    when (key) {
        Key.DirectionLeft, Key.DirectionRight ->
            if (!keyState.showControls && keyState.selectionMode == SelectionMode.NONE) {
                callbacks.onTriggerSeek(key == Key.DirectionRight)
                callbacks.onShowControlsChange(true)
                true
            } else {
                false
            }

        Key.DirectionCenter, Key.Enter, Key.NumPadEnter ->
            when {
                !keyState.showControls && keyState.selectionMode == SelectionMode.NONE -> {
                    callbacks.onShowControlsChange(true)
                    true
                }

                keyState.showControls && keyState.selectionMode == SelectionMode.NONE && !keyState.hasFocusedControl -> {
                    callbacks.onTogglePlay()
                    true
                }

                else -> false
            }

        Key.DirectionUp, Key.DirectionDown ->
            if (!keyState.showControls && keyState.selectionMode == SelectionMode.NONE) {
                callbacks.onShowControlsChange(true)
                true
            } else {
                false
            }

        Key.MediaNext -> selectAdjacentEpisode(keyState.storeState, keyState.component, isNext = true)

        Key.MediaPrevious -> selectAdjacentEpisode(keyState.storeState, keyState.component, isNext = false)

        else -> null
    }

private fun selectAdjacentEpisode(
    state: PlayerStore.State,
    component: PlayerComponent,
    isNext: Boolean,
): Boolean {
    if (isNext) {
        val hasNext = state.episodes.any { it.number == state.currentEpisodeNumber + 1 } ||
            (state.totalEpisodes > 0 && state.currentEpisodeNumber < state.totalEpisodes)
        if (!hasNext) return false
        component.onIntent(PlayerStore.Intent.SelectEpisode(state.currentEpisodeNumber + 1))
        return true
    }
    if (state.currentEpisodeNumber <= 1) return false
    component.onIntent(PlayerStore.Intent.SelectEpisode(state.currentEpisodeNumber - 1))
    return true
}

private fun handleOverlayKey(
    key: Key,
    keyState: PlayerKeyState,
    callbacks: PlayerKeyCallbacks,
): Boolean? =
    when (key) {
        Key.F ->
            callbacks.onToggleFullscreen?.let { toggle ->
                toggle()
                true
            } ?: false

        Key.C, Key.Menu -> {
            callbacks.onShowControlsChange(!keyState.showControls)
            true
        }

        Key.A -> toggleSelectionMode(keyState.selectionMode, SelectionMode.AUDIO, callbacks.onSelectionModeChange)

        Key.V -> toggleSelectionMode(keyState.selectionMode, SelectionMode.QUALITY, callbacks.onSelectionModeChange)

        Key.S -> toggleSelectionMode(keyState.selectionMode, SelectionMode.ANIME4K, callbacks.onSelectionModeChange)

        Key.E -> toggleSelectionMode(keyState.selectionMode, SelectionMode.EPISODES, callbacks.onSelectionModeChange)

        Key.Escape, Key.Back -> {
            when {
                keyState.selectionMode != SelectionMode.NONE -> callbacks.onSelectionModeChange(SelectionMode.NONE)
                keyState.showControls -> callbacks.onShowControlsChange(false)
                else -> callbacks.onBack()
            }
            true
        }

        else -> null
    }

private fun toggleSelectionMode(
    current: SelectionMode,
    target: SelectionMode,
    onSelectionModeChange: (SelectionMode) -> Unit,
): Boolean {
    onSelectionModeChange(if (current == target) SelectionMode.NONE else target)
    return true
}
