package com.tgknight.privatemusic.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.tgknight.privatemusic.core.designsystem.adaptive.WindowWidth
import com.tgknight.privatemusic.core.designsystem.glass.supportsDockBlur
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.ui.theme.musicTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicDesignTokensTest {
    @Test
    fun dockUsesReferenceRedAndRespectsOtherAccentsAndLightContrast() {
        assertEquals(Color(0xFFFF334A), musicColors(true, AccentColor.RED).dockAccent)
        for (accent in AccentColor.entries) {
            val light = musicColors(false, accent)
            assertEquals(light.primary, light.dockAccent)
            if (accent != AccentColor.RED) {
                assertEquals(Color(accent.argb), musicColors(true, accent).dockAccent)
            }
        }
    }

    @Test
    fun backdropDiffusionRequiresPlatformBlurAndSufficientRenderingBudget() {
        for (quality in GlassQuality.entries) {
            assertEquals(false, supportsDockBlur(24, quality))
            assertEquals(false, supportsDockBlur(30, quality))
            assertEquals(quality != GlassQuality.LIGHTWEIGHT, supportsDockBlur(31, quality))
        }
        assertEquals(false, supportsDockBlur(37, GlassQuality.LIGHTWEIGHT))
    }

    @Test
    fun redPaletteFollowsAppearanceAndGlassIsTranslucent() {
        val light = musicColors(false, AccentColor.RED)
        val dark = musicColors(true, AccentColor.RED)
        assertEquals(Color(0xFFE82049), light.primary)
        assertEquals(Color(0xFFFF375F), dark.primary)
        assertEquals(Color.White, light.background)
        assertEquals(Color.Black, dark.background)
        for (isDark in listOf(true, false)) {
            val tint = glassTokens(isDark).tint
            assertTrue(tint.alpha > 0f && tint.alpha < 1f)
        }
    }

    @Test
    fun typographyScalesWithinTheApprovedTitleRange() {
        val titles = WindowWidth.entries.map { musicTypography(it).headlineMedium.fontSize }
        assertEquals(listOf(34.sp, 36.sp, 38.sp, 38.sp, 40.sp), titles)
    }

    @Test
    fun motionRespectsDisabledAndReducedDurationScales() {
        assertEquals(MusicMotion.DISABLED, MusicMotion.forScale(0f))
        assertEquals(MusicMotion.REDUCED, MusicMotion.forScale(0.5f))
        assertEquals(MusicMotion.STANDARD, MusicMotion.forScale(1f))
        assertEquals(MusicMotion.STANDARD, MusicMotion.forScale(2f))
    }

    @Test
    fun constrainedRenderingAlwaysUsesTheLightweightPath() {
        val light = GlassQuality.LIGHTWEIGHT
        assertEquals(light, assessGlassQuality(24, true, false, 512, 800_000))
        assertEquals(light, assessGlassQuality(37, false, false, 512, 800_000))
        assertEquals(light, assessGlassQuality(37, true, true, 512, 800_000))
        assertEquals(light, assessGlassQuality(31, true, false, 128, 800_000))
        assertEquals(light, assessGlassQuality(33, true, false, 256, 4_000_000))
    }

    @Test
    fun enhancedQualityRequiresExplicitPerformanceValidation() {
        assertEquals(GlassQuality.STANDARD, assessGlassQuality(37, true, false, 512, 2_000_000))
        assertEquals(GlassQuality.STANDARD, assessGlassQuality(30, true, false, 512, 2_000_000, true))
        assertEquals(GlassQuality.ENHANCED, assessGlassQuality(31, true, false, 512, 2_000_000, true))
    }
}
