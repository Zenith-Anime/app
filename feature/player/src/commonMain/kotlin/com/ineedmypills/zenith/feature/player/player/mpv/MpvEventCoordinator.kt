package com.ineedmypills.zenith.feature.player.player.mpv

import com.ineedmypills.zenith.feature.player.player.PlaybackState
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class MpvEventCoordinator(
    val state: MpvPlayerStateFlows,
    private val engineProvider: () -> MpvEngine?,
    private val enhancer: MpvVideoEnhancer,
    private val interpolationController: MpvInterpolationController,
) {
    @Volatile var isLoadingFlag: Boolean = false
        private set

    @Volatile var isFileLoaded: Boolean = false
        private set

    @Volatile private var eofReached = false

    @Volatile private var cacheBuffering = false

    private var lastPositionMark: TimeMark? = null
    private var videoWidth = 0
    private var videoHeight = 0
    private var displayWidth = 0
    private var displayHeight = 0

    val listener: MpvEventListener = MpvEventListener(::handleEvent)

    fun setActiveShaders(shaders: List<String>) {
        state.mutableActiveShaders.value = shaders
        state.mutablePlaybackStats.value = state.mutablePlaybackStats.value.copy(activeShaders = shaders)
    }

    fun onEngineDetached() {
        isFileLoaded = false
    }

    fun markLoading() {
        isLoadingFlag = true
        isFileLoaded = false
        eofReached = false
        refreshPlaybackState()
    }

    fun selectTrack(
        property: String,
        index: Int,
    ) {
        engineProvider()?.setProperty(property, if (index < 0) "no" else index.toString())
        refreshTracks()
    }

    fun resetOnStop() {
        isFileLoaded = false
        resetTransientFlags()
        state.mutableAmbientResetGeneration.value++
        videoWidth = 0
        videoHeight = 0
        displayWidth = 0
        displayHeight = 0
        state.mutableVideoSize.value = 0 to 0
        state.mutableIsBuffering.value = false
        state.mutableCurrentPosition.value = 0L
        state.mutableDuration.value = 0L
        state.mutableAudioTracks.value = emptyList()
        state.mutableSubtitleTracks.value = emptyList()
        state.diagnostics.clearError()
        state.mutablePlaybackState.value = PlaybackState.IDLE
    }

    private fun handleEvent(event: MpvEvent) {
        when (event) {
            is MpvEvent.PropertyChange -> handleProperty(event.name, event.value)

            MpvEvent.StartFile -> {
                enhancer.onStartFile()
                cacheBuffering = false
                state.diagnostics.clearError()
                markLoading()
            }

            MpvEvent.FileLoaded -> handleFileLoaded()

            is MpvEvent.EndFile -> handleEndFile(event)

            is MpvEvent.LogMessage -> state.diagnostics.recordLog(event.entry)

            MpvEvent.Shutdown -> {
                isLoadingFlag = false
                cacheBuffering = false
                state.mutableIsPlaying.value = false
                refreshPlaybackState()
            }
        }
    }

    private fun handleFileLoaded() {
        isLoadingFlag = false
        cacheBuffering = false
        isFileLoaded = true
        eofReached = false
        val currentEngine = engineProvider()
        currentEngine?.getProperty("duration")?.getOrNull()?.toDoubleOrNull()?.let {
            state.mutableDuration.value = (it * 1000).toLong()
        }
        refreshTracks()
        refreshPlaybackState()
        currentEngine?.let(enhancer::reapply)
    }

    private fun handleEndFile(event: MpvEvent.EndFile) {
        resetTransientFlags()
        when (event.reason) {
            MpvEndFileReason.EOF -> eofReached = true

            MpvEndFileReason.ERROR -> {
                isFileLoaded = false
                state.diagnostics.recordError(event.error?.message ?: "MPV playback error")
            }

            MpvEndFileReason.STOP,
            MpvEndFileReason.QUIT,
            MpvEndFileReason.REDIRECT,
            MpvEndFileReason.UNKNOWN,
            -> isFileLoaded = false
        }
        refreshPlaybackState()
    }

    private fun resetTransientFlags() {
        isLoadingFlag = false
        cacheBuffering = false
        eofReached = false
        state.mutableIsPlaying.value = false
    }

    private fun handleProperty(
        name: String,
        value: Any?,
    ) {
        when (name) {
            "time-pos" -> (value as? Double)?.let { publishPosition((it * 1000).toLong()) }

            "duration" -> (value as? Double)?.let { state.mutableDuration.value = (it * 1000).toLong() }

            "pause" -> (value as? Boolean)?.let { state.mutableIsPlaying.value = !it }

            "speed" -> (value as? Double)?.let { state.mutablePlaybackSpeed.value = it.toFloat() }

            "track-list" -> refreshTracks()

            "paused-for-cache" -> (value as? Boolean)?.let { buffering ->
                cacheBuffering = buffering
                refreshPlaybackState()
            }

            "eof-reached" -> (value as? Boolean)?.let { reached ->
                eofReached = reached
                if (reached) state.mutableIsPlaying.value = false
                refreshPlaybackState()
            }

            "width", "height", "dwidth", "dheight" -> handleDimensionProperty(name, value)

            "vo" -> handleVoProperty(name, value)

            else -> MpvPlaybackStatsUpdater.apply(state.mutablePlaybackStats.value, name, value)?.let {
                state.mutablePlaybackStats.value = it
            }
        }
    }

    private fun handleDimensionProperty(
        name: String,
        value: Any?,
    ) {
        val pixels = (value as? Long)?.toInt() ?: return
        when (name) {
            "width" -> {
                videoWidth = pixels
                enhancer.onWidth(engineProvider(), videoWidth, isFileLoaded)
            }

            "height" -> {
                videoHeight = pixels
                enhancer.onHeight(engineProvider(), videoHeight, isFileLoaded)
            }

            "dwidth" -> displayWidth = pixels

            "dheight" -> displayHeight = pixels
        }
        updateResolution()
    }

    private fun handleVoProperty(
        name: String,
        value: Any?,
    ) {
        val voName = (value as? String).orEmpty()
        if (voName.isNotBlank()) {
            val currentEngine = engineProvider()
            enhancer.onVo(currentEngine, voName, isFileLoaded)
            interpolationController.onVo(voName, currentEngine)
        }
        MpvPlaybackStatsUpdater.apply(state.mutablePlaybackStats.value, name, value)?.let {
            state.mutablePlaybackStats.value = it
        }
    }

    private fun updateResolution() {
        if (videoWidth > 0 && videoHeight > 0) {
            state.mutablePlaybackStats.value =
                state.mutablePlaybackStats.value.copy(resolution = "${videoWidth}x$videoHeight")
        }
        val effectiveW = if (displayWidth > 0) displayWidth else videoWidth
        val effectiveH = if (displayHeight > 0) displayHeight else videoHeight
        if (effectiveW > 0 && effectiveH > 0) {
            state.mutableVideoSize.value = effectiveW to effectiveH
        }
    }

    private fun publishPosition(positionMs: Long) {
        val mark = lastPositionMark
        if (mark == null || mark.elapsedNow() >= POSITION_INTERVAL ||
            abs(positionMs - state.mutableCurrentPosition.value) >= POSITION_JUMP_MS
        ) {
            lastPositionMark = TimeSource.Monotonic.markNow()
            state.mutableCurrentPosition.value = positionMs
        }
    }

    private fun refreshPlaybackState() {
        val buffering = isLoadingFlag || cacheBuffering
        state.mutableIsBuffering.value = buffering
        state.mutablePlaybackState.value =
            when {
                eofReached -> PlaybackState.ENDED
                buffering -> PlaybackState.BUFFERING
                isFileLoaded -> PlaybackState.READY
                else -> PlaybackState.IDLE
            }
    }

    private fun refreshTracks() {
        val tracks = engineProvider()?.getProperty("track-list")?.getOrNull()?.let(MpvTrackParser::parse) ?: return
        state.mutableAudioTracks.value = tracks.audio
        state.mutableSubtitleTracks.value = tracks.subtitles
    }
}

private val POSITION_INTERVAL = 250.milliseconds
private const val POSITION_JUMP_MS = 1000L
