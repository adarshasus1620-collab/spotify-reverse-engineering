package com.tgknight.privatemusic.feature.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.glassTokens
import com.tgknight.privatemusic.core.designsystem.musicColors
import com.tgknight.privatemusic.core.designsystem.textAccent
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.domain.settings.UserPreferences
import com.tgknight.privatemusic.feature.navigation.AppUiState
import com.tgknight.privatemusic.feature.navigation.MusicTab
import com.tgknight.privatemusic.feature.navigation.activeTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPolicyTest {
    @Test
    fun disablingSystemAppearanceKeepsTheCurrentLightOrDarkMode() {
        assertEquals(ThemeMode.DARK, appearanceMode(automatic = false, dark = true))
        assertEquals(ThemeMode.LIGHT, appearanceMode(automatic = false, dark = false))
        for (dark in listOf(true, false)) assertEquals(ThemeMode.SYSTEM, appearanceMode(true, dark))
    }

    @Test
    fun privacyDetailUsesRemainingPaneWidthAndTextScale() {
        assertFalse(fitsSettingsDetail(360.dp, 1f))
        assertFalse(fitsSettingsDetail(719.dp, 0.8f))
        assertTrue(fitsSettingsDetail(720.dp, 1f))
        assertFalse(fitsSettingsDetail(900.dp, 1.5f))
        assertTrue(fitsSettingsDetail(1440.dp, 2f))
    }

    @Test
    fun privacyKeepsTheSettingsTabAndReturnsWithPreferencesIntact() {
        val settings = AppUiState(preferences = UserPreferences(ThemeMode.SYSTEM, AccentColor.MINT))
            .navigate(AppDestination.Settings)
        val privacy = settings.navigate(AppDestination.Privacy)
        assertEquals(MusicTab.SETTINGS, privacy.activeTab)
        assertEquals(settings, privacy.navigate(AppDestination.Privacy).goBack())
    }

    @Test
    fun settingsTextHasContrastOnGroupedSurfacesInBothThemes() {
        for (dark in listOf(true, false)) {
            for (accent in AccentColor.entries) {
                val colors = musicColors(dark, accent)
                val card = glassTokens(dark).tint.compositeOver(colors.surfaceContainerLow)
                for (ink in listOf(colors.onSurface, colors.onSurfaceVariant, colors.textAccent)) {
                    assertTrue("$accent text on $card", contrast(ink, card) >= 4.5f)
                }
                assertTrue(contrast(colors.onPrimary, colors.primary) >= 4.5f)
                assertTrue(contrast(Color.Black, Color(accent.argb)) >= 4.5f)
            }
        }
    }

    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }
}
