package com.ineedmypills.zenith.feature.player.ui

import com.ineedmypills.zenith.domain.model.BoundlessProjectionMode
import com.ineedmypills.zenith.feature.player.model.AspectRatioMode
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal sealed interface AmbientBarLayout {
    data object None : AmbientBarLayout

    data class Pillarbox(val barWidth: Float, val videoWidth: Float, val rightBarX: Float,) : AmbientBarLayout

    data class Letterbox(val barHeight: Float, val videoHeight: Float, val bottomBarY: Float,) : AmbientBarLayout
}

internal data class AnamorphicStrip(val srcStart: Int, val srcSize: Int, val dstStart: Int, val dstSize: Int,)

internal data class AmbientRect(val left: Float, val top: Float, val width: Float, val height: Float,)

internal data class BoundlessStrip(
    val srcStart: Int,
    val srcSize: Int,
    val dstMainStart: Int,
    val dstMainSize: Int,
    val dstPerpStart: Int,
    val dstPerpSize: Int,
)

private const val DEFAULT_VIDEO_ASPECT: Float = 16f / 9f
private const val ASPECT_EPSILON: Float = 0.005f
internal const val DEFAULT_ANAMORPHIC_STRIPS: Int = 16
internal const val DEFAULT_BOUNDLESS_STRIPS: Int = 64

internal fun resolveVideoAspect(videoSize: Pair<Int, Int>): Float {
    val (w, h) = videoSize
    return if (w > 0 && h > 0) {
        (w.toFloat() / h.toFloat()).coerceIn(0.25f, 4.0f)
    } else {
        DEFAULT_VIDEO_ASPECT
    }
}

internal fun computeAmbientBarLayout(
    containerWidth: Float,
    containerHeight: Float,
    videoSize: Pair<Int, Int>,
    aspectRatioMode: AspectRatioMode,
): AmbientBarLayout {
    if (aspectRatioMode != AspectRatioMode.FIT || containerWidth <= 1f || containerHeight <= 1f) {
        return AmbientBarLayout.None
    }
    val videoAspect = resolveVideoAspect(videoSize)
    val containerAspect = containerWidth / containerHeight
    if (abs(containerAspect - videoAspect) < ASPECT_EPSILON) {
        return AmbientBarLayout.None
    }
    return if (containerAspect > videoAspect) {
        val videoW = containerHeight * videoAspect
        val barW = (containerWidth - videoW) / 2f
        if (barW < 1f) {
            AmbientBarLayout.None
        } else {
            AmbientBarLayout.Pillarbox(
                barWidth = barW,
                videoWidth = videoW,
                rightBarX = containerWidth - barW,
            )
        }
    } else {
        val videoH = containerWidth / videoAspect
        val barH = (containerHeight - videoH) / 2f
        if (barH < 1f) {
            AmbientBarLayout.None
        } else {
            AmbientBarLayout.Letterbox(
                barHeight = barH,
                videoHeight = videoH,
                bottomBarY = containerHeight - barH,
            )
        }
    }
}

internal data class AnamorphicStripSpec(
    val srcOrigin: Int,
    val srcSpan: Int,
    val srcBound: Int,
    val dstOrigin: Int,
    val dstSpan: Int,
    val exponent: Float,
    val outerToInner: Boolean,
    val stripCount: Int = DEFAULT_ANAMORPHIC_STRIPS,
)

/**
 * Computes progressive non-linear panoramic stretch strips controlled by [AnamorphicStripSpec.exponent].
 *
 * When [AnamorphicStripSpec.outerToInner] is `true` (left/top wing, `t = 0` at outer bezel -> `t = 1` at inner seam),
 * source coordinate progresses as `t^exp` so outer bezel pixels stretch wider as exponent increases.
 * When `false` (right/bottom wing, `t = 0` at inner seam -> `t = 1` at outer bezel),
 * source coordinate progresses symmetrically as `1 - (1 - t)^exp`.
 */
