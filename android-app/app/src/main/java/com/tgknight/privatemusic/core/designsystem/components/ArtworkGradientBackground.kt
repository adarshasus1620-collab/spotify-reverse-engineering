package com.tgknight.privatemusic.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.artwork.ArtworkPalette

@Composable
fun ArtworkGradientBackground(
    palette: ArtworkPalette,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val top = paletteColor(palette.dominant)
    val middle = paletteColor(palette.secondary)
    val bottom = paletteColor(palette.base)
    CompositionLocalProvider(LocalContentColor provides palette.foreground) {
        Box(
            modifier.drawWithCache {
                val wash = Brush.verticalGradient(
                    0f to top.value, 0.58f to middle.value, 1f to bottom.value
                )
                onDrawBehind { drawRect(wash) }
            },
            content = content
        )
    }
}

@Composable
private fun paletteColor(color: Color): State<Color> = animateColorAsState(
    targetValue = color,
    animationSpec = when (LocalMusicMotion.current) {
        MusicMotion.DISABLED -> snap()
        MusicMotion.REDUCED -> tween(100)
        MusicMotion.STANDARD -> tween(280)
    },
    label = "cover palette"
)
