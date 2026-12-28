package com.ineedmypills.zenith.feature.player.ui

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap

private object NoOpBoundlessShaderController : BoundlessShaderController {
    override val isSupported: Boolean = false

    override fun createBrush(
        bitmap: ImageBitmap,
        params: BoundlessShaderParams,
    ): ShaderBrush? = null
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AgslBoundlessShaderController : BoundlessShaderController {
    private val shader: RuntimeShader? =
        runCatching { RuntimeShader(BOUNDLESS_SLIT_SCAN_SHADER_SOURCE) }.getOrNull()

    override val isSupported: Boolean
        get() = shader != null

    override fun createBrush(
        bitmap: ImageBitmap,
        params: BoundlessShaderParams,
    ): ShaderBrush? {
        val runtimeShader = shader ?: return null
        val inputShader =
            BitmapShader(
                bitmap.asAndroidBitmap(),
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
        runtimeShader.setInputShader("uTex", inputShader)
        runtimeShader.setFloatUniform("uBarRect", params.barX, params.barY, params.barWidth, params.barHeight)
        runtimeShader.setFloatUniform("uContainerSize", params.containerWidth, params.containerHeight)
        runtimeShader.setFloatUniform("uTexSize", bitmap.width.toFloat(), bitmap.height.toFloat())
        runtimeShader.setFloatUniform("uHeadOffset", params.headOffset)
        runtimeShader.setFloatUniform("uPerspectiveK", params.perspectiveK)
        runtimeShader.setFloatUniform("uVignetteAlpha", params.vignetteAlpha)
        runtimeShader.setFloatUniform("uBlurTexels", params.blurTexels)
        runtimeShader.setFloatUniform("uWingMode", params.wingMode.toFloat())
        return ShaderBrush(runtimeShader)
    }
}

internal actual fun createBoundlessShaderController(): BoundlessShaderController =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslBoundlessShaderController()
    } else {
        NoOpBoundlessShaderController
    }