internal fun computeAnamorphicStrips(spec: AnamorphicStripSpec): List<AnamorphicStrip> {
    if (spec.srcSpan <= 0 || spec.srcBound <= 0 || spec.dstSpan <= 0 || spec.stripCount <= 0) return emptyList()
    val exp = spec.exponent.coerceIn(1.0f, 4.0f)
    val safeCount = spec.stripCount.coerceIn(1, spec.dstSpan)
    val maxSrcStart = (spec.srcBound - 1).coerceAtLeast(0)

    return buildList(safeCount) {
        for (i in 0 until safeCount) {
            val t0 = i.toFloat() / safeCount
            val t1 = (i + 1).toFloat() / safeCount
            val d0 = spec.dstOrigin + (spec.dstSpan * t0).roundToInt()
            val d1 = spec.dstOrigin + (spec.dstSpan * t1).roundToInt()
            val stripDstSize = d1 - d0
            if (stripDstSize <= 0) continue

            val f0 = if (spec.outerToInner) t0.pow(exp) else 1f - (1f - t0).pow(exp)
            val f1 = if (spec.outerToInner) t1.pow(exp) else 1f - (1f - t1).pow(exp)
            val rawS0 = (spec.srcOrigin + spec.srcSpan * f0).roundToInt().coerceIn(0, maxSrcStart)
            val rawS1 = (spec.srcOrigin + spec.srcSpan * f1).roundToInt().coerceIn(rawS0 + 1, spec.srcBound)
            val stripSrcSize = (rawS1 - rawS0).coerceAtLeast(1).coerceAtMost(spec.srcBound - rawS0)
            add(
                AnamorphicStrip(
                    srcStart = rawS0,
                    srcSize = stripSrcSize,
                    dstStart = d0,
                    dstSize = stripDstSize,
                ),
            )
        }
    }
}

/**
 * Computes the overscanned halo rect around the active video frame for YouTube-style glow bleed,
 * clamped strictly inside the container bounds.
 */
internal fun computeYoutubeHaloRect(
    barLayout: AmbientBarLayout,
    containerWidth: Float,
    containerHeight: Float,
    maxBleedPx: Float,
    perpendicularPadPx: Float = 0f,
): AmbientRect? {
    if (containerWidth <= 0f || containerHeight <= 0f) return null
    val pad = perpendicularPadPx.coerceAtLeast(0f)
    val negPad = if (pad > 0f) -pad else 0f
    return when (barLayout) {
        is AmbientBarLayout.Pillarbox -> {
            val bleed = minOf(barLayout.barWidth * 0.72f, maxBleedPx.coerceAtLeast(0f))
            val left = (barLayout.barWidth - bleed).coerceAtLeast(0f)
            val right = (barLayout.rightBarX + bleed).coerceAtMost(containerWidth)
            AmbientRect(
                left = left,
                top = negPad,
                width = (right - left).coerceAtLeast(0f),
                height = containerHeight + pad * 2f,
            )
        }

        is AmbientBarLayout.Letterbox -> {
            val bleed = minOf(barLayout.barHeight * 0.72f, maxBleedPx.coerceAtLeast(0f))
            val top = (barLayout.barHeight - bleed).coerceAtLeast(0f)
            val bottom = (barLayout.bottomBarY + bleed).coerceAtMost(containerHeight)
            AmbientRect(
                left = negPad,
                top = top,
                width = containerWidth + pad * 2f,
                height = (bottom - top).coerceAtLeast(0f),
            )
        }

        AmbientBarLayout.None -> null
    }
}

/**
 * Computes contiguous slit-scan projection strips across one bar from outer bezel to inner seam.
 * In [BoundlessProjectionMode.PERSPECTIVE_3D], strips foreshorten toward the video seam and fan out
 * along straight vanishing rays toward the viewer; [BoundlessProjectionMode.CARDINAL_2D] stays linear.
 */
