package com.tgknight.privatemusic.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.components.GroupedSettingsCard
import com.tgknight.privatemusic.core.designsystem.components.SettingsSeparator
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.domain.settings.UserPreferences

@Composable
fun SettingsScreen(
    padding: PaddingValues,
    preferences: UserPreferences,
    onThemeMode: (ThemeMode) -> Unit,
    onAccentColor: (AccentColor) -> Unit,
    onNavigate: (AppDestination) -> Unit
) {
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = LocalMusicLayout.current.spacing.contentMargin),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Appearance", style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val label = mode.name.lowercase().replaceFirstChar { it.uppercase() }
                    if (mode == preferences.themeMode) {
                        Button(onClick = { onThemeMode(mode) }) { Text(label) }
                    } else {
                        OutlinedButton(onClick = { onThemeMode(mode) }) { Text(label) }
                    }
                }
            }
            Text("Accent color", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentColor.entries.forEach { accent ->
                    val label = accent.name.lowercase().replaceFirstChar { it.uppercase() }
                    if (accent == preferences.accentColor) {
                        Button(onClick = { onAccentColor(accent) }) { Text(label) }
                    } else {
                        OutlinedButton(onClick = { onAccentColor(accent) }) { Text(label) }
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Privacy", style = MaterialTheme.typography.titleLarge)
            Text(
                "No account, analytics, advertising SDK, or app permissions are configured. App data is excluded from backup.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = { onNavigate(AppDestination.Privacy) }) {
                Text("Open privacy dashboard")
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Playback & providers", style = MaterialTheme.typography.titleLarge)
            Text(
                "Playback and provider authorization are interfaces only; no provider credentials or audio are connected.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "Preferences and playlists are stored locally. Search is limited to illustrative sample content.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun PrivacyScreen(padding: PaddingValues, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = LocalMusicLayout.current.spacing.contentMargin),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("Privacy dashboard", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Private by default",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLarge
        )
        GroupedSettingsCard {
            PrivacyRow("Accounts", "None required")
            SettingsSeparator()
            PrivacyRow("Analytics and advertising", "No SDKs included")
            SettingsSeparator()
            PrivacyRow("Network permissions", "None declared")
            SettingsSeparator()
            PrivacyRow("Cloud backup / device transfer", "Disabled")
            SettingsSeparator()
            PrivacyRow("Playlist and preference storage", "On-device only")
            SettingsSeparator()
            PrivacyRow("Provider access", "Not connected")
        }
        Text(
            "The privacy filter is an extension point for future provider requests; no network requests are made by this milestone.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = onBack) { Text("Back to settings") }
    }
}

@Composable
private fun PrivacyRow(label: String, value: String) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
