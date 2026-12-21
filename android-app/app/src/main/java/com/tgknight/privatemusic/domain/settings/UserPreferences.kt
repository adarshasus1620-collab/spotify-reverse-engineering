package com.tgknight.privatemusic.domain.settings

import kotlinx.coroutines.flow.Flow

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

enum class AccentColor(val argb: Long) {
    RED(0xFFFF375F),
    MINT(0xFF72E0B2),
    BLUE(0xFF8CB8FF),
    LAVENDER(0xFFC1A6FF),
    CORAL(0xFFFF9C83)
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentColor: AccentColor = AccentColor.RED
)

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAccentColor(color: AccentColor)
}
