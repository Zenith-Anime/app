package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.BoundlessAmbientConfig
import com.ineedmypills.zenith.feature.player.player.PlaybackState
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val CONVEYOR_SPAN_PX = 320
private const val PILLARBOX_EDGE_RES = 360
private const val LETTERBOX_EDGE_RES = 480
private const val FRAME_MS_60FPS = 16.667f
private const val MAX_STEP_PX = 32

private data class WingBlitSpec(
    val source: ImageBitmap,
    val srcOffset: IntOffset,
    val srcSize: IntSize,
    val dstOffset: IntOffset,
    val dstSize: IntSize,
)

internal class BoundlessSlitScanBuffers {
    private val shiftPaint = Paint().apply {
        filterQuality = FilterQuality.None
        isAntiAlias = false
    }
    private val samplePaint = Paint().apply {
        filterQuality = FilterQuality.Low
        isAntiAlias = false
    }
    private val clearPaint = Paint().apply {
        blendMode = BlendMode.Clear
    }

    private var isPillarbox: Boolean? = null
    private var primaryA: ImageBitmap? = null
    private var primaryB: ImageBitmap? = null
    private var secondaryA: ImageBitmap? = null
    private var secondaryB: ImageBitmap? = null

    val firstWing: ImageBitmap? get() = primaryA
    val secondWing: ImageBitmap? get() = secondaryA

    fun ensureFor(fittedRect: FittedVideoIntRect): Boolean {
        val wantPillarbox = fittedRect.hasPillarboxBars
        if (isPillarbox == wantPillarbox && primaryA != null && secondaryA != null) return false
        isPillarbox = wantPillarbox
        val w = if (wantPillarbox) CONVEYOR_SPAN_PX else LETTERBOX_EDGE_RES
        val h = if (wantPillarbox) PILLARBOX_EDGE_RES else CONVEYOR_SPAN_PX
        primaryA = ImageBitmap(w, h)
        primaryB = ImageBitmap(w, h)
        secondaryA = ImageBitmap(w, h)
        secondaryB = ImageBitmap(w, h)
        clear()
        return true
    }

