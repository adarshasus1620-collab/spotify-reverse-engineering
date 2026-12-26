package com.tgknight.privatemusic.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.tgknight.privatemusic.domain.player.PlaybackCheckpoint
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaybackCheckpointStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val version = intPreferencesKey("version")
    private val id = stringPreferencesKey("track_id")
    private val position = longPreferencesKey("position_ms")
    private val track = "local:10312a03-a0e6-4bba-81f6-e5c3b9d64528"

    private suspend fun session(test: suspend (PlaybackCheckpointStore, DataStore<Preferences>) -> Unit) {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val disk = PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("fixture.preferences_pb") }
        try {
            withTimeout(10000) { test(PlaybackCheckpointStore(disk, scope), disk) }
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun absentFileHasNoSelection() = runBlocking {
        session { store, _ -> assertNull(store.read()) }
    }

    @Test fun freshOwnerReadsOnlyIdPositionAndVersionFromDisk() = runBlocking {
        val saved = PlaybackCheckpoint.from(track, 38420)!!
        session { store, disk ->
            store.save(saved)
            val fields = disk.data.first { it[position] == 38420L }
            assertEquals(setOf(version, id, position), fields.asMap().keys)
        }
        session { store, _ -> assertEquals(saved, store.read()) }
    }

    @Test fun rapidChangesKeepLatestAtomicPairAcrossReopen() = runBlocking {
        val final = PlaybackCheckpoint.from("local:last", 9900)!!
        session { store, disk ->
            repeat(300) { store.save(PlaybackCheckpoint.from("local:track-$it", it.toLong())!!) }
            store.save(final)
            assertEquals(final, store.read())
            assertEquals(final, disk.data.first { it[id] == final.trackId }.playbackCheckpoint())
        }
        session { store, _ -> assertEquals(final, store.read()) }
    }

    @Test fun previewRoundTripsWithoutPosition() = runBlocking {
        val saved = PlaybackCheckpoint.from("preview-3", 0)!!
        session { store, disk ->
            store.save(saved)
            disk.data.first { it[id] == saved.trackId }
        }
        session { store, _ -> assertEquals(saved, store.read()) }
    }

    @Test fun malformedFieldsAreRejected() {
        for (bad in listOf(
            preferencesOf(version to 1, id to track),
            preferencesOf(version to 1, position to 123L),
            preferencesOf(version to 1, id to "local:", position to 0L),
            preferencesOf(version to 1, id to track, position to -10L),
            preferencesOf(version to 1, id to track, position to Long.MAX_VALUE),
            preferencesOf(version to 1, id to "preview-2", position to 3L),
            preferencesOf(version to 1, id to "content://provider/document/music", position to 0L),
            preferencesOf(version to 1, id to track, stringPreferencesKey("position_ms") to "12"),
            preferencesOf(version to 1, intPreferencesKey("track_id") to 3, position to 0L)
        )) {
            assertThrows(IOException::class.java) { bad.playbackCheckpoint() }
        }
    }

    @Test fun truncatedFileIsReportedWithoutOverwritingItsContents() = runBlocking {
        val file = folder.root.resolve("fixture.preferences_pb")
        val broken = byteArrayOf(0x0A, 0x10, 0x01)
        file.writeBytes(broken)
        session { store, _ ->
            try {
                store.read()
                fail("Truncated data accepted")
            } catch (_: IOException) {
                assertArrayEquals(broken, file.readBytes())
            }
        }
    }

    @Test fun futureVersionIsNeverDowngraded() = runBlocking {
        session { store, disk ->
            val future = disk.edit { it[version] = 2 }
            try {
                store.read()
                fail("Unexpected version accepted")
            } catch (_: IOException) {
                // Retain the document for a newer application.
            }
            store.save(PlaybackCheckpoint.from(track, 123)!!)
            store.writeFailed.first { it }
            assertEquals(future, disk.data.first())
        }
    }
}
