package com.tgknight.privatemusic.feature.settings

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.SettingsSeparator
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode

// Turning off automatic appearance pins the visible theme without an unexpected flash.
internal fun appearanceMode(automatic: Boolean, dark: Boolean) = when {
    automatic -> ThemeMode.SYSTEM
    dark -> ThemeMode.DARK
    else -> ThemeMode.LIGHT
}

@get:StringRes
internal val AccentColor.title: Int
    get() = when (this) {
        AccentColor.RED -> R.string.accent_red
        AccentColor.BLUE -> R.string.accent_blue
        AccentColor.MINT -> R.string.accent_mint
        AccentColor.LAVENDER -> R.string.accent_lavender
        AccentColor.CORAL -> R.string.accent_coral
    }

@Composable
internal fun AppearanceSettings(mode: ThemeMode, onChange: (ThemeMode) -> Unit) {
    val system = mode == ThemeMode.SYSTEM
    val dark = isSystemInDarkTheme()
    SettingsGroup(R.string.appearance) {
        SettingRow(
            MusicGlyph.Theme, Color(0xFF3464D5), R.string.follow_system,
            Modifier.toggleable(system, role = Role.Switch) { onChange(appearanceMode(it, dark)) },
            detail = R.string.system_hint
        ) { AppearanceSwitch(system) }
        SettingsSeparator()
        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp).selectableGroup()) {
            val stacked = maxWidth < 168.dp * LocalDensity.current.fontScale
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModeTile(ThemeMode.LIGHT, mode, onChange, Modifier.fillMaxWidth())
                    ModeTile(ThemeMode.DARK, mode, onChange, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeTile(ThemeMode.LIGHT, mode, onChange, Modifier.weight(1f))
                    ModeTile(ThemeMode.DARK, mode, onChange, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppearanceSwitch(checked: Boolean) {
    // The parent row is the single focusable switch and contains the full touch area.
    val colors = MaterialTheme.colorScheme
    val progress = animateFloatAsState(if (checked) 1f else 0f, LocalMusicMotion.current.selection, label = "system switch")
    Canvas(Modifier.size(50.dp, 30.dp)) {
        val amount = progress.value.coerceIn(0f, 1f)
        val track = lerp(colors.outline, colors.primary, amount)
        val radius = size.height / 2
        drawRoundRect(track, cornerRadius = CornerRadius(radius))
        val position = if (layoutDirection == LayoutDirection.Ltr) amount else 1f - amount
        val thumb = Offset(radius + (size.width - 2 * radius) * position, radius)
        drawCircle(Color.Black.copy(alpha = 0.24f), radius - 1.dp.toPx(), thumb + Offset(0f, 1.dp.toPx()))
        drawCircle(lerp(Color.White, colors.onPrimary, amount), radius - 2.5.dp.toPx(), thumb)
    }
}

@Composable
private fun ModeTile(option: ThemeMode, mode: ThemeMode, onChange: (ThemeMode) -> Unit, modifier: Modifier) {
    val selected = mode == option
    val dark = option == ThemeMode.DARK
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(15.dp)
    val strength = animateFloatAsState(if (selected) 1f else 0f, LocalMusicMotion.current.selection, label = "theme")
    val highlight = strength.value.coerceIn(0f, 1f)
    Column(
        modifier.clip(shape).background(colors.primary.copy(alpha = 0.085f * highlight))
            .border(if (selected) 2.dp else 1.dp, lerp(colors.outlineVariant, colors.primary, highlight), shape)
            .selectable(selected, role = Role.RadioButton) { if (!selected) onChange(option) }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // A miniature music layout drawn locally, with no extra bitmaps or image decodes.
        Canvas(Modifier.widthIn(max = 128.dp).fillMaxWidth().height(68.dp)) {
            val surface = if (dark) Color(0xFF101015) else Color.White
            val ink = if (dark) Color.White else Color(0xFF17171C)
            val w = size.width
            val h = size.height
            drawRoundRect(surface, cornerRadius = CornerRadius(10.dp.toPx()))
            drawRoundRect(ink, Offset(w * 0.09f, h * 0.13f), Size(w * 0.4f, h * 0.07f), CornerRadius(2.dp.toPx()))
            for (i in 0..2) {
                val tint = when (i) {
                    0 -> colors.primary
                    1 -> Color(0xFF4779BC)
                    else -> Color(0xFFA060AD)
                }
                val x = w * (0.09f + i * 0.285f)
                drawRoundRect(tint, Offset(x, h * 0.3f), Size(w * 0.25f, h * 0.40f), CornerRadius(4.dp.toPx()))
                drawRoundRect(ink.copy(alpha = 0.55f), Offset(x, h * 0.79f), Size(w * 0.18f, h * 0.05f), CornerRadius(2.dp.toPx()))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SelectionMark(selected)
            Text(stringResource(if (dark) R.string.appearance_dark else R.string.appearance_light),
                style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SelectionMark(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(20.dp).border(1.dp, if (selected) colors.primary else colors.outline, CircleShape)) {
        if (selected) {
            MusicIcon(MusicGlyph.Check, Modifier.size(20.dp).background(colors.primary, CircleShape).padding(3.dp), colors.onPrimary)
        }
    }
}

@Composable
internal fun AccentSettings(accent: AccentColor, onChange: (AccentColor) -> Unit) {
    SettingsGroup(R.string.personalization) {
        SettingRow(MusicGlyph.Palette, Color(0xFF8446AB), R.string.accent_color, value = accent.title)
        SettingsSeparator()
        FlowRow(
            Modifier.selectableGroup().fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            AccentColor.entries.forEach { option ->
                val selected = accent == option
                val label = stringResource(option.title)
                val color = Color(option.argb)
                val scale = animateFloatAsState(if (selected) 1f else 0.86f, LocalMusicMotion.current.selection, label = "swatch")
                Box(
                    Modifier.size(48.dp).clip(CircleShape).semantics { contentDescription = label }
                        .selectable(selected, role = Role.RadioButton) { if (!selected) onChange(option) },
                    contentAlignment = Alignment.Center
                ) {
                    val ring = if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier
                    Box(Modifier.size(46.dp).then(ring).padding(5.dp).graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }.background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.23f), color)), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) MusicIcon(MusicGlyph.Check, Modifier.size(21.dp), Color.Black)
                    }
                }
            }
        }
    }
}
