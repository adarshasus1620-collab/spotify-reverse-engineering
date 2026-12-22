package com.tgknight.privatemusic.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.components.GroupedSettingsCard
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon

@Composable
internal fun SettingsPage(
    @StringRes title: Int,
    padding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit
) {
    val name = stringResource(title)
    val colors = MaterialTheme.colorScheme
    val margin = LocalMusicLayout.current.spacing.contentMargin.coerceAtMost(28.dp)
    val base = colors.surfaceContainerLow
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(lerp(base, colors.primary, 0.065f), base), endY = with(LocalDensity.current) { 250.dp.toPx() }
        )).semantics {
            paneTitle = name
            isTraversalGroup = true
        },
        contentAlignment = Alignment.TopCenter
    ) {
        // Scroll the padding with the rows so the final item clears the floating dock.
        Column(
            Modifier.widthIn(max = 680.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(padding).padding(horizontal = margin),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content
        )
    }
}

@Composable
internal fun SettingsGroup(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            stringResource(title), Modifier.padding(start = 10.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        GroupedSettingsCard(content = content)
    }
}

internal val rowInset = 44.dp

@Composable
internal fun SettingRow(
    glyph: MusicGlyph,
    tint: Color,
    @StringRes title: Int,
    modifier: Modifier = Modifier,
    @StringRes detail: Int? = null,
    @StringRes value: Int? = null,
    trailing: @Composable () -> Unit = {}
) = SettingRow(
    title, modifier, detail, value,
    leading = {
        Box(
            Modifier.size(32.dp).background(
                Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.12f), lerp(tint, Color.Black, 0.14f))),
                RoundedCornerShape(9.dp)
            ),
            contentAlignment = Alignment.Center
        ) { MusicIcon(glyph, Modifier.size(20.dp), Color.White) }
    },
    trailing = trailing
)

@Composable
internal fun SettingRow(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
    @StringRes detail: Int? = null,
    @StringRes value: Int? = null,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale > 1.2f
    val description: @Composable () -> Unit = {
        if (detail != null) {
            Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
    Column(
        modifier.fillMaxWidth().heightIn(min = 52.dp).semantics(mergeDescendants = true) {}
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            leading()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(title), Modifier.padding(end = 6.dp), style = MaterialTheme.typography.titleSmall)
                    if (value != null) {
                        Text(stringResource(value), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
                if (!largeText) description()
            }
            trailing()
        }
        // Give long descriptions the full width instead of squeezing them beside the switch.
        if (largeText) description()
    }
}
