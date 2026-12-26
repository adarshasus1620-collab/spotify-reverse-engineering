package com.tgknight.privatemusic.playback

import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.data.local.validPlaybackUri
import com.tgknight.privatemusic.domain.library.*
import com.tgknight.privatemusic.domain.player.*
import com.tgknight.privatemusic.feature.player.canToggle
import com.tgknight.privatemusic.feature.player.playbackClock
import org.junit.Assert.*
import org.junit.Test

internal fun song(key: String) = Track("local:$key", "Fixture", "", "", 12000, 0, TrackOrigin.LOCAL)
internal val media = Location(MusicSource(SourceKind.DEVICE, "device"),
    "content://media/external_primary/audio/media/42", "row", "stamp")
internal val file = Location(MusicSource(SourceKind.FILE, "content://provider/document/a"),
    "content://provider/document/a", "doc", "stamp")
internal val tree = Location(MusicSource(SourceKind.TREE, "content://provider/tree/a"),
    "content://provider/tree/a/document/b", "doc", "stamp")
internal fun CatalogEntry.disabled() = withLocations(locations.map { it.copy(status = TrackAvailability.MISSING) })
internal fun library() = CatalogSnapshot(entries = listOf(
    CatalogEntry(song("a"), "audio/mpeg", listOf(media, file), listOf(TrackAlias(song("old"), "audio/mpeg"))),
    CatalogEntry(song("b"), "audio/flac", listOf(tree)),
    CatalogEntry(song("c"), "audio/wav", listOf(file)).disabled()
))

class PlaybackPolicyTest {
    private fun sequence(vararg order: String) = PlaybackSequence.build("local:old", order.toList(), library())

    @Test fun acceptsAudioRowsOnScopedVolume() = assertTrue(media.validPlaybackUri())
    @Test fun acceptsLegacyAudioVolume() =
        assertTrue(media.copy(uri = "content://media/external/audio/media/4").validPlaybackUri())
    @Test fun rejectsMediaAuthoritySpoofing() =
        assertFalse(media.copy(uri = "content://media.evil/external/audio/media/4").validPlaybackUri())
    @Test fun rejectsNonAudioMediaRows() =
        assertFalse(media.copy(uri = "content://media/external/images/media/4").validPlaybackUri())
    @Test fun acceptsFileWithinExactGrant() = assertTrue(file.validPlaybackUri())
    @Test fun rejectsDifferentFileOnSameProvider() =
        assertFalse(file.copy(uri = file.uri + "2").validPlaybackUri())
    @Test fun acceptsTreeChild() = assertTrue(tree.validPlaybackUri())
    @Test fun rejectsSimilarlyNamedSiblingTree() =
        assertFalse(tree.copy(uri = "content://provider/tree/ab/document/b").validPlaybackUri())
    @Test fun rejectsBadSchemesEvenIfPersistedAsRoot() {
        for (uri in listOf("http://provider/1", "https://provider/1", "file:///test", "/tmp/a",
            "rtsp://provider/1", "content:///1", "content://provider/%xx")) {
            assertFalse(file.copy(source = file.source.copy(root = uri), uri = uri).validPlaybackUri())
        }
    }

    @Test fun canonicalizesBothCurrentAndSequence() {
        val result = sequence("local:b", "local:old")
        assertEquals("local:a", result.current)
        assertEquals(listOf("local:b", "local:a"), result.ids)
    }
    @Test fun deduplicatesReconciledReferencesInDisplayOrder() =
        assertEquals(listOf("local:a", "local:b"), sequence("local:old", "local:b", "local:a").ids)
    @Test fun skipsUnresolvedMissingAndPreviewEntries() =
        assertEquals(listOf("local:a"), sequence("preview-1", "local:a", "local:c", "local:gone").ids)
    @Test fun explicitSelectionOutsideCollectionIsSingle() =
        assertEquals(listOf("local:a"), sequence("local:b").ids)
    @Test fun noWrapOrInvalidIndex() {
        val order = sequence("local:a", "local:b")
        assertFalse(order.hasPrevious)
        assertTrue(order.hasNext)
        assertFalse(order.at(1)!!.hasNext)
        assertNull(order.at(2))
        assertNull(order.at(-1))
    }
    @Test fun emptySequenceHasNoControls() {
        val order = PlaybackSequence()
        assertNull(order.current)
        assertFalse(order.hasNext || order.hasPrevious)
    }
    @Test fun reconciliationKeepsCurrentAndRemovesDuplicates() {
        val original = PlaybackSequence(listOf("local:b", "local:old", "local:a"), 2)
        assertEquals(PlaybackSequence(listOf("local:b", "local:a"), 1), original.reconcile(library()))
    }
    @Test fun previewOriginCannotBeDisguisedAsLocalId() =
        assertFalse(song("a").copy(origin = TrackOrigin.PREVIEW).isLocalSelection())
    @Test fun previewIdCannotBeDisguisedAsLocalOrigin() =
        assertFalse(song("a").copy(id = "preview-1").isLocalSelection())
    @Test fun unavailableCannotStart() {
        val snapshot = PlaybackSnapshot(sequence("local:a"))
        assertTrue(snapshot.canToggle(song("a")))
        assertFalse(snapshot.canToggle(song("a").copy(availability = TrackAvailability.PERMISSION_REQUIRED)))
    }
    @Test fun staleControlsAndPreviewCannotToggleAnotherTrack() {
        val snapshot = PlaybackSnapshot(sequence("local:a"), Transport(playWhenReady = true))
        assertFalse(snapshot.canToggle(song("b")))
        assertFalse(snapshot.canToggle(song("a").copy(origin = TrackOrigin.PREVIEW)))
    }
    @Test fun noPlayerCannotStart() = assertFalse(null.canToggle(song("a")))
    @Test fun unknownOrZeroDurationCannotSeek() {
        val ready = Transport(PlaybackStatus.READY, seekable = true)
        assertFalse(ready.canSeek)
        assertFalse(ready.copy(durationMs = 0).canSeek)
        assertTrue(ready.copy(durationMs = 1).canSeek)
    }
    @Test fun durationAloneDoesNotAllowSeek() =
        assertFalse(Transport(PlaybackStatus.READY, durationMs = 10).canSeek)
    @Test fun durationClockHandlesUnknownAndLongTracks() {
        assertEquals("—", playbackClock(null))
        assertEquals("—", playbackClock(-1))
        assertEquals("0:00", playbackClock(0))
        assertEquals("61:01", playbackClock(3661000))
    }
    @Test fun permissionAndMissingRemainDistinct() {
        assertEquals(PlaybackFailure.PERMISSION, TrackAvailability.PERMISSION_REQUIRED.failure())
        assertEquals(PlaybackFailure.MISSING, TrackAvailability.MISSING.failure())
        assertEquals(PlaybackFailure.STORAGE, TrackAvailability.STORAGE_UNAVAILABLE.failure())
    }
}
