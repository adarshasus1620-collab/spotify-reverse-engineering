package com.tgknight.privatemusic.feature.discovery

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.components.CoverArtwork
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.MusicTrackRow
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.feature.library.FavoriteButton

@Composable
internal fun trackCount(count: Int) = pluralStringResource(R.plurals.track_count, count, count)

@Composable
internal fun ScreenTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
}

@Composable
internal fun FilterStrip(
    choices: List<CollectionKind>,
    selected: CollectionKind,
    onSelect: (CollectionKind) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = choices.indexOf(selected)
        if (index >= 0 && scroll.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            scroll.scrollToItem(index)
        }
    }
    LazyRow(
        state = scroll, modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(choices, key = { it.name }) { kind ->
            val active = selected == kind
            val fill = animateColorAsState(
                if (active) colors.primary else colors.surfaceVariant,
                if (LocalMusicMotion.current == MusicMotion.STANDARD) tween(140) else snap(),
                label = "filter selection"
            )
            Box(
                Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(CircleShape)
                    .selectable(active, role = Role.Tab) { onSelect(kind) },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    Modifier.background(fill.value, CircleShape)
                        .border(0.75.dp, colors.onSurface.copy(alpha = 0.10f), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (active) MusicIcon(MusicGlyph.Check, Modifier.size(15.dp), colors.onPrimary)
                    Text(
                        stringResource(kind.label), style = MaterialTheme.typography.bodySmall,
                        color = if (active) colors.onPrimary else colors.onSurface
                    )
                }
            }
        }
    }
}

@Composable
internal fun CollectionArtwork(tracks: List<Track>, modifier: Modifier, round: Boolean = false) {
    val shape = if (round) CircleShape else RoundedCornerShape(LocalMusicLayout.current.spacing.artworkRadius)
    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        when (tracks.size) {
            0 -> {
                Box(Modifier.matchParentSize().background(Brush.linearGradient(
                    listOf(Color(0xFF534384), Color(0xFF873555), Color(0xFF251D39))
                )))
                MusicIcon(MusicGlyph.Playlist, Modifier.fillMaxSize(0.45f), Color.White)
            }
            1 -> CoverArtwork(tracks.first(), Modifier.fillMaxSize(), 0.dp)
            else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                // Read across each row. Three covers use a full-height left pane.
                val left = if (tracks.size >= 4) listOf(tracks[0], tracks[2]) else listOf(tracks[0])
                val right = if (tracks.size >= 4) listOf(tracks[1], tracks[3]) else tracks.drop(1)
                for (column in listOf(left, right)) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        column.forEach { CoverArtwork(it, Modifier.weight(1f).fillMaxWidth(), 0.dp) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CollectionCell(
    entry: CollectionEntry,
    grid: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    trailing: @Composable () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val subtitle = when (entry.kind) {
        CollectionKind.SONGS -> entry.tracks.first().let {
            stringResource(R.string.track_metadata, it.artist, it.durationLabel())
        }
        CollectionKind.ALBUMS -> entry.tracks.first().artist
        else -> trackCount(entry.playlist?.trackIds?.size ?: entry.tracks.size)
    }
    val artist = entry.kind == CollectionKind.ARTISTS
    val largeText = LocalDensity.current.fontScale > 1.2f
    val shape = RoundedCornerShape(12.dp)
    val selection = if (selected) Modifier.background(colors.primary.copy(alpha = 0.14f), shape)
        .border(1.dp, colors.primary, shape) else Modifier
    val action = modifier.fillMaxWidth().clip(shape).then(selection)
        .clickable(role = Role.Button, onClick = onClick)
    val caption: @Composable () -> Unit = {
        Column {
            Text(
                entry.name, style = if (grid) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                maxLines = if (largeText) Int.MAX_VALUE else if (grid) 1 else 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                if (entry.playlist != null) subtitle else entry.tracks.firstOrNull()?.let {
                    com.tgknight.privatemusic.core.designsystem.components.sourceCaption(it, subtitle)
                } ?: subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                maxLines = if (largeText) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
    if (grid) {
        Column(action.padding(if (selected) 4.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            CollectionArtwork(entry.tracks, Modifier.fillMaxWidth().aspectRatio(1f), artist)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { caption() }
                if (entry.kind == CollectionKind.SONGS) FavoriteButton(entry.tracks.first()) else trailing()
            }
        }
    } else {
        Row(
            action.padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CollectionArtwork(entry.tracks, Modifier.size(54.dp), artist)
            Box(Modifier.weight(1f)) { caption() }
            if (entry.kind == CollectionKind.SONGS) FavoriteButton(entry.tracks.first()) else trailing()
        }
    }
}

@Composable
internal fun CollectionDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(26.dp)
        LiquidGlassSurface(
            Modifier.widthIn(max = 400.dp).fillMaxWidth().background(MaterialTheme.colorScheme.surface, shape),
            shape = shape
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), content = content)
            }
        }
    }
}

@Composable
internal fun GroupTracks(entry: CollectionEntry, onDismiss: () -> Unit, onTrack: (Track) -> Unit) {
    CollectionDialog(onDismiss) {
        Text(entry.name, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(if (entry.tracks.first().origin == com.tgknight.privatemusic.core.model.TrackOrigin.LOCAL)
            R.string.import_title else R.string.preview_catalog), color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(entry.tracks.size, key = { entry.tracks[it].id }) { index ->
            val track = entry.tracks[index]
            MusicTrackRow(track, onClick = {
                onDismiss()
                onTrack(track)
            }) { FavoriteButton(track) }
            }
        }
        MenuAction(stringResource(R.string.close), MusicGlyph.Clear, onClick = onDismiss)
    }
}

@Composable
internal fun MenuAction(
    label: String,
    glyph: MusicGlyph,
    color: Color = MaterialTheme.colorScheme.onSurface,
    selected: Boolean? = null,
    onClick: () -> Unit
) {
    val action = if (selected == null) Modifier.clickable(role = Role.Button, onClick = onClick)
    else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).then(action),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicIcon(glyph, Modifier.size(21.dp), color)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}
