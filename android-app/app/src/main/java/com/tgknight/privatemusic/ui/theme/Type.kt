package com.tgknight.privatemusic.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tgknight.privatemusic.core.designsystem.adaptive.WindowWidth

// Keep sizes in sp. Android applies the user's text scale separately.
internal fun musicTypography(width: WindowWidth): Typography {
    val step = when (width) {
        WindowWidth.COMPACT -> 0
        WindowWidth.MEDIUM -> 1
        WindowWidth.EXPANDED, WindowWidth.LARGE -> 2
        WindowWidth.EXTRA_LARGE -> 3
    }
    val body = step.coerceAtMost(1)
    val secondary = step.coerceAtMost(2)
    fun style(size: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size + if (size >= 22) 7 else 5).sp,
        letterSpacing = tracking.sp
    )

    return Typography(
        headlineMedium = style(34 + 2 * step, FontWeight.Bold, -0.6),
        headlineSmall = style(23 + 3 * step, FontWeight.SemiBold, -0.3),
        titleLarge = style(22 + step, FontWeight.Bold, -0.3),
        titleMedium = style(17 + body, FontWeight.SemiBold),
        titleSmall = style(16 + body, FontWeight.Medium),
        bodyLarge = style(16 + body, FontWeight.Normal),
        bodyMedium = style(14 + secondary, FontWeight.Normal),
        bodySmall = style(13 + secondary, FontWeight.Normal),
        labelLarge = style(15 + body, FontWeight.Medium),
        labelMedium = style(12 + body, FontWeight.Medium),
        labelSmall = style(11 + body, FontWeight.Medium)
    )
}

// Compatibility for the original template theme.
val Typography = musicTypography(WindowWidth.COMPACT)
