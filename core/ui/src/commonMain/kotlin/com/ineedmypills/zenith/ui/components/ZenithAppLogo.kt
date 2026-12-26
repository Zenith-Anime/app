package com.ineedmypills.zenith.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.ui.theme.ZenithEmerald
import com.ineedmypills.zenith.ui.theme.ZenithNeon
import com.ineedmypills.zenith.ui.theme.ZenithSurface

private const val LOGO_VIEWBOX = 512f
private const val ICON_CONTENT_SCALE = 0.80f
private const val ICON_CONTENT_OFFSET = 0.10f

private val LightIconCanvas = Color(0xFFF6F6F3)
private val LightIconInk = Color(0xFF111111)
private val DarkIconInk = Color(0xFFF5F5F5)
private val LightAccentStart = Color(0xFF149E2F)
private val LightAccentEnd = Color(0xFF059669)

/**
 * 4 Canonical Zenith Brand Icon Variants.
 */
public enum class AppIconVariant(public val id: String) {
    PRIMARY("primary"),
    PRIMARY_INVERTED("primary_inverted"),
    SECONDARY("secondary"),
    SECONDARY_INVERTED("secondary_inverted");

    public companion object {
        public fun fromId(id: String): AppIconVariant = entries.firstOrNull { it.id == id } ?: PRIMARY
    }
}

private data class ZenithFacetPaths(val left: Path, val top: Path, val bottom: Path,)

private fun buildZenithFacetPaths(
    offsetX: Float,
    offsetY: Float,
    scaleX: Float,
    scaleY: Float,
): ZenithFacetPaths {
    fun x(v: Float): Float = offsetX + v * scaleX
    fun y(v: Float): Float = offsetY + v * scaleY

    val left =
        Path().apply {
            moveTo(x(127.15f), y(85.04f))
            lineTo(x(179.20f), y(115.10f))
            lineTo(x(179.20f), y(311.18f))
            lineTo(x(127.15f), y(341.23f))
            close()
        }
    val top =
        Path().apply {
            moveTo(x(201.39f), y(127.91f))
            lineTo(x(423.25f), y(256.00f))
            lineTo(x(371.20f), y(286.05f))
            lineTo(x(201.39f), y(188.01f))
            close()
        }
    val bottom =
        Path().apply {
            moveTo(x(127.15f), y(426.96f))
            lineTo(x(349.01f), y(298.86f))
            lineTo(x(296.96f), y(268.81f))
            lineTo(x(127.15f), y(366.85f))
            close()
        }
    return ZenithFacetPaths(left = left, top = top, bottom = bottom)
}

/**
 * Official Zenith modular Play triangle renderer matching Android `ic_launcher_fg_primary.xml`.
 */
public fun DrawScope.drawZenithBolt(color: Color) {
    val facets = buildZenithFacetPaths(0f, 0f, size.width / LOGO_VIEWBOX, size.height / LOGO_VIEWBOX)
    drawPath(path = facets.left, color = color)
    drawPath(path = facets.top, color = color)
    drawPath(path = facets.bottom, color = color)
}

/**
 * Gradient overload for official Zenith modular Play triangle.
 */
public fun DrawScope.drawZenithBolt(brush: Brush) {
    val facets = buildZenithFacetPaths(0f, 0f, size.width / LOGO_VIEWBOX, size.height / LOGO_VIEWBOX)
    drawPath(path = facets.left, brush = brush)
    drawPath(path = facets.top, brush = brush)
    drawPath(path = facets.bottom, brush = brush)
}

/**
 * Standalone painter for Zenith window icon and icon previews matching Android `ic_launcher_fg_primary.xml`.
 */
