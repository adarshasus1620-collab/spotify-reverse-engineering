package com.tgknight.privatemusic.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.adaptive.WindowWidth
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.textAccent
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.feature.discovery.CollectionCell
import com.tgknight.privatemusic.feature.discovery.CollectionDialog
import com.tgknight.privatemusic.feature.discovery.CollectionKind
import com.tgknight.privatemusic.feature.discovery.CollectionOrder
import com.tgknight.privatemusic.feature.discovery.FilterStrip
import com.tgknight.privatemusic.feature.discovery.GroupTracks
import com.tgknight.privatemusic.feature.discovery.MenuAction
import com.tgknight.privatemusic.feature.discovery.LocalCatalog
import com.tgknight.privatemusic.feature.discovery.ScreenTitle
import com.tgknight.privatemusic.feature.discovery.collectionEntries
import com.tgknight.privatemusic.feature.discovery.ordered
import com.tgknight.privatemusic.feature.discovery.trackCount

private val filters = listOf(
    CollectionKind.PLAYLISTS, CollectionKind.ALBUMS, CollectionKind.ARTISTS,
    CollectionKind.SONGS, CollectionKind.FAVORITES
)

internal data class LibraryView(
    val kind: CollectionKind = CollectionKind.PLAYLISTS,
    val grid: Boolean = false,
    val playlistOrder: CollectionOrder = CollectionOrder.NEWEST,
    val catalogOrder: CollectionOrder = CollectionOrder.ASCENDING,
    val favoriteOrder: CollectionOrder = CollectionOrder.NEWEST
) {
    val order get() = when (kind) {
        CollectionKind.PLAYLISTS -> playlistOrder
        CollectionKind.FAVORITES -> favoriteOrder
        else -> catalogOrder
    }

    fun sortedBy(value: CollectionOrder) = if (kind == CollectionKind.PLAYLISTS) {
        copy(playlistOrder = value)
    } else if (kind == CollectionKind.FAVORITES) copy(favoriteOrder = value) else copy(catalogOrder = value)

    companion object {
        val Saver = listSaver<LibraryView, String>(
            save = { listOf(it.kind.name, it.grid.toString(), it.playlistOrder.name, it.catalogOrder.name, it.favoriteOrder.name) },
            restore = {
                LibraryView(
                    CollectionKind.valueOf(it[0]), it[1].toBoolean(),
                    CollectionOrder.valueOf(it[2]), CollectionOrder.valueOf(it[3]),
                    it.getOrNull(4)?.let(CollectionOrder::valueOf) ?: CollectionOrder.NEWEST
                )
            }
        )
    }
}

