package com.tgknight.privatemusic.domain.player

import com.tgknight.privatemusic.domain.library.Location

internal enum class PlaybackStatus { IDLE, RESOLVING, PREPARING, BUFFERING, READY, ENDED, FAILED }

internal enum class PlaybackFailure {
    MISSING, PERMISSION, STORAGE, PROVIDER, UNVERIFIED, UNREADABLE, UNSUPPORTED, MALFORMED, OUTPUT, FOCUS
}

/** A single, coherent player event. Periodic position reads never invalidate the app shell. */
internal data class Transport(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val positionMs: Long = 0,
    val durationMs: Long? = null,
    val seekable: Boolean = false,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val suppressed: Boolean = false,
    val failure: PlaybackFailure? = null
) {
    val canSeek get() = seekable && durationMs != null && durationMs > 0 &&
        (status == PlaybackStatus.READY || status == PlaybackStatus.BUFFERING || status == PlaybackStatus.ENDED)
}

internal data class PlaybackSnapshot(
    val sequence: PlaybackSequence = PlaybackSequence(),
    val transport: Transport = Transport()
)

/** Main-thread adapter. Each preparation owns its callback until reset or release. */
internal interface PlaybackEngine {
    val positionMs: Long
    fun prepare(id: String, source: Location, positionMs: Long, observe: (Transport) -> Unit)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun reset()
    fun release()
}
