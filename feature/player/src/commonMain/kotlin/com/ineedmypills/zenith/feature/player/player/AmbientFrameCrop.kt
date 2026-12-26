package com.ineedmypills.zenith.feature.player.player

import androidx.compose.ui.unit.IntRect
import kotlin.math.roundToInt

private const val CROP_ASPECT_EPSILON = 0.005f

/**
 * Computes the active un-letterboxed video sub-rectangle inside a viewport-sized rendered frame
 * (such as Desktop libmpv FBO output where keepaspect=yes bakes black bars into the FBO).
 */
internal fun computeActiveVideoSubRect(
    frameWidth: Int,
    frameHeight: Int,
    videoSize: Pair<Int, Int>,
): IntRect {
    if (frameWidth <= 0 || frameHeight <= 0) return IntRect.Zero
    val (vidW, vidH) = videoSize
    if (vidW <= 0 || vidH <= 0) return IntRect(0, 0, frameWidth, frameHeight)
    val videoAspect = (vidW.toFloat() / vidH.toFloat()).coerceIn(0.25f, 4.0f)
    val frameAspect = frameWidth.toFloat() / frameHeight.toFloat()
    return when {
        frameAspect > videoAspect + CROP_ASPECT_EPSILON -> {
            val activeW = (frameHeight * videoAspect).roundToInt().coerceIn(1, frameWidth)
            val activeX = ((frameWidth - activeW) / 2).coerceIn(0, frameWidth - activeW)
            IntRect(activeX, 0, activeX + activeW, frameHeight)
        }

        frameAspect < videoAspect - CROP_ASPECT_EPSILON -> {
            val activeH = (frameWidth / videoAspect).roundToInt().coerceIn(1, frameHeight)
            val activeY = ((frameHeight - activeH) / 2).coerceIn(0, frameHeight - activeH)
            IntRect(0, activeY, frameWidth, activeY + activeH)
        }

        else -> IntRect(0, 0, frameWidth, frameHeight)
    }
}
