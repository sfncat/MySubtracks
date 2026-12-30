package com.subtracks.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import com.subtracks.di.AppContainer

data class ArtworkColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
)

@Composable
fun rememberArtworkColors(
    container: AppContainer,
    sourceId: Long,
    coverArt: String?,
): ArtworkColors? {
    val colors by produceState<ArtworkColors?>(initialValue = null, sourceId, coverArt) {
        val bitmap = container.coverArtLoader.load(sourceId, coverArt, thumbnail = true)
        value = bitmap?.let(::artworkColors)
    }
    return colors
}

fun artworkColors(bitmap: ImageBitmap): ArtworkColors? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val pixels = bitmap.toPixelMap()
    val stepX = (width / 12).coerceAtLeast(1)
    val stepY = (height / 12).coerceAtLeast(1)
    var sumR = 0f
    var sumG = 0f
    var sumB = 0f
    var weight = 0f
    var bestColor: Color? = null
    var bestScore = 0f
    var y = 0
    while (y < height) {
        var x = 0
        while (x < width) {
            val c = pixels[x, y]
            val maxC = maxOf(c.red, c.green, c.blue)
            val minC = minOf(c.red, c.green, c.blue)
            val saturation = maxC - minC
            val brightness = (c.red + c.green + c.blue) / 3f
            if (brightness in 0.08f..0.92f) {
                val w = 0.15f + saturation
                sumR += c.red * w
                sumG += c.green * w
                sumB += c.blue * w
                weight += w
                val score = saturation * (1f - kotlin.math.abs(brightness - 0.5f))
                if (score > bestScore) {
                    bestScore = score
                    bestColor = Color(c.red, c.green, c.blue)
                }
            }
            x += stepX
        }
        y += stepY
    }
    if (weight <= 0f) return null
    val average = Color(sumR / weight, sumG / weight, sumB / weight)
    val seed = if (bestScore > 0.12f && bestColor != null) bestColor else average
    val white = Color.White
    val black = Color.Black
    return ArtworkColors(
        primary = mix(seed, white, 0.35f),
        onPrimary = mix(seed, black, 0.7f),
        primaryContainer = mix(seed, black, 0.45f),
        onPrimaryContainer = mix(seed, white, 0.82f),
        surface = mix(seed, black, 0.88f),
        surfaceVariant = mix(seed, black, 0.72f),
        onSurface = mix(seed, white, 0.92f),
        onSurfaceVariant = mix(seed, white, 0.65f),
    )
}

private fun mix(a: Color, b: Color, t: Float): Color =
    Color(
        red = (a.red + (b.red - a.red) * t).coerceIn(0f, 1f),
        green = (a.green + (b.green - a.green) * t).coerceIn(0f, 1f),
        blue = (a.blue + (b.blue - a.blue) * t).coerceIn(0f, 1f),
        alpha = 1f,
    )
