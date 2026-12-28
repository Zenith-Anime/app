package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode

private class SkiaBoundlessShaderController : BoundlessShaderController {
    private val effect: RuntimeEffect? =
        runCatching { RuntimeEffect.makeForShader(BOUNDLESS_SLIT_SCAN_SHADER_SOURCE) }.getOrNull()
    private val builder: RuntimeShaderBuilder? = effect?.let(::RuntimeShaderBuilder)

    override val isSupported: Boolean
        get() = builder != null

    override fun createBrush(
        bitmap: ImageBitmap,
        params: BoundlessShaderParams,
    ): ShaderBrush? {
        val shaderBuilder = builder ?: return null
        val skiaImage = Image.makeFromBitmap(bitmap.asSkiaBitmap())
        val inputShader =
            skiaImage.makeShader(
                tmx = FilterTileMode.CLAMP,
                tmy = FilterTileMode.CLAMP,
                sampling = SamplingMode.LINEAR,
            )
        shaderBuilder.child("uTex", inputShader)
        shaderBuilder.uniform("uBarRect", params.barX, params.barY, params.barWidth, params.barHeight)
        shaderBuilder.uniform("uContainerSize", params.containerWidth, params.containerHeight)
        shaderBuilder.uniform("uTexSize", bitmap.width.toFloat(), bitmap.height.toFloat())
        shaderBuilder.uniform("uHeadOffset", params.headOffset)
        shaderBuilder.uniform("uPerspectiveK", params.perspectiveK)
        shaderBuilder.uniform("uVignetteAlpha", params.vignetteAlpha)
        shaderBuilder.uniform("uBlurTexels", params.blurTexels)
        shaderBuilder.uniform("uWingMode", params.wingMode.toFloat())
        val shader = shaderBuilder.makeShader()
        return ShaderBrush(shader.asComposeShader())
    }
}

internal actual fun createBoundlessShaderController(): BoundlessShaderController =
    SkiaBoundlessShaderController()
