package com.ineedmypills.zenith.feature.player.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.ineedmypills.zenith.domain.model.InterpolationAvailability
import com.ineedmypills.zenith.domain.model.InterpolationEngine
import com.ineedmypills.zenith.domain.model.MpvTemporalConfig
import com.ineedmypills.zenith.domain.model.MvToolsConfig
import com.ineedmypills.zenith.domain.model.RifeConfig
import com.ineedmypills.zenith.domain.model.ShaderAvailability
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.feature.player.model.AspectRatioMode
import com.ineedmypills.zenith.feature.player.player.mpv.MpvColorParams
import com.ineedmypills.zenith.feature.player.player.mpv.MpvEngine
import com.ineedmypills.zenith.feature.player.player.mpv.MpvEventCoordinator
import com.ineedmypills.zenith.feature.player.player.mpv.MpvInterpolationController
import com.ineedmypills.zenith.feature.player.player.mpv.MpvLogEntry
import com.ineedmypills.zenith.feature.player.player.mpv.MpvMediaRequest
import com.ineedmypills.zenith.feature.player.player.mpv.MpvOptions
import com.ineedmypills.zenith.feature.player.player.mpv.MpvPlatform
import com.ineedmypills.zenith.feature.player.player.mpv.MpvPlayerStateFlows
import com.ineedmypills.zenith.feature.player.player.mpv.MpvSessionState
import com.ineedmypills.zenith.feature.player.player.mpv.MpvShaderPipeline
import com.ineedmypills.zenith.feature.player.player.mpv.MpvVideoEnhancer
import com.ineedmypills.zenith.feature.player.player.mpv.ShaderLibrary
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow

