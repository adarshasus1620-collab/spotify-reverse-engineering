package com.tgknight.privatemusic.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.SettingsSeparator
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface
import com.tgknight.privatemusic.feature.discovery.ScreenTitle

@Composable
fun PrivacyScreen(padding: PaddingValues, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val backFocus = remember { FocusRequester() }
    val input = LocalInputModeManager.current
    LaunchedEffect(Unit) {
        if (input.inputMode == InputMode.Keyboard) backFocus.requestFocus()
    }
    SettingsPage(R.string.privacy_title, padding) {
        Column {
            Row(
                Modifier.heightIn(min = 48.dp).focusRequester(backFocus).clickable(role = Role.Button, onClick = onBack),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassSurface(Modifier.size(36.dp), shape = CircleShape) {
                    MusicIcon(MusicGlyph.Back, Modifier.align(Alignment.Center).size(20.dp), colors.primary)
                }
                Text(stringResource(R.string.settings_back), style = MaterialTheme.typography.labelLarge)
            }
            ScreenTitle(stringResource(R.string.privacy_title))
        }
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(64.dp).drawWithCache {
                    val glow = Brush.radialGradient(
                        listOf(colors.primary.copy(alpha = 0.26f), Color.Transparent), radius = size.width
                    )
                    onDrawBehind { drawCircle(glow, radius = size.width) }
                },
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassSurface(Modifier.size(60.dp), shape = CircleShape, artworkTint = colors.primary) {
                    MusicIcon(MusicGlyph.Privacy, Modifier.align(Alignment.Center).size(34.dp), colors.primary)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.local_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.local_summary), style = MaterialTheme.typography.bodyMedium)
            }
        }
        SettingsGroup(R.string.privacy_data) {
            SettingRow(MusicGlyph.Device, Color(0xFF3464D5), R.string.privacy_storage, detail = R.string.privacy_storage_detail)
            SettingsSeparator(rowInset)
            SettingRow(MusicGlyph.Heart, Color(0xFFC12B54), R.string.privacy_session, detail = R.string.privacy_session_detail)
            SettingsSeparator(rowInset)
            SettingRow(MusicGlyph.Library, Color(0xFF6950BA), R.string.privacy_backup, detail = R.string.privacy_backup_detail)
        }
        SettingsGroup(R.string.privacy_access) {
            SettingRow(MusicGlyph.Artist, Color(0xFF3753AC), R.string.privacy_accounts, detail = R.string.privacy_accounts_detail)
            SettingsSeparator(rowInset)
            SettingRow(MusicGlyph.Privacy, Color(0xFF16765E), R.string.privacy_telemetry, detail = R.string.privacy_telemetry_detail)
            SettingsSeparator(rowInset)
            SettingRow(MusicGlyph.Network, Color(0xFF316C90), R.string.privacy_network, detail = R.string.privacy_network_detail)
        }
        SettingsGroup(R.string.privacy_filtering) {
            SettingRow(MusicGlyph.Filter, Color(0xFF575965), R.string.privacy_filter_status, detail = R.string.privacy_filter_detail)
            SettingsSeparator(rowInset)
            Text(
                stringResource(R.string.privacy_planned), Modifier.padding(vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant
            )
        }
    }
}
