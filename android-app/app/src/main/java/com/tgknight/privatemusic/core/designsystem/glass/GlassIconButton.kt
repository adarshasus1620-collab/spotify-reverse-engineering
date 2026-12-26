package com.tgknight.privatemusic.core.designsystem.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.dockAccent

@Composable
fun GlassIconButton(
    glyph: MusicGlyph,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isSelected: Boolean? = null,
    artworkTint: Color? = null,
    floatingDiameter: Dp? = null,
    role: Role = Role.Button,
    tint: Color = if (isSelected == true) MaterialTheme.colorScheme.primary else LocalContentColor.current,
    controlDiameter: Dp? = null,
    controlIconSize: Dp? = null
) {
    val spacing = LocalMusicLayout.current.spacing
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val motion = LocalMusicMotion.current
    val scale = animateFloatAsState(
        if (pressed && motion == MusicMotion.STANDARD) 0.92f else 1f,
        animationSpec = if (motion == MusicMotion.STANDARD) spring(0.88f, 800f) else snap(),
        label = "glass press"
    )
    Box(
        modifier.sizeIn(minWidth = spacing.touchTarget, minHeight = spacing.touchTarget)
            .then(if (floatingDiameter == null) Modifier.clip(CircleShape) else Modifier)
            .then(
                if (focused && floatingDiameter != null) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                } else Modifier
            )
            .semantics { if (isSelected != null) selected = isSelected }
            .clickable(
                interactionSource = source,
                indication = if (floatingDiameter == null) androidx.compose.foundation.LocalIndication.current else null,
                enabled = enabled, role = role, onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            modifier = Modifier.size(controlDiameter ?: floatingDiameter ?: (32.dp + spacing.artworkRadius)).graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
            shape = CircleShape,
            artworkTint = artworkTint,
            selected = isSelected == true || pressed,
            floating = floatingDiameter != null,
            lightPosition = {
                if (motion == MusicMotion.STANDARD) 0.30f + (1f - scale.value) * 4f else 0.30f
            }
        ) {
            if (floatingDiameter != null) {
                val accent = MaterialTheme.colorScheme.dockAccent
                val strength = animateFloatAsState(
                    if (isSelected == true || pressed) 1f else 0f,
                    motion.selection, label = "search highlight"
                )
                Box(
                    Modifier.matchParentSize().drawWithCache {
                        val light = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.08f), accent.copy(alpha = 0.27f)),
                            center = Offset(size.width / 2, size.height * 0.24f),
                            radius = size.height * 0.88f
                        )
                        onDrawBehind { drawRect(light, alpha = strength.value.coerceIn(0f, 1f)) }
                    }
                )
            }
            MusicIcon(
                glyph, Modifier.align(Alignment.Center).size(
                    controlIconSize ?: if (floatingDiameter != null) 24.dp else 20.dp + spacing.artworkRadius / 4
                ),
                tint = if (enabled) tint else tint.copy(alpha = 0.42f), description = description
            )
        }
    }
}
