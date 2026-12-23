package com.tgknight.privatemusic.core.storage

// Pin the existing on-disk names independently of the implementation.
internal const val PRIMARY = "playlists.json"
internal const val PREVIOUS = "$PRIMARY.prev"
internal const val LEGACY_TEMP = "$PRIMARY.tmp"
internal const val STAGE_PREFIX = "$PRIMARY.stage-"
internal const val RECOVERY_PREFIX = "$PRIMARY.recovery-"
