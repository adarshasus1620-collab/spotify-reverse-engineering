package com.tgknight.privatemusic.core.designsystem.glass

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

// A fixed outer meniscus, an inset reflected edge and a pair of opposing
// glints. The light is read in draw only, never during layout or cache setup.
internal fun Modifier.opticalFinish(shape: Shape, dark: Boolean, light: () -> Float) = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val circle = shape == CircleShape
    val bright = Color.White.copy(alpha = if (dark) 0.28f else 0.62f)
    val shade = Color.Black.copy(alpha = if (dark) 0.09f else 0.15f)
    val rim = Brush.linearGradient(
        0f to bright, 0.19f to bright.copy(alpha = 0.10f), 0.38f to shade,
        0.61f to Color.Transparent, 0.84f to bright, 1f to shade
    )
    val inner = Brush.verticalGradient(
        0f to shade, 0.28f to Color.Transparent, 0.75f to Color.Transparent,
        1f to Color.White.copy(alpha = if (dark) 0.09f else 0.22f)
    )
    val white = Color.White
    val edge = Brush.verticalGradient(
        0f to white.copy(alpha = 0.09f),
        (if (circle) 0.32f else 0.15f) to Color.Transparent,
        0.78f to Color.Transparent,
        0.94f to shade.copy(alpha = 0.035f),
        1f to white.copy(alpha = 0.07f)
    )
    // Half of the centered stroke is outside the clipped lens.
    val stroke = Stroke(1.dp.toPx().coerceAtLeast(1.5f))
    val inset = 4.dp.toPx().coerceAtMost(size.minDimension * 0.2f)
    val radius = (size.width * if (circle) 0.43f else 0.23f).coerceAtLeast(1f)
    val spot = Brush.radialGradient(
        listOf(white.copy(alpha = 0.34f), white.copy(alpha = 0.065f), Color.Transparent),
        center = Offset.Zero, radius = radius
    )
    val flatten = size.height * (if (circle) 0.24f else 0.105f) / radius
    onDrawBehind {
        if (size.isEmpty()) return@onDrawBehind
        drawRect(edge)
        scale(1f - inset / size.width, 1f - inset / size.height) {
            drawOutline(outline, inner, style = stroke)
        }
        drawOutline(outline, rim, style = stroke)
        val x = size.width * light().coerceIn(0.08f, 0.92f)
        translate(x, if (circle) size.height * 0.06f else 0f) {
            scale(1f, flatten, Offset.Zero) { drawCircle(spot, radius, Offset.Zero) }
        }
        translate(size.width - x, size.height - inset / 2) {
            scale(0.74f, flatten * 0.65f, Offset.Zero) { drawCircle(spot, radius, Offset.Zero, alpha = 0.58f) }
        }
    }
}
