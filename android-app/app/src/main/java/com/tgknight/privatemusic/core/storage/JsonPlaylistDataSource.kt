package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.library.PlaylistStorageState
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// One coordinator per application. Reads, recovery, compare-and-replace and
// publication share the lock, including when several clients use the repository.
internal class JsonPlaylistDataSource(private val files: StorageFiles) {
    private val mutex = Mutex()
    private val atomic = AtomicJsonFile(files)
    private val current = MutableStateFlow<PlaylistStorageState>(PlaylistStorageState.Loading)
    val state = current.asStateFlow()
    private var committedBytes: ByteArray? = null
    private var lastGood: PlaylistStorageState.Ready? = null
    private var candidate: ByteArray? = null

    private fun publish(document: PlaylistDocument, bytes: ByteArray?, recovered: Boolean = false) {
        val ready = PlaylistStorageState.Ready(document.playlists, document.revision, recovered)
        committedBytes = bytes
        candidate = null
        lastGood = ready
        current.value = ready
    }

    private fun block(error: IOException): StorageException {
        val problem = (error as? StorageException)?.problem ?: StorageProblem.INACCESSIBLE
        current.value = PlaylistStorageState.Blocked(problem, lastGood)
        return StorageException(problem)
    }

    suspend fun load(confirmCandidate: Boolean = false) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                if ((current.value as? PlaylistStorageState.Blocked)?.problem == StorageProblem.UNCERTAIN) {
                    // Do not retry the previous mutation. Re-establish durability first.
                    try {
                        files.syncDirectory()
                    } catch (_: IOException) {
                        fail(StorageProblem.UNCERTAIN)
                    }
                }
                readOrRecover(confirmCandidate)
            } catch (error: IOException) {
                block(error)
            }
            Unit
        }
    }

    // A missing or damaged document may be recoverable. Inaccessible, oversized
    // and unsupported documents must never fall through to an older revision.
    private fun decode(bytes: ByteArray?): PlaylistDocument? {
        if (bytes == null) return null
        return try {
            PlaylistJsonCodec.decode(bytes)
        } catch (failure: StorageException) {
            if (failure.problem != StorageProblem.CORRUPT) throw failure
            null
        }
    }

    private fun readOrRecover(confirmCandidate: Boolean) {
        val original = files.read(PRIMARY)
        val document = decode(original)
        if (document != null) {
            publish(document, original)
            return
        }
        val previous = files.read(PREVIOUS)
        val backup = decode(previous)
        if (backup != null && previous != null) {
            if (backup.playlists.isEmpty() && (!confirmCandidate || !previous.contentEquals(candidate))) {
                candidate = previous
                fail(StorageProblem.EMPTY_RECOVERY)
            }
            restore(original, previous, backup)
            return
        }
        val names = files.names()
        val stages = names.filter { it == LEGACY_TEMP || it.startsWith(STAGE_PREFIX) }
        if (original == null && previous == null && stages.isEmpty() && committedBytes == null &&
            names.none { it.startsWith(RECOVERY_PREFIX) }
        ) {
            publish(PlaylistDocument(0, emptyList()), null)
            return
        }
        if (stages.count { it.startsWith(STAGE_PREFIX) } > MAX_STAGES) fail(StorageProblem.LIMIT)
        var found: ByteArray? = null
        var decoded: PlaylistDocument? = null
        for (name in stages) {
            val bytes = files.read(name) ?: fail(StorageProblem.INACCESSIBLE)
            val staged = decode(bytes) ?: continue
            if (found != null && !bytes.contentEquals(found)) fail(StorageProblem.CONFLICT)
            found = bytes
            decoded = staged
        }
        if (found == null || decoded == null) fail(StorageProblem.CORRUPT)
        if (!confirmCandidate || !found.contentEquals(candidate)) {
            candidate = found
            fail(if (decoded.playlists.isEmpty()) StorageProblem.EMPTY_RECOVERY else StorageProblem.RECOVERY_REQUIRED)
        }
        restore(original, found, decoded)
    }

    private fun restore(original: ByteArray?, bytes: ByteArray, document: PlaylistDocument) {
        if (original != null) atomic.preserveDamaged(original)
        atomic.publish(PRIMARY, bytes, original)
        publish(document, bytes, recovered = true)
    }

    suspend fun mutate(transform: (List<Playlist>) -> List<Playlist>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (current.value == PlaylistStorageState.Loading) {
                try {
                    readOrRecover(false)
                } catch (error: IOException) {
                    throw block(error)
                }
            }
            val status = current.value
            if (status is PlaylistStorageState.Blocked) fail(status.problem)
            val ready = checkNotNull(lastGood)
            val updated = transform(ready.playlists)
            if (updated == ready.playlists) return@withLock
            if (ready.revision == Long.MAX_VALUE) fail(StorageProblem.LIMIT)
            val next = PlaylistDocument(ready.revision + 1, updated)
            val bytes = PlaylistJsonCodec.encode(next)
            val verified = PlaylistJsonCodec.decode(bytes)
            if (verified != next) fail(StorageProblem.INVALID)
            val caller = currentCoroutineContext()
            caller.ensureActive()
            try {
                val original = committedBytes
                if (!original.contentEquals(files.read(PRIMARY))) fail(StorageProblem.CONFLICT)
                if (original != null) {
                    val previous = files.read(PREVIOUS)
                    if (previous != null && !previous.contentEquals(original)) {
                        val backup = decode(previous)
                        if (backup == null) atomic.preserveDamaged(previous)
                        else if (backup.revision > ready.revision) fail(StorageProblem.CONFLICT)
                    }
                    if (!original.contentEquals(previous)) atomic.publish(PREVIOUS, original, previous)
                }
                // Check cancellation after the staging fsync. Once rename starts,
                // finish reconciliation and publish under the same lock even on cancellation.
                withContext(NonCancellable) {
                    atomic.publish(PRIMARY, bytes, original) { caller.ensureActive() }
                    publish(verified, bytes)
                }
            } catch (failure: StorageException) {
                when (failure.problem) {
                    StorageProblem.UNCERTAIN, StorageProblem.CONFLICT, StorageProblem.UNSUPPORTED,
                    StorageProblem.INACCESSIBLE -> throw block(failure)
                    else -> throw failure
                }
            } catch (_: IOException) {
                fail(StorageProblem.WRITE_FAILED)
            }
        }
    }
}
