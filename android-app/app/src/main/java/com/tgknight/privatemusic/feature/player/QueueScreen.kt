package com.tgknight.privatemusic.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.MusicTrackRow
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.core.designsystem.components.availabilityLabel
import com.tgknight.privatemusic.feature.discovery.durationLabel
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.library.FavoriteButton

internal fun upcomingPreviews(selectedId: String): List<Track> = if (selectedId.startsWith("local:")) emptyList() else previewTracks.filterNot { it.id == selectedId }

@Composable
internal fun QueueScreen(
    selected: Track,
    onClose: () -> Unit,
    onTrackSelected: (Track) -> Unit
) {
    val snapshot = playbackFor(selected)
    val sequence = snapshot?.sequence
    val playback = LocalPlayback.current
    val catalog = com.tgknight.privatemusic.feature.discovery.LocalCatalog.current
    val upcoming = remember(selected.id, sequence, catalog) {
        if (sequence == null) upcomingPreviews(selected.id)
        else sequence.ids.drop(sequence.index + 1).mapNotNull(catalog::resolve)
    }
    val margin = LocalMusicLayout.current.spacing.contentMargin.coerceAtMost(26.dp)
    val secondary = Color.White.copy(alpha = 0.76f)
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(Modifier.widthIn(max = 660.dp).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerAction(MusicGlyph.Clear, stringResource(R.string.close_queue), onClose)
                Text(
                    stringResource(R.string.open_queue), Modifier.weight(1f).semantics { heading() },
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge
                )
                Box(Modifier.size(48.dp))
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = margin, end = margin, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                item("selected") {
                    Text(
                        stringResource(R.string.preview_selected), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium
                    )
                    MusicTrackRow(
                        selected, onClick = onClose, secondary = secondary,
                        modifier = Modifier.semantics { this.selected = true },
                        actionLabel = stringResource(R.string.close_queue),
                        subtitle = stringResource(R.string.track_metadata, selected.artist, selected.durationLabel())
                    ) {
                        FavoriteButton(selected)
                    }
                    Text(
                        stringResource(snapshot.label(selected)), color = secondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider(Modifier.padding(vertical = 15.dp), thickness = 0.5.dp, color = Color.White.copy(alpha = 0.18f))
                    Text(
                        stringResource(when {
                            selected.origin != TrackOrigin.LOCAL -> R.string.upcoming_previews
                            sequence == null -> R.string.import_queue
                            upcoming.isEmpty() -> R.string.playback_last
                            else -> R.string.playback_upcoming
                        }), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(upcoming, key = { it.id }) { track ->
                    MusicTrackRow(
                        track, onClick = {
                            if (sequence == null) onTrackSelected(track)
                            else {
                                playback?.jump(track.id)
                                onClose()
                            }
                        }, secondary = secondary,
                        subtitle = stringResource(R.string.track_metadata, track.artist, track.durationLabel())
                    ) { FavoriteButton(track) }
                }
            }
        }
    }
}
