package com.tgknight.privatemusic.core.storage

// Only application-defined basenames may participate in transactions.
internal enum class StorageDocumentSpec(val primary: String) {
    PLAYLISTS("playlists.json"),
    FAVORITES("favorites.json"),
    CATALOG("manifest.json");

    val previous = "$primary.prev"
    val legacyTemp = "$primary.tmp"
    val stagePrefix = "$primary.stage-"
    val recoveryPrefix = "$primary.recovery-"

    fun owns(name: String): Boolean = '/' !in name && '\\' !in name &&
        (name == primary || name == previous || name == legacyTemp ||
            name.startsWith(stagePrefix) || name.startsWith(recoveryPrefix) ||
                (this == CATALOG && (segmentName.matches(name) || segmentStage.matches(name))))

    companion object {
        val segmentStage = Regex("segment-[0-9a-f-]{36}[.]tmp")
        val segmentName = Regex("segment-[0-9a-f]{64}[.]json")
    }
}

internal data class JsonDocument<T>(val revision: Long, val entries: List<T>)

internal interface DocumentCodec<T> {
    fun isEmpty(document: JsonDocument<T>) = document.entries.isEmpty()
    fun decode(bytes: ByteArray): JsonDocument<T>
    fun encode(document: JsonDocument<T>): ByteArray
}
