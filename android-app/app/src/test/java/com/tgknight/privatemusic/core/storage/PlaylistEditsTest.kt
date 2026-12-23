package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.library.PlaylistEdit
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PlaylistEditsTest {
    private val v1 = """{"schemaVersion":1,"revision":7,"playlists":${String(legacy, Charsets.UTF_8)}}""".toByteArray()
    private val fixture = Fixture(PRIMARY to v1)
    private val repo = fixture.repo
    private val source = PlaylistJsonCodec.decode(v1).entries.first()
    private val current get() = fixture.ready.entries.first()
    private val metadata = PlaylistEdit.Metadata("  Drive  ", "東京\nNight 🎵")
    private val move = PlaylistEdit.Reorder(listOf(1, 0, 2))

    @Test fun firstRealChangeUpgradesOnlyOnce() = runBlocking {
        repo.load()
        repo.edit(source, PlaylistEdit.Metadata(source.name, ""))
        repo.edit(source, PlaylistEdit.Reorder(listOf(0, 1, 2)))
        assertEquals(0, fixture.writes)
        repo.edit(source, metadata)
        assertArrayEquals(v1, fixture.disk[PREVIOUS])
        assertTrue(String(fixture.disk.getValue(PRIMARY)).contains("\"schemaVersion\":2"))
        assertEquals(8L, fixture.ready.revision)
        val writes = fixture.writes
        repo.load()
        assertEquals(writes, fixture.writes)
        assertEquals(source.copy(name = "Drive", description = metadata.description), current)
    }

    @Test fun legacyArrayUpgradesDirectly() = runBlocking {
        fixture.disk[PRIMARY] = legacy
        repo.edit(source, metadata)
        assertArrayEquals(legacy, fixture.disk[PREVIOUS])
        assertEquals(1L, fixture.ready.revision)
        assertEquals(source.trackIds, current.trackIds)
    }

    @Test fun v1CannotAcceptUndeclaredDescriptions() {
        val malformed = String(v1).replace("\"name\"", "\"description\":\"x\",\"name\"")
        val failure = assertThrows(StorageException::class.java) { PlaylistJsonCodec.decode(malformed.toByteArray()) }
        assertEquals(StorageProblem.UNSUPPORTED, failure.problem)
    }

    @Test fun invalidVersionTwoDescriptionsFailClosed() {
        for (description in listOf("null", "4", "[]", "\""+ "x".repeat(501) + "\"")) {
            val input = String(v1).replace("Version\":1", "Version\":2")
                .replace("\"name\"", "\"description\":$description,\"name\"")
            assertThrows(StorageException::class.java) { PlaylistJsonCodec.decode(input.toByteArray()) }
        }
    }

    @Test fun exactFieldLimitsRoundTripAndDescriptionCanClear() = runBlocking {
        repo.edit(source, PlaylistEdit.Metadata("n".repeat(40), "d".repeat(500)))
        assertEquals(500, current.description.length)
        repo.edit(current, PlaylistEdit.Metadata(current.name, ""))
        repo.load()
        assertEquals("", current.description)
    }

    @Test fun invalidMetadataDoesNotMigrate() = runBlocking {
        for (bad in listOf(metadata.copy(name = " "), metadata.copy(name = "n".repeat(41)),
            metadata.copy(description = "x".repeat(501)))) {
            expectFailure(StorageProblem.INVALID) { repo.edit(source, bad) }
        }
        assertEquals(0, fixture.writes)
    }

    @Test fun removeOnlyRequestedOccurrence() = runBlocking {
        repo.edit(source, move)
        repo.edit(current, PlaylistEdit.Remove(2, "unknown"))
        assertEquals(listOf("unknown", "preview-3"), current.trackIds)
    }

    @Test fun removeFinalTrackKeepsPlaylist() = runBlocking {
        repo.load()
        while (current.trackIds.isNotEmpty()) repo.edit(current, PlaylistEdit.Remove(0, current.trackIds.first()))
        assertEquals(source.copy(trackIds = emptyList()), current)
    }

    @Test fun removalChecksPositionAndId() = runBlocking {
        for (pos in listOf(-1, 0, 3)) {
            expectFailure(StorageProblem.INVALID) { repo.edit(source, PlaylistEdit.Remove(pos, "unknown")) }
        }
        assertEquals(0, fixture.writes)
    }

    @Test fun invalidPermutationsNeverPublish() = runBlocking {
        for (order in listOf(listOf(1, 1, 0), listOf(1, 0), listOf(0, 1, 3), listOf(-1, 1, 2))) {
            expectFailure(StorageProblem.INVALID) { repo.edit(source, PlaylistEdit.Reorder(order)) }
        }
        assertEquals(0, fixture.writes)
    }

    @Test fun explicitMoveCommitsOneRevisionAndSurvivesRestart() = runBlocking {
        repo.edit(source, move)
        assertEquals(8L, fixture.ready.revision)
        assertEquals(2, fixture.writes) // Previous snapshot and one new primary.
        val again = JsonPlaylistDataSource(fixture)
        again.load()
        assertEquals(source.copy(trackIds = listOf("unknown", "preview-3", "unknown")),
            again.state.value.visible!!.entries.first())
    }

    @Test fun missingPlaylistIsNeverRecreatedByEdit() = runBlocking {
        repo.delete(source.id)
        expectFailure(StorageProblem.MISSING_PLAYLIST) { repo.edit(source, move) }
        assertFalse(fixture.ready.entries.contains(source))
    }

    @Test fun staleChangesCannotOverwriteTrackAdd() = runBlocking {
        repo.addTrack(source.id, "added")
        for (edit in listOf(metadata, move, PlaylistEdit.Remove(0, "preview-3"))) {
            expectFailure(StorageProblem.STALE_EDIT) { repo.edit(source, edit) }
        }
        expectFailure(StorageProblem.STALE_EDIT) { repo.delete(source.id, source) }
        assertEquals(source.trackIds + "added", current.trackIds)
    }

    @Test fun concurrentChangesToSameSnapshotCannotBothWin() = runBlocking {
        val results = listOf(metadata, move).map { edit ->
            async {
                try {
                    repo.edit(source, edit)
                    true
                } catch (failure: StorageException) {
                    assertEquals(StorageProblem.STALE_EDIT, failure.problem)
                    false
                }
            }
        }.awaitAll()
        assertEquals(1, results.count { it })
        assertEquals(8L, fixture.ready.revision)
    }

    @Test fun unrelatedPlaylistChangesDoNotInvalidateDraft() = runBlocking {
        repo.addTrack("p1", "new")
        repo.edit(source, metadata)
        assertEquals("Drive", current.name)
        assertEquals(listOf("new"), fixture.ready.entries.last().trackIds)
    }

    @Test fun failedMigrationKeepsBothCopies() = runBlocking {
        fixture.hook = { if (it == "before:$PRIMARY") throw StorageException(StorageProblem.FULL) }
        expectFailure(StorageProblem.FULL) { repo.edit(source, metadata) }
        assertArrayEquals(v1, fixture.disk[PRIMARY])
        assertArrayEquals(v1, fixture.disk[PREVIOUS])
        assertEquals(source, current)
    }

    @Test fun damagedVersionTwoCanRecoverVersionOne() = runBlocking {
        repo.edit(source, metadata)
        fixture.disk[PRIMARY] = "{".toByteArray()
        repo.load()
        assertEquals(source, current)
        assertTrue(fixture.ready.recovered)
        assertArrayEquals(v1, fixture.disk[PRIMARY])
    }
}
