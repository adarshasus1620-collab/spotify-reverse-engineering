package com.tgknight.privatemusic.playback

import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.domain.library.AudioSourceResolver
import com.tgknight.privatemusic.domain.library.CatalogSnapshot
import com.tgknight.privatemusic.domain.library.Location
import com.tgknight.privatemusic.domain.library.SourceResolution
import com.tgknight.privatemusic.domain.player.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Commands, state publication and player callbacks are serialized on the ViewModel's main thread. */
internal class PlaybackCoordinator(
    private val scope: CoroutineScope,
    private val engine: PlaybackEngine,
    private val resolver: AudioSourceResolver,
    private val catalog: () -> CatalogSnapshot?,
    private val unlocked: () -> Boolean,
    private val save: ((PlaybackCheckpoint) -> Unit)? = null,
    private val awaitCheckpoint: suspend () -> Unit = { delay(15_000L) }
) {
    private val mutable = MutableStateFlow(PlaybackSnapshot())
    val state = mutable.asStateFlow()
    private val sequence get() = state.value.sequence
    private val transport get() = state.value.transport
    private var foreground = false
    private var request = 0L
    private var preparation: Job? = null
    private var timer: Job? = null
    var canRestore = true
        private set
    private var activeSource: Location? = null
    private val attached get() = activeSource != null
    private var wantsAudio = false
    private val attempted = mutableSetOf<Location>()

    /** Cold restore is a presentation change only. Play must go through resolve() again. */
    fun restore(point: PlaybackCheckpoint): Boolean {
        if (!canRestore || sequence.current != null) return false
        val entry = catalog()?.byId?.get(point.trackId) ?: return false
        val track = entry.track
        if (!track.isLocalSelection()) return false
        canRestore = false
        val duration = track.durationMs.takeIf { it > 0 }
        val at = if (duration != null && point.positionMs >= duration) 0L else point.positionMs
        val unavailable = if (entry.accessible.isEmpty()) track.availability.failure() else null
        mutable.value = PlaybackSnapshot(
            PlaybackSequence(listOf(track.id), 0),
            Transport(positionMs = at, durationMs = duration, failure = unavailable)
        )
        if (track.id != point.trackId || at != point.positionMs) checkpoint()
        return true
    }

    fun checkpoint() {
        val id = sequence.current ?: return
        record(id, if (transport.status == PlaybackStatus.ENDED) 0L else position())
    }

    private fun record(id: String, at: Long) {
        val sink = save ?: return
        PlaybackCheckpoint.from(id, at)?.let(sink)
    }

    private fun stopTimer() {
        timer?.cancel()
        timer = null
    }

    private fun updateTimer() {
        if (!foreground || !attached || !transport.isPlaying || save == null) {
            stopTimer()
        } else if (timer == null) {
            timer = scope.launch {
                while (foreground && attached && transport.isPlaying) {
                    awaitCheckpoint()
                    checkpoint()
                }
            }
        }
    }

    fun foreground() {
        foreground = true
        if (!unlocked() && attached) background()
    }

    private fun invalidate(release: Boolean = false) {
        request++
        stopTimer()
        preparation?.cancel()
        preparation = null
        activeSource = null
        wantsAudio = false
        if (release) engine.release() else engine.reset()
    }

    fun background() {
        foreground = false
        val saved = if (transport.status == PlaybackStatus.ENDED) 0 else position()
        sequence.current?.let { record(it, saved) }
        invalidate(release = true)
        publish(transport.copy(status = PlaybackStatus.IDLE, positionMs = saved, isPlaying = false,
            playWhenReady = false, seekable = false, suppressed = false))
    }

    private fun clear() {
        invalidate()
        mutable.value = PlaybackSnapshot()
        attempted.clear()
    }

    fun select(track: Track, order: List<String>) {
        canRestore = false
        if (!track.isLocalSelection()) {
            clear()
            if (track.id.startsWith("preview-")) record(track.id, 0)
            return
        }
        val snapshot = catalog() ?: CatalogSnapshot()
        val next = PlaybackSequence.build(track.id, order, snapshot)
        if (sequence.current == next.current && (transport.isPlaying || wantsAudio)) {
            mutable.value = state.value.copy(sequence = next)
            return
        }
        val resumeAt = if (sequence.current == next.current && transport.status != PlaybackStatus.ENDED) position() else 0
        start(next, resumeAt)
    }

    fun reconcile(snapshot: CatalogSnapshot?) {
        val id = sequence.current ?: return
        if (snapshot == null || snapshot.byId[id] == null) {
            fail(PlaybackFailure.UNVERIFIED)
            return
        }
        val current = sequence.reconcile(snapshot)
        mutable.value = state.value.copy(sequence = current)
        val entry = snapshot.byId.getValue(id)
        if (current.current != id) checkpoint()
        if (entry.accessible.isEmpty()) fail(entry.track.availability.failure())
        else if (attached && activeSource !in entry.accessible) {
            // A catalog update can revoke/relink the playing source. Never follow it blindly.
            val at = position()
            if (wantsAudio) start(current, at) else fail(PlaybackFailure.UNVERIFIED)
        } else if (!attached && !wantsAudio && transport.failure in retryable) {
            publish(Transport(positionMs = transport.positionMs, durationMs = entry.track.durationMs.takeIf { it > 0 }))
        }
    }

    fun position(): Long = if (attached) engine.positionMs else transport.positionMs

    fun toggle() {
        if (sequence.current == null) return
        if (wantsAudio || transport.isPlaying) {
            val at = position()
            wantsAudio = false
            if (attached) {
                engine.pause()
                publish(transport.copy(isPlaying = false, playWhenReady = false, positionMs = at))
            } else {
                invalidate()
                publish(Transport(positionMs = at))
            }
            checkpoint()
        } else if (attached && transport.status != PlaybackStatus.ENDED && foreground && unlocked()) {
            wantsAudio = true
            engine.play()
        } else {
            start(sequence, if (transport.status == PlaybackStatus.ENDED) 0 else transport.positionMs)
        }
    }

    fun seek(positionMs: Long) {
        val duration = transport.durationMs ?: return
        if (!attached || !transport.canSeek || !foreground) return
        engine.seekTo(positionMs.coerceIn(0, duration))
        checkpoint()
    }

    fun previous() {
        if (transport.canSeek && (position() > 3000L || !sequence.hasPrevious)) seek(0)
        else sequence.at(sequence.index - 1)?.let { start(it, 0) }
    }

    fun next() { sequence.at(sequence.index + 1)?.let { start(it, 0) } }

    fun jump(id: String) {
        sequence.at(sequence.ids.indexOf(id))?.let { start(it, 0) }
    }

    private fun start(next: PlaybackSequence, position: Long) {
        attempted.clear()
        resolve(next, position, null)
    }

    private fun resolve(next: PlaybackSequence, position: Long, prior: PlaybackFailure?) {
        val id = next.current ?: return
        invalidate()
        mutable.value = PlaybackSnapshot(next, Transport(positionMs = position))
        record(id, position)
        if (!foreground || !unlocked()) return
        val row = catalog()?.byId?.get(id)
        if (row == null) return fail(PlaybackFailure.UNVERIFIED)
        if (row.track.availability != TrackAvailability.AVAILABLE) return fail(row.track.availability.failure())
        if (attempted.size >= 32 || row.accessible.all { it in attempted }) {
            return fail(prior ?: PlaybackFailure.UNVERIFIED)
        }
        val token = request
        wantsAudio = true
        publish(Transport(PlaybackStatus.RESOLVING, position, playWhenReady = true))
        preparation = scope.launch {
            try {
                val result = resolver.resolve(id, attempted.toSet())
                if (token != request || !foreground) return@launch
                if (!unlocked()) return@launch background()
                when (result) {
                    SourceResolution.PreviewOnly -> fail(PlaybackFailure.UNVERIFIED)
                    is SourceResolution.Unavailable -> fail(result.status.failure())
                    is SourceResolution.Authorized -> {
                        attempted.addAll(result.rejected)
                        if (!attempted.add(result.location) || result.location !in
                            catalog()?.byId?.get(id)?.accessible.orEmpty()) return@launch fail(PlaybackFailure.UNVERIFIED)
                        activeSource = result.location
                        publish(transport.copy(status = PlaybackStatus.PREPARING))
                        engine.prepare(id, result.location, position) { event ->
                            if (token == request && foreground && attached) onEvent(event)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (token == request) fail(PlaybackFailure.OUTPUT)
            }
        }
    }

    private fun onEvent(event: Transport) {
        val failure = event.failure
        if (failure != null) {
            if (wantsAudio && failure in retryable && unlocked()) {
                resolve(sequence, event.positionMs, failure)
            } else fail(failure, event.positionMs)
            return
        }
        val paused = (transport.isPlaying || transport.playWhenReady) && !event.isPlaying &&
            (!event.playWhenReady || event.suppressed)
        wantsAudio = event.playWhenReady
        publish(event)
        if (paused || event.status == PlaybackStatus.ENDED) checkpoint()
        if (event.status == PlaybackStatus.ENDED) {
            if (wantsAudio && sequence.hasNext && unlocked()) next()
            else {
                wantsAudio = false
                publish(event.copy(playWhenReady = false, isPlaying = false))
            }
        }
    }

    private fun publish(event: Transport) {
        mutable.value = state.value.copy(transport = event)
        updateTimer()
    }

    private fun fail(failure: PlaybackFailure, position: Long = position()) {
        invalidate()
        publish(Transport(PlaybackStatus.FAILED, position, durationMs = transport.durationMs, failure = failure))
        checkpoint()
    }

    private companion object {
        val retryable = setOf(PlaybackFailure.PERMISSION, PlaybackFailure.MISSING, PlaybackFailure.PROVIDER,
            PlaybackFailure.UNREADABLE, PlaybackFailure.UNVERIFIED, PlaybackFailure.STORAGE)
    }
}