internal fun computeBoundlessProjectionStrips(
    bufSpan: Int,
    dstMainOrigin: Int,
    dstMainSpan: Int,
    perpSpan: Int,
    outerToInner: Boolean,
    mode: BoundlessProjectionMode,
    stripCount: Int = DEFAULT_BOUNDLESS_STRIPS,
    videoMainSpan: Int = dstMainSpan * 4,
): List<BoundlessStrip> {
    if (bufSpan <= 0 || dstMainSpan <= 0 || perpSpan <= 0 || stripCount <= 0) return emptyList()
    val k = computeBoundlessPerspectiveK(mode, dstMainSpan, videoMainSpan)
    val safeCount = stripCount.coerceIn(1, dstMainSpan)
    val maxSrcStart = (bufSpan - 1).coerceAtLeast(0)

    val params =
        BoundlessStripParams(
            safeCount = safeCount,
            bufSpan = bufSpan,
            maxSrcStart = maxSrcStart,
            dstMainOrigin = dstMainOrigin,
            dstMainSpan = dstMainSpan,
            perpSpan = perpSpan,
            outerToInner = outerToInner,
            k = k,
        )
    return buildList(safeCount) {
        for (i in 0 until safeCount) {
            buildBoundlessStrip(index = i, params = params)?.let(::add)
        }
    }
}

private data class BoundlessStripParams(
    val safeCount: Int,
    val bufSpan: Int,
    val maxSrcStart: Int,
    val dstMainOrigin: Int,
    val dstMainSpan: Int,
    val perpSpan: Int,
    val outerToInner: Boolean,
    val k: Float,
)

internal fun computeBoundlessPerspectiveK(
    mode: BoundlessProjectionMode,
    dstMainSpan: Int,
    videoMainSpan: Int,
): Float =
    if (mode == BoundlessProjectionMode.PERSPECTIVE_3D) {
        val barRatio = (2f * dstMainSpan.toFloat()) / videoMainSpan.coerceAtLeast(1).toFloat()
        (1f + barRatio * 1.85f).coerceIn(1.32f, 2.15f)
    } else {
        1.0f
    }

private fun buildBoundlessStrip(
    index: Int,
    params: BoundlessStripParams,
): BoundlessStrip? {
    val u0 = index.toFloat() / params.safeCount
    val u1 = (index + 1).toFloat() / params.safeCount
    val d0 = params.dstMainOrigin + (params.dstMainSpan * u0).roundToInt()
    val d1 = params.dstMainOrigin + (params.dstMainSpan * u1).roundToInt()
    val dSize = d1 - d0
    if (dSize <= 0) return null

    val s0 = if (params.outerToInner) 1f - u0 else u0
    val s1 = if (params.outerToInner) 1f - u1 else u1
    val tA = projectiveCoord(minOf(s0, s1), params.k)
    val tB = projectiveCoord(maxOf(s0, s1), params.k)
    val buf0 = if (params.outerToInner) (1f - tB) * params.bufSpan else tA * params.bufSpan
    val buf1 = if (params.outerToInner) (1f - tA) * params.bufSpan else tB * params.bufSpan
    val rawS0 = buf0.roundToInt().coerceIn(0, params.maxSrcStart)
    val rawS1 = buf1.roundToInt().coerceIn(rawS0 + 1, params.bufSpan)

    val perpScale = 1f + (params.k - 1f) * (s0 + s1) * 0.5f
    val expand = (0.5f * params.perpSpan * (perpScale - 1f)).roundToInt()
    return BoundlessStrip(
        srcStart = rawS0,
        srcSize = (rawS1 - rawS0).coerceAtLeast(1).coerceAtMost(params.bufSpan - rawS0),
        dstMainStart = d0,
        dstMainSize = dSize,
        dstPerpStart = -expand,
        dstPerpSize = params.perpSpan + expand * 2,
    )
}

private fun projectiveCoord(
    s: Float,
    k: Float,
): Float {
    val clamped = s.coerceIn(0f, 1f)
    return (clamped * k) / (1f + clamped * (k - 1f))
}
