package com.tgknight.privatemusic.playback

import android.content.Context
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.tgknight.privatemusic.domain.library.Location
import com.tgknight.privatemusic.domain.player.PlaybackEngine
import com.tgknight.privatemusic.domain.player.PlaybackFailure
import com.tgknight.privatemusic.domain.player.PlaybackStatus
import com.tgknight.privatemusic.domain.player.Transport

/** Main looper only. The coordinator calls release on background and can prepare again later. */
@androidx.annotation.OptIn(UnstableApi::class)
internal class Media3PlaybackEngine(private val context: Context, private val opener: LocalOpener) : PlaybackEngine {
    private var player: ExoPlayer? = null
    private var listener: Player.Listener? = null
    override val positionMs get() = player?.currentPosition?.coerceAtLeast(0) ?: 0L

    private fun create(): ExoPlayer {
        // Only explicitly constructed, verified progressive sources may load. No default URI handler.
        val denied = ProgressiveMediaSource.Factory { throw SecurityException() }
        val attributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        return ExoPlayer.Builder(context, denied)
            .setLooper(Looper.getMainLooper())
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setUsePlatformDiagnostics(false)
            .build().also { engine ->
                engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            }
    }

    override fun prepare(id: String, source: Location, positionMs: Long, observe: (Transport) -> Unit) {
        val engine = player ?: create().also { player = it }
        val events = object : Player.Listener {
            private var focusLost = false
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                focusLost = !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (listener !== this || player.currentMediaItem?.mediaId != id) return
                val status = when (player.playbackState) {
                    Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
                    Player.STATE_READY -> PlaybackStatus.READY
                    Player.STATE_ENDED -> PlaybackStatus.ENDED
                    else -> PlaybackStatus.PREPARING
                }
                val error = player.playerError?.let(::playbackFailure) ?: when {
                    focusLost -> PlaybackFailure.FOCUS
                    status == PlaybackStatus.READY && !player.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO) ->
                        PlaybackFailure.UNSUPPORTED
                    else -> null
                }
                observe(Transport(
                    status = if (error == null) status else PlaybackStatus.FAILED,
                    positionMs = player.currentPosition.coerceAtLeast(0),
                    durationMs = player.duration.takeIf { it >= 0 },
                    seekable = player.isCurrentMediaItemSeekable,
                    isPlaying = player.isPlaying,
                    playWhenReady = player.playWhenReady,
                    suppressed = player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE,
                    failure = error
                ))
            }
        }
        engine.setMediaSource(localMediaSource(id, source, opener), positionMs)
        listener = events
        engine.addListener(events)
        engine.prepare()
        engine.play()
    }

    override fun play() { player?.play() }
    override fun pause() { player?.pause() }
    override fun seekTo(positionMs: Long) { player?.seekTo(positionMs) }

    private fun detach() {
        listener?.let { player?.removeListener(it) }
        listener = null
    }

    override fun reset() {
        detach()
        player?.apply {
            pause()
            stop()
            clearMediaItems()
        }
    }

    override fun release() {
        detach()
        val engine = player
        player = null
        engine?.release()
    }
}

internal fun playbackFailure(error: PlaybackException): PlaybackFailure {
    generateSequence<Throwable>(error) { it.cause }.take(8).filterIsInstance<LocalReadFailure>()
        .firstOrNull()?.let { return it.failure }
    return when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> PlaybackFailure.PERMISSION
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PlaybackFailure.MISSING
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_DECODING_FAILED -> PlaybackFailure.MALFORMED
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> PlaybackFailure.UNSUPPORTED
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE -> PlaybackFailure.UNREADABLE
        else -> PlaybackFailure.OUTPUT
    }
}
