package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.data.library.LocalFavoritesRepository
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.Favorite
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FavoritesStorageTest {
    private val spec = StorageDocumentSpec.FAVORITES
    private val disk = Fixture(PRIMARY to legacy)
    private fun reopen() = LocalFavoritesRepository(JsonFavoritesDataSource(disk))
    private val favorites = reopen()
    private val item = Favorite("unresolved:音楽", 9)
    private val next = Favorite("preview-1", 10)
    private val snapshot = FavoritesJsonCodec.encode(JsonDocument(1, listOf(item)))
    private val problem get() = (favorites.state.value as DocumentState.Blocked).problem

    @Test fun pathsAndRetentionCannotOverlap() {
        assertFalse(spec.owns(PRIMARY))
        assertFalse(spec.owns(STAGE_PREFIX + "abc"))
        assertFalse(spec.owns(spec.stagePrefix + "../x"))
        assertFalse(spec.owns(spec.primary + ".other"))
        assertTrue(spec.owns(spec.previous))
    }

    @Test fun freshLoadNeverWritesOrMigratesPlaylists() = runBlocking {
        favorites.load()
        assertTrue(favorites.state.value.visible!!.entries.isEmpty())
        assertEquals(0, disk.writes)
        assertArrayEquals(legacy, disk.disk[PRIMARY])
    }

    @Test fun unknownIdsAndTimestampsSurviveReopen() = runBlocking {
        favorites.add(item)
        favorites.add(next)
        val again = reopen()
        again.load()
        assertEquals(listOf(item, next), again.state.value.visible!!.entries)
        assertArrayEquals(snapshot, disk.disk[spec.previous])
        assertArrayEquals(legacy, disk.disk[PRIMARY])
    }

    @Test fun repeatedAddAndAbsentRemoveDoNotWrite() = runBlocking {
        favorites.add(item)
        val writes = disk.writes
        favorites.add(item.copy(addedAtEpochMs = 58))
        favorites.remove("absent")
        assertEquals(writes, disk.writes)
        assertEquals(item, favorites.state.value.visible!!.entries.single())
    }

    @Test fun removalPersistsAnEmptyDocument() = runBlocking {
        favorites.add(item)
        favorites.remove(item.trackId)
        val again = reopen()
        again.load()
        assertEquals(DocumentState.Ready(emptyList<Favorite>(), 2), again.state.value)
    }

    @Test fun blankKeysAndNegativeDatesAreRefused() = runBlocking {
        expectFailure(StorageProblem.INVALID) { favorites.add(Favorite("", 0)) }
        expectFailure(StorageProblem.INVALID) { favorites.add(Favorite("test", -1)) }
        expectFailure(StorageProblem.INVALID) { favorites.remove(" ") }
        assertEquals(0, disk.writes)
    }

    @Test fun malformedEntriesNeverBecomeEmptyFavorites() {
        for (bad in listOf("[]", "{}", "null", """{"trackId":"x","addedAtEpochMs":"9"}""",
            """{"trackId":"x","addedAtEpochMs":-1}""", """{"trackId":" ","addedAtEpochMs":9}""")) {
            val json = """{"schemaVersion":1,"revision":2,"favorites":[$bad]}"""
            assertThrows(StorageException::class.java) { FavoritesJsonCodec.decode(json.toByteArray()) }
        }
    }

    @Test fun duplicateTrackIdsFailValidation() {
        val bytes = FavoritesJsonCodec.encode(JsonDocument(2, listOf(item, item)))
        assertThrows(StorageException::class.java) { FavoritesJsonCodec.decode(bytes) }
    }

    @Test fun newerAndForeignDocumentsBlockRecovery() = runBlocking {
        disk.disk[spec.previous] = snapshot
        for (value in listOf("""{"schemaVersion":2,"favorites":[""", """{"schemaVersion":1,"revision":2,"playlists":[]}""")) {
            disk.disk[spec.primary] = value.toByteArray()
            favorites.load()
            assertEquals(StorageProblem.UNSUPPORTED, problem)
            expectFailure(StorageProblem.UNSUPPORTED) { favorites.add(next) }
            assertEquals(0, disk.writes)
        }
    }

    @Test fun damagedDocumentArchivedBeforeRestore() = runBlocking {
        val damaged = "{".toByteArray()
        disk.disk[spec.primary] = damaged
        disk.disk[spec.previous] = snapshot
        favorites.load()
        assertTrue(favorites.state.value.visible!!.recovered)
        assertArrayEquals(snapshot, disk.disk[spec.primary])
        assertArrayEquals(damaged, disk.disk.filterKeys { it.startsWith(spec.recoveryPrefix) }.values.single())
    }

    @Test fun orphanStageRequiresConfirmation() = runBlocking {
        disk.disk[spec.stagePrefix + "orphan"] = snapshot
        favorites.load()
        assertEquals(StorageProblem.RECOVERY_REQUIRED, problem)
        favorites.recoverCandidate()
        assertArrayEquals(snapshot, disk.disk[spec.primary])
    }

    @Test fun emptyCopyRequiresExplicitRestore() = runBlocking {
        disk.disk[spec.previous] = FavoritesJsonCodec.encode(JsonDocument(2, emptyList()))
        favorites.load()
        assertEquals(StorageProblem.EMPTY_RECOVERY, problem)
        assertFalse(spec.primary in disk.disk)
        favorites.recoverCandidate()
        assertTrue(favorites.state.value.visible!!.recovered)
    }

    @Test fun blockedFavoritesLeavePlaylistsWritable() = runBlocking {
        disk.disk[spec.primary] = "broken".toByteArray()
        favorites.load()
        assertEquals(StorageProblem.CORRUPT, problem)
        disk.repo.create("Valid")
        assertEquals(3, disk.ready.entries.size)
        assertEquals("broken", String(disk.disk.getValue(spec.primary)))
    }

    @Test fun blockedPlaylistsLeaveFavoritesWritable() = runBlocking {
        repeat(MAX_STAGES) { disk.disk[STAGE_PREFIX + it] = legacy }
        expectFailure(StorageProblem.LIMIT) { disk.repo.create("Limit") }
        favorites.add(next)
        assertEquals(next, favorites.state.value.visible!!.entries.single())
    }

    @Test fun failedSavePreservesLastCommittedSet() = runBlocking {
        favorites.add(item)
        disk.hook = { if (it == "before:" + spec.primary) throw StorageException(StorageProblem.FULL) }
        expectFailure(StorageProblem.FULL) { favorites.add(next) }
        assertEquals(listOf(item), favorites.state.value.visible!!.entries)
        assertArrayEquals(snapshot, disk.disk[spec.primary])
    }

    @Test fun uncertainSaveMustReconcileBeforeMoreWrites() = runBlocking {
        disk.hook = { if (it == "sync:" + spec.primary) throw StorageException(StorageProblem.INACCESSIBLE) }
        expectFailure(StorageProblem.UNCERTAIN) { favorites.add(item) }
        expectFailure(StorageProblem.UNCERTAIN) { favorites.add(next) }
        disk.hook = {}
        favorites.load()
        assertEquals(listOf(item), favorites.state.value.visible!!.entries)
    }

    @Test fun concurrentRequestsKeepExactlyOneEntryPerTrack() = runBlocking {
        (0 until 32).map { async { favorites.add(Favorite("track-" + it % 8, it.toLong())) } }.awaitAll()
        val saved = favorites.state.value.visible!!
        assertEquals(8, saved.entries.distinctBy { it.trackId }.size)
        assertEquals(8L, saved.revision)
    }
}
