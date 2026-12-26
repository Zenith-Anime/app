package com.ineedmypills.zenith.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import coil3.Image
import com.ineedmypills.zenith.ui.graphics.toComposeImageBitmap
import com.kmpalette.palette.graphics.Palette

public object PaletteExtractor {
    public fun extractVibrantColor(imageBitmap: ImageBitmap): Color? =
        try {
            val palette = Palette.from(imageBitmap).generate()
            val rgb =
                palette.vibrantSwatch?.rgb
                    ?: palette.lightVibrantSwatch?.rgb
                    ?: palette.darkVibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: palette.mutedSwatch?.rgb
            rgb?.let { Color(it) }
        } catch (_: Exception) {
            null
        }

    public fun extractPalette(image: Image): Color? {
        val imageBitmap = image.toComposeImageBitmap() ?: return null
        return extractVibrantColor(imageBitmap)
    }
}
