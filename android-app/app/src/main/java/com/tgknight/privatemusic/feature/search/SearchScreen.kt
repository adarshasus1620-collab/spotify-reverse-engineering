package com.tgknight.privatemusic.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.artwork.PreviewArtwork
import com.tgknight.privatemusic.core.designsystem.components.CoverArtwork
import com.tgknight.privatemusic.core.designsystem.components.IOSSearchField
import com.tgknight.privatemusic.core.designsystem.components.MusicSectionHeader
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.feature.discovery.CollectionCell
import com.tgknight.privatemusic.feature.discovery.CollectionEntry
import com.tgknight.privatemusic.feature.discovery.CollectionKind
import com.tgknight.privatemusic.feature.discovery.FilterStrip
import com.tgknight.privatemusic.feature.discovery.GroupTracks
import com.tgknight.privatemusic.feature.discovery.ScreenTitle
import com.tgknight.privatemusic.feature.discovery.collectionEntries
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.library.LocalLibrary
import com.tgknight.privatemusic.feature.library.StorageNotice

private val searchFilters = listOf(
    CollectionKind.ALL, CollectionKind.SONGS, CollectionKind.ALBUMS,
    CollectionKind.PLAYLISTS, CollectionKind.ARTISTS
)

@Composable
internal fun SearchScreen(
    padding: PaddingValues,
    query: String,
    playlists: List<Playlist>,
    onQueryChange: (String) -> Unit,
    onPlaylist: (Playlist) -> Unit,
    onTrackSelected: (Track) -> Unit
) {
    val layout = LocalMusicLayout.current
    val spacing = layout.spacing
    val focus = LocalFocusManager.current
    val scroll = rememberLazyGridState()
    var filter by rememberSaveable { mutableStateOf(CollectionKind.ALL) }
    var groupKey by rememberSaveable { mutableStateOf<String?>(null) }
    val browse = query.isBlank() && filter == CollectionKind.ALL
    val favorites = LocalLibrary.current.dates.keys
    val waitingForPlaylists = filter == CollectionKind.PLAYLISTS && LocalLibrary.current.playlists !is DocumentState.Ready
    val catalog = com.tgknight.privatemusic.feature.discovery.LocalCatalog.current
    val playCollection = com.tgknight.privatemusic.feature.player.collectionAction(onTrackSelected)
    val results by androidx.compose.runtime.produceState(
        emptyList<CollectionEntry>(), browse, query, filter, playlists, favorites, catalog
    ) {
        value = if (browse) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            collectionEntries(filter, playlists, favorites, query, catalog = catalog)
        }
    }
    val top = if (filter == CollectionKind.ALL && !browse) results.firstOrNull() else null
    val groups = remember(results, top) {
        val rest = if (top == null) results else results.subList(1, results.size)
        rest.groupBy { it.kind }
    }

    fun selectFilter(value: CollectionKind) {
        focus.clearFocus()
        scroll.requestScrollToItem(0)
        filter = value
    }
    fun open(entry: CollectionEntry) {
        focus.clearFocus()
        when {
            entry.playlist != null -> onPlaylist(entry.playlist)
            entry.kind == CollectionKind.SONGS -> playCollection(entry.tracks.first(),
                results.filter { it.kind == CollectionKind.SONGS }.map { it.tracks.first() })
            else -> groupKey = entry.key
        }
    }

    results.firstOrNull { it.key == groupKey }?.let { entry ->
        GroupTracks(entry, { groupKey = null }) { playCollection(it, entry.tracks) }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(layout.searchColumns),
        modifier = Modifier.fillMaxSize(),
        state = scroll,
        contentPadding = PaddingValues(
            start = spacing.contentMargin, end = spacing.contentMargin,
            top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()
        ),
        horizontalArrangement = Arrangement.spacedBy(spacing.gridGap)
    ) {
        item("search", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ScreenTitle(stringResource(R.string.tab_search))
                IOSSearchField(query, {
                    if (it.isEmpty()) filter = CollectionKind.ALL
                    onQueryChange(it)
                })
            }
        }
        if (browse) {
            item("browse", span = { GridItemSpan(maxLineSpan) }) {
                MusicSectionHeader(stringResource(R.string.browse), Modifier.padding(top = 20.dp, bottom = 12.dp))
            }
            items(searchFilters.drop(1), key = { it.name }) { kind ->
                val cover = when (kind) {
                    CollectionKind.SONGS -> PreviewArtwork.RAIN
                    CollectionKind.ALBUMS -> PreviewArtwork.ORBIT
                    CollectionKind.PLAYLISTS -> PreviewArtwork.CURRENT
                    else -> PreviewArtwork.SATELLITES
                }
                val track = previewTracks.first { it.id == cover.trackId }
                BrowseTile(stringResource(kind.label), track) { selectFilter(kind) }
            }
            if (catalog.recent.isNotEmpty()) {
                item("recent", span = { GridItemSpan(maxLineSpan) }) {
                    MusicSectionHeader(stringResource(R.string.import_recent), Modifier.padding(vertical = 12.dp))
                }
                items(catalog.recent, key = { it.id }) { song ->
                    BrowseTile(song.title, song) { playCollection(song, catalog.recent) }
                }
            }
            item("catalog", span = { GridItemSpan(maxLineSpan) }) {
                MusicSectionHeader(stringResource(R.string.preview_catalog), Modifier.padding(top = 12.dp, bottom = 12.dp))
            }
            items(previewTracks, key = { it.id }) { track ->
                BrowseTile(track.album, track) {
                    selectFilter(CollectionKind.ALBUMS)
                    onQueryChange(track.album)
                }
            }
        } else {
            item("filters", span = { GridItemSpan(maxLineSpan) }) {
                FilterStrip(searchFilters, filter, ::selectFilter)
            }
            if (waitingForPlaylists) {
                item("storage", span = { GridItemSpan(maxLineSpan) }) { Column { StorageNotice(false) } }
            } else if (results.isEmpty()) {
                item("empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.no_results), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(if (query.isBlank()) R.string.empty_playlists else R.string.search_hint),
                            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton({
                            selectFilter(CollectionKind.ALL)
                            onQueryChange("")
                        }) { Text(stringResource(R.string.browse)) }
                    }
                }
            }
            if (top != null) {
                item("top", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        MusicSectionHeader(
                            stringResource(R.string.top_result), Modifier.padding(vertical = 10.dp),
                            badge = stringResource(top.kind.label)
                        )
                        CollectionCell(
                            top, false, { open(top) },
                            Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            groups.forEach { (kind, entries) ->
                item("heading/$kind", span = { GridItemSpan(maxLineSpan) }) {
                    MusicSectionHeader(stringResource(kind.label), Modifier.padding(top = 14.dp, bottom = 4.dp))
                }
                items(entries, key = { it.key }, span = { GridItemSpan(maxLineSpan) }) { entry ->
                    CollectionCell(entry, false, { open(entry) })
                }
            }
        }
    }
}

@Composable
private fun BrowseTile(label: String, track: Track, onClick: () -> Unit) {
    val spacing = LocalMusicLayout.current.spacing
    val base = PreviewArtwork.forTrack(track.id)?.palette?.dominant ?: Color(track.artworkColor)
    Box(
        Modifier.padding(bottom = spacing.gridGap).fillMaxWidth()
            .clip(RoundedCornerShape(spacing.artworkRadius + 2.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.TopStart
    ) {
        CoverArtwork(track, Modifier.matchParentSize(), 0.dp)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            listOf(base, base.copy(alpha = 0.68f), Color.Transparent)
        )))
        // Protect wrapped labels even where the artwork is nearly white.
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.60f), Color.Black.copy(alpha = 0.10f))
        )))
        Text(
            label, Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(12.dp),
            color = Color.White, style = MaterialTheme.typography.titleMedium
        )
    }
}
