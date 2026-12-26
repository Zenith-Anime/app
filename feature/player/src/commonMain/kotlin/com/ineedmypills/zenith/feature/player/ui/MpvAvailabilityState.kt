package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.runtime.Composable
import com.ineedmypills.zenith.feature.player.player.ZenithPlayer

@Composable
internal expect fun rememberIsMpvMissing(player: ZenithPlayer): Boolean
