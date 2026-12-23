package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.data.library.LocalPlaylistRepository
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class Fixture(vararg initial: Pair<String, ByteArray>) : StorageFiles {
    val disk = initial.toMap().toMutableMap()
    var hook: (String) -> Unit = {}
    val source = JsonPlaylistDataSource(this)
    val repo = LocalPlaylistRepository(source)
    val ready get() = repo.state.value as DocumentState.Ready
    val problem get() = (repo.state.value as DocumentState.Blocked).problem
    var writes = 0
    var lastRename: String? = null

    override fun names() = disk.keys.toList()
    override fun read(name: String): ByteArray? {
        hook("read:$name")
        return disk[name]?.copyOf()
    }

    override fun createSynced(name: String, bytes: ByteArray) {
        check(name !in disk)
        writes++
        hook("create")
        disk[name] = bytes.copyOf(bytes.size / 2)
        hook("partial")
        disk[name] = bytes.copyOf()
        hook("file-sync")
    }

    override fun replace(stage: String, destination: String) {
        hook("before:$destination")
        disk[destination] = checkNotNull(disk.remove(stage))
        lastRename = destination
        hook("after:$destination")
    }

    override fun syncDirectory() = hook("sync:$lastRename")

    override fun discardOwnStage(name: String): Boolean {
        hook("discard")
        return disk.remove(name) != null
    }
}

internal suspend fun expectFailure(reason: StorageProblem, action: suspend () -> Unit) {
    try {
        action()
        throw AssertionError("Expected $reason")
    } catch (failure: StorageException) {
        assertEquals(reason, failure.problem)
    }
}

class PlaylistRecoveryTest {
    private val corrupt = "[{".toByteArray()
    private val future = """{"playlists":[],"schemaVersion":99,"revision":2}""".toByteArray()

    @Test
    fun freshInstallAndUnreadableDirectoryAreDistinct() = runBlocking {
        val fixture = Fixture()
        fixture.repo.load()
        assertEquals(DocumentState.Ready(emptyList<Playlist>(), 0), fixture.ready)
        assertEquals(0, fixture.writes)
        fixture.hook = { if (it == "read:$PRIMARY") throw IOException() }
        fixture.repo.load()
        assertEquals(StorageProblem.INACCESSIBLE, fixture.problem)
        expectFailure(StorageProblem.INACCESSIBLE) { fixture.repo.create("blocked") }
        assertTrue(fixture.disk.isEmpty())
    }