public class ZenithIconPainter(
    public val variant: AppIconVariant = AppIconVariant.PRIMARY,
    public val cornerRadiusRatio: Float = 0.20f,
) : Painter() {
    private var customBgColor: Color? = null
    private var customBoltColor: Color? = null

    public constructor(
        bgColor: Color,
        boltColor: Color,
        cornerRadiusRatio: Float = 0.20f,
    ) : this(AppIconVariant.PRIMARY, cornerRadiusRatio) {
        this.customBgColor = bgColor
        this.customBoltColor = boltColor
    }

    override val intrinsicSize: Size = Size(128f, 128f)

    override fun DrawScope.onDraw() {
        val cornerRadius = CornerRadius(size.width * cornerRadiusRatio)
        drawIconBackground(cornerRadius)
        drawIconMark()
    }

    private fun DrawScope.drawIconBackground(cornerRadius: CornerRadius) {
        val bgColor = customBgColor
        if (bgColor != null) {
            drawRoundRect(color = bgColor, size = size, cornerRadius = cornerRadius)
            return
        }
        when (variant) {
            AppIconVariant.PRIMARY, AppIconVariant.SECONDARY_INVERTED ->
                drawRoundRect(color = ZenithSurface, size = size, cornerRadius = cornerRadius)

            AppIconVariant.PRIMARY_INVERTED ->
                drawRoundRect(color = LightIconCanvas, size = size, cornerRadius = cornerRadius)

            AppIconVariant.SECONDARY -> drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(ZenithNeon, ZenithEmerald),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
                size = size,
                cornerRadius = cornerRadius,
            )
        }
    }

    private fun DrawScope.drawIconMark() {
        val offsetX = size.width * ICON_CONTENT_OFFSET
        val offsetY = size.height * ICON_CONTENT_OFFSET
        val scaleX = (size.width * ICON_CONTENT_SCALE) / LOGO_VIEWBOX
        val scaleY = (size.height * ICON_CONTENT_SCALE) / LOGO_VIEWBOX
        val facets = buildZenithFacetPaths(offsetX, offsetY, scaleX, scaleY)

        val boltColor = customBoltColor
        if (boltColor != null) {
            drawPath(path = facets.left, color = boltColor)
            drawPath(path = facets.top, color = boltColor)
            drawPath(path = facets.bottom, color = boltColor)
            return
        }
        drawVariantFacets(facets, offsetX, offsetY, scaleX, scaleY)
    }

    private fun DrawScope.drawVariantFacets(
        facets: ZenithFacetPaths,
        offsetX: Float,
        offsetY: Float,
        scaleX: Float,
        scaleY: Float,
    ) {
        val accentStart = Offset(offsetX + 201.39f * scaleX, offsetY + 127.91f * scaleY)
        val accentEnd = Offset(offsetX + 423.25f * scaleX, offsetY + 256.00f * scaleY)
        when (variant) {
            AppIconVariant.PRIMARY -> {
                val topBrush = Brush.linearGradient(listOf(ZenithNeon, ZenithEmerald), accentStart, accentEnd)
                drawPath(path = facets.left, color = DarkIconInk)
                drawPath(path = facets.top, brush = topBrush)
                drawPath(path = facets.bottom, color = DarkIconInk)
            }

            AppIconVariant.PRIMARY_INVERTED -> {
                val topBrush = Brush.linearGradient(listOf(LightAccentStart, LightAccentEnd), accentStart, accentEnd)
                drawPath(path = facets.left, color = LightIconInk)
                drawPath(path = facets.top, brush = topBrush)
                drawPath(path = facets.bottom, color = LightIconInk)
            }

            AppIconVariant.SECONDARY -> {
                drawPath(path = facets.left, color = ZenithSurface)
                drawPath(path = facets.top, color = ZenithSurface)
                drawPath(path = facets.bottom, color = ZenithSurface)
            }

            AppIconVariant.SECONDARY_INVERTED -> {
                val fullBrush = Brush.linearGradient(
                    colors = listOf(ZenithNeon, ZenithEmerald),
                    start = Offset(offsetX + 127.15f * scaleX, offsetY + 85.04f * scaleY),
                    end = Offset(offsetX + 423.25f * scaleX, offsetY + 426.96f * scaleY),
                )
                drawPath(path = facets.left, brush = fullBrush)
                drawPath(path = facets.top, brush = fullBrush)
                drawPath(path = facets.bottom, brush = fullBrush)
            }
        }
    }
}

/**
 * Official Zenith Application Logo component with official brand colors & canonical geometry.
 */
@Composable
public fun ZenithAppLogo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    variant: AppIconVariant = AppIconVariant.PRIMARY,
    cornerRadiusRatio: Float = 0.20f,
) {
    val painter =
        remember(variant, cornerRadiusRatio) {
            ZenithIconPainter(variant = variant, cornerRadiusRatio = cornerRadiusRatio)
        }
    Image(
        painter = painter,
        contentDescription = null,
        modifier = modifier.size(size),
    )
}

/**
 * Overload for custom color pairing.
 */
@Composable
public fun ZenithAppLogo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    containerColor: Color = ZenithNeon,
    iconColor: Color = ZenithSurface,
    cornerRadiusRatio: Float = 0.20f,
) {
    val painter =
        remember(containerColor, iconColor, cornerRadiusRatio) {
            ZenithIconPainter(
                bgColor = containerColor,
                boltColor = iconColor,
                cornerRadiusRatio = cornerRadiusRatio,
            )
        }
    Image(
        painter = painter,
        contentDescription = null,
        modifier = modifier.size(size),
    )
}
