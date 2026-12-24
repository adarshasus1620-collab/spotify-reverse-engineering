package com.tgknight.privatemusic.feature.discovery

import com.tgknight.privatemusic.core.model.*
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.navigation.AppUiState
import com.tgknight.privatemusic.feature.player.upcomingPreviews
import org.junit.Assert.*
import org.junit.Test

class ImportedMusicTest {
    private val local = previewTracks.first().copy(id = "local:test", origin = TrackOrigin.LOCAL, durationMs = 0)
    private val resolver = TrackResolver(listOf(local) + previewTracks)

    @Test fun oldReferencesResolveWithoutChangingOrderOrAddingTheSameTrackAgain() {
        val alias = "local:previous"
        val catalog = TrackResolver(listOf(local), mapOf(alias to local.id))
        val playlist = Playlist("p", "P", listOf(alias, "missing", alias), 1)
        assertEquals(listOf(local, local), playlist.knownTracks(catalog))
        assertTrue(playlist.candidates(catalog).isEmpty())
        assertEquals(mapOf(local.id to 2L), catalog.favoriteDates(mapOf(alias to 2L, local.id to 8L)))
        assertEquals(local, catalog.resolve(alias))
    }

    @Test fun mixedPlaylistPreservesOrderAndUnknownReferences() {
        val saved = Playlist("p", "p", listOf("absent", local.id, "preview-2", local.id), 0)
        assertEquals(listOf(local, previewTracks[1], local), saved.knownTracks(resolver))
        assertEquals("absent", saved.trackIds.first())
        assertFalse(local in saved.candidates(resolver))
    }

    @Test fun localFavoriteIsIndependentOfSameTitledPreview() {
        val result = collectionEntries(CollectionKind.FAVORITES, emptyList(), setOf(local.id), catalog = resolver)
        assertEquals(local, result.single().tracks.single())
    }

    @Test fun sameArtistOrAlbumNeverMixesPreviewAndImport() {
        for (kind in listOf(CollectionKind.ARTISTS, CollectionKind.ALBUMS)) {
            val result = collectionEntries(kind, emptyList(), emptySet(), catalog = resolver)
            assertEquals(6, result.size)
            assertEquals(6, result.distinctBy { it.key }.size)
        }
    }

    @Test fun searchesBothKindsCaseInsensitively() {
        val result = collectionEntries(CollectionKind.SONGS, emptyList(), emptySet(), "mira sol", catalog = resolver)
        assertEquals(2, result.size)
    }

    @Test fun localSelectionHasNoPreviewQueueAndCanSwitchBack() {
        val state = AppUiState(selectedLocalTrack = local)
        assertEquals(local, state.selectedPreviewTrack)
        assertTrue(upcomingPreviews(local.id).isEmpty())
        assertEquals(previewTracks[1], state.selectPreviewTrack("preview-2").selectedPreviewTrack)
    }

    @Test fun unknownDurationHasNoInventedLength() = assertEquals("—", local.durationLabel())
}
