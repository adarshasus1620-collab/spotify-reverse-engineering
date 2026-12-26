package com.tgknight.privatemusic.feature.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.LocalGlassTokens
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.components.CoverArtwork
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.feature.discovery.LocalCatalog

@Composable
internal fun MusicSidebar(
    state: AppUiState,
    scroll: LazyListState,
    onSelect: (AppDestination) -> Unit,
    onPlaylist: (String) -> Unit,
    onTrack: (Track) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val catalog = LocalCatalog.current
    val playCollection = com.tgknight.privatemusic.feature.player.collectionAction(onTrack)
    val favoriteTracks = androidx.compose.runtime.remember(state.favoriteDates, catalog) {
        state.favoriteTrackIds.mapNotNull(catalog::resolve).sortedByDescending { state.favoriteDates[it.id] }
    }
    val active = state.activeTab
    val selectedPlaylist = state.backStack.lastOrNull {
        it is AppDestination.PlaylistDetails
    } as? AppDestination.PlaylistDetails
    LiquidGlassSurface(
        modifier.testTag("musicSidebar"),
        shape = RoundedCornerShape(LocalMusicLayout.current.spacing.groupRadius)
    ) {
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            LazyColumn(Modifier.weight(1f), state = scroll) {
                item {
                    Text(
                        stringResource(R.string.app_name),
                        Modifier.padding(10.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                for (tab in navigationTabs) {
                    item(key = tab.name) { SidebarTab(tab, tab == active, onSelect) }
                }
                item("create") {
                    SidebarEntry(stringResource(R.string.playlist_create), MusicGlyph.Add, false, Role.Button, onCreate)
                }
                if (favoriteTracks.isNotEmpty()) {
                    item { SidebarHeading(stringResource(R.string.sidebar_favorites)) }
                    items(
                        favoriteTracks,
                        key = { "favorite/${it.id}" }
                    ) { track ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { playCollection(track, favoriteTracks) }.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoverArtwork(track, Modifier.size(32.dp), 6.dp)
                            Text(track.title, maxLines = if (LocalDensity.current.fontScale > 1.2f) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (state.playlists.isNotEmpty()) {
                    item { SidebarHeading(stringResource(R.string.sidebar_playlists)) }
                    items(state.playlists, key = { "playlist/${it.id}" }) { playlist ->
                        SidebarEntry(
                            playlist.name, MusicGlyph.Playlist,
                            selectedPlaylist?.playlistId == playlist.id, Role.Button
                        ) { onPlaylist(playlist.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarHeading(text: String) {
    Text(
        text, Modifier.padding(start = 10.dp, top = 18.dp, bottom = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SidebarTab(tab: MusicTab, selected: Boolean, onSelect: (AppDestination) -> Unit) {
    SidebarEntry(stringResource(tab.label), tab.glyph, selected, Role.Tab) { onSelect(tab.destination) }
}

@Composable
private fun SidebarEntry(
    label: String,
    glyph: MusicGlyph,
    selected: Boolean,
    role: Role,
    onClick: () -> Unit
) {
    val highlight = LocalGlassTokens.current.selection
    val strength = animateFloatAsState(
        if (selected) 1f else 0f, LocalMusicMotion.current.selection, label = "sidebar selection"
    )
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(15.dp))
            .drawBehind { drawRect(highlight, alpha = strength.value.coerceIn(0f, 1f)) }
            .selectable(selected, role = role, onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MusicIcon(glyph, tint = MaterialTheme.colorScheme.primary)
        Text(
            label,
            style = if (selected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            maxLines = if (LocalDensity.current.fontScale > 1.2f) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis
        )
    }
}
