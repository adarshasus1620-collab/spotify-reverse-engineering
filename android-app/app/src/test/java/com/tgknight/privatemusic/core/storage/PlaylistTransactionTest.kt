package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.data.library.LocalPlaylistRepository
import com.tgknight.privatemusic.domain.library.PlaylistStorageState
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTransactionTest {
    @Test
    fun injectedFailuresBeforeReplacementNeverChangeCommittedBytes() = runBlocking {
        for (event in listOf("create", "partial", "file-sync", "before:$PREVIOUS", "before:$PRIMARY")) {
            val fixture = Fixture(PRIMARY to legacy)
            fixture.repo.load()
            fixture.hook = { if (it == event) throw IOException() }
            expectFailure(StorageProblem.WRITE_FAILED) { fixture.repo.create("uncommitted") }
            assertArrayEquals(event, legacy, fixture.disk[PRIMARY])
            assertEquals(0L, fixture.ready.revision)
            fixture.hook = {}
            fixture.repo.load()
            assertEquals(2, fixture.ready.playlists.size)
        }
    }

    @Test
    fun fullDiskDuringPrimaryStagingDoesNotPublishOrDropThePriorLibrary() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy, PREVIOUS to legacy)
        fixture.hook = { if (it == "partial") throw StorageException(StorageProblem.FULL) }
        expectFailure(StorageProblem.FULL) { fixture.repo.delete("p2") }
        assertEquals(2, fixture.ready.playlists.size)
        assertArrayEquals(legacy, fixture.disk[PRIMARY])
        assertArrayEquals(legacy, fixture.disk[PREVIOUS])
    }

    @Test
    fun stagingValidationAndCleanupFailureDoNotExposePartialData() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy, PREVIOUS to legacy)
        fixture.repo.load()
        fixture.hook = { event ->
            if (event == "file-sync") {
                val staged = fixture.disk.keys.single { it.startsWith(STAGE_PREFIX) }
                fixture.disk[staged] = "[]".toByteArray()
            }
            if (event == "discard") throw IOException()
        }
        expectFailure(StorageProblem.WRITE_FAILED) { fixture.repo.delete("p2") }
        assertArrayEquals(legacy, fixture.disk[PRIMARY])
        assertEquals(2, fixture.ready.playlists.size)
    }

    @Test
    fun renameErrorAfterCommitReconcilesExactDocumentWithoutRepeatingCreate() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy)
        fixture.hook = { if (it == "after:$PRIMARY") throw IOException() }
        val created = fixture.repo.create("reconciled")
        assertEquals(1, fixture.ready.playlists.count { it.id == created.id })
        assertEquals(fixture.ready.playlists, PlaylistJsonCodec.decode(fixture.disk.getValue(PRIMARY)).playlists)
        assertEquals(1L, fixture.ready.revision)
    }

    @Test
    fun unresolvedDirectorySyncBlocksMutationsUntilReconciled() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy)
        fixture.hook = { if (it == "sync:$PRIMARY") throw IOException() }
        expectFailure(StorageProblem.UNCERTAIN) { fixture.repo.create("pending") }
        val bytes = fixture.disk.getValue(PRIMARY)
        expectFailure(StorageProblem.UNCERTAIN) { fixture.repo.delete("p1") }
        fixture.repo.load()
        assertEquals(StorageProblem.UNCERTAIN, fixture.problem)
        assertArrayEquals(bytes, fixture.disk[PRIMARY])
        fixture.hook = {}
        fixture.repo.load()
        assertEquals(1L, fixture.ready.revision)
        assertEquals(1, fixture.ready.playlists.count { it.name == "pending" })
        fixture.repo.addTrack("p1", "preview-5")
        assertEquals(2L, fixture.ready.revision)
        assertArrayEquals(bytes, fixture.disk[PREVIOUS])
    }

    @Test
    fun externalChangeBetweenLoadAndMutationCannotBeClobbered() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy)
        fixture.repo.load()
        fixture.disk[PRIMARY] = "[]".toByteArray()
        expectFailure(StorageProblem.CONFLICT) { fixture.repo.create("stale") }
        assertArrayEquals("[]".toByteArray(), fixture.disk[PRIMARY])
        assertEquals(0, fixture.writes)
    }

    @Test
    fun concurrentClientsSerializeMutationsAndIgnoreDuplicateTracks() = runBlocking {
        val fixture = Fixture()
        val clients = listOf(fixture.repo, LocalPlaylistRepository(fixture.source))
        val created = (1..24).map { i -> async { clients[i % 2].create("List $i") } }.awaitAll()
        assertEquals(24, created.map { it.id }.toSet().size)
        val id = created.first().id
        (0..59).map { i -> async { clients[i % 2].addTrack(id, "track-${i % 20}") } }.awaitAll()
        val snapshot = fixture.ready
        assertEquals(44L, snapshot.revision)
        assertEquals(24, snapshot.playlists.size)
        assertEquals(20, snapshot.playlists.single { it.id == id }.trackIds.distinct().size)
        assertEquals(snapshot.playlists, PlaylistJsonCodec.decode(fixture.disk.getValue(PRIMARY)).playlists)
        assertEquals(setOf(PRIMARY, PREVIOUS), fixture.disk.keys)
    }

    @Test
    fun addAndDeleteRaceCannotResurrectPlaylist() = runBlocking {
        val fixture = Fixture(PRIMARY to legacy)
        val add = async {
            try {
                fixture.repo.addTrack("p1", "other")
            } catch (error: StorageException) {
                assertEquals(StorageProblem.MISSING_PLAYLIST, error.problem)
            }
        }
        fixture.repo.delete("p1")
        add.await()
        assertFalse(fixture.ready.playlists.any { it.id == "p1" })
        assertEquals(1, fixture.ready.playlists.size)
    }

    @Test
    fun cancellationDuringStagingLeavesPreviousVersion() = cancelDuring("file-sync", false)

    @Test
    fun cancellationAfterRenameStillPublishesTheCommit() = cancelDuring("after:$PRIMARY", true)

    private fun cancelDuring(point: String, committed: Boolean) = runBlocking {
        val fixture = Fixture(PRIMARY to legacy, PREVIOUS to legacy)
        fixture.repo.load()
        val paused = CompletableDeferred<Unit>()
        val resume = CountDownLatch(1)
        val caller = Thread.currentThread()
        fixture.hook = {
            assertTrue(caller !== Thread.currentThread())
            if (it == point) {
                paused.complete(Unit)
                assertTrue(resume.await(5, TimeUnit.SECONDS))
            }
        }
        val job = launch { fixture.repo.create("cancelled") }
        try {
            kotlinx.coroutines.withTimeout(5000) { paused.await() }
            job.cancel()
        } finally {
            resume.countDown()
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(if (committed) 1L else 0L, fixture.ready.revision)
        val stored = PlaylistJsonCodec.decode(fixture.disk.getValue(PRIMARY))
        assertEquals(fixture.ready.playlists, stored.playlists)
        assertEquals(committed, stored.playlists.any { it.name == "cancelled" })
    }
}
