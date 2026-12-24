package com.tgknight.privatemusic.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.SettingsSeparator
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.domain.settings.UserPreferences
import com.tgknight.privatemusic.feature.discovery.ScreenTitle

// The scaffold has already removed the sidebar and horizontal system insets.
internal fun fitsSettingsDetail(width: Dp, fontScale: Float): Boolean =
    width >= 720.dp * fontScale.coerceAtLeast(1f)

@Composable
fun SettingsScreen(
    padding: PaddingValues,
    preferences: UserPreferences,
    onThemeMode: (ThemeMode) -> Unit,
    onAccentColor: (AccentColor) -> Unit,
    onNavigate: (AppDestination) -> Unit,
    privacyOpen: Boolean = false,
    onBack: () -> Unit = {}
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = privacyOpen && fitsSettingsDetail(maxWidth, LocalDensity.current.fontScale)
        Row(Modifier.fillMaxSize()) {
            if (!privacyOpen || split) {
                Box(Modifier.weight(1f)) {
                    SettingsPage(R.string.tab_settings, padding) {
                        ScreenTitle(stringResource(R.string.tab_settings))
                        AppearanceSettings(preferences.themeMode, onThemeMode)
                        AccentSettings(preferences.accentColor, onAccentColor)
                        SettingsGroup(R.string.settings_privacy) {
                            SettingRow(
                                MusicGlyph.Privacy, Color(0xFF16765E),
                                if (split) R.string.close_privacy else R.string.open_privacy,
                                Modifier.clickable(role = Role.Button) {
                                    if (split) onBack() else onNavigate(AppDestination.Privacy)
                                },
                                detail = R.string.privacy_summary
                            ) {
                                MusicIcon(
                                    if (split) MusicGlyph.Clear else MusicGlyph.Chevron,
                                    Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        com.tgknight.privatemusic.feature.importmusic.ImportLink()
                        PlaybackAndAbout()
                    }
                }
            }
            if (split) VerticalDivider()
            if (privacyOpen) {
                Box(Modifier.weight(1f)) { PrivacyScreen(padding, onBack) }
            }
        }
    }
}

@Composable
private fun PlaybackAndAbout() {
    SettingsGroup(R.string.settings_playback) {
        SettingRow(MusicGlyph.Play, Color(0xFFD02850), R.string.audio_title, detail = R.string.audio_detail)
        SettingsSeparator(rowInset)
        SettingRow(MusicGlyph.Network, Color(0xFF3753AC), R.string.providers_title, detail = R.string.providers_detail)
    }
    SettingsGroup(R.string.settings_about) {
        SettingRow(
            R.string.app_name, detail = R.string.app_detail,
            leading = {
                Image(
                    painterResource(R.drawable.privatemusic_logo),
                    contentDescription = null, // The adjacent app name already identifies the logo.
                    modifier = Modifier.size(32.dp)
                )
            }
        )
        SettingsSeparator(rowInset)
        val motion = when (LocalMusicMotion.current) {
            MusicMotion.STANDARD -> R.string.motion_full
            MusicMotion.REDUCED -> R.string.motion_reduced
            MusicMotion.DISABLED -> R.string.motion_off
        }
        SettingRow(
            MusicGlyph.Motion, Color(0xFF6950BA), R.string.motion_title,
            detail = R.string.motion_detail, value = motion
        )
    }
}