    fun clear() {
        listOf(primaryA, primaryB, secondaryA, secondaryB).forEach { bmp ->
            if (bmp != null) {
                Canvas(bmp).drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), clearPaint)
            }
        }
    }

    fun seedFromFrame(
        frame: ImageBitmap,
        edgeOffsetFraction: Float,
    ) {
        val pillar = isPillarbox ?: return
        val span = CONVEYOR_SPAN_PX
        if (pillar) {
            advancePillarbox(frame, edgeOffsetFraction, span)
        } else {
            advanceLetterbox(frame, edgeOffsetFraction, span)
        }
    }

    fun advance(
        frame: ImageBitmap,
        edgeOffsetFraction: Float,
        stepPx: Int,
    ) {
        val step = stepPx.coerceIn(1, MAX_STEP_PX)
        when (isPillarbox) {
            true -> advancePillarbox(frame, edgeOffsetFraction, step)
            false -> advanceLetterbox(frame, edgeOffsetFraction, step)
            null -> Unit
        }
    }

    private fun advancePillarbox(
        frame: ImageBitmap,
        edgeOffsetFraction: Float,
        step: Int,
    ) {
        val lSrc = primaryA ?: return
        val lDst = primaryB ?: return
        val rSrc = secondaryA ?: return
        val rDst = secondaryB ?: return
        val imgW = frame.width
        val imgH = frame.height
        if (imgW <= 2 || imgH <= 2) return

        val offX = computeEdgeInset(imgW, edgeOffsetFraction)
        val offY = computeEdgeInset(imgH, edgeOffsetFraction)
        val sliver = if (imgW >= 200) 2 else 1
        val srcH = (imgH - offY * 2).coerceAtLeast(1)
        val shiftW = (lSrc.width - step).coerceAtLeast(0)
        val rightX = (imgW - offX - sliver).coerceIn(0, imgW - 1)

        shiftAndSampleWing(
            dst = lDst,
            shift = WingBlitSpec(lSrc, IntOffset(step, 0), IntSize(shiftW, lSrc.height), IntOffset.Zero, IntSize(shiftW, lSrc.height)),
            sample = WingBlitSpec(frame, IntOffset(offX, offY), IntSize(sliver, srcH), IntOffset(shiftW, 0), IntSize(step, lSrc.height)),
        )
        shiftAndSampleWing(
            dst = rDst,
            shift = WingBlitSpec(rSrc, IntOffset.Zero, IntSize(shiftW, rSrc.height), IntOffset(step, 0), IntSize(shiftW, rSrc.height)),
            sample = WingBlitSpec(frame, IntOffset(rightX, offY), IntSize(sliver, srcH), IntOffset.Zero, IntSize(step, rSrc.height)),
        )
        swapBuffers(lDst, lSrc, rDst, rSrc)
    }

    private fun advanceLetterbox(
        frame: ImageBitmap,
        edgeOffsetFraction: Float,
        step: Int,
    ) {
        val tSrc = primaryA ?: return
        val tDst = primaryB ?: return
        val bSrc = secondaryA ?: return
        val bDst = secondaryB ?: return
        val imgW = frame.width
        val imgH = frame.height
        if (imgW <= 2 || imgH <= 2) return

        val offX = computeEdgeInset(imgW, edgeOffsetFraction)
        val offY = computeEdgeInset(imgH, edgeOffsetFraction)
        val sliver = if (imgH >= 200) 2 else 1
        val srcW = (imgW - offX * 2).coerceAtLeast(1)
        val shiftH = (tSrc.height - step).coerceAtLeast(0)
        val botY = (imgH - offY - sliver).coerceIn(0, imgH - 1)

        shiftAndSampleWing(
            dst = tDst,
            shift = WingBlitSpec(tSrc, IntOffset(0, step), IntSize(tSrc.width, shiftH), IntOffset.Zero, IntSize(tSrc.width, shiftH)),
            sample = WingBlitSpec(frame, IntOffset(offX, offY), IntSize(srcW, sliver), IntOffset(0, shiftH), IntSize(tSrc.width, step)),
        )
        shiftAndSampleWing(
            dst = bDst,
            shift = WingBlitSpec(bSrc, IntOffset.Zero, IntSize(bSrc.width, shiftH), IntOffset(0, step), IntSize(bSrc.width, shiftH)),
            sample = WingBlitSpec(frame, IntOffset(offX, botY), IntSize(srcW, sliver), IntOffset.Zero, IntSize(bSrc.width, step)),
        )
        swapBuffers(tDst, tSrc, bDst, bSrc)
    }

    private fun computeEdgeInset(
        span: Int,
        edgeOffsetFraction: Float,
    ): Int {
        val minInset = if (span >= 120) 2 else 1
        return (span * edgeOffsetFraction).roundToInt().coerceIn(minInset, span / 4)
    }

    private fun shiftAndSampleWing(
        dst: ImageBitmap,
        shift: WingBlitSpec,
        sample: WingBlitSpec,
    ) {
        val canvas = Canvas(dst)
        canvas.drawRect(0f, 0f, dst.width.toFloat(), dst.height.toFloat(), clearPaint)
        if (shift.srcSize.width > 0 && shift.srcSize.height > 0) {
            canvas.drawImageRect(
                image = shift.source,
                srcOffset = shift.srcOffset,
                srcSize = shift.srcSize,
                dstOffset = shift.dstOffset,
                dstSize = shift.dstSize,
                paint = shiftPaint,
            )
        }
        canvas.drawImageRect(
            image = sample.source,
            srcOffset = sample.srcOffset,
            srcSize = sample.srcSize,
            dstOffset = sample.dstOffset,
            dstSize = sample.dstSize,
            paint = samplePaint,
        )
    }

    private fun swapBuffers(
        newPrimaryA: ImageBitmap,
        newPrimaryB: ImageBitmap,
        newSecondaryA: ImageBitmap,
        newSecondaryB: ImageBitmap,
    ) {
        primaryA = newPrimaryA
        primaryB = newPrimaryB
        secondaryA = newSecondaryA
        secondaryB = newSecondaryB
    }
}

