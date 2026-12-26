package com.tgknight.privatemusic.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout

// A null callback exposes a read-only, disabled range with no seek action.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSlider(
    fraction: Float,
    description: String,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    railColor: Color = color.copy(alpha = 0.24f),
    onChange: ((Float) -> Unit)? = null,
    onFinished: (() -> Unit)? = null
) {
    val value = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
    val bounds = modifier.fillMaxWidth().height(LocalMusicLayout.current.spacing.touchTarget)
        .semantics { contentDescription = description }
    if (onChange == null) {
        PlaybackRail(value, color, railColor, bounds.progressSemantics(value).semantics { disabled() })
    } else {
        Slider(
            value = value, onValueChange = onChange, onValueChangeFinished = onFinished, modifier = bounds,
            thumb = {},
            track = { PlaybackRail(it.value, color, railColor, Modifier.fillMaxWidth().height(14.dp), showThumb = true) }
        )
    }
}

@Composable
private fun PlaybackRail(
    value: Float,
    color: Color,
    railColor: Color,
    modifier: Modifier,
    showThumb: Boolean = false
) {
    Canvas(modifier) {
        val thickness = 4.dp.toPx().coerceAtMost(size.height)
        val radius = CornerRadius(thickness / 2)
        val top = (size.height - thickness) / 2
        drawRoundRect(railColor, Offset(0f, top), Size(size.width, thickness), radius)
        drawRoundRect(
            Color.White.copy(alpha = 0.18f), Offset(radius.x, top),
            Size((size.width - thickness).coerceAtLeast(0f), 0.7.dp.toPx()), radius
        )
        val width = value * size.width
        val start = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
        if (width > 0f) drawRoundRect(color, Offset(start, top), Size(width, thickness), radius)
        if (showThumb) {
            val thumb = Offset(if (layoutDirection == LayoutDirection.Rtl) start else width, center.y)
            drawCircle(color.copy(alpha = 0.30f), 7.dp.toPx(), thumb)
            drawCircle(color, 5.dp.toPx(), thumb)
        }
    }
}
