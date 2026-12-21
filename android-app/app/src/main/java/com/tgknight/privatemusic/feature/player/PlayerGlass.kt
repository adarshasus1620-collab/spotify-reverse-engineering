package com.tgknight.privatemusic.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.GlassTokens
import com.tgknight.privatemusic.core.designsystem.LocalGlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassTokens
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.glass.GlassIconButton
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface

// This material is scoped to Now Playing. Dock and collection glass retain their own tokens.
@Composable
internal fun PlayerGlassButton(
    glyph: MusicGlyph,
    description: String,
    selected: Boolean? = null,
    diameter: Dp = 42.dp,
    iconSize: Dp = 22.dp,
    onClick: (() -> Unit)? = null
) {
    val play = glyph == MusicGlyph.Play
    val ink = LocalContentColor.current
    val dark = ink == Color.White
    val accent = MaterialTheme.colorScheme.primary
    val simple = LocalGlassQuality.current == GlassQuality.LIGHTWEIGHT
    val active = onClick != null
    val edge = if (active) 32.dp + LocalMusicLayout.current.spacing.artworkRadius else diameter
    val tokens = remember(dark, play, accent) {
        GlassTokens(
            tint = when {
                play -> Color.White.copy(alpha = if (dark) 0.73f else 0.64f)
                dark -> Color(0x26111824)
                else -> Color(0x66FFFFFF)
            },
            topHighlight = Color.White.copy(alpha = if (play) 0.92f else 0.62f),
            bottomShade = Color.Black.copy(alpha = if (dark) 0.18f else 0.11f),
            selection = accent.copy(alpha = 0.16f)
        )
    }
    val tint = when {
        play -> Color(0xFF10131C)
        selected == true -> accent
        active -> ink
        else -> ink.copy(alpha = 0.68f)
    }

    CompositionLocalProvider(LocalGlassTokens provides tokens) {
        Box(contentAlignment = Alignment.Center) {
            // The specular rim stays put as the active button face springs inward.
            Box(
                Modifier.size(edge)
                    .shadow(if (play) 7.dp else if (simple) 0.dp else 2.dp, CircleShape, clip = false)
                    .lensLight(dark, play, simple, accent)
            )
            if (onClick != null) {
                GlassIconButton(glyph, description, onClick, isSelected = selected, tint = tint)
            } else {
                // Deliberately omit a clickable modifier, including its accessibility action.
                LiquidGlassSurface(
                    Modifier.size(edge).semantics {
                        contentDescription = description
                        role = Role.Button
                        disabled()
                    },
                    shape = CircleShape
                ) {
                    MusicIcon(glyph, Modifier.align(Alignment.Center).size(iconSize), tint)
                }
            }
        }
    }
}

private fun Modifier.lensLight(dark: Boolean, play: Boolean, simple: Boolean, accent: Color) =
    drawWithCache {
        val white = Color.White
        val reflection = Brush.linearGradient(
            0f to white.copy(alpha = 0.62f),
            0.29f to white.copy(alpha = if (play) 0.42f else 0.16f),
            0.57f to white.copy(alpha = 0.045f),
            1f to lerp(white, accent, if (play) 0.34f else 0.10f).copy(alpha = 0.31f)
        )
        val rim = Brush.linearGradient(
            0f to white.copy(alpha = 0.96f), 0.23f to white.copy(alpha = 0.16f),
            0.6f to Color.Black.copy(alpha = if (dark) 0.12f else 0.22f),
            1f to white.copy(alpha = 0.76f)
        )
        val pool = if (simple && !play) null else Brush.radialGradient(
            listOf(white.copy(alpha = if (play) 0.56f else 0.22f), Color.Transparent),
            center = Offset(size.width * 0.58f, size.height * 1.16f), radius = size.height * 0.56f
        )
        val stroke = Stroke((if (play) 1.4.dp else 0.9.dp).toPx())
        onDrawBehind {
            drawCircle(reflection)
            if (pool != null) drawCircle(pool)
            drawCircle(rim, radius = size.minDimension / 2 - stroke.width / 2, style = stroke)
        }
    }
