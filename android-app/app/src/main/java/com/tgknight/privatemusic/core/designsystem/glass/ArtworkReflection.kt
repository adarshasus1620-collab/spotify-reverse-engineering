package com.tgknight.privatemusic.core.designsystem.glass

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.core.graphics.scale
import com.tgknight.privatemusic.core.designsystem.artwork.LocalArtworkCache
import com.tgknight.privatemusic.core.designsystem.artwork.PreviewArtwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalReflection = compositionLocalOf<Bitmap?> { null }

// Shared by both dock shapes. Only the five local covers are eligible. The
// tiny sample discards detail before interpolation, without a screen capture.
@Composable
internal fun rememberReflection(trackId: String): Bitmap? {
    val cache = LocalArtworkCache.current ?: return null
    val art = PreviewArtwork.forTrack(trackId) ?: return null
    var map by remember(cache, art) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(cache, art) {
        val sample = cache.load(art, 128) ?: return@LaunchedEffect
        map = withContext(Dispatchers.Default) { sample.scale(96, 36, filter = true) }
    }
    return map
}

internal const val COLUMNS = 16
internal const val ROWS = 8

// Positive derivative throughout the lens. Compress texels at both edges
// and magnify the middle without allowing adjacent triangles to fold over.
private fun bend(t: Float) = t + 0.72f * t * (1f - t) * (2f * t - 1f)

internal fun reflectionMesh(width: Float, height: Float, mirrored: Boolean): FloatArray {
    val vertices = FloatArray(2 * (COLUMNS + 1) * (ROWS + 1))
    var i = 0
    for (row in 0..ROWS) {
        val y = bend(row.toFloat() / ROWS)
        for (col in 0..COLUMNS) {
            val x = bend(col.toFloat() / COLUMNS)
            val bow = 0.52f * y * (1f - y) * (1f - 4f * x * (1f - x))
            vertices[i++] = x * width
            vertices[i++] = (if (mirrored) 1f - y - bow else y + bow) * height
        }
    }
    return vertices
}

internal fun Modifier.reflection(
    map: Bitmap?,
    mirrored: Boolean,
    strength: Float,
    light: () -> Float
): Modifier {
    if (map == null) return this
    return drawWithCache {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (255 * strength).toInt() }
        val overscan = size.width * 0.12f
        val vertices = reflectionMesh(size.width + overscan, size.height, mirrored)
        onDrawBehind {
            translate(left = -overscan * light().coerceIn(0f, 1f)) {
                drawIntoCanvas {
                    it.nativeCanvas.drawBitmapMesh(map, COLUMNS, ROWS, vertices, 0, null, 0, paint)
                }
            }
        }
    }
}
