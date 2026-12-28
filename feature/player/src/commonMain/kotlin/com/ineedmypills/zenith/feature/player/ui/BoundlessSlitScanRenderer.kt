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

private data class WingStripCache(val firstStrips: List<BoundlessStrip>, val secondStrips: List<BoundlessStrip>,)

private data class RingBlitSpec(
    val source: ImageBitmap,
    val srcOffset: IntOffset,
    val srcSize: IntSize,
    val dstStart: Int,
    val step: Int,
)

/**
 * Double-wing ring buffer storing slit-scan edge history without full-buffer copies.
 *
 * [firstWing] keeps logical index `0` as oldest (outer bezel) and `span - 1` as newest (inner seam),
 * while [secondWing] keeps logical index `0` as newest (inner seam) and `span - 1` as oldest (outer bezel).
 */
internal class BoundlessSlitScanBuffers {
    private val samplePaint =
        Paint().apply {
            filterQuality = FilterQuality.Medium
            blendMode = BlendMode.Src
            isAntiAlias = false
        }
    private val clearPaint =
        Paint().apply {
            blendMode = BlendMode.Clear
        }

    private var isPillarbox: Boolean? = null
    private var primary: ImageBitmap? = null
    private var secondary: ImageBitmap? = null
    private var primaryCanvas: Canvas? = null
    private var secondaryCanvas: Canvas? = null

    var firstHeadOffset: Int = 0
        private set
    var secondHeadOffset: Int = 0
        private set

    val firstWing: ImageBitmap? get() = primary
    val secondWing: ImageBitmap? get() = secondary

    fun ensureFor(fittedRect: FittedVideoIntRect): Boolean {
        val wantPillarbox = fittedRect.hasPillarboxBars
        if (isPillarbox == wantPillarbox && primary != null && secondary != null) return false
        isPillarbox = wantPillarbox
        val w = if (wantPillarbox) CONVEYOR_SPAN_PX else LETTERBOX_EDGE_RES
        val h = if (wantPillarbox) PILLARBOX_EDGE_RES else CONVEYOR_SPAN_PX
        val newPrimary = ImageBitmap(w, h)
        val newSecondary = ImageBitmap(w, h)
        primary = newPrimary
        secondary = newSecondary
        primaryCanvas = Canvas(newPrimary)
        secondaryCanvas = Canvas(newSecondary)
        clear()
        return true
    }

    fun clear() {
        firstHeadOffset = 0
        secondHeadOffset = 0
        val p = primary
        val s = secondary
        if (p != null) {
            primaryCanvas?.drawRect(0f, 0f, p.width.toFloat(), p.height.toFloat(), clearPaint)
        }
        if (s != null) {
            secondaryCanvas?.drawRect(0f, 0f, s.width.toFloat(), s.height.toFloat(), clearPaint)
        }
    }

