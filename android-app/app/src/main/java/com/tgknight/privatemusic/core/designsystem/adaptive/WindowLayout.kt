package com.tgknight.privatemusic.core.designsystem.adaptive

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

// Also usable by isolated screen previews and tests without the application host.
val LocalMusicLayout = compositionLocalOf { AdaptiveLayoutPolicy.resolve(0.dp, 0.dp) }

@Composable
internal fun rememberWindowLayout(): AdaptiveLayoutInfo {
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val bounds = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val horizontal = bounds.getLeft(density, direction) + bounds.getRight(density, direction)
    val vertical = bounds.getTop(density) + bounds.getBottom(density)
    return remember(window, density.density, density.fontScale, horizontal, vertical) {
        with(density) {
            AdaptiveLayoutPolicy.resolve(
                width = window.width.toDp(),
                height = window.height.toDp(),
                fontScale = fontScale,
                horizontalInsets = horizontal.toDp(),
                verticalInsets = vertical.toDp()
            )
        }
    }
}
