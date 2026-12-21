package com.tgknight.privatemusic.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.domain.settings.AccentColor

@Immutable
data class GlassTokens(
    val tint: Color,
    val topHighlight: Color,
    val bottomShade: Color,
    val selection: Color
) {
    val edgeWidth get() = 0.75.dp
    val capsuleRadiusPercent get() = 50
}

private val darkGlass = GlassTokens(
    tint = Color(0xCC1C1C1E),
    topHighlight = Color(0x40FFFFFF),
    bottomShade = Color(0x33000000),
    selection = Color(0x29FFFFFF)
)
private val lightGlass = GlassTokens(
    tint = Color(0xD9FFFEFC),
    topHighlight = Color(0xE6FFFFFF),
    bottomShade = Color(0x14000000),
    selection = Color(0x12000000)
)

val LocalGlassTokens = compositionLocalOf { darkGlass }

// Match the warmer red of the illuminated tab. Keep the light appearance's
// contrast adjustment and every other selected palette unchanged.
internal val ColorScheme.dockAccent: Color
    get() = if (primary == Color(AccentColor.RED.argb)) Color(0xFFFF334A) else primary

// Small labels need more contrast than the illuminated icon on the same surface.
internal val ColorScheme.textAccent: Color
    get() = when (primary) {
        Color(AccentColor.RED.argb) -> Color(0xFFFF94A7)
        Color(0xFFE82049) -> Color(0xFFA41132)
        else -> primary
    }

internal fun glassTokens(dark: Boolean) = if (dark) darkGlass else lightGlass

private val darkPalette = darkColorScheme(
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0C0C0E),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF242426),
    surfaceContainerHighest = Color(0xFF2C2C2E),
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFFA1A1A6),
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFF38383A),
    secondary = Color(0xFFA1A1A6),
    secondaryContainer = Color(0xFF38383A),
    onSecondaryContainer = Color.White
)

private val lightPalette = lightColorScheme(
    background = Color.White,
    onBackground = Color(0xFF111113),
    surface = Color.White,
    onSurface = Color(0xFF111113),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F2F7),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF2F2F7),
    surfaceContainerHighest = Color(0xFFE5E5EA),
    surfaceVariant = Color(0xFFF2F2F7),
    onSurfaceVariant = Color(0xFF65656B),
    outline = Color(0xFF78787D),
    outlineVariant = Color(0xFFD1D1D6),
    secondary = Color(0xFF65656B),
    secondaryContainer = Color(0xFFE5E5EA),
    onSecondaryContainer = Color(0xFF111113)
)

internal fun musicColors(dark: Boolean, accent: AccentColor): ColorScheme {
    val primary = if (dark) Color(accent.argb) else when (accent) {
        AccentColor.RED -> Color(0xFFE82049)
        AccentColor.MINT -> Color(0xFF246B4D)
        AccentColor.BLUE -> Color(0xFF315E9B)
        AccentColor.LAVENDER -> Color(0xFF674B9B)
        AccentColor.CORAL -> Color(0xFF9A4D3D)
    }
    return (if (dark) darkPalette else lightPalette).copy(
        primary = primary,
        onPrimary = if (dark || accent == AccentColor.RED) Color.Black else Color.White,
        surfaceTint = primary
    )
}