    @Test
    fun migrationIsDeferredUntilRealMutationAndPreservesTheWholeLegacyFile() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy)
        fixture.repo.load()
        val original = fixture.ready.entries
        fixture.repo.addTrack("p2", "preview-3")
        assertEquals(0, fixture.writes)
        val created = fixture.repo.create("  Mix  ")
        assertEquals("Mix", created.name)
        assertEquals(original + created, fixture.ready.entries)
        assertArrayEquals(legacy, fixture.disk[PREVIOUS])
        val reopened = LocalPlaylistRepository(JsonPlaylistDataSource(fixture))
        reopened.load()
        reopened.load()
        assertEquals(fixture.ready, reopened.state.value)
        assertEquals(1L, fixture.ready.revision)
        assertEquals(2, fixture.writes)
    }

    @Test
    fun validCommittedDocumentWinsOverPendingMutation() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy, LEGACY_TEMP to "[]".toByteArray())
        fixture.repo.load()
        assertEquals(2, fixture.ready.entries.size)
        assertEquals(0, fixture.writes)
        assertTrue(LEGACY_TEMP in fixture.disk)
    }

    @Test
    fun missingAndCorruptPrimaryRecoverVerifiedSnapshotOnlyAfterPreservation() = runBlocking {
        for (damaged in listOf(null, corrupt)) {
            val fixture = Fixture(PREVIOUS to legacy)
            if (damaged != null) fixture.disk[PRIMARY] = damaged
            fixture.repo.load()
            assertTrue(fixture.ready.recovered)
            assertArrayEquals(legacy, fixture.disk[PRIMARY])
            if (damaged != null) assertArrayEquals(damaged, fixture.disk.filterKeys {
                it.startsWith(RECOVERY_PREFIX)
            }.values.single())
            val writes = fixture.writes
            fixture.repo.load()
            assertEquals(writes, fixture.writes)
            assertFalse(fixture.ready.recovered)
        }
    }

    @Test
    fun corruptAndFutureDocumentsAreNeverClearedOrDowngraded() = runBlocking {
        val fixture = Fixture(PRIMARY to future, PREVIOUS to legacy)
        fixture.repo.load()
        fixture.repo.recoverCandidate()
        assertEquals(StorageProblem.UNSUPPORTED, fixture.problem)
        expectFailure(StorageProblem.UNSUPPORTED) { fixture.repo.create("unsafe") }
        assertArrayEquals(future, fixture.disk[PRIMARY])
        assertEquals(0, fixture.writes)
        val damaged = Fixture(PRIMARY to corrupt, PREVIOUS to corrupt)
        damaged.repo.load()
        assertEquals(StorageProblem.CORRUPT, damaged.problem)
        expectFailure(StorageProblem.CORRUPT) { damaged.repo.create("unsafe") }
        assertArrayEquals(corrupt, damaged.disk[PRIMARY])
        assertEquals(0, damaged.writes)
    }

    @Test
    fun emptyBackupCannotSilentlyResetADamagedLibrary() = runBlocking {
        val fixture = Fixture(PRIMARY to corrupt, PREVIOUS to "[]".toByteArray())
        fixture.repo.load()
        assertEquals(StorageProblem.EMPTY_RECOVERY, fixture.problem)
        assertArrayEquals(corrupt, fixture.disk[PRIMARY])
        fixture.repo.recoverCandidate()
        assertTrue(fixture.ready.recovered)
        assertTrue(fixture.disk.keys.any { it.startsWith(RECOVERY_PREFIX) })
    }

    @Test
    fun temporaryCandidatesRequireConfirmationOfUnchangedContent() = runBlocking {
        for (name in listOf(LEGACY_TEMP, STAGE_PREFIX + "interrupted")) {
            val fixture = Fixture(name to legacy)
            fixture.repo.load()
            assertEquals(StorageProblem.RECOVERY_REQUIRED, fixture.problem)
            expectFailure(StorageProblem.RECOVERY_REQUIRED) { fixture.repo.create("blocked") }
            fixture.disk[name] = "[]".toByteArray()
            fixture.repo.recoverCandidate()
            assertEquals(StorageProblem.EMPTY_RECOVERY, fixture.problem)
            assertFalse(PRIMARY in fixture.disk)
            fixture.repo.recoverCandidate()
            assertTrue(fixture.ready.recovered)
            assertTrue(name in fixture.disk)
        }
    }

    @Test
    fun conflictingUncommittedCandidatesAreKept() = runBlocking {
        val fixture = Fixture(LEGACY_TEMP to legacy, STAGE_PREFIX + "2" to "[]".toByteArray())
        fixture.repo.load()
        assertEquals(StorageProblem.CONFLICT, fixture.problem)
        assertEquals(0, fixture.writes)
        assertEquals(2, fixture.disk.size)
    }

    @Test
    fun recoveryAndStageRetentionLimitsNeverEvictDamagedData() = runBlocking {
        val fixture = Fixture(PRIMARY to corrupt, PREVIOUS to legacy)
        repeat(MAX_RECOVERY) { fixture.disk[RECOVERY_PREFIX + it] = byteArrayOf(it.toByte()) }
        fixture.repo.load()
        assertEquals(StorageProblem.LIMIT, fixture.problem)
        assertArrayEquals(corrupt, fixture.disk[PRIMARY])
        val full = Fixture(PRIMARY to legacy)
        repeat(MAX_STAGES) { full.disk[STAGE_PREFIX + it] = corrupt }
        full.repo.load()
        expectFailure(StorageProblem.LIMIT) { full.repo.create("no room") }
        assertEquals(MAX_STAGES + 1, full.disk.size)
    }

    @Test
    fun futureSchemaIsProtectedEvenWhenTheRemainderIsTruncated() = runBlocking {
        val source = """{"schemaVersion":3,"playlists":[""".toByteArray()
        val fixture = Fixture(PRIMARY to source, PREVIOUS to legacy)
        fixture.repo.load()
        assertEquals(StorageProblem.UNSUPPORTED, fixture.problem)
        assertArrayEquals(source, fixture.disk[PRIMARY])
        assertEquals(0, fixture.writes)
    }

    @Test
    fun damagedBackupIsArchivedBeforeRotationAndFutureBackupBlocksRotation() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy, PREVIOUS to corrupt)
        fixture.repo.create("new")
        assertArrayEquals(corrupt, fixture.disk.filterKeys { it.startsWith(RECOVERY_PREFIX) }.values.single())
        assertArrayEquals(legacy, fixture.disk[PREVIOUS])
        val newer = Fixture(PRIMARY to legacy, PREVIOUS to future)
        expectFailure(StorageProblem.UNSUPPORTED) { newer.repo.delete("p1") }
        assertArrayEquals(future, newer.disk[PREVIOUS])
        assertArrayEquals(legacy, newer.disk[PRIMARY])
    }

    @Test
    fun failedPreservationLeavesCorruptPrimaryAndBackupIntact() = runBlocking {
        val fixture = Fixture(PRIMARY to corrupt, PREVIOUS to legacy)
        fixture.hook = { if (it == "partial") throw StorageException(StorageProblem.FULL) }
        fixture.repo.load()
        assertEquals(StorageProblem.FULL, fixture.problem)
        assertArrayEquals(corrupt, fixture.disk[PRIMARY])
        assertArrayEquals(legacy, fixture.disk[PREVIOUS])
    }
}
