package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.ineedmypills.zenith.feature.player.model.AspectRatioMode
import kotlin.math.abs
import kotlin.math.roundToInt

private const val FITTED_ASPECT_EPSILON = 0.005f

internal data class FittedVideoIntRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val containerWidth: Int,
    val containerHeight: Int,
) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height
    val rightBarWidth: Int get() = (containerWidth - right).coerceAtLeast(0)
    val bottomBarHeight: Int get() = (containerHeight - bottom).coerceAtLeast(0)
    val hasPillarboxBars: Boolean get() = x > 0 || rightBarWidth > 0
    val hasLetterboxBars: Boolean get() = y > 0 || bottomBarHeight > 0
    val hasBars: Boolean get() = hasPillarboxBars || hasLetterboxBars
}

internal fun computeFittedVideoIntRect(
    containerWidth: Int,
    containerHeight: Int,
    videoSize: Pair<Int, Int>,
    aspectRatioMode: AspectRatioMode,
): FittedVideoIntRect {
    val safeW = containerWidth.coerceAtLeast(0)
    val safeH = containerHeight.coerceAtLeast(0)
    if (safeW <= 1 || safeH <= 1 || aspectRatioMode != AspectRatioMode.FIT || videoSize.first <= 0 ||
        videoSize.second <= 0
    ) {
        return fullContainerRect(safeW, safeH)
    }

    val videoAspect = resolveVideoAspect(videoSize)
    val containerAspect = safeW.toFloat() / safeH.toFloat()
    if (abs(containerAspect - videoAspect) < FITTED_ASPECT_EPSILON) {
        return fullContainerRect(safeW, safeH)
    }

    return if (containerAspect > videoAspect) {
        val fittedW = (safeH * videoAspect).roundToInt().coerceIn(1, safeW)
        FittedVideoIntRect((safeW - fittedW) / 2, 0, fittedW, safeH, safeW, safeH)
    } else {
        val fittedH = (safeW / videoAspect).roundToInt().coerceIn(1, safeH)
        FittedVideoIntRect(0, (safeH - fittedH) / 2, safeW, fittedH, safeW, safeH)
    }
}

private fun fullContainerRect(
    width: Int,
    height: Int,
): FittedVideoIntRect = FittedVideoIntRect(0, 0, width, height, width, height)

internal fun Modifier.fittedVideoBounds(
    videoSize: Pair<Int, Int>,
    aspectRatioMode: AspectRatioMode,
): Modifier =
    this.layout { measurable, constraints ->
        val containerW = constraints.maxWidth
        val containerH = constraints.maxHeight
        val rect = computeFittedVideoIntRect(containerW, containerH, videoSize, aspectRatioMode)
        val placeable = measurable.measure(Constraints.fixed(rect.width, rect.height))
        layout(containerW, containerH) {
            placeable.place(rect.x, rect.y)
        }
    }