@Composable
internal fun LibraryScreen(
    padding: PaddingValues,
    playlists: List<Playlist>,
    favorites: Set<String>,
    view: LibraryView,
    onView: (LibraryView) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
    onTrackSelected: (Track) -> Unit,
    selectedId: String? = null
) {
    val layout = LocalMusicLayout.current
    val spacing = layout.spacing
    val kind = view.kind
    val playlistMode = kind == CollectionKind.PLAYLISTS
    val library = LocalLibrary.current
    val playCollection = com.tgknight.privatemusic.feature.player.collectionAction(onTrackSelected)
    val favoriteMode = kind == CollectionKind.FAVORITES
    val status = if (favoriteMode) library.favorites else library.playlists
    val catalog = LocalCatalog.current
    val missing = remember(favorites, favoriteMode, catalog) {
        if (favoriteMode) favorites.filter { catalog.resolve(it) == null }.toSet() else emptySet()
    }
    val entries by androidx.compose.runtime.produceState(
        emptyList<com.tgknight.privatemusic.feature.discovery.CollectionEntry>(),
        kind, playlists, favorites, library.dates, catalog, view.order
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            collectionEntries(kind, playlists, favorites, favoriteDates = library.dates, catalog = catalog).ordered(view.order)
        }
    }
    var sorting by rememberSaveable { mutableStateOf(false) }
    var menuKey by rememberSaveable { mutableStateOf<String?>(null) }
    val scroll = rememberLazyGridState()
    fun change(next: LibraryView) {
        if (next.kind != kind || next.order != view.order) scroll.requestScrollToItem(0)
        onView(next)
    }
    if (sorting) {
        CollectionDialog({ sorting = false }) {
            Text(stringResource(R.string.sort_by), style = MaterialTheme.typography.titleLarge)
            val choices = if (playlistMode || favoriteMode) CollectionOrder.entries
                else listOf(CollectionOrder.ASCENDING, CollectionOrder.DESCENDING)
            for (option in choices) {
                MenuAction(
                    stringResource(option.label),
                    if (option == view.order) MusicGlyph.Check else MusicGlyph.Sort,
                    if (option == view.order) MaterialTheme.colorScheme.textAccent else MaterialTheme.colorScheme.onSurface,
                    selected = option == view.order
                ) {
                    sorting = false
                    change(view.sortedBy(option))
                }
            }
        }
    }
    entries.firstOrNull { it.key == menuKey }?.let { entry ->
        val playlist = entry.playlist
        if (playlist == null) {
            GroupTracks(entry, { menuKey = null }) { playCollection(it, entry.tracks) }
        } else {
            PlaylistOptions(playlist, { menuKey = null }, onDelete, onOpen = onOpenPlaylist)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(when {
            !view.grid -> 1
            layout.widthClass == WindowWidth.COMPACT -> minOf(2, layout.playlistColumns)
            else -> layout.playlistColumns
        }),
        state = scroll,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.contentMargin, end = spacing.contentMargin,
            top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()
        ),
        horizontalArrangement = Arrangement.spacedBy(spacing.gridGap)
    ) {
        item("title", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(stringResource(R.string.your_library), Modifier.weight(1f))
                IconButton({
                    change(view.copy(kind = CollectionKind.PLAYLISTS))
                    scroll.requestScrollToItem(0)
                    onCreatePlaylist()
                }) {
                    MusicIcon(MusicGlyph.Add, Modifier.size(26.dp), description = stringResource(R.string.create_playlist))
                }
            }
        }
        item("import", span = { GridItemSpan(maxLineSpan) }) {
            com.tgknight.privatemusic.feature.importmusic.ImportLink()
        }
        item("categories", span = { GridItemSpan(maxLineSpan) }) {
            FilterStrip(filters, kind) { change(view.copy(kind = it)) }
        }
        item("controls", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button) { sorting = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MusicIcon(MusicGlyph.Sort, Modifier.size(18.dp), description = stringResource(R.string.sort_by))
                    Text(stringResource(view.order.label), style = MaterialTheme.typography.bodySmall)
                }
                IconButton({ change(view.copy(grid = !view.grid)) }) {
                    MusicIcon(
                        if (view.grid) MusicGlyph.Queue else MusicGlyph.Grid,
                        description = stringResource(if (view.grid) R.string.view_list else R.string.view_grid)
                    )
                }
            }
        }
        if (playlistMode) {
            item("favoritesLink", span = { GridItemSpan(maxLineSpan) }) {
                FavoritesLink(favorites.size.takeIf { library.favorites.visible != null }) { change(view.copy(kind = CollectionKind.FAVORITES)) }
            }
        } else {
            item("scope", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(if (kind == CollectionKind.FAVORITES) R.string.sidebar_favorites else if (catalog.imported.isEmpty()) R.string.preview_catalog else R.string.songs),
                    Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if ((playlistMode || favoriteMode) && status !is DocumentState.Ready) {
            item("storage", span = { GridItemSpan(maxLineSpan) }) {
                Column { StorageNotice(favoriteMode) }
            }
        }
        items(missing.toList(), key = { "unavailable/$it" }) { id ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.track_unavailable), Modifier.weight(1f))
                FavoriteButton(id, stringResource(R.string.track_unavailable))
            }
        }
        if (entries.isEmpty() && missing.isEmpty() && status is DocumentState.Ready) {
            item("empty", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(if (playlistMode) R.string.empty_playlists else R.string.empty_favorites),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (playlistMode) TextButton(onCreatePlaylist) { Text(stringResource(R.string.create_playlist)) }
                }
            }
        }
        items(entries, key = { it.key }) { entry ->
            val playlist = entry.playlist
            val selected = playlist != null && playlist.id == selectedId
            CollectionCell(
                entry, view.grid,
                onClick = {
                    when {
                        playlist != null -> onOpenPlaylist(playlist)
                        entry.kind == CollectionKind.SONGS -> playCollection(entry.tracks.first(),
                            entries.filter { it.kind == CollectionKind.SONGS }.map { it.tracks.first() })
                        else -> menuKey = entry.key
                    }
                },
                modifier = Modifier.then(
                    if (LocalMusicMotion.current == MusicMotion.STANDARD) Modifier.animateItem() else Modifier
                ).padding(bottom = if (view.grid) 16.dp else 2.dp)
                    .semantics { if (playlist != null) this.selected = selected },
                selected = selected
            ) {
                if (playlist != null) {
                    IconButton({ menuKey = entry.key }) {
                        MusicIcon(MusicGlyph.More, description = stringResource(R.string.playlist_options, playlist.name))
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesLink(count: Int?, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(54.dp).background(
                    Brush.linearGradient(listOf(Color(0xFF442271), Color(0xFFEE294C))), RoundedCornerShape(10.dp)
                ), contentAlignment = Alignment.Center
            ) { MusicIcon(MusicGlyph.Heart, tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.sidebar_favorites), style = MaterialTheme.typography.titleSmall)
                Text(count?.let { trackCount(it) } ?: stringResource(if (LocalLibrary.current.favorites == DocumentState.Loading) R.string.loading_favorites else R.string.favorite_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MusicIcon(MusicGlyph.Chevron, Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(Modifier.padding(start = 66.dp, bottom = 8.dp), thickness = 0.5.dp)
    }
}
