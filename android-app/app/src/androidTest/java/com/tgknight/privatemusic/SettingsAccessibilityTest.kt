package com.tgknight.privatemusic

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.domain.settings.UserPreferences
import com.tgknight.privatemusic.feature.settings.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsAccessibilityTest {
    @get:Rule val compose = createComposeRule()

    private fun render(scale: Float) {
        compose.setContent {
            var preferences by remember { mutableStateOf(UserPreferences(ThemeMode.SYSTEM, AccentColor.MINT)) }
            var privacy by remember { mutableStateOf(false) }
            PrivateMusicTheme(preferences.themeMode == ThemeMode.DARK, preferences.accentColor) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, scale),
                    LocalMusicMotion provides MusicMotion.DISABLED
                ) {
                    Box(Modifier.size(280.dp, 300.dp)) {
                        SettingsScreen(
                            PaddingValues(), preferences,
                            { preferences = preferences.copy(themeMode = it) },
                            { preferences = preferences.copy(accentColor = it) },
                            { privacy = it == AppDestination.Privacy },
                            privacyOpen = privacy, onBack = { privacy = false }
                        )
                    }
                }
            }
        }
    }

    @Test
    fun systemSwitchAndNamedSwatchesExposeSelectionAndTouchTargets() {
        render(1f)
        val system = compose.onNodeWithText("Follow system")
        system.assertIsOn().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Dark").performScrollTo().performClick().assertIsSelected()
        system.assertIsOff().performScrollTo().performClick().assertIsOn()
        compose.onNodeWithContentDescription("Mint").assertIsSelected()
        for (name in listOf("Blue", "Lavender", "Mint", "Red", "Coral")) {
            compose.onNodeWithContentDescription(name).performScrollTo()
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
                .performClick().assertIsSelected()
        }
    }

    @Test
    fun dashboardMatchesPackagedNetworkAndBackupConfiguration() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(Manifest.permission.INTERNET))
        assertEquals(0, app.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        render(1f)
        compose.onNodeWithText("Audio playback").performScrollTo()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        compose.onNodeWithText("Open privacy dashboard").performScrollTo().performClick()
        for (id in listOf(R.string.privacy_backup_detail, R.string.privacy_network_detail, R.string.privacy_filter_detail)) {
            compose.onNodeWithText(app.getString(id)).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun largeTypeKeepsPrivacyReachableAndFilteringInformational() {
        render(2f)
        compose.onNodeWithText("Light").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Open privacy dashboard").performScrollTo().performClick()
        compose.onNodeWithText("Local storage").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Internet access").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Unavailable").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        compose.onNodeWithText("Back to settings").performScrollTo().performClick()
        compose.onNodeWithText("Light").performScrollTo().assertIsSelected()
    }
}
