package com.tgknight.privatemusic.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.artwork.ArtworkPalette
import com.tgknight.privatemusic.core.designsystem.artwork.trackPalette
import com.tgknight.privatemusic.core.designsystem.components.ArtworkGradientBackground
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.MusicSectionHeader
import com.tgknight.privatemusic.core.designsystem.components.MusicTrackRow
import com.tgknight.privatemusic.core.designsystem.glass.GlassIconButton
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.PlaylistEdit
import com.tgknight.privatemusic.feature.discovery.CollectionArtwork
import com.tgknight.privatemusic.feature.discovery.CollectionDialog
import com.tgknight.privatemusic.feature.discovery.MenuAction
import com.tgknight.privatemusic.feature.discovery.LocalCatalog
import com.tgknight.privatemusic.feature.discovery.candidates
import com.tgknight.privatemusic.feature.discovery.coverTracks
import com.tgknight.privatemusic.feature.discovery.durationLabel
import com.tgknight.privatemusic.feature.discovery.trackCount
import kotlinx.coroutines.launch

@Composable
internal fun PlaylistDetailsScreen(
    playlist: Playlist?,
    padding: PaddingValues,
    onDelete: (Playlist) -> Unit,
    onAddTrack: (String, String) -> Unit,
    onBack: () -> Unit,
    onTrackSelected: (Track) -> Unit
) {
    val library = LocalLibrary.current
    if (playlist == null && library.playlists !is DocumentState.Ready) {
        Column(Modifier.padding(padding)) {
            MenuAction(stringResource(R.string.back), MusicGlyph.Back, onClick = onBack)
            StorageNotice(false)
        }
        return
    }
    if (playlist == null) {
        Column(Modifier.padding(padding)) {
            MenuAction(stringResource(R.string.back), MusicGlyph.Back, onClick = onBack)
            Text(stringResource(R.string.playlist_missing), style = MaterialTheme.typography.titleLarge)
        }
        return
    }
    val catalog = LocalCatalog.current
    val playCollection = com.tgknight.privatemusic.feature.player.collectionAction(onTrackSelected)
    val tracks = remember(playlist, catalog) { playlist.coverTracks(catalog) }
    var rowMenu by remember(playlist) { mutableStateOf<Int?>(null) }
    rowMenu?.let { position ->
        val id = playlist.trackIds[position]
        val track = catalog.resolve(id)
        val title = track?.title ?: stringResource(R.string.track_unavailable)
        CollectionDialog({ rowMenu = null }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (track != null || id in library.dates) FavoriteButton(track?.id ?: id, title)
            }
            if (library.playlists is DocumentState.Ready) {
                MenuAction(stringResource(R.string.remove_track), MusicGlyph.Delete, MaterialTheme.colorScheme.error) {
                    rowMenu = null
                    library.showDialog(PlaylistDialogState(editing = playlist, removal = PlaylistEdit.Remove(position, id)))
                }
            } else StorageNotice(false)
            MenuAction(stringResource(R.string.close), MusicGlyph.Clear) { rowMenu = null }
        }
    }
    val available = remember(playlist, catalog) { playlist.candidates(catalog) }
    var query by remember(playlist.id) { mutableStateOf("") }
    val filtered by androidx.compose.runtime.produceState(available, available, query) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            available.filter { catalog.songLabels.getValue(it.id).contains(query.trim(), ignoreCase = true) }
        }
    }
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val motion = LocalMusicMotion.current
    val margin = LocalMusicLayout.current.spacing.contentMargin
    var menu by rememberSaveable(playlist.id) { mutableStateOf(false) }
    val addSongs: (() -> Unit)? = if (available.isEmpty() || library.playlists !is DocumentState.Ready) null else {
        {
            scope.launch {
                // The header occupies one item before the saved tracks.
                val index = 1 + playlist.trackIds.size
                if (motion == MusicMotion.STANDARD) scroll.animateScrollToItem(index)
                else scroll.scrollToItem(index)
            }
        }
    }
    if (menu) {
        PlaylistOptions(playlist, { menu = false }, onDelete, onAdd = addSongs)
    }

    LazyColumn(
        Modifier.fillMaxSize(), state = scroll,
        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding())
    ) {
        item("header") {
            PlaylistHeader(playlist, tracks, padding, onBack, { menu = true }, addSongs)
            if (library.playlists !is DocumentState.Ready) Column { StorageNotice(false) }
        }
        itemsIndexed(playlist.trackIds, key = { index, id -> "saved/$index/$id" }) { index, id ->
            val track = catalog.resolve(id)
            val label = track?.title ?: stringResource(R.string.track_unavailable)
            val options: @Composable () -> Unit = {
                IconButton({ rowMenu = index }) {
                    MusicIcon(MusicGlyph.More, description = stringResource(R.string.playlist_row_options, label, index + 1))
                }
            }
            if (track == null) {
                Row(Modifier.padding(horizontal = margin), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    options()
                }
            } else {
                MusicTrackRow(
                    track, { playCollection(track, playlist.trackIds.mapNotNull(catalog::resolve)) }, Modifier.padding(horizontal = margin),
                    subtitle = stringResource(R.string.track_metadata, track.artist, track.durationLabel())
                ) {
                    if (track.id in library.dates) FavoriteButton(track)
                    options()
                }
            }
        }
        if (available.isNotEmpty() && library.playlists is DocumentState.Ready) {
            item("add") {
                Column(Modifier.padding(horizontal = margin, vertical = 12.dp)) {
                    MusicSectionHeader(stringResource(R.string.add_songs))
                    if (catalog.imported.isNotEmpty()) {
                        com.tgknight.privatemusic.core.designsystem.components.IOSSearchField(query, { query = it })
                        if (filtered.isEmpty()) Text(stringResource(R.string.no_results))
                    }
                    if (playlist.trackIds.isEmpty()) {
                        Text(stringResource(R.string.playlist_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(filtered, key = { "add/${it.id}" }) { track ->
                MusicTrackRow(track, { playCollection(track, filtered) }, Modifier.padding(horizontal = margin)) {
                    IconButton({ onAddTrack(playlist.id, track.id) }) {
                        MusicIcon(
                            MusicGlyph.Add, Modifier.size(26.dp), MaterialTheme.colorScheme.primary,
                            stringResource(R.string.add_song, track.title)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistHeader(
    playlist: Playlist,
    tracks: List<Track>,
    padding: PaddingValues,
    onBack: () -> Unit,
    onOptions: () -> Unit,
    onAdd: (() -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    val seed = tracks.firstOrNull()?.let { trackPalette(it) }
    val dominant = seed?.dominant ?: Color(0xFF76428B)
    val background = colors.background
    val palette = ArtworkPalette(
        dominant = lerp(background, dominant, if (background == Color.Black) 0.92f else 0.26f),
        secondary = lerp(background, dominant, 0.19f),
        base = background, highlight = seed?.highlight ?: colors.primary, foreground = colors.onBackground
    )
    ArtworkGradientBackground(palette, Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = padding.calculateTopPadding())) {
            val edge = (maxWidth * 0.46f).coerceAtMost(230.dp)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(onBack) {
                        MusicIcon(MusicGlyph.Back, description = stringResource(R.string.back))
                    }
                    GlassIconButton(
                        MusicGlyph.More, stringResource(R.string.playlist_options, playlist.name),
                        onOptions, artworkTint = dominant
                    )
                }
                CollectionArtwork(tracks.take(4), Modifier.size(edge))
                Text(
                    playlist.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    stringResource(R.string.track_metadata, trackCount(playlist.trackIds.size),
                        stringResource(R.string.playlist_preview)),
                    color = LocalContentColor.current.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center
                )
                if (playlist.description.isNotBlank()) {
                    Text(playlist.description, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                }
                if (onAdd != null) {
                    IconButton(onAdd, Modifier.padding(vertical = 6.dp).background(colors.primary, CircleShape)) {
                        MusicIcon(MusicGlyph.Add, Modifier.size(26.dp), colors.onPrimary, stringResource(R.string.add_songs))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlaylistOptions(
    playlist: Playlist,
    onDismiss: () -> Unit,
    onDelete: (Playlist) -> Unit,
    onOpen: ((Playlist) -> Unit)? = null,
    onAdd: (() -> Unit)? = null
) {
    CollectionDialog(onDismiss) {
        Row(
            Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CollectionArtwork(playlist.coverTracks(LocalCatalog.current), Modifier.size(56.dp))
            Column(Modifier.weight(1f)) {
                Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                Text(trackCount(playlist.trackIds.size), style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onDismiss) { MusicIcon(MusicGlyph.Clear, description = stringResource(R.string.close)) }
        }
        HorizontalDivider(thickness = 0.5.dp)
        if (onOpen != null) MenuAction(stringResource(R.string.open_playlist), MusicGlyph.Playlist) {
            onDismiss()
            onOpen(playlist)
        }
        val library = LocalLibrary.current
        if (library.playlists !is DocumentState.Ready) {
            StorageNotice(false)
            return@CollectionDialog
        }
        MenuAction(stringResource(R.string.edit_playlist), MusicGlyph.Adjustments) {
            onDismiss()
            library.showDialog(PlaylistDialogState(
                name = playlist.name, editing = playlist, description = playlist.description
            ))
        }
        if (playlist.trackIds.size > 1) {
            MenuAction(stringResource(R.string.reorder_tracks), MusicGlyph.Sort) {
                onDismiss()
                library.showDialog(PlaylistDialogState(editing = playlist, positions = playlist.trackIds.indices.toList()))
            }
        }
        if (onAdd != null) MenuAction(stringResource(R.string.add_songs), MusicGlyph.Add) {
            onDismiss()
            onAdd()
        }
        HorizontalDivider(thickness = 0.5.dp)
        MenuAction(stringResource(R.string.playlist_delete), MusicGlyph.Delete, MaterialTheme.colorScheme.error) {
            onDismiss()
            onDelete(playlist)
        }
    }
}