/** Single [ZenithPlayer] implementation for all platforms talking to libmpv through [MpvEngine]. */
public abstract class MpvZenithPlayer internal constructor(
    private val appDispatchers: AppDispatchers,
    private val playerSettings: PlayerSettingsRepository?,
    internal val platform: MpvPlatform,
    shaderLibrary: ShaderLibrary,
) : ZenithPlayer {
    internal val mpvPlayerSettings: PlayerSettingsRepository? get() = playerSettings
    private val scope = CoroutineScope(SupervisorJob() + appDispatchers.default)
    private val stateFlows = MpvPlayerStateFlows(playerSettings)

    @Volatile internal var engine: MpvEngine? = null

    private val shaderPipeline =
        MpvShaderPipeline(
            platform = platform,
            library = shaderLibrary,
            scope = scope,
            ioDispatcher = appDispatchers.io,
            onBlockedChanged = { stateFlows.mutableIsAnime4KBlocked.value = it },
            onActiveChanged = { shaders ->
                stateFlows.mutableActiveShaders.value = shaders
                stateFlows.mutablePlaybackStats.value =
                    stateFlows.mutablePlaybackStats.value.copy(activeShaders = shaders)
            },
            onConflictChanged = { stateFlows.mutableShaderConflict.value = it },
        )

    private val sessionState = MpvSessionState(playerSettings)
    internal val enhancer: MpvVideoEnhancer = MpvVideoEnhancer(platform, playerSettings, shaderPipeline)
    private val interpolationController =
        MpvInterpolationController(
            platform = platform,
            playerSettings = playerSettings,
            setProperties = { props -> MpvSessionState.setAll(engine, props) },
            updateDecoder = ::updateDecoder,
            onConflictChanged = { stateFlows.mutableInterpolationConflict.value = it },
        )

    internal val eventCoordinator: MpvEventCoordinator =
        MpvEventCoordinator(stateFlows, { engine }, enhancer, interpolationController)

    override val currentPosition: StateFlow<Long> = stateFlows.currentPosition
    override val duration: StateFlow<Long> = stateFlows.duration
    override val isPlaying: StateFlow<Boolean> = stateFlows.isPlaying
    override val isBuffering: StateFlow<Boolean> = stateFlows.isBuffering
    override val playbackSpeed: StateFlow<Float> = stateFlows.playbackSpeed
    override val playbackState: StateFlow<PlaybackState> = stateFlows.playbackState
    override val audioTracks: StateFlow<List<TrackInfo>> = stateFlows.audioTracks
    override val subtitleTracks: StateFlow<List<TrackInfo>> = stateFlows.subtitleTracks
    override val subtitleScale: StateFlow<Float> = stateFlows.subtitleScale
    override val subtitleDelay: StateFlow<Double> = stateFlows.subtitleDelay
    override val availableShaders: List<String> = shaderLibrary.names
    override val activeShaders: StateFlow<List<String>> = stateFlows.activeShaders
    override val isAnime4KBlocked: StateFlow<Boolean> = stateFlows.isAnime4KBlocked
    override val shaderConflict: StateFlow<ShaderAvailability?> = stateFlows.shaderConflict
    override val interpolationConflict: StateFlow<InterpolationAvailability?> = stateFlows.interpolationConflict
    override val ambientColors: StateFlow<List<Color>> = stateFlows.ambientColors
    override val ambientImage: StateFlow<ImageBitmap?> = stateFlows.ambientImage
    override val ambientResetGeneration: StateFlow<Long> = stateFlows.ambientResetGeneration
    override val playbackStats: StateFlow<PlaybackStats> = stateFlows.playbackStats
    override val videoSize: StateFlow<Pair<Int, Int>> = stateFlows.videoSize
    override val playbackError: StateFlow<String?> = stateFlows.playbackError
    override val recentLogs: StateFlow<ImmutableList<MpvLogEntry>> = stateFlows.recentLogs

    @Volatile private var media: MpvMediaRequest? = null

    @Volatile internal var isReleased: Boolean = false
        private set
    private var appliedGpuNext: Boolean? = null
    private var appliedVulkan: Boolean? = null

    internal val ambientSampler: MpvAmbientSampler =
        MpvAmbientSampler(
            scope = scope,
            ioDispatcher = appDispatchers.io,
            playerSettings = playerSettings,
            isPlaying = eventCoordinator.state.isPlaying,
            playbackState = eventCoordinator.state.playbackState,
            callbacks =
                AmbientSamplerCallbacks(
                    isReleased = { isReleased },
                    captureFrame = ::captureAmbientFrame,
                    onColors = ::setAmbientColors,
                    onImage = { eventCoordinator.state.mutableAmbientImage.value = it },
                ),
        )

    override fun setAmbientColors(colors: List<Color>) {
        eventCoordinator.state.mutableAmbientColors.value = colors
    }

    override fun clearPlaybackError() {
        eventCoordinator.state.diagnostics.clearError()
    }

    /** Adopts an initialized engine, replacing (and releasing) any previous one, and replays the current media on it. */
    internal fun attachEngine(newEngine: MpvEngine) {
        if (isReleased) {
            newEngine.release()
            return
        }
        detachEngine()
        engine = newEngine
        newEngine.setListener(eventCoordinator.listener)
        MpvOptions.OBSERVED_PROPERTIES.forEach { (name, format) -> newEngine.observe(name, format) }
        sessionState.replay(newEngine, playbackSpeed.value, subtitleScale.value, subtitleDelay.value)
        interpolationController.replay(newEngine)
        onEngineAttached(newEngine)
        media?.let { MpvOptions.loadMedia(newEngine, it) }
    }

    /** Releases the current engine, remembering position and pause state so a later [attachEngine] resumes seamlessly. */
    internal open fun detachEngine() {
        val old = engine ?: return
        engine = null
        media = media?.copy(startMs = currentPosition.value, paused = !isPlaying.value)
        enhancer.reset()
        eventCoordinator.onEngineDetached()
        old.setListener(null)
        old.release()
    }

    protected open suspend fun captureAmbientFrame(targetDimension: Int = 96): AmbientFrame? = null

    internal open fun onEngineAttached(engine: MpvEngine) {
        ambientSampler.start()
    }

    internal fun extractEdgeColors(frame: AmbientFrame): List<Color> = MpvAmbientSampler.extractEdgeColors(frame)

    override fun play() {
        eventCoordinator.state.mutableIsPlaying.value = true
        engine?.setProperty("pause", "no")
    }

    override fun pause() {
        eventCoordinator.state.mutableIsPlaying.value = false
        engine?.setProperty("pause", "yes")
    }

    override fun seekTo(positionMs: Long) {
        eventCoordinator.state.mutableCurrentPosition.value = positionMs
        eventCoordinator.state.mutableAmbientResetGeneration.value++
        ambientSampler.onSeekOrMediaReset()
        engine?.command("seek", (positionMs / 1000.0).toString(), "absolute")
    }

    override fun setPlaybackSpeed(speed: Float) {
        eventCoordinator.state.mutablePlaybackSpeed.value = speed
        engine?.setProperty("speed", speed.toString())
    }

    override fun selectAudioTrack(index: Int) {
        eventCoordinator.selectTrack("aid", index)
    }

    override fun selectSubtitleTrack(index: Int) {
        eventCoordinator.selectTrack("sid", index)
    }

    override fun setSubtitleScale(scale: Float) {
        eventCoordinator.state.mutableSubtitleScale.value = scale
        engine?.setProperty("sub-scale", scale.toString())
    }

    override fun setSubtitleDelay(delaySeconds: Double) {
        eventCoordinator.state.mutableSubtitleDelay.value = delaySeconds
        engine?.setProperty("sub-delay", delaySeconds.toString())
    }

    override fun setPreferredSubtitleLanguage(language: String) {
        sessionState.updateSlang(engine, language)
    }

    override fun addExternalSubtitleTrack(
        url: String,
        title: String
    ) {
        engine?.command("sub-add", url, "auto", title)
    }

    override fun setMediaUrl(
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long
    ) {
        val request = MpvMediaRequest(url, headers, startPositionMs, paused = false)
        media = request
        eventCoordinator.state.mutableCurrentPosition.value = startPositionMs
        eventCoordinator.state.mutableAmbientResetGeneration.value++
        ambientSampler.onSeekOrMediaReset()
        eventCoordinator.markLoading()
        engine?.let { MpvOptions.loadMedia(it, request) }
    }

    override fun setControlsVisible(visible: Boolean) {}

    override fun selectShaders(shaderNames: List<String>) {
        val current = engine ?: return
        if (eventCoordinator.isFileLoaded) enhancer.applyCustomShaders(current, shaderNames)
    }

    override fun updateShaderOptions(
        anime4kStrength: Float,
        hdrExposure: Float,
        hdrContrast: Float
    ) {
        enhancer.updateStrength(engine, anime4kStrength, eventCoordinator.isFileLoaded)
        sessionState.updateHdr(engine, hdrExposure, hdrContrast)
    }

    override fun updateAnime4kPreset(
        type: String,
        mode: String
    ) {
        enhancer.updatePreset(engine, type, mode, eventCoordinator.isFileLoaded)
    }

    override fun updateAnime4kPostFilters(
        darken: Boolean,
        thin: Boolean,
        deblur: Boolean
    ) {
        enhancer.updatePostFilters(engine, darken, thin, deblur, eventCoordinator.isFileLoaded)
    }

    override fun updateColorSettings(
        brightness: Int,
        saturation: Int,
        contrast: Int,
        gamma: Int,
        hue: Int,
        sharpness: Int,
    ) {
        sessionState.updateColor(
            engine,
            MpvColorParams(
                brightness = brightness,
                saturation = saturation,
                contrast = contrast,
                gamma = gamma,
                hue = hue,
                sharpness = sharpness,
                isGpuNext = platform.isGpuNext,
            ),
        )
    }

    override fun updateDebanding(
        enabled: Boolean,
        preset: String
    ) {
        sessionState.updateDebanding(engine, enabled, preset)
    }

    override fun updateToneMapping(algorithm: String) {
        sessionState.updateToneMapping(engine, algorithm)
    }

    override fun toggleNativeStats() {
        engine?.command("script-binding", "stats/display-stats-toggle")
    }

    override fun updateDecoder(decoderType: String) {
        val current = engine ?: return
        MpvOptions.applyDecoder(current, decoderType, platform.isMobile)
        enhancer.reapply(current)
        interpolationController.reapply(current)
    }

    override fun updateMpvHighQualityScaling(enabled: Boolean) {
        sessionState.updateHighQualityScaling(engine, enabled)
    }

    override fun updateInterpolation(
        engine: InterpolationEngine,
        mpvConfig: MpvTemporalConfig,
        mvToolsConfig: MvToolsConfig,
        rifeConfig: RifeConfig,
    ) {
        interpolationController.applyInterpolation(engine, mpvConfig, mvToolsConfig, rifeConfig, this.engine)
    }

    override fun updateMpvAntiRinging(enabled: Boolean) {
        sessionState.updateAntiRinging(engine, enabled)
    }

    override fun updateVolumeNormalization(enabled: Boolean) {
        sessionState.updateVolumeNormalization(engine, enabled)
    }

    protected open fun recreateEngineForBackendChange() {
        val current = engine ?: return
        if (eventCoordinator.isFileLoaded) enhancer.reapply(current)
    }

    override fun updateRenderBackend(
        useGpuNext: Boolean,
        useVulkan: Boolean
    ) {
        val prevGpuNext = appliedGpuNext
        val prevVulkan = appliedVulkan
        appliedGpuNext = useGpuNext
        appliedVulkan = useVulkan
        if (prevGpuNext == null || prevVulkan == null) return
        if (prevGpuNext != useGpuNext || prevVulkan != useVulkan) {
            recreateEngineForBackendChange()
        } else {
            val current = engine ?: return
            if (eventCoordinator.isFileLoaded) enhancer.reapply(current)
        }
    }

    override fun setAspectRatio(mode: AspectRatioMode) {
        sessionState.updateAspectRatio(engine, mode)
    }

    override fun stop() {
        media = null
        eventCoordinator.resetOnStop()
        ambientSampler.onSeekOrMediaReset()
        engine?.command("stop")
    }

    override fun release() {
        if (isReleased) return
        isReleased = true
        ambientSampler.stop()
        scope.cancel()
        detachEngine()
    }

    override fun command(vararg args: String): Boolean = executeMpvCommand(*args)
}
