package com.tgknight.privatemusic

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.tgknight.privatemusic.core.storage.AndroidStorageFiles
import com.tgknight.privatemusic.core.storage.JsonPlaylistDataSource
import com.tgknight.privatemusic.core.storage.PREVIOUS
import com.tgknight.privatemusic.core.storage.PRIMARY
import com.tgknight.privatemusic.core.storage.RECOVERY_PREFIX
import com.tgknight.privatemusic.data.library.LocalPlaylistRepository
import com.tgknight.privatemusic.domain.library.PlaylistStorageState
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaylistStorageDeviceTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val temporary = TemporaryFolder(app.cacheDir)

    private fun isolatedContext(): Context {
        val root = temporary.root.canonicalFile
        val directory = temporary.newFolder().canonicalFile
        check(root.parentFile == app.cacheDir.canonicalFile && directory.parentFile == root)
        check(directory.list()?.isEmpty() == true)
        return object : ContextWrapper(app) {
            // Keep even applicationContext.filesDir inside this test's fresh cache folder.
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = directory
        }
    }

    @Test
    fun androidDescriptorSyncReplacementAndRestartPreserveLegacyData() = runBlocking {
        val context = isolatedContext()
        val files = AndroidStorageFiles(context)
        val legacy = """[{"id":"saved","name":"Mix","trackIds":["unknown"],"createdAtEpochMs":42}]""".toByteArray()
        files.createSynced(PRIMARY, legacy)
        val repository = LocalPlaylistRepository(JsonPlaylistDataSource(files))
        repository.load()
        repository.addTrack("saved", "preview-3")
        assertArrayEquals(legacy, files.read(PREVIOUS))
        val reopened = LocalPlaylistRepository(JsonPlaylistDataSource(AndroidStorageFiles(context)))
        reopened.load()
        val ready = reopened.state.value as PlaylistStorageState.Ready
        assertEquals(1L, ready.revision)
        assertEquals(listOf("unknown", "preview-3"), ready.playlists.single().trackIds)
        assertEquals(42L, ready.playlists.single().createdAtEpochMs)
    }

    @Test
    fun realRecoveryPreservesDamagedBytesInAnIsolatedDirectory() = runBlocking {
        val files = AndroidStorageFiles(isolatedContext())
        val damaged = "[{".toByteArray()
        val backup = """[{"id":"saved","name":"Mix","trackIds":[],"createdAtEpochMs":42}]""".toByteArray()
        files.createSynced(PRIMARY, damaged)
        files.createSynced(PREVIOUS, backup)
        val repository = LocalPlaylistRepository(JsonPlaylistDataSource(files))
        repository.load()
        assertTrue((repository.state.value as PlaylistStorageState.Ready).recovered)
        assertArrayEquals(backup, files.read(PRIMARY))
        assertArrayEquals(damaged, files.read(files.names().single { it.startsWith(RECOVERY_PREFIX) }))
    }
}
