package com.tgknight.privatemusic.core.designsystem.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassTokens

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    artworkTint: Color? = null,
    selected: Boolean = false,
    floating: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val simple = LocalGlassQuality.current == GlassQuality.LIGHTWEIGHT
    val outline = shape ?: RoundedCornerShape(if (floating) 39 else tokens.capsuleRadiusPercent)
    if (floating) {
        DockGlass(modifier, outline, artworkTint, simple, content)
        return
    }
    val fill = remember(tokens, simple, artworkTint, selected) {
        val tint = tokens.tint
        val tinted = if (artworkTint != null && !simple) {
            artworkTint.copy(alpha = 0.12f).compositeOver(tint)
        } else tint
        val body = if (selected) tokens.selection.compositeOver(tinted) else tinted
        val top = tokens.topHighlight.copy(alpha = 0.08f).compositeOver(body)
        val base = tokens.bottomShade.copy(alpha = 0.045f).compositeOver(body)
        if (simple) Brush.verticalGradient(listOf(top, base))
        else Brush.verticalGradient(0f to top, 0.32f to body, 0.91f to base, 1f to body)
    }
    val rim = remember(tokens, simple) {
        if (simple) Brush.verticalGradient(listOf(tokens.topHighlight, tokens.bottomShade))
        else Brush.linearGradient(
            0f to tokens.topHighlight, 0.42f to tokens.selection,
            0.68f to tokens.bottomShade, 1f to tokens.topHighlight
        )
    }
    Box(modifier.clip(outline).background(fill).border(tokens.edgeWidth, rim, outline), content = content)
}

@Composable
private fun DockGlass(
    modifier: Modifier,
    shape: Shape,
    artworkTint: Color?,
    simple: Boolean,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = LocalDockBackdrop.current
    val tokens = LocalGlassTokens.current
    val ground = MaterialTheme.colorScheme.background
    val dark = ground == Color.Black
    val search = shape == CircleShape
    val rim = remember(dark) {
        val glint = Color.White.copy(alpha = if (dark) 0.32f else 0.95f)
        val shade = Color.Black.copy(alpha = if (dark) 0.08f else 0.18f)
        Brush.linearGradient(
            0f to glint, 0.31f to shade, 0.64f to glint.copy(alpha = 0.16f),
            0.82f to shade, 1f to glint
        )
    }

    // Block a second, sharp copy of the list below the diffused one. On the
    // lightweight path the undercoat limits raw contrast to at most 2%.
    val backing = ground.copy(alpha = if (backdrop == null) 0.98f else 1f)
    Box(
        modifier.shadow(if (simple) 3.dp else 7.dp, shape, clip = false)
            .clip(shape).background(backing).border(tokens.edgeWidth, rim, shape)
            .pointerInput(Unit) {} // Shield gaps and disabled buttons from taps on the list.
    ) {
        backdrop?.Diffusion(Modifier.matchParentSize())
        Box(
            Modifier.matchParentSize().drawWithCache {
                val glass = when {
                    !dark -> Color(0xFFF5F6FA)
                    search -> Color(0xFF4B4B4F)
                    artworkTint != null -> Color(0xFF35373B)
                    else -> Color(0xFF242427)
                }
                val body = glass.copy(alpha = if (dark) 0.83f else 0.88f)
                val white = Color.White
                val fill = Brush.verticalGradient(
                    0f to white.copy(alpha = 0.22f).compositeOver(body),
                    0.16f to white.copy(alpha = 0.035f).compositeOver(body),
                    0.49f to body,
                    0.82f to body,
                    1f to white.copy(alpha = 0.14f).compositeOver(body)
                )
                val reflection = Brush.horizontalGradient(
                    0f to white.copy(alpha = 0.10f),
                    0.14f to Color.Transparent,
                    0.48f to Color.Transparent,
                    0.7f to white.copy(alpha = if (artworkTint == null) 0.035f else 0.11f),
                    0.95f to Color.Transparent,
                    1f to white.copy(alpha = 0.08f)
                )
                val pool = artworkTint?.let {
                    Brush.radialGradient(
                        listOf(it.copy(alpha = if (dark) 0.33f else 0.13f), it.copy(alpha = 0f)),
                        center = Offset(size.width * 0.23f, size.height * 0.8f),
                        radius = size.width * 0.46f
                    )
                }
                onDrawBehind {
                    drawRect(fill)
                    if (pool != null) drawRect(pool)
                    drawRect(reflection)
                }
            }
        )
        content()
    }
}
