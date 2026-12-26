package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ineedmypills.zenith.feature.player.model.AspectRatioMode
import com.ineedmypills.zenith.feature.player.player.ZenithPlayer

@Composable
public expect fun VideoPlayerHost(
    player: ZenithPlayer,
    aspectRatioMode: AspectRatioMode,
    modifier: Modifier = Modifier,
    onUserActivity: (() -> Unit)? = null,
    onToggleControls: (() -> Unit)? = null,
    overlay: (@Composable () -> Unit)? = null,
)
