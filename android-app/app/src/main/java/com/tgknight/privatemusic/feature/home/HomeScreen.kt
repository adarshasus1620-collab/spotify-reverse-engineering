package com.tgknight.privatemusic.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.components.CoverArtwork
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.MusicSectionHeader
import com.tgknight.privatemusic.core.designsystem.components.MusicTrackRow
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.feature.discovery.CollectionArtwork
import com.tgknight.privatemusic.feature.discovery.CollectionKind
import com.tgknight.privatemusic.feature.discovery.ScreenTitle
import com.tgknight.privatemusic.feature.discovery.coverTracks
import com.tgknight.privatemusic.feature.discovery.trackCount
import com.tgknight.privatemusic.feature.library.FavoriteButton
import java.util.Calendar

private val shortcuts = listOf(
    CollectionKind.FAVORITES to MusicGlyph.Heart, CollectionKind.PLAYLISTS to MusicGlyph.Playlist,
    CollectionKind.ALBUMS to MusicGlyph.Album, CollectionKind.ARTISTS to MusicGlyph.Artist
)

@Composable
internal fun HomeScreen(
    padding: PaddingValues,
    playlists: List<Playlist>,
    onCollection: (CollectionKind) -> Unit,
    onPlaylist: (Playlist) -> Unit,
    onSettings: () -> Unit,
    onTrackSelected: (Track) -> Unit
) {
    val spacing = LocalMusicLayout.current.spacing
    val margin = spacing.contentMargin
    val inset = Modifier.padding(horizontal = margin)
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) {
        in 5..11 -> R.string.greeting_morning
        in 12..17 -> R.string.greeting_afternoon
        else -> R.string.greeting_evening
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val content = maxWidth - margin * 2
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = when {
            content >= 620.dp * scale -> 4
            content >= 240.dp * scale -> 2
            else -> 1
        }
        val largeText = scale > 1.2f
        val featured = ((content - spacing.artworkGap) / 2).coerceIn(minOf(136.dp * scale, 238.dp), 238.dp)
        val small = (content / 3).coerceIn(minOf(102.dp * scale, 160.dp), 160.dp)
        val groups = remember(columns) { shortcuts.chunked(columns) }
        val catalog = com.tgknight.privatemusic.feature.discovery.LocalCatalog.current
        val playCollection = com.tgknight.privatemusic.feature.player.collectionAction(onTrackSelected)
        val artists = remember(catalog) { catalog.tracks.distinctBy(Track::artist) }
        val albums = remember(catalog) { catalog.albums.values.map { it.first() } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item("welcome") {
                Column(inset) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val name = stringResource(R.string.app_name)
                        Text(
                            buildAnnotatedString {
                                append(name.substringBefore("Music"))
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                                    append(name.removePrefix(name.substringBefore("Music")))
                                }
                            },
                            Modifier.weight(1f), style = MaterialTheme.typography.titleLarge
                        )
                        IconButton(onSettings) {
                            MusicIcon(MusicGlyph.Settings, description = stringResource(R.string.tab_settings))
                        }
                    }
                    ScreenTitle(stringResource(greeting))
                    Text(
                        stringResource(if (catalog.imported.isEmpty()) R.string.preview_catalog else R.string.import_title), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item("shortcuts") {
                Column(inset.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    groups.forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            group.forEach { (kind, glyph) ->
                                QuickLink(kind.label, glyph, Modifier.weight(1f)) { onCollection(kind) }
                            }
                        }
                    }
                }
            }
            item("import") {
                com.tgknight.privatemusic.feature.importmusic.LocalImport.current?.let { open ->
                    QuickLink(
                        R.string.import_music, MusicGlyph.Device,
                        inset.fillMaxWidth().padding(top = 12.dp)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), RoundedCornerShape(14.dp)),
                        open
                    )
                }
            }
            if (catalog.recent.isNotEmpty()) {
                item("recent") {
                    MusicSectionHeader(stringResource(R.string.import_recent), inset.padding(top = 10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = margin),
                        horizontalArrangement = Arrangement.spacedBy(spacing.artworkGap)
                    ) {
                        items(catalog.recent, key = { it.id }) { song ->
                            com.tgknight.privatemusic.core.designsystem.components.ArtworkCard(
                                song, song.title, song.artist, { playCollection(song, catalog.recent) }, Modifier.width(small)
                            )
                        }
                    }
                }
            }
            item("featured") {
                MusicSectionHeader(stringResource(R.string.featured_albums), inset.padding(top = 10.dp)) {
                    onCollection(CollectionKind.ALBUMS)
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = margin),
                    horizontalArrangement = Arrangement.spacedBy(spacing.artworkGap)
                ) {
                    items(albums, key = { it.id }) { track ->
                        Box(
                            Modifier.width(featured).heightIn(min = featured).clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button) {
                                    playCollection(track, catalog.albums.getValue(Triple(track.album, track.artist, track.origin)))
                                },
                            contentAlignment = Alignment.BottomStart
                        ) {
                            CoverArtwork(track, Modifier.matchParentSize(), 0.dp)
                            Column(
                                Modifier.fillMaxWidth().background(Brush.verticalGradient(
                                    0f to Color.Transparent, 0.28f to Color.Black.copy(alpha = 0.60f),
                                    1f to Color.Black.copy(alpha = 0.86f)
                                )).padding(start = 12.dp, end = 10.dp, top = 32.dp, bottom = 10.dp)
                            ) {
                                Text(
                                    track.album, style = MaterialTheme.typography.titleMedium, color = Color.White,
                                    maxLines = if (largeText) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    track.artist, style = MaterialTheme.typography.bodySmall, color = Color.White,
                                    maxLines = if (largeText) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            if (playlists.isNotEmpty()) {
                item("playlists") {
                    MusicSectionHeader(stringResource(R.string.sidebar_playlists), inset.padding(top = 12.dp)) {
                        onCollection(CollectionKind.PLAYLISTS)
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = margin),
                        horizontalArrangement = Arrangement.spacedBy(spacing.artworkGap)
                    ) {
                        items(playlists, key = { it.id }) { playlist ->
                            Column(Modifier.width(small).clickable(role = Role.Button) { onPlaylist(playlist) }) {
                                val tracks = remember(playlist, catalog) { playlist.coverTracks(catalog) }
                                CollectionArtwork(tracks, Modifier.fillMaxWidth().aspectRatio(1f))
                                Text(
                                    playlist.name, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelLarge,
                                    maxLines = if (largeText) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(trackCount(playlist.trackIds.size), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            item("artists") {
                MusicSectionHeader(stringResource(R.string.artists), inset.padding(top = 12.dp)) {
                    onCollection(CollectionKind.ARTISTS)
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = margin),
                    horizontalArrangement = Arrangement.spacedBy(spacing.artworkGap)
                ) {
                    items(artists, key = { it.artist }) { track ->
                        Column(
                            Modifier.width(small).clickable(role = Role.Button) {
                                playCollection(track, catalog.artists.getValue(track.artist to track.origin))
                            },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CoverArtwork(track, Modifier.size(small), small / 2)
                            Text(
                                track.artist, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall,
                                maxLines = if (largeText) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            item("songs") {
                MusicSectionHeader(stringResource(R.string.preview_songs), inset.padding(top = 10.dp)) {
                    onCollection(CollectionKind.SONGS)
                }
            }
            items(previewTracks, key = { it.id }) { track ->
                MusicTrackRow(
                    track, onClick = { onTrackSelected(track) }, modifier = inset,
                    subtitle = stringResource(R.string.track_metadata, track.artist, track.album)
                ) { FavoriteButton(track) }
            }
        }
    }
}

@Composable
private fun QuickLink(@androidx.annotation.StringRes label: Int, glyph: MusicGlyph, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(
            Brush.horizontalGradient(listOf(colors.primary.copy(alpha = 0.11f), Color.Transparent))
        ).background(colors.surfaceVariant.copy(alpha = 0.70f))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MusicIcon(glyph, Modifier.size(26.dp), colors.primary)
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
    }
}
