package com.tgknight.privatemusic.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.adaptive.rememberWindowLayout
import com.tgknight.privatemusic.core.designsystem.artwork.LocalArtworkCache
import com.tgknight.privatemusic.core.designsystem.artwork.rememberArtworkCache
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.ui.theme.musicTypography

@Composable
fun PrivateMusicTheme(
    darkTheme: Boolean,
    accentColor: AccentColor,
    content: @Composable () -> Unit
) {
    val layout = rememberWindowLayout()
    val typography = remember(layout.widthClass) { musicTypography(layout.widthClass) }
    val colors = remember(darkTheme, accentColor) { musicColors(darkTheme, accentColor) }

    CompositionLocalProvider(
        LocalArtworkCache provides rememberArtworkCache(),
        LocalMusicLayout provides layout,
        LocalGlassTokens provides glassTokens(darkTheme),
        LocalGlassQuality provides currentGlassQuality(),
        LocalMusicMotion provides currentMotionPolicy()
    ) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
