package com.tgknight.privatemusic.core.storage

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.domain.settings.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class UserPreferencesTest {
    // Literal keys verify compatibility with the existing DataStore file.
    private val theme = stringPreferencesKey("theme_mode")
    private val accent = stringPreferencesKey("accent_color")

    @Test
    fun initialAndEmptyStorePreferencesAgreeOnRedAndDark() {
        val expected = UserPreferences(ThemeMode.DARK, AccentColor.RED)
        assertEquals(expected, UserPreferences())
        assertEquals(expected, emptyPreferences().toUserPreferences())
    }

    @Test
    fun existingNamesAndNewRedRoundTripAcrossAppearances() {
        val stored = mapOf(
            "MINT" to AccentColor.MINT, "BLUE" to AccentColor.BLUE,
            "CORAL" to AccentColor.CORAL, "LAVENDER" to AccentColor.LAVENDER,
            "RED" to AccentColor.RED
        )
        for (mode in ThemeMode.entries) {
            for ((name, color) in stored) {
                val values = preferencesOf(theme to mode.name, accent to name)
                assertEquals(UserPreferences(mode, color), values.toUserPreferences())
            }
        }
    }

    @Test
    fun unexpectedKeyTypeKeepsIndependentSettingsAndDoesNotRewriteData() {
        val wrongType = intPreferencesKey("theme_mode")
        val values = preferencesOf(wrongType to 17, accent to "MINT")
        assertEquals(UserPreferences(ThemeMode.DARK, AccentColor.MINT), values.toUserPreferences())
        assertEquals(17, values[wrongType])
    }

    @Test
    fun missingAndUnknownValuesFallBackIndependently() {
        assertEquals(
            UserPreferences(ThemeMode.SYSTEM, AccentColor.RED),
            preferencesOf(theme to "SYSTEM").toUserPreferences()
        )
        assertEquals(
            UserPreferences(ThemeMode.LIGHT, AccentColor.RED),
            preferencesOf(theme to "LIGHT", accent to "UNKNOWN").toUserPreferences()
        )
        assertEquals(
            UserPreferences(ThemeMode.DARK, AccentColor.BLUE),
            preferencesOf(theme to "UNKNOWN", accent to "BLUE").toUserPreferences()
        )
    }
}
