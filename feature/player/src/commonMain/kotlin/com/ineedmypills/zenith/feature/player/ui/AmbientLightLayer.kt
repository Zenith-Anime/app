package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.AmbientLightMode
import com.ineedmypills.zenith.domain.model.BoundlessAmbientConfig
import com.ineedmypills.zenith.feature.player.model.AspectRatioMode
import com.ineedmypills.zenith.feature.player.player.PlaybackState
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.roundToInt

private const val STANDARD_XFADE_MS = 65
private const val YOUTUBE_XFADE_MS = 1800
private const val YOUTUBE_EFFECT_OPACITY = 0.68f
private const val PAUSE_DIM_FACTOR = 0.60f
private const val SOURCE_EDGE_INSET_FRACTION = 0.02f

private val YoutubeSmoothEasing = CubicBezierEasing(0.37f, 0.0f, 0.63f, 1.0f)

@Composable
internal fun AmbientLightLayer(
    ambientColors: ImmutableList<Color>,
    isEnabled: Boolean,
    intensity: Float,
    isPlaying: Boolean,
    playbackState: PlaybackState,
    modifier: Modifier = Modifier,
    videoSize: Pair<Int, Int> = 0 to 0,
    ambientImage: ImageBitmap? = null,
    ambientType: String = AmbientLightMode.STANDARD.rawId,
    aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    boundlessConfig: BoundlessAmbientConfig = BoundlessAmbientConfig(),
    ambientResetGeneration: Long = 0L,
) {
    if (!isEnabled || intensity <= 0.01f || (ambientImage == null && ambientColors.isEmpty())) {
        return
    }

    val mode = AmbientLightMode.fromRawId(ambientType)
    val clampedIntensity = intensity.coerceIn(0f, 1f)
    val isActivePlayback = isPlaying && playbackState == PlaybackState.READY
    val targetAlpha = when (mode) {
        AmbientLightMode.BOUNDLESS -> clampedIntensity

        AmbientLightMode.YOUTUBE ->
            clampedIntensity * YOUTUBE_EFFECT_OPACITY *
            if (isActivePlayback) 1f else PAUSE_DIM_FACTOR

        AmbientLightMode.STANDARD -> clampedIntensity * if (isActivePlayback) 1f else PAUSE_DIM_FACTOR
    }

    val motion = MaterialTheme.zenithMotion
    val reduceMotion = LocalIsLowPerf.current || motion.isReducedMotion
    val alphaSpec = if (reduceMotion) snap() else motion.slowEffects<Float>()
    val currentAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = alphaSpec,
        label = "ambientAlpha",
    )
    if (currentAlpha <= 0.001f) return

    val fallbackColor = ambientColors.firstOrNull() ?: MaterialTheme.colorScheme.scrim
    val colorSpec = if (reduceMotion) snap() else motion.slowEffects<Color>()
    val animatedTop by animateColorAsState(ambientColors.getOrNull(0) ?: fallbackColor, colorSpec, label = "ambientTop")
    val animatedRight by animateColorAsState(ambientColors.getOrNull(1) ?: fallbackColor, colorSpec, label = "ambientRight")
    val animatedBottom by animateColorAsState(ambientColors.getOrNull(2) ?: fallbackColor, colorSpec, label = "ambientBottom")
    val animatedLeft by animateColorAsState(ambientColors.getOrNull(3) ?: fallbackColor, colorSpec, label = "ambientLeft")

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fittedRect = computeFittedVideoIntRect(
            containerWidth = constraints.maxWidth,
            containerHeight = constraints.maxHeight,
            videoSize = videoSize,
            aspectRatioMode = aspectRatioMode,
        )
        if (!fittedRect.hasBars) return@BoxWithConstraints

        if (ambientImage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = currentAlpha
                        compositingStrategy = CompositingStrategy.Offscreen
                    }.drawWithContent {
                        drawContent()
                        if (mode == AmbientLightMode.BOUNDLESS) {
                            drawBoundlessVignette(fittedRect, boundlessConfig.vignetteStrength)
                        }
                    },
            ) {
                when (mode) {
                    AmbientLightMode.STANDARD -> {
                        StandardBlurAmbient(
                            ambientImage = ambientImage,
                            reduceMotion = reduceMotion,
                            modifier = Modifier.fillMaxSize().blur(
                                radius = 48.dp,
                                edgeTreatment = BlurredEdgeTreatment.Rectangle,
                            ),
                        )
                    }

                    AmbientLightMode.YOUTUBE -> {
                        YoutubeAmbient(
                            ambientImage = ambientImage,
                            reduceMotion = reduceMotion,
                            ambientResetGeneration = ambientResetGeneration,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    AmbientLightMode.BOUNDLESS -> {
                        BoundlessSlitScanCanvas(
                            ambientImage = ambientImage,
                            fittedRect = fittedRect,
                            config = boundlessConfig,
                            isPlaying = isPlaying,
                            playbackState = playbackState,
                            ambientResetGeneration = ambientResetGeneration,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        } else {
            AmbientFallbackGradientCanvas(
                fittedRect = fittedRect,
                currentAlpha = currentAlpha,
                animatedTop = animatedTop,
                animatedRight = animatedRight,
                animatedBottom = animatedBottom,
                animatedLeft = animatedLeft,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun StandardBlurAmbient(
    ambientImage: ImageBitmap,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    var previousFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    var activeFrame by remember { mutableStateOf(ambientImage) }
    val fade = remember { Animatable(1f) }

    LaunchedEffect(ambientImage) {
        if (ambientImage !== activeFrame) {
            previousFrame = activeFrame
            activeFrame = ambientImage
            fade.snapTo(0f)
            if (reduceMotion) {
                fade.snapTo(1f)
            } else {
                fade.animateTo(1f, animationSpec = tween(STANDARD_XFADE_MS, easing = LinearEasing))
            }
        }
    }

    Canvas(modifier = modifier) {
        val prev = previousFrame
        val progress = fade.value
        if (prev != null && progress < 1f) {
            drawStandardAlignedFrame(prev, alpha = 1f)
        }
        drawStandardAlignedFrame(activeFrame, alpha = progress)
    }
}

@Composable
private fun YoutubeAmbient(
    ambientImage: ImageBitmap,
    reduceMotion: Boolean,
    ambientResetGeneration: Long,
    modifier: Modifier = Modifier,
) {
    var backFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    var frontFrame by remember { mutableStateOf(ambientImage) }
    val crossfade = remember { Animatable(1f) }

    LaunchedEffect(ambientImage, ambientResetGeneration) {
        if (ambientImage !== frontFrame) {
            backFrame = frontFrame
            frontFrame = ambientImage
            crossfade.snapTo(0f)
            if (reduceMotion) {
                crossfade.snapTo(1f)
            } else {
                crossfade.animateTo(1f, animationSpec = tween(YOUTUBE_XFADE_MS, easing = YoutubeSmoothEasing))
            }
        }
    }

    Canvas(
        modifier = modifier.blur(
            radius = 100.dp,
            edgeTreatment = BlurredEdgeTreatment.Rectangle,
        ),
    ) {
        val progress = crossfade.value
        val prev = backFrame
        if (prev != null && progress < 1f) {
            drawStandardAlignedFrame(prev, alpha = 1f)
        }
        drawStandardAlignedFrame(frontFrame, alpha = progress)
    }
}

private fun DrawScope.drawStandardAlignedFrame(
    image: ImageBitmap,
    alpha: Float,
) {
    val w = size.width.roundToInt().coerceAtLeast(1)
    val h = size.height.roundToInt().coerceAtLeast(1)
    drawInsetImage(image, IntOffset.Zero, IntSize(w, h), alpha)
}

private fun DrawScope.drawInsetImage(
    image: ImageBitmap,
    dstOffset: IntOffset,
    dstSize: IntSize,
    alpha: Float,
) {
    val imgW = image.width
    val imgH = image.height
    if (imgW <= 0 || imgH <= 0) return
    val insetX = (imgW * SOURCE_EDGE_INSET_FRACTION).roundToInt().coerceIn(0, (imgW - 1) / 4)
    val insetY = (imgH * SOURCE_EDGE_INSET_FRACTION).roundToInt().coerceIn(0, (imgH - 1) / 4)
    val srcW = (imgW - insetX * 2).coerceAtLeast(1)
    val srcH = (imgH - insetY * 2).coerceAtLeast(1)
    drawImage(
        image = image,
        srcOffset = IntOffset(insetX, insetY),
        srcSize = IntSize(srcW, srcH),
        dstOffset = dstOffset,
        dstSize = dstSize,
        alpha = alpha,
    )
}

@Composable
private fun AmbientFallbackGradientCanvas(
    fittedRect: FittedVideoIntRect,
    currentAlpha: Float,
    animatedTop: Color,
    animatedRight: Color,
    animatedBottom: Color,
    animatedLeft: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (currentAlpha <= 0.001f || w <= 0f || h <= 0f) return@Canvas
        if (fittedRect.hasPillarboxBars) {
            val leftW = fittedRect.x.toFloat()
            if (leftW > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(animatedLeft.copy(alpha = currentAlpha * 0.65f), Color.Transparent),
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
                        colors = listOf(Color.Transparent, animatedRight.copy(alpha = currentAlpha * 0.65f)),
                        startX = rightX,
                        endX = w,
                    ),
                    topLeft = Offset(rightX, 0f),
                    size = Size(w - rightX, h),
                )
            }
        } else if (fittedRect.hasLetterboxBars) {
            val topH = fittedRect.y.toFloat()
            if (topH > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(animatedTop.copy(alpha = currentAlpha * 0.65f), Color.Transparent),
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
                        colors = listOf(Color.Transparent, animatedBottom.copy(alpha = currentAlpha * 0.65f)),
                        startY = bottomY,
                        endY = h,
                    ),
                    topLeft = Offset(0f, bottomY),
                    size = Size(w, h - bottomY),
                )
            }
        }
    }
}