    fun seedFromFrame(
        frame: ImageBitmap,
        edgeOffsetFraction: Float,
    ) {
        val pillar = isPillarbox ?: return
        firstHeadOffset = 0
        secondHeadOffset = 0
        if (pillar) {
            advancePillarbox(frame, edgeOffsetFraction, CONVEYOR_SPAN_PX)
        } else {
            advanceLetterbox(frame, edgeOffsetFraction, CONVEYOR_SPAN_PX)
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
        val leftBmp = primary ?: return
        val rightBmp = secondary ?: return
        val leftCanvas = primaryCanvas ?: return
        val rightCanvas = secondaryCanvas ?: return
        val imgW = frame.width
        val imgH = frame.height
        if (imgW <= 2 || imgH <= 2) return

        val offX = computeEdgeInset(imgW, edgeOffsetFraction)
        val offY = computeEdgeInset(imgH, edgeOffsetFraction)
        val sliver = if (imgW >= 200) 2 else 1
        val srcH = (imgH - offY * 2).coerceAtLeast(1)
        val rightX = (imgW - offX - sliver).coerceIn(0, imgW - 1)
        val span = leftBmp.width

        writeWrappedColumns(
            canvas = leftCanvas,
            span = span,
            height = leftBmp.height,
            blit = RingBlitSpec(frame, IntOffset(offX, offY), IntSize(sliver, srcH), firstHeadOffset, step),
        )
        firstHeadOffset = (firstHeadOffset + step) % span

        val nextRightHead = (secondHeadOffset - step + span) % span
        writeWrappedColumns(
            canvas = rightCanvas,
            span = span,
            height = rightBmp.height,
            blit = RingBlitSpec(frame, IntOffset(rightX, offY), IntSize(sliver, srcH), nextRightHead, step),
        )
        secondHeadOffset = nextRightHead
    }

    private fun advanceLetterbox(
        frame: ImageBitmap,
        edgeOffsetFraction: Float,
        step: Int,
    ) {
        val topBmp = primary ?: return
        val botBmp = secondary ?: return
        val topCanvas = primaryCanvas ?: return
        val botCanvas = secondaryCanvas ?: return
        val imgW = frame.width
        val imgH = frame.height
        if (imgW <= 2 || imgH <= 2) return

        val offX = computeEdgeInset(imgW, edgeOffsetFraction)
        val offY = computeEdgeInset(imgH, edgeOffsetFraction)
        val sliver = if (imgH >= 200) 2 else 1
        val srcW = (imgW - offX * 2).coerceAtLeast(1)
        val botY = (imgH - offY - sliver).coerceIn(0, imgH - 1)
        val span = topBmp.height

        writeWrappedRows(
            canvas = topCanvas,
            width = topBmp.width,
            span = span,
            blit = RingBlitSpec(frame, IntOffset(offX, offY), IntSize(srcW, sliver), firstHeadOffset, step),
        )
        firstHeadOffset = (firstHeadOffset + step) % span

        val nextBotHead = (secondHeadOffset - step + span) % span
        writeWrappedRows(
            canvas = botCanvas,
            width = botBmp.width,
            span = span,
            blit = RingBlitSpec(frame, IntOffset(offX, botY), IntSize(srcW, sliver), nextBotHead, step),
        )
        secondHeadOffset = nextBotHead
    }

    private fun writeWrappedColumns(
        canvas: Canvas,
        span: Int,
        height: Int,
        blit: RingBlitSpec,
    ) {
        val firstPart = minOf(blit.step, span - blit.dstStart)
        if (firstPart > 0) {
            canvas.drawImageRect(
                image = blit.source,
                srcOffset = blit.srcOffset,
                srcSize = blit.srcSize,
                dstOffset = IntOffset(blit.dstStart, 0),
                dstSize = IntSize(firstPart, height),
                paint = samplePaint,
            )
        }
        val remainder = blit.step - firstPart
        if (remainder > 0) {
            canvas.drawImageRect(
                image = blit.source,
                srcOffset = blit.srcOffset,
                srcSize = blit.srcSize,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(remainder, height),
                paint = samplePaint,
            )
        }
    }

    private fun writeWrappedRows(
        canvas: Canvas,
        width: Int,
        span: Int,
        blit: RingBlitSpec,
    ) {
        val firstPart = minOf(blit.step, span - blit.dstStart)
        if (firstPart > 0) {
            canvas.drawImageRect(
                image = blit.source,
                srcOffset = blit.srcOffset,
                srcSize = blit.srcSize,
                dstOffset = IntOffset(0, blit.dstStart),
                dstSize = IntSize(width, firstPart),
                paint = samplePaint,
            )
        }
        val remainder = blit.step - firstPart
        if (remainder > 0) {
            canvas.drawImageRect(
                image = blit.source,
                srcOffset = blit.srcOffset,
                srcSize = blit.srcSize,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(width, remainder),
                paint = samplePaint,
            )
        }
    }

    private fun computeEdgeInset(
        span: Int,
        edgeOffsetFraction: Float,
    ): Int {
        val minInset = if (span >= 120) 2 else 1
        return (span * edgeOffsetFraction).roundToInt().coerceIn(minInset, span / 4)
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
    isMobile: Boolean = false,
    reduceMotion: Boolean = false,
) {
    val buffers = remember { BoundlessSlitScanBuffers() }
    var frameTick by remember { mutableIntStateOf(0) }
    val latestImage by rememberUpdatedState(ambientImage)
    val latestConfig by rememberUpdatedState(config)
    val minIntervalMs =
        when {
            reduceMotion -> 64f
            isMobile -> 32f
            else -> 0f
        }
    val stripCount = if (isMobile || reduceMotion) DEFAULT_BOUNDLESS_STRIPS / 2 else DEFAULT_BOUNDLESS_STRIPS
    val stripCache =
        remember(fittedRect, config.projectionMode, stripCount) {
            buildStripCache(fittedRect, config, stripCount)
        }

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

    LaunchedEffect(isPlaying, playbackState, fittedRect.hasPillarboxBars, minIntervalMs) {
        if (!isPlaying || playbackState != PlaybackState.READY) return@LaunchedEffect
        buffers.ensureFor(fittedRect)
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val rawDtMs = if (lastNanos == 0L) FRAME_MS_60FPS else (nowNanos - lastNanos) / 1_000_000f
                if (minIntervalMs > 0f && rawDtMs < minIntervalMs) return@withFrameNanos
                val dtMs = rawDtMs.coerceIn(1f, 64f)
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

    val shaderController = rememberBoundlessShaderController()
    val useShader = shaderController.isSupported
    val effectiveBlurDp =
        when {
            reduceMotion -> 0f
            isMobile -> minOf(config.blurDp, 16f)
            else -> config.blurDp
        }
    val blurModifier =
        if (!useShader && effectiveBlurDp >= 0.5f) {
            modifier.blur(radius = effectiveBlurDp.dp)
        } else {
            modifier
        }
    Canvas(modifier = blurModifier) {
        // Read frameTick so Compose redraws only when a conveyor step or reset completed.
        if (frameTick < 0) return@Canvas
        val renderedWithShader =
            useShader &&
                drawBoundlessWithShader(
                    controller = shaderController,
                    buffers = buffers,
                    fittedRect = fittedRect,
                    config = config,
                    blurTexels = effectiveBlurDp,
                )
        if (!renderedWithShader) {
            drawBoundlessWings(
                buffers = buffers,
                fittedRect = fittedRect,
                config = config,
                stripCache = stripCache,
            )
            drawBoundlessVignette(fittedRect, config.vignetteStrength)
        }
    }
}

private data class ShaderDrawContext(
    val controller: BoundlessShaderController,
    val firstWing: ImageBitmap,
    val secondWing: ImageBitmap,
    val buffers: BoundlessSlitScanBuffers,
    val fittedRect: FittedVideoIntRect,
    val config: BoundlessAmbientConfig,
    val vignetteAlpha: Float,
    val blurTexels: Float,
)

private fun DrawScope.drawBoundlessWithShader(
    controller: BoundlessShaderController,
    buffers: BoundlessSlitScanBuffers,
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
    blurTexels: Float,
): Boolean {
    if (size.width <= 0f || size.height <= 0f || !fittedRect.hasBars) return false
    val firstWing = buffers.firstWing ?: return false
    val secondWing = buffers.secondWing ?: return false
    val ctx =
        ShaderDrawContext(
            controller = controller,
            firstWing = firstWing,
            secondWing = secondWing,
            buffers = buffers,
            fittedRect = fittedRect,
            config = config,
            vignetteAlpha = config.vignetteStrength.coerceIn(0f, 1f) * 0.75f,
            blurTexels = if (blurTexels >= 0.5f) (blurTexels * 2.0f).coerceIn(1.5f, 8f) else 0f,
        )
    return if (fittedRect.hasPillarboxBars) {
        drawShaderPillarboxWings(ctx)
    } else {
        drawShaderLetterboxWings(ctx)
    }
}

private fun DrawScope.drawShaderPillarboxWings(ctx: ShaderDrawContext): Boolean {
    val containerW = size.width
    val containerH = size.height
    val fittedRect = ctx.fittedRect
    val videoW = fittedRect.width.coerceAtLeast(1)
    val leftW = fittedRect.x.toFloat()
    val rightW = fittedRect.rightBarWidth.toFloat()
    val mainSpan = maxOf(fittedRect.x, fittedRect.rightBarWidth)
    val perspectiveK = computeBoundlessPerspectiveK(ctx.config.projectionMode, mainSpan, videoW)
    val bleedPx = ceil(16.dp.toPx()).coerceAtMost(videoW * 0.25f)

    if (leftW > 0f) {
        val leftBrush =
            ctx.controller.createBrush(
                ctx.firstWing,
                BoundlessShaderParams(
                    barX = 0f,
                    barY = 0f,
                    barWidth = leftW,
                    barHeight = containerH,
                    containerWidth = containerW,
                    containerHeight = containerH,
                    headOffset = ctx.buffers.firstHeadOffset.toFloat(),
                    perspectiveK = perspectiveK,
                    vignetteAlpha = ctx.vignetteAlpha,
                    blurTexels = ctx.blurTexels,
                    wingMode = WING_MODE_LEFT,
                ),
            ) ?: return false
        drawRect(brush = leftBrush, topLeft = Offset.Zero, size = Size(leftW + bleedPx, containerH))
    }

    if (rightW > 0f) {
        val rightX = fittedRect.right.toFloat()
        val rightBrush =
            ctx.controller.createBrush(
                ctx.secondWing,
                BoundlessShaderParams(
                    barX = rightX,
                    barY = 0f,
                    barWidth = rightW,
                    barHeight = containerH,
                    containerWidth = containerW,
                    containerHeight = containerH,
                    headOffset = ctx.buffers.secondHeadOffset.toFloat(),
                    perspectiveK = perspectiveK,
                    vignetteAlpha = ctx.vignetteAlpha,
                    blurTexels = ctx.blurTexels,
                    wingMode = WING_MODE_RIGHT,
                ),
            ) ?: return false
        drawRect(brush = rightBrush, topLeft = Offset(rightX - bleedPx, 0f), size = Size(rightW + bleedPx, containerH))
    }
    return true
}

private fun DrawScope.drawShaderLetterboxWings(ctx: ShaderDrawContext): Boolean {
    val containerW = size.width
    val containerH = size.height
    val fittedRect = ctx.fittedRect
    val videoH = fittedRect.height.coerceAtLeast(1)
    val topH = fittedRect.y.toFloat()
    val botH = fittedRect.bottomBarHeight.toFloat()
    val mainSpan = maxOf(fittedRect.y, fittedRect.bottomBarHeight)
    val perspectiveK = computeBoundlessPerspectiveK(ctx.config.projectionMode, mainSpan, videoH)
    val bleedPx = ceil(16.dp.toPx()).coerceAtMost(videoH * 0.25f)

    if (topH > 0f) {
        val topBrush =
            ctx.controller.createBrush(
                ctx.firstWing,
                BoundlessShaderParams(
                    barX = 0f,
                    barY = 0f,
                    barWidth = containerW,
                    barHeight = topH,
                    containerWidth = containerW,
                    containerHeight = containerH,
                    headOffset = ctx.buffers.firstHeadOffset.toFloat(),
                    perspectiveK = perspectiveK,
                    vignetteAlpha = ctx.vignetteAlpha,
                    blurTexels = ctx.blurTexels,
                    wingMode = WING_MODE_TOP,
                ),
            ) ?: return false
        drawRect(brush = topBrush, topLeft = Offset.Zero, size = Size(containerW, topH + bleedPx))
    }

    if (botH > 0f) {
        val botY = fittedRect.bottom.toFloat()
        val botBrush =
            ctx.controller.createBrush(
                ctx.secondWing,
                BoundlessShaderParams(
                    barX = 0f,
                    barY = botY,
                    barWidth = containerW,
                    barHeight = botH,
                    containerWidth = containerW,
                    containerHeight = containerH,
                    headOffset = ctx.buffers.secondHeadOffset.toFloat(),
                    perspectiveK = perspectiveK,
                    vignetteAlpha = ctx.vignetteAlpha,
                    blurTexels = ctx.blurTexels,
                    wingMode = WING_MODE_BOTTOM,
                ),
            ) ?: return false
        drawRect(brush = botBrush, topLeft = Offset(0f, botY - bleedPx), size = Size(containerW, botH + bleedPx))
    }
    return true
}

private fun buildStripCache(
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
    stripCount: Int,
): WingStripCache =
    when {
        !fittedRect.hasBars -> WingStripCache(emptyList(), emptyList())
        fittedRect.hasPillarboxBars -> buildPillarboxStripCache(fittedRect, config, stripCount)
        else -> buildLetterboxStripCache(fittedRect, config, stripCount)
    }

private fun buildPillarboxStripCache(
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
    stripCount: Int,
): WingStripCache {
    val fullH = fittedRect.containerHeight.coerceAtLeast(1)
    val videoW = fittedRect.width.coerceAtLeast(1)
    val left =
        if (fittedRect.x > 0) {
            computeBoundlessProjectionStrips(
                bufSpan = CONVEYOR_SPAN_PX,
                dstMainOrigin = 0,
                dstMainSpan = fittedRect.x,
                perpSpan = fullH,
                outerToInner = true,
                mode = config.projectionMode,
                stripCount = stripCount,
                videoMainSpan = videoW,
            )
        } else {
            emptyList()
        }
    val right =
        if (fittedRect.rightBarWidth > 0) {
            computeBoundlessProjectionStrips(
                bufSpan = CONVEYOR_SPAN_PX,
                dstMainOrigin = fittedRect.right,
                dstMainSpan = fittedRect.rightBarWidth,
                perpSpan = fullH,
                outerToInner = false,
                mode = config.projectionMode,
                stripCount = stripCount,
                videoMainSpan = videoW,
            )
        } else {
            emptyList()
        }
    return WingStripCache(left, right)
}

private fun buildLetterboxStripCache(
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
    stripCount: Int,
): WingStripCache {
    val fullW = fittedRect.containerWidth.coerceAtLeast(1)
    val videoH = fittedRect.height.coerceAtLeast(1)
    val top =
        if (fittedRect.y > 0) {
            computeBoundlessProjectionStrips(
                bufSpan = CONVEYOR_SPAN_PX,
                dstMainOrigin = 0,
                dstMainSpan = fittedRect.y,
                perpSpan = fullW,
                outerToInner = true,
                mode = config.projectionMode,
                stripCount = stripCount,
                videoMainSpan = videoH,
            )
        } else {
            emptyList()
        }
    val bottom =
        if (fittedRect.bottomBarHeight > 0) {
            computeBoundlessProjectionStrips(
                bufSpan = CONVEYOR_SPAN_PX,
                dstMainOrigin = fittedRect.bottom,
                dstMainSpan = fittedRect.bottomBarHeight,
                perpSpan = fullW,
                outerToInner = false,
                mode = config.projectionMode,
                stripCount = stripCount,
                videoMainSpan = videoH,
            )
        } else {
            emptyList()
        }
    return WingStripCache(top, bottom)
}

private fun DrawScope.drawBoundlessWings(
    buffers: BoundlessSlitScanBuffers,
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
    stripCache: WingStripCache,
) {
    if (size.width <= 0f || size.height <= 0f || !fittedRect.hasBars) return
    val firstWing = buffers.firstWing ?: return
    val secondWing = buffers.secondWing ?: return
    if (fittedRect.hasPillarboxBars) {
        drawPillarboxBoundlessWings(firstWing, secondWing, buffers, fittedRect, config, stripCache)
    } else {
        drawLetterboxBoundlessWings(firstWing, secondWing, buffers, fittedRect, config, stripCache)
    }
}

private fun DrawScope.drawPillarboxBoundlessWings(
    firstWing: ImageBitmap,
    secondWing: ImageBitmap,
    buffers: BoundlessSlitScanBuffers,
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
    stripCache: WingStripCache,
) {
    val videoW = fittedRect.width.coerceAtLeast(1)
    val minBleed = ceil(8.dp.toPx()).toInt()
    val bleedPx =
        ceil((config.blurDp * 3f + 8f).dp.toPx()).toInt().coerceIn(minBleed, (videoW / 2).coerceAtLeast(minBleed))

    for (strip in stripCache.firstStrips) {
        drawRingStripHorizontal(firstWing, buffers.firstHeadOffset, strip)
    }
    stripCache.firstStrips.lastOrNull()?.let { inner ->
        drawRingStripHorizontal(firstWing, buffers.firstHeadOffset, inner.copy(dstMainStart = fittedRect.x, dstMainSize = bleedPx))
    }

    for (strip in stripCache.secondStrips) {
        drawRingStripHorizontal(secondWing, buffers.secondHeadOffset, strip)
    }
    stripCache.secondStrips.firstOrNull()?.let { inner ->
        drawRingStripHorizontal(
            secondWing,
            buffers.secondHeadOffset,
            inner.copy(dstMainStart = fittedRect.right - bleedPx, dstMainSize = bleedPx),
        )
    }
}

private fun DrawScope.drawLetterboxBoundlessWings(
    firstWing: ImageBitmap,
    secondWing: ImageBitmap,
    buffers: BoundlessSlitScanBuffers,
    fittedRect: FittedVideoIntRect,
    config: BoundlessAmbientConfig,
    stripCache: WingStripCache,
) {
    val videoH = fittedRect.height.coerceAtLeast(1)
    val minBleed = ceil(8.dp.toPx()).toInt()
    val bleedPx =
        ceil((config.blurDp * 3f + 8f).dp.toPx()).toInt().coerceIn(minBleed, (videoH / 2).coerceAtLeast(minBleed))

    for (strip in stripCache.firstStrips) {
        drawRingStripVertical(firstWing, buffers.firstHeadOffset, strip)
    }
    stripCache.firstStrips.lastOrNull()?.let { inner ->
        drawRingStripVertical(firstWing, buffers.firstHeadOffset, inner.copy(dstMainStart = fittedRect.y, dstMainSize = bleedPx))
    }

    for (strip in stripCache.secondStrips) {
        drawRingStripVertical(secondWing, buffers.secondHeadOffset, strip)
    }
    stripCache.secondStrips.firstOrNull()?.let { inner ->
        drawRingStripVertical(
            secondWing,
            buffers.secondHeadOffset,
            inner.copy(dstMainStart = fittedRect.bottom - bleedPx, dstMainSize = bleedPx),
        )
    }
}

private fun DrawScope.drawRingStripHorizontal(
    ring: ImageBitmap,
    headOffset: Int,
    strip: BoundlessStrip,
) {
    val span = ring.width
    val physStart = (headOffset + strip.srcStart) % span
    if (physStart + strip.srcSize <= span) {
        drawImage(
            image = ring,
            srcOffset = IntOffset(physStart, 0),
            srcSize = IntSize(strip.srcSize, ring.height),
            dstOffset = IntOffset(strip.dstMainStart, strip.dstPerpStart),
            dstSize = IntSize(strip.dstMainSize, strip.dstPerpSize),
            filterQuality = FilterQuality.Low,
        )
        return
    }
    val firstSrcW = span - physStart
    val firstDstW =
        (strip.dstMainSize * (firstSrcW.toFloat() / strip.srcSize)).roundToInt().coerceIn(1, strip.dstMainSize)
    drawImage(
        image = ring,
        srcOffset = IntOffset(physStart, 0),
        srcSize = IntSize(firstSrcW, ring.height),
        dstOffset = IntOffset(strip.dstMainStart, strip.dstPerpStart),
        dstSize = IntSize(firstDstW, strip.dstPerpSize),
        filterQuality = FilterQuality.Low,
    )
    val secondSrcW = strip.srcSize - firstSrcW
    val secondDstW = strip.dstMainSize - firstDstW
    if (secondSrcW > 0 && secondDstW > 0) {
        drawImage(
            image = ring,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(secondSrcW, ring.height),
            dstOffset = IntOffset(strip.dstMainStart + firstDstW, strip.dstPerpStart),
            dstSize = IntSize(secondDstW, strip.dstPerpSize),
            filterQuality = FilterQuality.Low,
        )
    }
}

private fun DrawScope.drawRingStripVertical(
    ring: ImageBitmap,
    headOffset: Int,
    strip: BoundlessStrip,
) {
    val span = ring.height
    val physStart = (headOffset + strip.srcStart) % span
    if (physStart + strip.srcSize <= span) {
        drawImage(
            image = ring,
            srcOffset = IntOffset(0, physStart),
            srcSize = IntSize(ring.width, strip.srcSize),
            dstOffset = IntOffset(strip.dstPerpStart, strip.dstMainStart),
            dstSize = IntSize(strip.dstPerpSize, strip.dstMainSize),
            filterQuality = FilterQuality.Low,
        )
        return
    }
    val firstSrcH = span - physStart
    val firstDstH =
        (strip.dstMainSize * (firstSrcH.toFloat() / strip.srcSize)).roundToInt().coerceIn(1, strip.dstMainSize)
    drawImage(
        image = ring,
        srcOffset = IntOffset(0, physStart),
        srcSize = IntSize(ring.width, firstSrcH),
        dstOffset = IntOffset(strip.dstPerpStart, strip.dstMainStart),
        dstSize = IntSize(strip.dstPerpSize, firstDstH),
        filterQuality = FilterQuality.Low,
    )
    val secondSrcH = strip.srcSize - firstSrcH
    val secondDstH = strip.dstMainSize - firstDstH
    if (secondSrcH > 0 && secondDstH > 0) {
        drawImage(
            image = ring,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(ring.width, secondSrcH),
            dstOffset = IntOffset(strip.dstPerpStart, strip.dstMainStart + firstDstH),
            dstSize = IntSize(strip.dstPerpSize, secondDstH),
            filterQuality = FilterQuality.Low,
        )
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
