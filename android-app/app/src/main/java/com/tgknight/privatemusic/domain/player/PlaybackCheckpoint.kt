package com.tgknight.privatemusic.domain.player

/** A single selection only. Neither a URI nor a playback intent belongs in the checkpoint. */
@ConsistentCopyVisibility
internal data class PlaybackCheckpoint private constructor(val trackId: String, val positionMs: Long) {
    companion object {
        private val localId = Regex("local:[A-Za-z0-9_-]{1,128}")
        private val previewId = Regex("preview-[0-9]{1,6}")

        fun from(trackId: String?, positionMs: Long?): PlaybackCheckpoint? {
            if (trackId == null || positionMs == null || positionMs !in 0..Long.MAX_VALUE / 1000L) return null
            if (!localId.matches(trackId) && !(positionMs == 0L && previewId.matches(trackId))) return null
            return PlaybackCheckpoint(trackId, positionMs)
        }
    }
}
