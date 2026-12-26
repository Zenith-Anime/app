package com.ineedmypills.zenith.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.zenithMotion
import io.github.kmpbits.skeletal.SkeletalScope
import io.github.kmpbits.skeletal.SkeletonContainer
import io.github.kmpbits.skeletal.SkeletonShape

public object ZenithSkeletonDefaults {
    public val DefaultCornerRadius: Dp = 8.dp

    public val shimmerColors: List<Color>
        @Composable
        @ReadOnlyComposable
        get() =
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.surfaceContainerHighest,
                MaterialTheme.colorScheme.surfaceContainerHigh,
            )

    public val staticColor: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
public fun ZenithSkeletonContainer(
    loading: Boolean,
    modifier: Modifier = Modifier,
    isLowPerf: Boolean = LocalIsLowPerf.current,
    cornerRadius: Dp = ZenithSkeletonDefaults.DefaultCornerRadius,
    content: @Composable SkeletalScope.() -> Unit,
) {
    val motion = MaterialTheme.zenithMotion
    val reduceMotion = isLowPerf || motion.isReducedMotion
    val entranceAlpha = remember { Animatable(if (loading && !reduceMotion) 0f else 1f) }

    LaunchedEffect(loading, reduceMotion) {
        if (entranceAlpha.value < 1f) {
            entranceAlpha.animateTo(
                targetValue = 1f,
                animationSpec = if (reduceMotion) snap() else motion.defaultEffects(),
            )
        }
    }

    SkeletonContainer(
        loading = loading && !reduceMotion,
        modifier = modifier.graphicsLayer { alpha = entranceAlpha.value },
        shimmerColors = ZenithSkeletonDefaults.shimmerColors,
        cornerRadius = cornerRadius,
        content = content,
    )
}

@Composable
public fun <T> ZenithSkeletonTransition(
    targetState: T,
    modifier: Modifier = Modifier,
    animateSize: Boolean = false,
    isLowPerf: Boolean = LocalIsLowPerf.current,
    label: String = "zenith_skeleton_transition",
    content: @Composable (T) -> Unit,
) {
    val motion = MaterialTheme.zenithMotion
    val reduceMotion = isLowPerf || motion.isReducedMotion

    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        label = label,
        contentKey = { it },
        transitionSpec = {
            val enterSpec =
                when {
                    isLowPerf -> snap<Float>()
                    motion.isReducedMotion -> motion.fastEffects<Float>()
                    animateSize -> motion.defaultEffects<Float>()
                    else -> motion.slowEffects<Float>()
                }
            val exitSpec =
                when {
                    isLowPerf -> snap<Float>()
                    motion.isReducedMotion -> motion.fastEffects<Float>()
                    animateSize -> motion.fastEffects<Float>()
                    else -> motion.defaultEffects<Float>()
                }
            val sizeTransform =
                if (animateSize && !reduceMotion) {
                    SizeTransform(clip = false) { _, _ -> motion.defaultSpatial() }
                } else {
                    SizeTransform(clip = false) { _, _ -> snap() }
                }
            (fadeIn(animationSpec = enterSpec) togetherWith fadeOut(animationSpec = exitSpec))
                .using(sizeTransform)
        },
    ) { state ->
        content(state)
    }
}

@Composable
public fun SkeletalScope.ZenithSkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    isLowPerf: Boolean = LocalIsLowPerf.current,
) {
    val useStatic = isLowPerf || MaterialTheme.zenithMotion.isReducedMotion
    val staticColor = ZenithSkeletonDefaults.staticColor
    Box(
        modifier =
            modifier
                .clip(shape)
                .then(
                    if (useStatic) {
                        Modifier.background(staticColor)
                    } else {
                        Modifier.skeleton(SkeletonShape.RoundedCorner(0.dp))
                    },
                ),
    )
}

@Composable
public fun Modifier.zenithSkeletonOverlay(
    scope: SkeletalScope,
    isLoading: Boolean,
    shape: Shape = MaterialTheme.shapes.small,
    isLowPerf: Boolean = LocalIsLowPerf.current,
): Modifier {
    val motion = MaterialTheme.zenithMotion
    val useStatic = isLowPerf || motion.isReducedMotion
    val overlayAlpha by animateFloatAsState(
        targetValue = if (isLoading) 1f else 0f,
        animationSpec =
            when {
                isLowPerf -> snap()
                motion.isReducedMotion -> motion.fastEffects()
                else -> motion.defaultEffects()
            },
        label = "zenith_skeleton_overlay_alpha",
    )
    if (!isLoading && overlayAlpha <= 0.001f) return this

    val staticColor = ZenithSkeletonDefaults.staticColor
    return if (useStatic) {
        this
            .clip(shape)
            .drawWithContent {
                drawContent()
                if (overlayAlpha > 0f) {
                    drawRect(color = staticColor, alpha = overlayAlpha)
                }
            }.graphicsLayer { alpha = 1f - overlayAlpha }
    } else {
        with(scope) {
            this@zenithSkeletonOverlay
                .clip(shape)
                .skeleton(SkeletonShape.RoundedCorner(0.dp))
        }
    }
}
