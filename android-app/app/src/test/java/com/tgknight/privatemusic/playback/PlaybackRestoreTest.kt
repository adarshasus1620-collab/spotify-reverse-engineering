package com.tgknight.privatemusic.playback

import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.domain.library.*
import com.tgknight.privatemusic.domain.player.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class PlaybackRestoreTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val ticks = Channel<Unit>()
    private val saves = mutableListOf<PlaybackCheckpoint>()
    private var catalog: CatalogSnapshot? = library()
    private var denied = false
    private val resolved = mutableListOf<String>()
    private val prepared = mutableListOf<Pair<String, Long>>()
    private var position = 0L
    private lateinit var event: (Transport) -> Unit
    private val engine = object : PlaybackEngine {
        override val positionMs get() = position
        override fun prepare(id: String, source: Location, positionMs: Long, observe: (Transport) -> Unit) {
            prepared.add(id to positionMs)
            position = positionMs
            event = observe
        }
        override fun play() = error("Should resolve before playing a restored track")
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) { position = positionMs }
        override fun reset() { position = 0 }
        override fun release() { position = 0 }
    }
    private val player = PlaybackCoordinator(scope, engine, { id, _ ->
        resolved.add(id)
        if (denied) SourceResolution.Unavailable(TrackAvailability.PERMISSION_REQUIRED)
        else SourceResolution.Authorized(catalog!!.byId.getValue(id).accessible.first())
    }, { catalog }, { true }, { saves.add(it) }, { ticks.receive() })
    private val state get() = player.state.value
    private val playing = Transport(PlaybackStatus.READY, durationMs = 12000, seekable = true,
        isPlaying = true, playWhenReady = true)
    private fun saved(id: String = "local:a", at: Long = 4500) = PlaybackCheckpoint.from(id, at)!!
    private fun play() {
        player.foreground()
        player.select(song("a"), listOf("local:a", "local:b"))
        event(playing)
    }

    @After fun close() = scope.cancel()

    @Test fun restoreDoesNotPrepareResolveOrPlayAcrossForegroundTransitions() {
        assertTrue(player.restore(saved()))
        player.foreground()
        player.background()
        player.foreground()
        assertEquals("local:a", state.sequence.current)
        assertEquals(4500L, player.position())
        assertEquals(12000L, state.transport.durationMs)
        assertFalse(state.transport.isPlaying || state.transport.playWhenReady)
        assertFalse(state.sequence.hasNext || state.sequence.hasPrevious)
        assertTrue(prepared.isEmpty() && resolved.isEmpty())
        assertFalse(ticks.trySend(Unit).isSuccess)
    }

    @Test fun aliasRestoresCanonicalTrackAndOnlyExplicitPlayPreparesAtSavedPosition() {
        player.foreground()
        assertTrue(player.restore(saved("local:old")))
        assertEquals("local:a", state.sequence.current)
        assertEquals(saved(), saves.single())
        assertTrue(prepared.isEmpty())
        player.toggle()
        assertEquals(listOf("local:a"), resolved)
        assertEquals(listOf("local:a" to 4500L), prepared)
    }

    @Test fun accessRevokedSinceCheckpointIsRecheckedBeforePlay() {
        player.foreground()
        player.restore(saved())
        denied = true
        player.toggle()
        assertEquals(PlaybackFailure.PERMISSION, state.transport.failure)
        assertTrue(prepared.isEmpty())
        assertEquals(saved(), saves.last())
    }

    @Test fun missingFileKeepsReferenceAndPosition() {
        assertTrue(player.restore(saved("local:c")))
        assertEquals("local:c", state.sequence.current)
        player.background()
        player.foreground()
        assertEquals(PlaybackFailure.MISSING, state.transport.failure)
        assertEquals(4500L, player.position())
        assertTrue(prepared.isEmpty())
    }

    @Test fun unknownTrackDoesNotSelectAnotherSongOrOverwriteStorage() {
        assertFalse(player.restore(saved("local:gone")))
        assertNull(state.sequence.current)
        player.background()
        assertTrue(saves.isEmpty() && prepared.isEmpty())
    }

    @Test fun unavailableCatalogDoesNotDestroySavedPoint() {
        catalog = null
        assertFalse(player.restore(saved()))
        assertTrue(saves.isEmpty())
        catalog = library()
        assertTrue(player.restore(saved()))
    }

    @Test fun restoredGrantAloneCannotStartAudio() {
        val snapshot = library()
        val row = snapshot.entries.first()
        catalog = CatalogSnapshot(entries = listOf(row.withLocations(
            row.locations.map { it.copy(status = TrackAvailability.PERMISSION_REQUIRED) }
        )))
        player.restore(saved())
        assertEquals(PlaybackFailure.PERMISSION, state.transport.failure)
        catalog = snapshot
        player.reconcile(snapshot)
        assertNull(state.transport.failure)
        assertEquals(4500L, player.position())
        assertFalse(state.transport.playWhenReady)
        assertTrue(prepared.isEmpty())
    }

    @Test fun positionPastDurationStartsAtZeroOnlyWhenAsked() {
        assertTrue(player.restore(saved(at = 12001)))
        assertEquals(0L, player.position())
        assertFalse(state.transport.playWhenReady)
        assertEquals(saved(at = 0), saves.single())
    }

    @Test fun lateStartupReadCannotDisplaceLocalSelection() {
        play()
        assertFalse(player.restore(saved("local:b")))
        assertEquals("local:a", state.sequence.current)
        assertEquals(1, prepared.size)
    }

    @Test fun selectingPreviewInvalidatesPendingLocalRestoreAndNeverStartsIt() {
        player.select(song("a").copy(origin = TrackOrigin.PREVIEW, id = "preview-2"), emptyList())
        assertFalse(player.restore(saved()))
        assertNull(state.sequence.current)
        assertEquals(saved("preview-2", 0), saves.single())
        assertTrue(prepared.isEmpty())
    }

    @Test fun checkpointUsesLivePositionAndDoesNotPublishProgressToUi() {
        play()
        val original = state
        position = 7042
        assertTrue(ticks.trySend(Unit).isSuccess)
        assertEquals(saved(at = 7042), saves.last())
        assertSame(original, state)
    }

    @Test fun pauseStopsPeriodicSavesAndCapturesFinalPosition() {
        play()
        position = 5501
        player.toggle()
        assertEquals(saved(at = 5501), saves.last())
        assertFalse(ticks.trySend(Unit).isSuccess)
    }

    @Test fun seekAndLifecycleSaveActualPositionBeforeRelease() {
        play()
        player.seek(6440)
        assertEquals(saved(at = 6440), saves.last())
        position = 6677
        player.background()
        assertEquals(0L, position)
        assertEquals(saved(at = 6677), saves.last())
        assertFalse(ticks.trySend(Unit).isSuccess)
    }

    @Test fun naturalAdvanceStoresNewIdWithoutPriorPosition() {
        play()
        position = 12000
        event(playing.copy(status = PlaybackStatus.ENDED, positionMs = 12000, isPlaying = false))
        assertEquals(saved("local:b", 0), saves.last())
    }

    @Test fun focusPauseSavesAndStopsPeriodicTimer() {
        play()
        position = 5179
        event(playing.copy(positionMs = position, isPlaying = false, playWhenReady = false))
        assertEquals(saved(at = position), saves.last())
        assertFalse(ticks.trySend(Unit).isSuccess)
    }
}
