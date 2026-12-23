package com.tgknight.privatemusic.domain.library

import java.io.IOException

enum class StorageProblem {
    INACCESSIBLE, FULL, CORRUPT, UNSUPPORTED, LIMIT, INVALID, MISSING_PLAYLIST,
    RECOVERY_REQUIRED, EMPTY_RECOVERY, CONFLICT, STALE_EDIT, UNCERTAIN, WRITE_FAILED
}

class StorageException(val problem: StorageProblem) : IOException(problem.name)

sealed interface DocumentState<out T> {
    data object Loading : DocumentState<Nothing>
    data class Ready<out T>(
        val entries: List<T>,
        val revision: Long,
        val recovered: Boolean = false
    ) : DocumentState<T>
    data class Blocked<out T>(val problem: StorageProblem, val lastGood: Ready<T>?) : DocumentState<T>

    val visible: Ready<T>?
        get() = when (this) {
            is Ready -> this
            is Blocked -> lastGood
            Loading -> null
        }
}
