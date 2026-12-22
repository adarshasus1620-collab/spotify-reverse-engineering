package com.tgknight.privatemusic.feature.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material3.ColorScheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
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
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface
import com.tgknight.privatemusic.core.designsystem.textAccent
import com.tgknight.privatemusic.core.navigation.AppDestination

@Composable
internal fun FloatingTabBar(
    active: MusicTab,
    height: Dp,
    onSelect: (AppDestination) -> Unit,
    onCreate: () -> Unit
) {
    val motion = LocalMusicMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val target = navigationTabs.indexOf(active).toFloat()
    val lead = animateFloatAsState(target, motion.selection, label = "selected destination")
    val trail = animateFloatAsState(
        target, if (motion == MusicMotion.STANDARD) spring(0.88f, 260f) else motion.selection,
        label = "trailing glass edge"
    )
    // Both drawing passes follow the same springs without remeasuring the tabs.
    val lens = remember(lead, trail, motion, rtl, target) {
        { selectionBounds(target, lead.value, trail.value, motion, rtl) }
    }
    LiquidGlassSurface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), floating = true,
        lightPosition = {
            val bounds = lens()
            (bounds.start + bounds.end) / (2f * NAVIGATION_SLOTS)
        }
    ) {
        BoxWithConstraints(Modifier.padding(4.dp)) {
            val width = navigationWidth(maxWidth, LocalDensity.current.fontScale)
            val overflow = if (width > maxWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier
            Row(overflow.width(width).selectableGroup().selectionLens(lens), verticalAlignment = Alignment.CenterVertically) {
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
    val tint = if (selected == true) colors.lensIcon else colors.onSurface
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
            label, color = if (selected == true) colors.lensLabel else colors.onSurface,
            fontWeight = if (selected == true) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center
        )
    }
}

internal val ColorScheme.lensLabel: Color
    get() = lerp(textAccent, onSurface, 0.68f)

internal val ColorScheme.lensIcon: Color
    get() = lerp(dockAccent, onSurface, 0.39f)

// Bounds in slots, packed into a Size to keep the animation path allocation-free.
@JvmInline
internal value class LensBounds(private val edges: Size) {
    val start get() = edges.width
    val end get() = edges.height
}

internal fun selectionBounds(
    target: Float,
    lead: Float,
    trail: Float,
    motion: MusicMotion,
    rtl: Boolean
): LensBounds {
    val moving = motion == MusicMotion.STANDARD
    val front = (if (moving) lead else target).coerceIn(0f, navigationTabs.lastIndex.toFloat())
    val lag = if (moving) (trail - front).coerceIn(-0.34f, 0.34f) else 0f
    val start = (front + minOf(lag, 0f)).coerceAtLeast(0f)
    val end = (front + 1f + maxOf(lag, 0f)).coerceAtMost(navigationTabs.size.toFloat())
    return LensBounds(if (rtl) Size(NAVIGATION_SLOTS - end, NAVIGATION_SLOTS - start) else Size(start, end))
}

@Composable
private fun Modifier.selectionLens(bounds: () -> LensBounds): Modifier {
    val accent = MaterialTheme.colorScheme.dockAccent
    return drawWithCache {
        val slot = size.width / NAVIGATION_SLOTS
        val corner = CornerRadius(21.dp.toPx())
        val stroke = Stroke(0.6.dp.toPx())
        val glow = Brush.verticalGradient(
            0f to accent.copy(alpha = 0.24f), 0.22f to accent.copy(alpha = 0.10f),
            0.74f to accent.copy(alpha = 0.055f), 1f to accent.copy(alpha = 0.22f)
        )
        val rim = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.32f), 0.27f to accent.copy(alpha = 0.14f),
            0.66f to accent.copy(alpha = 0.08f), 1f to accent.copy(alpha = 0.34f)
        )
        onDrawBehind {
            val lens = bounds()
            val width = lens.end - lens.start
            val squeeze = (width - 1f) * 0.14f * size.height
            val start = Offset(lens.start * slot, squeeze)
            val area = Size(width * slot, size.height - 2f * squeeze)
            drawRoundRect(glow, start, area, corner)
            drawRoundRect(rim, start, area, corner, style = stroke)
        }
    }
}
