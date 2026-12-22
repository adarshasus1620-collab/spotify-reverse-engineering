package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import java.io.IOException
import java.util.UUID

internal const val PRIMARY = "playlists.json"
internal const val PREVIOUS = "$PRIMARY.prev"
internal const val LEGACY_TEMP = "$PRIMARY.tmp"
internal const val STAGE_PREFIX = "$PRIMARY.stage-"
internal const val RECOVERY_PREFIX = "$PRIMARY.recovery-"
internal const val MAX_RECOVERY = 3
internal const val MAX_STAGES = 4

internal fun fail(problem: StorageProblem): Nothing = throw StorageException(problem)

internal class AtomicJsonFile(private val files: StorageFiles) {
    // Only the exact stage created in this operation can be cleaned up.
    // Process-death remnants are retained and counted on the next transaction.
    fun publish(destination: String, bytes: ByteArray, before: ByteArray?, beforeRename: () -> Unit = {}) {
        require(destination == PRIMARY || destination == PREVIOUS)
        if (files.names().count { it.startsWith(STAGE_PREFIX) } >= MAX_STAGES) fail(StorageProblem.LIMIT)
        val stage = STAGE_PREFIX + UUID.randomUUID()
        files.createSynced(stage, bytes)
        var attempted = false
        try {
            if (!bytes.contentEquals(files.read(stage))) fail(StorageProblem.WRITE_FAILED)
            if (!before.contentEquals(files.read(destination))) fail(StorageProblem.CONFLICT)
            beforeRename()
            attempted = true
            replaceAndConfirm(stage, destination, bytes, before)
        } finally {
            // After an ambiguous rename leave all evidence intact.
            if (!attempted) discard(stage)
        }
    }

    private fun discard(stage: String) {
        try {
            files.discardOwnStage(stage)
        } catch (_: IOException) {
            // Non-authoritative residue counts toward the hard stage limit.
        }
    }

    private fun replaceAndConfirm(stage: String, destination: String, bytes: ByteArray, before: ByteArray?) {
        try {
            files.replace(stage, destination)
            files.syncDirectory()
            if (!bytes.contentEquals(files.read(destination))) fail(StorageProblem.UNCERTAIN)
        } catch (failure: IOException) {
            val actual = try {
                files.read(destination)
            } catch (_: IOException) {
                fail(StorageProblem.UNCERTAIN)
            }
            when {
                bytes.contentEquals(actual) -> {
                    // A rename may have completed even when the caller received an error.
                    try {
                        files.syncDirectory()
                    } catch (_: IOException) {
                        fail(StorageProblem.UNCERTAIN)
                    }
                }
                before.contentEquals(actual) -> {
                    discard(stage)
                    throw failure
                }
                else -> fail(StorageProblem.UNCERTAIN)
            }
        }
    }

    fun preserveDamaged(bytes: ByteArray) {
        val existing = files.names().filter { it.startsWith(RECOVERY_PREFIX) }
        if (existing.any { bytes.contentEquals(files.read(it)) }) {
            files.syncDirectory()
            return
        }
        if (existing.size >= MAX_RECOVERY) fail(StorageProblem.LIMIT)
        val name = RECOVERY_PREFIX + UUID.randomUUID()
        files.createSynced(name, bytes)
        files.syncDirectory()
        if (!bytes.contentEquals(files.read(name))) fail(StorageProblem.WRITE_FAILED)
    }
}
