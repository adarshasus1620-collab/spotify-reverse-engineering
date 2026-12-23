package com.tgknight.privatemusic.core.storage

// Only application-defined basenames may participate in transactions.
internal enum class StorageDocumentSpec(val primary: String) {
    PLAYLISTS("playlists.json"),
    FAVORITES("favorites.json");

    val previous = "$primary.prev"
    val legacyTemp = "$primary.tmp"
    val stagePrefix = "$primary.stage-"
    val recoveryPrefix = "$primary.recovery-"

    fun owns(name: String): Boolean = '/' !in name && '\\' !in name &&
        (name == primary || name == previous || name == legacyTemp ||
            name.startsWith(stagePrefix) || name.startsWith(recoveryPrefix))
}

internal data class JsonDocument<T>(val revision: Long, val entries: List<T>)

internal interface DocumentCodec<T> {
    fun decode(bytes: ByteArray): JsonDocument<T>
    fun encode(document: JsonDocument<T>): ByteArray
}
