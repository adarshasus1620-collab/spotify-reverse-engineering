package com.tgknight.privatemusic.core.storage

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.domain.settings.UserPreferences
import com.tgknight.privatemusic.domain.settings.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.preferencesDataStore by preferencesDataStore(name = "private_music_preferences")
private val THEME_MODE = stringPreferencesKey("theme_mode")
private val ACCENT_COLOR = stringPreferencesKey("accent_color")

internal fun Preferences.toUserPreferences(): UserPreferences {
    val defaults = UserPreferences()
    val values = asMap()
    val mode = values[THEME_MODE] as? String
    val accent = values[ACCENT_COLOR] as? String
    return UserPreferences(
        themeMode = ThemeMode.entries.firstOrNull { it.name == mode } ?: defaults.themeMode,
        accentColor = AccentColor.entries.firstOrNull { it.name == accent } ?: defaults.accentColor
    )
}

class DataStoreUserPreferencesRepository(context: Context) : UserPreferencesRepository {
    private val dataStore = context.applicationContext.preferencesDataStore

    override val preferences: Flow<UserPreferences> = dataStore.data.map { it.toUserPreferences() }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    override suspend fun setAccentColor(color: AccentColor) {
        dataStore.edit { it[ACCENT_COLOR] = color.name }
    }
}
