package com.tgknight.privatemusic.feature.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.dockAccent
import com.tgknight.privatemusic.core.designsystem.textAccent
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface
import com.tgknight.privatemusic.core.navigation.AppDestination

@Composable
internal fun FloatingTabBar(
    active: MusicTab,
    height: Dp,
    onSelect: (AppDestination) -> Unit,
    onCreate: () -> Unit
) {
    LiquidGlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), floating = true) {
        BoxWithConstraints(Modifier.padding(4.dp)) {
            val width = navigationWidth(maxWidth, LocalDensity.current.fontScale)
            val overflow = if (width > maxWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier
            Row(overflow.width(width).selectableGroup().selectionLens(active), verticalAlignment = Alignment.CenterVertically) {
                for (tab in navigationTabs) {
                    val selected = active == tab
                    val glyph = when (tab) {
                        MusicTab.HOME -> if (selected) MusicGlyph.Home else MusicGlyph.HomeOutline
                        MusicTab.SEARCH -> if (selected) MusicGlyph.SearchSelected else MusicGlyph.Search
                        MusicTab.LIBRARY -> if (selected) MusicGlyph.CollectionSelected else MusicGlyph.Collection
                        MusicTab.SETTINGS -> MusicGlyph.Settings
                    }
                    NavigationItem(
                        glyph, stringResource(tab.label), selected,
                        Modifier.weight(1f).heightIn(min = height - 8.dp)
                    ) { onSelect(tab.destination) }
                }
                NavigationItem(
                    MusicGlyph.Add, stringResource(R.string.playlist_create), null,
                    Modifier.weight(1f).heightIn(min = height - 8.dp), onCreate
                )
            }
        }
    }
}

@Composable
private fun NavigationItem(
    glyph: MusicGlyph,
    label: String,
    selected: Boolean?,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val motion = LocalMusicMotion.current
    val scale = animateFloatAsState(
        when {
            motion != MusicMotion.STANDARD -> 1f
            pressed -> 0.88f
            selected == true -> 1.05f
            else -> 1f
        }, motion.selection, label = "dock press"
    )
    val action = if (selected == null) {
        Modifier.clickable(source, LocalIndication.current, role = Role.Button, onClick = onClick)
    } else {
        Modifier.selectable(selected, source, LocalIndication.current, role = Role.Tab, onClick = onClick)
    }
    val colors = MaterialTheme.colorScheme
    val tint = if (selected == true) colors.dockAccent else colors.onSurface
    Column(
        modifier.clip(RoundedCornerShape(21.dp)).then(action).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        MusicIcon(glyph, Modifier.size(23.dp).graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }, tint)
        Text(
            label, color = if (selected == true) colors.textAccent else colors.onSurface,
            fontWeight = if (selected == true) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Modifier.selectionLens(active: MusicTab): Modifier {
    val accent = MaterialTheme.colorScheme.dockAccent
    val position = animateFloatAsState(
        navigationTabs.indexOf(active).toFloat(), LocalMusicMotion.current.selection, label = "selected destination"
    )
    return drawWithCache {
        val slot = size.width / NAVIGATION_SLOTS
        val bounds = Size(slot, size.height)
        val corner = CornerRadius(21.dp.toPx())
        val stroke = Stroke(0.8.dp.toPx())
        val glow = Brush.verticalGradient(
            listOf(accent.copy(alpha = 0.19f), accent.copy(alpha = 0.08f), accent.copy(alpha = 0.16f))
        )
        onDrawBehind {
            val x = position.value * slot
            val start = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - slot - x else x, 0f)
            drawRoundRect(glow, start, bounds, corner)
            drawRoundRect(accent.copy(alpha = 0.23f), start, bounds, corner, style = stroke)
        }
    }
}
