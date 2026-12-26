package com.ineedmypills.zenith.feature.player.player.mpv

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.ineedmypills.zenith.domain.model.InterpolationAvailability
import com.ineedmypills.zenith.domain.model.ShaderAvailability
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.feature.player.player.PlaybackState
import com.ineedmypills.zenith.feature.player.player.PlaybackStats
import com.ineedmypills.zenith.feature.player.player.TrackInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class MpvPlayerStateFlows(playerSettings: PlayerSettingsRepository?,) {
    val mutableCurrentPosition: MutableStateFlow<Long> = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = mutableCurrentPosition.asStateFlow()
    val mutableDuration: MutableStateFlow<Long> = MutableStateFlow(0L)
    val duration: StateFlow<Long> = mutableDuration.asStateFlow()
    val mutableIsPlaying: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = mutableIsPlaying.asStateFlow()
    val mutableIsBuffering: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = mutableIsBuffering.asStateFlow()
    val mutablePlaybackSpeed: MutableStateFlow<Float> = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = mutablePlaybackSpeed.asStateFlow()
    val mutablePlaybackState: MutableStateFlow<PlaybackState> = MutableStateFlow(PlaybackState.IDLE)
    val playbackState: StateFlow<PlaybackState> = mutablePlaybackState.asStateFlow()
    val mutableAudioTracks: MutableStateFlow<List<TrackInfo>> = MutableStateFlow(emptyList())
    val audioTracks: StateFlow<List<TrackInfo>> = mutableAudioTracks.asStateFlow()
    val mutableSubtitleTracks: MutableStateFlow<List<TrackInfo>> = MutableStateFlow(emptyList())
    val subtitleTracks: StateFlow<List<TrackInfo>> = mutableSubtitleTracks.asStateFlow()
    val mutableSubtitleScale: MutableStateFlow<Float> =
        MutableStateFlow(playerSettings?.subtitleFontScale?.value ?: 1.0f)
    val subtitleScale: StateFlow<Float> = mutableSubtitleScale.asStateFlow()
    val mutableSubtitleDelay: MutableStateFlow<Double> = MutableStateFlow(playerSettings?.subtitleDelay?.value ?: 0.0)
    val subtitleDelay: StateFlow<Double> = mutableSubtitleDelay.asStateFlow()
    val mutableActiveShaders: MutableStateFlow<List<String>> = MutableStateFlow(emptyList())
    val activeShaders: StateFlow<List<String>> = mutableActiveShaders.asStateFlow()
    val mutableIsAnime4KBlocked: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isAnime4KBlocked: StateFlow<Boolean> = mutableIsAnime4KBlocked.asStateFlow()
    val mutableShaderConflict: MutableStateFlow<ShaderAvailability?> = MutableStateFlow(null)
    val shaderConflict: StateFlow<ShaderAvailability?> = mutableShaderConflict.asStateFlow()
    val mutableInterpolationConflict: MutableStateFlow<InterpolationAvailability?> = MutableStateFlow(null)
    val interpolationConflict: StateFlow<InterpolationAvailability?> = mutableInterpolationConflict.asStateFlow()
    val mutableAmbientColors: MutableStateFlow<List<Color>> = MutableStateFlow(emptyList())
    val ambientColors: StateFlow<List<Color>> = mutableAmbientColors.asStateFlow()
    val mutableAmbientImage: MutableStateFlow<ImageBitmap?> = MutableStateFlow(null)
    val ambientImage: StateFlow<ImageBitmap?> = mutableAmbientImage.asStateFlow()
    val mutableAmbientResetGeneration: MutableStateFlow<Long> = MutableStateFlow(0L)
    val ambientResetGeneration: StateFlow<Long> = mutableAmbientResetGeneration.asStateFlow()
    val mutablePlaybackStats: MutableStateFlow<PlaybackStats> = MutableStateFlow(PlaybackStats())
    val playbackStats: StateFlow<PlaybackStats> = mutablePlaybackStats.asStateFlow()
    val mutableVideoSize: MutableStateFlow<Pair<Int, Int>> = MutableStateFlow(0 to 0)
    val videoSize: StateFlow<Pair<Int, Int>> = mutableVideoSize.asStateFlow()
    val diagnostics: MpvDiagnosticsBuffer = MpvDiagnosticsBuffer()
    val playbackError: StateFlow<String?> = diagnostics.lastError
    val recentLogs: StateFlow<ImmutableList<MpvLogEntry>> = diagnostics.recentLogs
}
