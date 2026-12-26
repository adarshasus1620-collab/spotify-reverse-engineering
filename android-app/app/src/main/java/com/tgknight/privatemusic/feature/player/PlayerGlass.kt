package com.tgknight.privatemusic.feature.player

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
    val play = glyph == MusicGlyph.Play || glyph == MusicGlyph.Pause
    val ink = LocalContentColor.current
    val dark = ink == Color.White
    val accent = MaterialTheme.colorScheme.primary
    val simple = LocalGlassQuality.current == GlassQuality.LIGHTWEIGHT
    val active = onClick != null
    val tokens = remember(dark, play, accent) {
        GlassTokens(
            tint = when {
                play -> Color.White.copy(alpha = if (dark) 0.66f else 0.56f)
                dark -> Color(0x3D111824)
                else -> Color(0x52FFFFFF)
            },
            topHighlight = Color.White.copy(alpha = if (play) 0.42f else 0.28f),
            bottomShade = Color.Black.copy(alpha = if (dark) 0.09f else 0.06f),
            selection = accent.copy(alpha = 0.12f)
        )
    }
    val tint = when {
        play -> Color(0xFF10131C)
        selected == true -> accent
        active -> ink
        else -> ink.copy(alpha = 0.68f)
    }

    CompositionLocalProvider(LocalGlassTokens provides tokens) {
        if (onClick != null) {
            GlassIconButton(glyph, description, onClick, isSelected = selected, tint = tint,
                controlDiameter = if (play || glyph == MusicGlyph.Next || glyph == MusicGlyph.Previous) diameter else null,
                controlIconSize = if (play || glyph == MusicGlyph.Next || glyph == MusicGlyph.Previous) iconSize else null)
        } else {
            // The same optical finish as the active buttons, without a clickable action.
            LiquidGlassSurface(
                Modifier.size(diameter)
                    .shadow(if (play) 6.dp else if (simple) 0.dp else 2.dp, CircleShape, clip = false)
                    .semantics {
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
