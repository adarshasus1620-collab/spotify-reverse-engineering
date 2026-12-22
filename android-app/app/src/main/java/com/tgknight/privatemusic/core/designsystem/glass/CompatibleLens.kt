package com.tgknight.privatemusic.core.designsystem.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

// API 24–30 and failed platform effects. The entire tap pass runs in the
// reduced strip. At most one temporary alpha layer is active at any time.
internal fun DrawScope.blurStrip(source: GraphicsLayer, radius: Float) {
    val step = radius.coerceIn(0.75f, 4f)
    drawLayer(source)
    val canvas = drawContext.canvas.nativeCanvas
    for (i in 1..8) {
        val x = when (i) {
            1, 5, 7 -> -step
            2, 6, 8 -> step
            else -> 0f
        }
        val y = when (i) {
            3, 5, 6 -> -step
            4, 7, 8 -> step
            else -> 0f
        }
        // A running mean of the center and its eight neighbors.
        val checkpoint = canvas.saveLayerAlpha(0f, 0f, size.width, size.height, 255 / (i + 1))
        try {
            translate(x, y) { drawLayer(source) }
        } finally {
            canvas.restoreToCount(checkpoint)
        }
    }
}

// The compatibility lens uses five non-overlapping patches of the same
// softened source. Inset sampling bends each edge without a bitmap readback.
internal inline fun DrawScope.drawLens(mode: Displacement, draw: DrawScope.() -> Unit) {
    if (mode != Displacement.BANDS) {
        draw()
        return
    }
    val width = size.width
    val height = size.height
    val band = minOf(8.dp.toPx(), size.minDimension * 0.16f)
    // Magnify about each interior seam so the displacement falls to zero
    // where the border meets the undistorted reading area.
    val magnification = 1.45f
    clipRect(0f, 0f, width, band) {
        scale(1f, magnification, Offset(0f, band)) { draw() }
    }
    clipRect(0f, height - band, width, height) {
        scale(1f, magnification, Offset(0f, height - band)) { draw() }
    }
    clipRect(0f, band, band, height - band) {
        scale(magnification, 1f, Offset(band, 0f)) { draw() }
    }
    clipRect(width - band, band, width, height - band) {
        scale(magnification, 1f, Offset(width - band, 0f)) { draw() }
    }
    clipRect(band, band, width - band, height - band) { draw() }
}
