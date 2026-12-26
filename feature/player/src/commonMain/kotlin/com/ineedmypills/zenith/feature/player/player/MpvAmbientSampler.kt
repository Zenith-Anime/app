package com.ineedmypills.zenith.feature.player.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.ineedmypills.zenith.domain.model.AmbientLightMode
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal data class AmbientSamplerCallbacks(
    val isReleased: () -> Boolean,
    val captureFrame: suspend (Int) -> AmbientFrame?,
    val onColors: (List<Color>) -> Unit,
    val onImage: (ImageBitmap) -> Unit,
)

/** Samples video frames at a cadence and resolution suited to the active [AmbientLightMode]. */
internal class MpvAmbientSampler(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val playerSettings: PlayerSettingsRepository?,
    private val isPlaying: StateFlow<Boolean>,
    private val playbackState: StateFlow<PlaybackState>,
    private val callbacks: AmbientSamplerCallbacks,
) {
    private var samplingJob: Job? = null
    private var resetRefreshJob: Job? = null

    fun start() {
        samplingJob?.cancel()
        samplingJob =
            scope.launch(ioDispatcher) {
                var lastMode: AmbientLightMode? = null
                var wasActive = false
                while (isActive && !callbacks.isReleased()) {
                    val isAmbientOn = playerSettings?.ambientModeEnabled?.value ?: true
                    val mode = AmbientLightMode.fromRawId(playerSettings?.ambientModeType?.value)
                    val isActiveNow = isAmbientOn && isPlaying.value && playbackState.value == PlaybackState.READY
                    if (isActiveNow) {
                        sampleOnce(mode)
                    }
                    lastMode = mode
                    wasActive = isActiveNow
                    awaitNextTick(mode, isActiveNow)
                }
            }
    }

    /** Refreshes the sampled frame after seek or media switch, even while paused. */
    fun onSeekOrMediaReset() {
        resetRefreshJob?.cancel()
        resetRefreshJob =
            scope.launch(ioDispatcher) {
                delay(SEEK_REFRESH_DEBOUNCE_MS)
                val isAmbientOn = playerSettings?.ambientModeEnabled?.value ?: true
                if (!callbacks.isReleased() && isAmbientOn && playbackState.value == PlaybackState.READY) {
                    val mode = AmbientLightMode.fromRawId(playerSettings?.ambientModeType?.value)
                    sampleOnce(mode)
                }
            }
    }

    fun stop() {
        samplingJob?.cancel()
        samplingJob = null
        resetRefreshJob?.cancel()
        resetRefreshJob = null
    }

    private suspend fun awaitNextTick(
        mode: AmbientLightMode,
        wasActive: Boolean,
    ) {
        val totalDelay = intervalMsFor(mode)
        if (!wasActive || totalDelay <= MODE_POLL_SLICE_MS) {
            delay(if (wasActive) totalDelay else MODE_POLL_SLICE_MS)
            return
        }
        // Poll in short slices so switching away from YouTube mode responds immediately.
        var elapsed = 0L
        while (elapsed < totalDelay && !callbacks.isReleased()) {
            delay(MODE_POLL_SLICE_MS)
            elapsed += MODE_POLL_SLICE_MS
            val currentMode = AmbientLightMode.fromRawId(playerSettings?.ambientModeType?.value)
            if (currentMode != mode || !isPlaying.value) break
        }
    }

    private suspend fun sampleOnce(mode: AmbientLightMode) {
        val targetDim = targetDimensionFor(mode)
        try {
            val frame = callbacks.captureFrame(targetDim) ?: return
            try {
                if (frame.width > 0 && frame.height > 0) {
                    val colors = extractEdgeColors(frame)
                    if (colors.isNotEmpty()) callbacks.onColors(colors)
                    frame.toImageBitmap()?.let(callbacks.onImage)
                }
            } finally {
                frame.release()
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Best-effort ambient frame sampling.
        }
    }

    companion object {
        private const val SEEK_REFRESH_DEBOUNCE_MS = 120L
        private const val MODE_POLL_SLICE_MS = 100L

        internal fun targetDimensionFor(mode: AmbientLightMode): Int =
            when (mode) {
                AmbientLightMode.YOUTUBE -> 16
                AmbientLightMode.STANDARD -> 96
                AmbientLightMode.BOUNDLESS -> 320
            }

        internal fun intervalMsFor(mode: AmbientLightMode): Long =
            when (mode) {
                AmbientLightMode.YOUTUBE -> 2500L
                AmbientLightMode.STANDARD -> 90L
                AmbientLightMode.BOUNDLESS -> 33L
            }

        fun extractEdgeColors(frame: AmbientFrame): List<Color> {
            val w = frame.width
            val h = frame.height
            if (w <= 0 || h <= 0) return emptyList()
            val insetX = (w * 0.03f).toInt().coerceIn(0, (w - 1) / 2)
            val insetY = (h * 0.03f).toInt().coerceIn(0, (h - 1) / 2)
            val spanX = (w - insetX * 2).coerceAtLeast(1)
            val spanY = (h - insetY * 2).coerceAtLeast(1)

            fun avgEdge(
                count: Int,
                pixelAt: (Int) -> Int,
            ): Color {
                var r = 0L
                var g = 0L
                var b = 0L
                for (i in 0 until count) {
                    val p = pixelAt(i)
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                }
                return Color((r / count).toInt(), (g / count).toInt(), (b / count).toInt())
            }

            return listOf(
                avgEdge(spanX) { i -> frame.getRgb(insetX + i, insetY) },
                avgEdge(spanY) { i -> frame.getRgb(w - 1 - insetX, insetY + i) },
                avgEdge(spanX) { i -> frame.getRgb(insetX + i, h - 1 - insetY) },
                avgEdge(spanY) { i -> frame.getRgb(insetX, insetY + i) },
            )
        }
    }
}