@Composable
internal fun BoundlessSlitScanCanvas(
    ambientImage: ImageBitmap?,
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
    isPlaying: Boolean,
    playbackState: PlaybackState,
    ambientResetGeneration: Long,
    modifier: Modifier = Modifier,
) {
    val buffers = remember { BoundlessSlitScanBuffers() }
    var frameTick by remember { mutableIntStateOf(0) }
    val latestImage by rememberUpdatedState(ambientImage)
    val latestConfig by rememberUpdatedState(config)

    LaunchedEffect(fittedRect.hasPillarboxBars, ambientResetGeneration) {
        buffers.ensureFor(fittedRect)
        buffers.clear()
        latestImage?.let { frame ->
            buffers.seedFromFrame(frame, latestConfig.edgeOffsetFraction)
        }
        frameTick++
    }

    LaunchedEffect(ambientImage) {
        if (ambientImage != null && !isPlaying && playbackState == PlaybackState.READY) {
            buffers.ensureFor(fittedRect)
            buffers.seedFromFrame(ambientImage, latestConfig.edgeOffsetFraction)
            frameTick++
        }
    }

    LaunchedEffect(isPlaying, playbackState, fittedRect.hasPillarboxBars) {
        if (!isPlaying || playbackState != PlaybackState.READY) return@LaunchedEffect
        buffers.ensureFor(fittedRect)
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dtMs = if (lastNanos ==
                    0L
                ) {
                        FRAME_MS_60FPS
                    } else {
                        ((nowNanos - lastNanos) / 1_000_000f).coerceIn(1f, 64f)
                    }
                lastNanos = nowNanos
                val frame = latestImage
                if (frame != null) {
                    val step =
                        (latestConfig.speedPxPerFrame * (dtMs / FRAME_MS_60FPS)).roundToInt().coerceIn(1, MAX_STEP_PX)
                    buffers.advance(frame, latestConfig.edgeOffsetFraction, step)
                    frameTick++
                }
            }
        }
    }

    val blurModifier = if (config.blurDp >= 0.5f) modifier.blur(radius = config.blurDp.dp) else modifier
    Canvas(modifier = blurModifier) {
        // Read frameTick so Compose redraws only when a conveyor step or reset completed.
        if (frameTick < 0) return@Canvas
        val first = buffers.firstWing ?: return@Canvas
        val second = buffers.secondWing ?: return@Canvas
        drawBoundlessWings(first, second, fittedRect, config)
    }
}

private fun DrawScope.drawBoundlessWings(
    firstWing: ImageBitmap,
    secondWing: ImageBitmap,
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
) {
    if (size.width <= 0f || size.height <= 0f || !fittedRect.hasBars) return
    if (fittedRect.hasPillarboxBars) {
        drawPillarboxBoundlessWings(firstWing, secondWing, fittedRect, config)
    } else {
        drawLetterboxBoundlessWings(firstWing, secondWing, fittedRect, config)
    }
}

private fun DrawScope.drawPillarboxBoundlessWings(
    firstWing: ImageBitmap,
    secondWing: ImageBitmap,
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
) {
    val fullH = fittedRect.containerHeight.coerceAtLeast(1)
    val videoW = fittedRect.width.coerceAtLeast(1)
    val minBleed = ceil(8.dp.toPx()).toInt()
    val bleedPx =
        ceil((config.blurDp * 3f + 8f).dp.toPx()).toInt().coerceIn(minBleed, (videoW / 2).coerceAtLeast(minBleed))

    if (fittedRect.x > 0) {
        val leftStrips = computeBoundlessProjectionStrips(
            firstWing.width, 0, fittedRect.x, fullH, outerToInner = true, config.projectionMode, videoMainSpan = videoW,
        )
        for (strip in leftStrips) {
            drawImage(firstWing, IntOffset(strip.srcStart, 0), IntSize(strip.srcSize, firstWing.height), IntOffset(strip.dstMainStart, strip.dstPerpStart), IntSize(strip.dstMainSize, strip.dstPerpSize), filterQuality = FilterQuality.Low)
        }
        leftStrips.lastOrNull()?.let { inner ->
            drawImage(firstWing, IntOffset(inner.srcStart, 0), IntSize(inner.srcSize, firstWing.height), IntOffset(fittedRect.x, inner.dstPerpStart), IntSize(bleedPx, inner.dstPerpSize), filterQuality = FilterQuality.Low)
        }
    }

    if (fittedRect.rightBarWidth > 0) {
        val rightStrips = computeBoundlessProjectionStrips(
            secondWing.width, fittedRect.right, fittedRect.rightBarWidth, fullH, outerToInner = false, config.projectionMode, videoMainSpan = videoW,
        )
        for (strip in rightStrips) {
            drawImage(secondWing, IntOffset(strip.srcStart, 0), IntSize(strip.srcSize, secondWing.height), IntOffset(strip.dstMainStart, strip.dstPerpStart), IntSize(strip.dstMainSize, strip.dstPerpSize), filterQuality = FilterQuality.Low)
        }
        rightStrips.firstOrNull()?.let { inner ->
            drawImage(
                image = secondWing,
                srcOffset = IntOffset(inner.srcStart, 0),
                srcSize = IntSize(inner.srcSize, secondWing.height),
                dstOffset = IntOffset(fittedRect.right - bleedPx, inner.dstPerpStart),
                dstSize = IntSize(bleedPx, inner.dstPerpSize),
                filterQuality = FilterQuality.Low,
            )
        }
    }
}

