package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush

internal data class BoundlessShaderParams(
    val barX: Float,
    val barY: Float,
    val barWidth: Float,
    val barHeight: Float,
    val containerWidth: Float,
    val containerHeight: Float,
    val headOffset: Float,
    val perspectiveK: Float,
    val vignetteAlpha: Float,
    val blurTexels: Float,
    val wingMode: Int,
)

internal const val WING_MODE_LEFT: Int = 0
internal const val WING_MODE_RIGHT: Int = 1
internal const val WING_MODE_TOP: Int = 2
internal const val WING_MODE_BOTTOM: Int = 3

/**
 * Shared SkSL / AGSL fragment shader for single-pass Boundless slit-scan rendering.
 * Combines inverse perspective projection, ring-buffer wrap, soft 5-tap blur, and outer vignette.
 */
internal const val BOUNDLESS_SLIT_SCAN_SHADER_SOURCE: String = """
uniform shader uTex;
uniform float4 uBarRect;
uniform float2 uContainerSize;
uniform float2 uTexSize;
uniform float uHeadOffset;
uniform float uPerspectiveK;
uniform float uVignetteAlpha;
uniform float uBlurTexels;
uniform float uWingMode;

float wrapCoord(float x, float span) {
    float r = mod(x, span);
    return r < 0.0 ? r + span : r;
}

half4 sampleWrapped(float logicalMain, float perpNorm, float isHorizontal) {
    float span = isHorizontal > 0.5 ? uTexSize.x : uTexSize.y;
    float clampedMain = clamp(logicalMain, 0.5, span - 0.5);
    if (isHorizontal > 0.5) {
        float px = wrapCoord(uHeadOffset + clampedMain, uTexSize.x);
        float py = clamp(perpNorm * uTexSize.y, 0.5, uTexSize.y - 0.5);
        return uTex.eval(float2(px, py));
    }
    float px = clamp(perpNorm * uTexSize.x, 0.5, uTexSize.x - 0.5);
    float py = wrapCoord(uHeadOffset + clampedMain, uTexSize.y);
    return uTex.eval(float2(px, py));
}

half4 main(float2 fragCoord) {
    float isHorizontal = uWingMode < 1.5 ? 1.0 : 0.0;
    float outerToInner = (uWingMode < 0.5 || (uWingMode > 1.5 && uWingMode < 2.5)) ? 1.0 : 0.0;

    float u = isHorizontal > 0.5
        ? clamp((fragCoord.x - uBarRect.x) / max(uBarRect.z, 1.0), 0.0, 1.0)
        : clamp((fragCoord.y - uBarRect.y) / max(uBarRect.w, 1.0), 0.0, 1.0);

    float s = outerToInner > 0.5 ? (1.0 - u) : u;
    float t = (s * uPerspectiveK) / (1.0 + s * (uPerspectiveK - 1.0));
    float span = isHorizontal > 0.5 ? uTexSize.x : uTexSize.y;
    float logicalMain = (outerToInner > 0.5 ? (1.0 - t) : t) * (span - 1.0);

    float perpSpan = isHorizontal > 0.5 ? uContainerSize.y : uContainerSize.x;
    float perpPos = isHorizontal > 0.5 ? fragCoord.y : fragCoord.x;
    float perpScale = 1.0 + (uPerspectiveK - 1.0) * s;
    float perpNorm = (perpPos - 0.5 * perpSpan) / max(perpSpan * perpScale, 1.0) + 0.5;

    half4 col = sampleWrapped(logicalMain, perpNorm, isHorizontal);
    if (uBlurTexels > 0.01) {
        float perpStep = uBlurTexels / max(isHorizontal > 0.5 ? uTexSize.y : uTexSize.x, 1.0);
        half4 n = sampleWrapped(logicalMain, perpNorm - perpStep, isHorizontal);
        half4 s = sampleWrapped(logicalMain, perpNorm + perpStep, isHorizontal);
        half4 w = sampleWrapped(logicalMain - uBlurTexels, perpNorm, isHorizontal);
        half4 e = sampleWrapped(logicalMain + uBlurTexels, perpNorm, isHorizontal);
        half4 nw = sampleWrapped(logicalMain - uBlurTexels, perpNorm - perpStep, isHorizontal);
        half4 ne = sampleWrapped(logicalMain + uBlurTexels, perpNorm - perpStep, isHorizontal);
        half4 sw = sampleWrapped(logicalMain - uBlurTexels, perpNorm + perpStep, isHorizontal);
        half4 se = sampleWrapped(logicalMain + uBlurTexels, perpNorm + perpStep, isHorizontal);
        col = col * 0.25 + (n + s + w + e) * 0.125 + (nw + ne + sw + se) * 0.0625;
    }

    float vig = clamp(s * 2.0 - 1.0, 0.0, 1.0) * uVignetteAlpha;
    col.rgb *= half(1.0 - vig);
    return col;
}
"""

internal interface BoundlessShaderController {
    val isSupported: Boolean

    fun createBrush(
        bitmap: ImageBitmap,
        params: BoundlessShaderParams,
    ): ShaderBrush?
}

internal expect fun createBoundlessShaderController(): BoundlessShaderController

@androidx.compose.runtime.Composable
internal fun rememberBoundlessShaderController(): BoundlessShaderController =
    androidx.compose.runtime.remember { createBoundlessShaderController() }
