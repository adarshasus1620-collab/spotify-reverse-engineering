package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.data.library.LocalPlaylistRepository
import com.tgknight.privatemusic.domain.library.PlaylistStorageState
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// Exercise actual host file replacement separately from the deterministic fault fixtures.
// Android-specific directory fsync and errno mapping require the device adapter test.
class PlaylistFilesystemTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun hostAtomicMovesSurviveRepeatedReopensAndPreserveOnePreviousRevision() = runBlocking {
        val directory = temporary.newFolder()
        val disk = object : StorageFiles {
            fun file(name: String) = File(directory, name)
            override fun names() = checkNotNull(directory.list()).toList()
            override fun read(name: String) = file(name).takeIf { it.exists() }?.readBytes()
            override fun createSynced(name: String, bytes: ByteArray) {
                val file = file(name)
                check(file.createNewFile())
                FileOutputStream(file).use {
                    it.write(bytes)
                    it.fd.sync()
                }
            }
            override fun replace(stage: String, destination: String) {
                Files.move(
                    file(stage).toPath(), file(destination).toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
                )
            }
            override fun syncDirectory() = Unit
            override fun discardOwnStage(name: String) = file(name).delete()
        }
        disk.createSynced(PRIMARY, legacy)
        fun reopen() = LocalPlaylistRepository(JsonPlaylistDataSource(disk))
        reopen().addTrack("p1", "unknown")
        assertArrayEquals(legacy, disk.read(PREVIOUS))
        val migrated = disk.read(PRIMARY)
        reopen().create("Next")
        assertArrayEquals(migrated, disk.read(PREVIOUS))
        val last = reopen()
        last.load()
        assertEquals(2L, (last.state.value as PlaylistStorageState.Ready).revision)
        assertEquals(setOf(PRIMARY, PREVIOUS), disk.names().toSet())
    }
}