private fun DrawScope.drawLetterboxBoundlessWings(
    firstWing: ImageBitmap,
    secondWing: ImageBitmap,
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
) {
    val fullW = fittedRect.containerWidth.coerceAtLeast(1)
    val videoH = fittedRect.height.coerceAtLeast(1)
    val minBleed = ceil(8.dp.toPx()).toInt()
    val bleedPx =
        ceil((config.blurDp * 3f + 8f).dp.toPx()).toInt().coerceIn(minBleed, (videoH / 2).coerceAtLeast(minBleed))

    if (fittedRect.y > 0) {
        val topStrips = computeBoundlessProjectionStrips(
            firstWing.height, 0, fittedRect.y, fullW, outerToInner = true, config.projectionMode, videoMainSpan = videoH,
        )
        for (strip in topStrips) {
            drawImage(firstWing, IntOffset(0, strip.srcStart), IntSize(firstWing.width, strip.srcSize), IntOffset(strip.dstPerpStart, strip.dstMainStart), IntSize(strip.dstPerpSize, strip.dstMainSize), filterQuality = FilterQuality.Low)
        }
        topStrips.lastOrNull()?.let { inner ->
            drawImage(firstWing, IntOffset(0, inner.srcStart), IntSize(firstWing.width, inner.srcSize), IntOffset(inner.dstPerpStart, fittedRect.y), IntSize(inner.dstPerpSize, bleedPx), filterQuality = FilterQuality.Low)
        }
    }

    if (fittedRect.bottomBarHeight > 0) {
        val botStrips = computeBoundlessProjectionStrips(
            secondWing.height, fittedRect.bottom, fittedRect.bottomBarHeight, fullW, outerToInner = false, config.projectionMode, videoMainSpan = videoH,
        )
        for (strip in botStrips) {
            drawImage(secondWing, IntOffset(0, strip.srcStart), IntSize(secondWing.width, strip.srcSize), IntOffset(strip.dstPerpStart, strip.dstMainStart), IntSize(strip.dstPerpSize, strip.dstMainSize), filterQuality = FilterQuality.Low)
        }
        botStrips.firstOrNull()?.let { inner ->
            drawImage(
                secondWing, IntOffset(0, inner.srcStart), IntSize(secondWing.width, inner.srcSize),
                IntOffset(
                    inner.dstPerpStart,
                fittedRect.bottom - bleedPx
                ),
                    IntSize(inner.dstPerpSize, bleedPx), filterQuality = FilterQuality.Low
            )
        }
    }
}

internal fun DrawScope.drawBoundlessVignette(
    fittedRect: FittedVideoIntRect,
    strength: Float,
) {
    val alpha = (strength.coerceIn(0f, 1f) * 0.75f)
    if (alpha <= 0.01f || !fittedRect.hasBars) return
    val dark = Color.Black.copy(alpha = alpha)
    if (fittedRect.hasPillarboxBars) {
        drawPillarboxVignette(fittedRect, dark)
    } else if (fittedRect.hasLetterboxBars) {
        drawLetterboxVignette(fittedRect, dark)
    }
}

private fun DrawScope.drawPillarboxVignette(
    fittedRect: FittedVideoIntRect,
    dark: Color,
) {
    val w = size.width
    val h = size.height
    val leftW = fittedRect.x.toFloat()
    if (leftW > 0f) {
        drawRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(0f to dark, 0.5f to Color.Transparent, 1f to Color.Transparent),
                startX = 0f,
                endX = leftW,
            ),
            topLeft = Offset.Zero,
            size = Size(leftW, h),
        )
    }
    val rightX = fittedRect.right.toFloat()
    if (w > rightX) {
        drawRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(0f to Color.Transparent, 0.5f to Color.Transparent, 1f to dark),
                startX = rightX,
                endX = w,
            ),
            topLeft = Offset(rightX, 0f),
            size = Size(w - rightX, h),
        )
    }
}

private fun DrawScope.drawLetterboxVignette(
    fittedRect: FittedVideoIntRect,
    dark: Color,
) {
    val w = size.width
    val h = size.height
    val topH = fittedRect.y.toFloat()
    if (topH > 0f) {
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(0f to dark, 0.5f to Color.Transparent, 1f to Color.Transparent),
                startY = 0f,
                endY = topH,
            ),
            topLeft = Offset.Zero,
            size = Size(w, topH),
        )
    }
    val bottomY = fittedRect.bottom.toFloat()
    if (h > bottomY) {
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(0f to Color.Transparent, 0.5f to Color.Transparent, 1f to dark),
                startY = bottomY,
                endY = h,
            ),
            topLeft = Offset(0f, bottomY),
            size = Size(w, h - bottomY),
        )
    }
}
