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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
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
    lightPosition: () -> Float = { 0.27f },
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val simple = LocalGlassQuality.current == GlassQuality.LIGHTWEIGHT
    val outline = shape ?: RoundedCornerShape(if (floating) 39 else tokens.capsuleRadiusPercent)
    if (floating) {
        DockGlass(modifier, outline, shape == null, artworkTint, lightPosition, content)
        return
    }
    if (outline == CircleShape) {
        val dark = tokens.tint.luminance() < 0.5f
        val body = if (artworkTint == null) tokens.tint else {
            artworkTint.copy(alpha = 0.14f).compositeOver(tokens.tint)
        }
        val fill = if (selected) tokens.selection.compositeOver(body) else body
        Box(
            modifier.clip(outline).background(fill).opticalFinish(outline, dark, lightPosition),
            content = content
        )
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

internal data class DockAppearance(
    val base: Color,
    val transmission: Float,
    val edgeTransmission: Float,
    val reflectionMix: Float,
    val guard: Color
)

internal fun dockAppearance(dark: Boolean, sampled: Boolean): DockAppearance {
    // Only clamp the luminance extremes behind the controls. Darken and Lighten
    // leave already-readable pixels unchanged, without a CPU brightness readback.
    val guard = if (dark) Color(0xFF31343B).copy(alpha = 0.77f)
        else Color(0xFFF3F5FC).copy(alpha = 0.8f)
    val base = if (dark) Color(0xFF343944) else Color(0xFFF7F9FF)
    return if (sampled) DockAppearance(base, if (dark) 0.69f else 0.64f, 0.91f, 0.035f, guard)
    else DockAppearance(base, 0.45f, 0.76f, 0f, guard)
}

@Composable
private fun DockGlass(
    modifier: Modifier,
    shape: Shape,
    mini: Boolean,
    artworkTint: Color?,
    light: () -> Float,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = LocalDockBackdrop.current
    val ground = MaterialTheme.colorScheme.background
    val dark = ground.luminance() < 0.5f
    val appearance = remember(dark, backdrop != null) { dockAppearance(dark, backdrop != null) }
    val highlight = sampledLight(backdrop?.plan?.lightHz ?: 0, light)
    // Only the processed body may reach the lens. The undercoat protects against
    // sharp text on the first layout, on a resize or after a rendering failure.
    Box(
        modifier.shadow(3.dp, shape, clip = false).clip(shape).background(ground)
            .pointerInput(Unit) {}
    ) {
        backdrop?.Diffusion(Modifier.matchParentSize(), mini)
        Box(
            Modifier.matchParentSize()
                .reflection(if (mini) LocalReflection.current else null, false, appearance.reflectionMix, highlight)
                .drawWithCache {
                    val face = appearance.base.copy(alpha = 1f - appearance.transmission)
                    val edge = appearance.base.copy(alpha = 1f - appearance.edgeTransmission)
                    val wash = Brush.verticalGradient(0f to edge, 0.16f to face, 0.83f to face, 1f to edge)
                    val guard = appearance.guard
                    val clear = guard.copy(alpha = 0f)
                    val protection = Brush.verticalGradient(
                        0f to clear, 0.15f to guard, 0.86f to guard, 1f to clear
                    )
                    val pool = artworkTint?.let {
                        Brush.radialGradient(
                            listOf(it.copy(alpha = 0.065f), it.copy(alpha = 0f)),
                            center = Offset(size.width * 0.14f, size.height * 0.85f),
                            radius = (size.width * 0.43f).coerceAtLeast(1f)
                        )
                    }
                    onDrawBehind {
                        drawRect(wash)
                        if (pool != null) drawRect(pool)
                        drawRect(protection, blendMode = if (dark) BlendMode.Darken else BlendMode.Lighten)
                    }
                }
                .opticalFinish(shape, dark, highlight)
        )
        content()
    }
}
