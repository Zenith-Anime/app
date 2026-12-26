package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester

internal val LocalPlayerPlayFocusRequester = staticCompositionLocalOf<FocusRequester?> { null }

@Composable
@androidx.compose.runtime.NonRestartableComposable
internal fun PlayerTooltipAnchor(
    tooltipText: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    PlayerHudTooltip(
        tooltipText = tooltipText,
        modifier = modifier,
        content = content,
    )
}
