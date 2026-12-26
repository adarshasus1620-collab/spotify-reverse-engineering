package com.tgknight.privatemusic.playback

import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.domain.library.*
import com.tgknight.privatemusic.domain.player.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private class RecordingEngine : PlaybackEngine {
    val opens = mutableListOf<Pair<String, Location>>()
    val callbacks = mutableListOf<(Transport) -> Unit>()
    var releases = 0
    var resumes = 0
    var pauses = 0
    var resets = 0
    var seeks = mutableListOf<Long>()
    var broken = false
    override var positionMs = 0L

    override fun prepare(id: String, source: Location, positionMs: Long, observe: (Transport) -> Unit) {
        check(!broken)
        opens.add(id to source)
        callbacks.add(observe)
        this.positionMs = positionMs
    }
    override fun play() { resumes++ }
    override fun pause() { pauses++ }
    override fun seekTo(positionMs: Long) { seeks.add(positionMs) }
    override fun reset() { resets++ }
    override fun release() { releases++ }
}

class PlaybackCoordinatorTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val engine = RecordingEngine()
    private var catalog: CatalogSnapshot? = library()
    private var locked = false
    private var hold = false
    private var denied = false
    private val pending = mutableListOf<Continuation<SourceResolution>>()
    private val resolver = AudioSourceResolver { id, excluded ->
        val location = catalog!!.byId.getValue(id).accessible.first { it !in excluded }
        when {
            hold -> suspendCoroutine { pending.add(it) }
            denied -> SourceResolution.Unavailable(TrackAvailability.PERMISSION_REQUIRED)
            else -> SourceResolution.Authorized(location)
        }
    }
    private val player = PlaybackCoordinator(scope, engine, resolver, { catalog }, { !locked }).apply { foreground() }
    private val snapshot get() = player.state.value
    private val transport get() = snapshot.transport
    private val ids = listOf("local:a", "preview-1", "local:c", "local:b")
    private val playing = Transport(PlaybackStatus.READY, durationMs = 12000, seekable = true,
        isPlaying = true, playWhenReady = true)
    private val ended = playing.copy(status = PlaybackStatus.ENDED, isPlaying = false, positionMs = 12000)
    private val failed = Transport(PlaybackStatus.FAILED, failure = PlaybackFailure.PERMISSION)
    private fun select(id: String = "a") = player.select(song(id), ids)
    private fun send(event: Transport) = engine.callbacks.last().invoke(event)
    private fun ready() {
        select()
        send(playing)
    }

    @After fun close() = scope.cancel()

    @Test fun lazyUntilSelection() {
        assertTrue(engine.opens.isEmpty())
        assertEquals(PlaybackStatus.IDLE, transport.status)
    }
    @Test fun preparationDoesNotPretendAudioIsPlaying() {
        select()
        assertFalse(transport.isPlaying)
        assertEquals(PlaybackStatus.PREPARING, transport.status)
    }
    @Test fun historicalSelectionUsesCanonicalMediaId() {
        select("old")
        assertEquals("local:a", engine.opens.single().first)
    }
    @Test fun tappingCurrentTrackDoesNotRestartIt() {
        ready()
        select()
        assertEquals(1, engine.opens.size)
    }
    @Test fun endedAdvancesOnlyToEligibleLocalTrack() {
        ready()
        send(ended)
        assertEquals("local:b", snapshot.sequence.current)
        assertEquals(2, engine.opens.size)
    }
    @Test fun lastTrackStopsAtEndAndReplayStartsAtZero() {
        select("b")
        send(ended)
        assertEquals(1, engine.opens.size)
        assertFalse(transport.playWhenReady)
        player.toggle()
        assertEquals("local:b", engine.opens.last().first)
        assertEquals(0L, engine.positionMs)
    }
    @Test fun previousRestartsAfterThreshold() {
        select("b")
        send(playing)
        engine.positionMs = 3001
        player.previous()
        assertEquals(listOf(0L), engine.seeks)
        assertEquals("local:b", snapshot.sequence.current)
    }
    @Test fun previousBeforeThresholdUsesCollection() {
        select("b")
        send(playing)
        engine.positionMs = 3000
        player.previous()
        assertEquals("local:a", snapshot.sequence.current)
    }
    @Test fun nextAtEndDoesNothing() {
        select("b")
        player.next()
        assertEquals(1, engine.opens.size)
    }
    @Test fun jumpKeepsSequenceAndRejectsUnknown() {
        ready()
        player.jump("local:unknown")
        assertEquals(1, engine.opens.size)
        player.jump("local:b")
        assertTrue(snapshot.sequence.hasPrevious)
    }
    @Test fun seekClampsToDuration() {
        ready()
        player.seek(-5)
        player.seek(Long.MAX_VALUE)
        assertEquals(listOf(0L, 12000L), engine.seeks)
    }
    @Test fun unseekableIgnoresSeek() {
        select()
        send(playing.copy(seekable = false))
        player.seek(10)
        assertTrue(engine.seeks.isEmpty())
    }
    @Test fun readsEnginePositionOnlyWhenAttached() {
        ready()
        engine.positionMs = 9154
        assertEquals(9154L, player.position())
        player.background()
        engine.positionMs = 0
        assertEquals(9154L, player.position())
    }
    @Test fun pauseAndResumeDoNotPrepareAgain() {
        ready()
        player.toggle()
        assertFalse(transport.isPlaying)
        player.toggle()
        assertEquals(1, engine.pauses)
        assertEquals(1, engine.resumes)
        assertEquals(1, engine.opens.size)
    }
    @Test fun suppressionIsDistinctFromPlaying() {
        ready()
        send(playing.copy(suppressed = true, isPlaying = false))
        assertFalse(transport.isPlaying)
        assertTrue(transport.playWhenReady)
        player.toggle()
        assertEquals(1, engine.pauses)
    }
    @Test fun noisyPauseDoesNotAutoResume() {
        ready()
        send(playing.copy(isPlaying = false, playWhenReady = false))
        player.foreground()
        assertFalse(transport.isPlaying)
        assertEquals(0, engine.resumes)
    }
    @Test fun lostFocusCannotTriggerAlternateSource() {
        ready()
        send(failed.copy(failure = PlaybackFailure.FOCUS))
        assertEquals(PlaybackFailure.FOCUS, transport.failure)
        assertEquals(1, engine.opens.size)
    }
    @Test fun selectionWhileLockedOpensNothing() {
        locked = true
        select()
        assertTrue(engine.opens.isEmpty())
    }
    @Test fun unavailableSelectionDoesNotPrepareAnotherFile() {
        select("c")
        assertEquals(PlaybackFailure.MISSING, transport.failure)
        assertTrue(engine.opens.isEmpty())
    }
    @Test fun deniedSourceStaysUnavailableUntilUserRetry() {
        denied = true
        select()
        assertEquals(PlaybackFailure.PERMISSION, transport.failure)
        denied = false
        player.toggle()
        assertEquals(1, engine.opens.size)
    }
    @Test fun permissionLossReopensSafAtSamePosition() {
        ready()
        send(failed.copy(positionMs = 4231))
        assertEquals(listOf(media, file), engine.opens.map { it.second })
        assertEquals(4231L, engine.positionMs)
    }
    @Test fun fallbackExhaustionStops() {
        ready()
        send(failed)
        send(failed)
        assertEquals(2, engine.opens.size)
        assertEquals(PlaybackFailure.PERMISSION, transport.failure)
    }
    @Test fun decoderFailureDoesNotRetryDifferentLocations() {
        ready()
        send(failed.copy(failure = PlaybackFailure.UNSUPPORTED))
        assertEquals(PlaybackFailure.UNSUPPORTED, transport.failure)
        assertEquals(1, engine.opens.size)
    }
    @Test fun preflightRejectionsAreNotTriedAgainOnFailure() {
        hold = true
        select()
        pending.single().resume(SourceResolution.Authorized(file, setOf(media)))
        send(failed)
        assertEquals(1, pending.size)
        assertEquals(PlaybackFailure.PERMISSION, transport.failure)
    }
    @Test fun fallbackSourceRevokedWhileFirstSourceRestored() {
        ready()
        send(failed)
        send(playing)
        val restored = library().entries.first().copy(locations = listOf(media))
        catalog = CatalogSnapshot(entries = listOf(restored))
        player.reconcile(catalog)
        assertEquals(listOf(media, file, media), engine.opens.map { it.second })
    }
    @Test fun backgroundAfterCompletionReplaysFromBeginning() {
        select("b")
        engine.positionMs = 12000
        send(ended)
        player.background()
        player.foreground()
        player.toggle()
        assertEquals(0L, engine.positionMs)
    }
    @Test fun screenLockBeforeResolutionReturnsPreventsPlayback() {
        hold = true
        select()
        locked = true
        pending.single().resume(SourceResolution.Authorized(media))
        assertTrue(engine.opens.isEmpty())
        assertFalse(transport.playWhenReady)
    }
    @Test fun initializationFailureBecomesOutputError() {
        engine.broken = true
        select()
        assertEquals(PlaybackFailure.OUTPUT, transport.failure)
    }
    @Test fun blockedCatalogStopsPlayback() {
        ready()
        catalog = null
        player.reconcile(null)
        assertFalse(transport.isPlaying)
        assertEquals(PlaybackFailure.UNVERIFIED, transport.failure)
    }
    @Test fun switchingToPreviewInvalidatesAttachedEngine() {
        ready()
        player.select(song("a").copy(origin = TrackOrigin.PREVIEW), ids)
        send(playing)
        assertNull(snapshot.sequence.current)
        assertFalse(transport.isPlaying)
    }
    @Test fun oldCallbacksCannotAdvanceNewSelection() {
        ready()
        player.next()
        engine.callbacks.first().invoke(ended)
        engine.callbacks.first().invoke(failed)
        assertEquals("local:b", snapshot.sequence.current)
        assertEquals(PlaybackStatus.PREPARING, transport.status)
    }
    @Test fun nonCooperativeOldResolutionCannotReplaceNewSelection() {
        hold = true
        select()
        hold = false
        select("b")
        pending.single().resume(SourceResolution.Authorized(media))
        assertEquals("local:b", engine.opens.single().first)
    }
    @Test fun unexpectedResolverLocationFailsClosed() {
        hold = true
        select()
        pending.single().resume(SourceResolution.Authorized(tree))
        assertTrue(engine.opens.isEmpty())
        assertEquals(PlaybackFailure.UNVERIFIED, transport.failure)
    }
    @Test fun pauseCancelsInFlightResolution() {
        hold = true
        select()
        player.toggle()
        pending.single().resume(SourceResolution.Authorized(media))
        assertTrue(engine.opens.isEmpty())
    }
    @Test fun backgroundDuringResolutionPreventsLateAutoplay() {
        hold = true
        select()
        player.background()
        player.foreground()
        pending.single().resume(SourceResolution.Authorized(media))
        assertTrue(engine.opens.isEmpty())
    }
    @Test fun backgroundDuringFallbackPreventsLateAutoplay() {
        ready()
        hold = true
        send(failed)
        player.background()
        player.foreground()
        pending.single().resume(SourceResolution.Authorized(file))
        assertEquals(1, engine.opens.size)
        assertFalse(transport.playWhenReady)
    }
    @Test fun backgroundDuringPreparationReleasesAndIgnoresCallbacks() {
        select()
        player.background()
        send(playing)
        send(ended)
        assertEquals(1, engine.releases)
        assertFalse(transport.isPlaying)
        assertEquals(1, engine.opens.size)
    }
    @Test fun resumeRequiresExplicitPlayAndRestoresPosition() {
        ready()
        engine.positionMs = 7100
        player.background()
        player.foreground()
        assertEquals(1, engine.opens.size)
        player.toggle()
        assertEquals(2, engine.opens.size)
        assertEquals(7100L, engine.positionMs)
    }
}
