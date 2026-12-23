package com.tgknight.privatemusic

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.tgknight.privatemusic.core.storage.AndroidStorageFiles
import com.tgknight.privatemusic.core.storage.JsonFavoritesDataSource
import com.tgknight.privatemusic.core.storage.JsonPlaylistDataSource
import com.tgknight.privatemusic.core.storage.StorageDocumentSpec
import com.tgknight.privatemusic.data.library.LocalFavoritesRepository
import com.tgknight.privatemusic.data.library.LocalPlaylistRepository
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.Favorite
import com.tgknight.privatemusic.domain.library.PlaylistEdit
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaylistStorageDeviceTest {
    private val spec = StorageDocumentSpec.PLAYLISTS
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
        files.createSynced(spec.primary, legacy)
        val repository = LocalPlaylistRepository(JsonPlaylistDataSource(files))
        repository.load()
        repository.addTrack("saved", "preview-3")
        assertArrayEquals(legacy, files.read(spec.previous))
        val reopened = LocalPlaylistRepository(JsonPlaylistDataSource(AndroidStorageFiles(context)))
        reopened.load()
        val ready = reopened.state.value as DocumentState.Ready
        assertEquals(1L, ready.revision)
        assertEquals(listOf("unknown", "preview-3"), ready.entries.single().trackIds)
        assertEquals(42L, ready.entries.single().createdAtEpochMs)
    }

    @Test
    fun realRecoveryPreservesDamagedBytesInAnIsolatedDirectory() = runBlocking {
        val files = AndroidStorageFiles(isolatedContext())
        val damaged = "[{".toByteArray()
        val backup = """[{"id":"saved","name":"Mix","trackIds":[],"createdAtEpochMs":42}]""".toByteArray()
        files.createSynced(spec.primary, damaged)
        files.createSynced(spec.previous, backup)
        val repository = LocalPlaylistRepository(JsonPlaylistDataSource(files))
        repository.load()
        assertTrue((repository.state.value as DocumentState.Ready).recovered)
        assertArrayEquals(backup, files.read(spec.primary))
        assertArrayEquals(damaged, files.read(files.names().single { it.startsWith(spec.recoveryPrefix) }))
    }
    @Test
    fun playlistMigrationAndFavoritesStayIndependentOnDisk() = runBlocking {
        val context = isolatedContext()
        val files = AndroidStorageFiles(context)
        val v1 = """{"schemaVersion":1,"revision":5,"playlists":[{"id":"p","name":"Test","createdAtEpochMs":1,"trackIds":["gone","preview-2","gone"]}]}""".toByteArray()
        files.createSynced(spec.primary, v1)
        fun favorites() = LocalFavoritesRepository(
            JsonFavoritesDataSource(AndroidStorageFiles(context, StorageDocumentSpec.FAVORITES))
        )
        favorites().add(Favorite("gone", 42))
        assertArrayEquals(v1, files.read(spec.primary))
        val playlists = LocalPlaylistRepository(JsonPlaylistDataSource(files))
        playlists.load()
        val saved = playlists.state.value.visible!!.entries.single()
        playlists.edit(saved, PlaylistEdit.Metadata("New", "Local"))
        assertArrayEquals(v1, files.read(spec.previous))
        val reopened = JsonPlaylistDataSource(AndroidStorageFiles(context))
        reopened.load()
        assertEquals(saved.copy(name = "New", description = "Local"), reopened.state.value.visible!!.entries.single())
        val restored = favorites()
        restored.load()
        assertEquals(listOf(Favorite("gone", 42)), restored.state.value.visible!!.entries)
    }

    @Test
    fun favoritesRecoverWithoutTouchingPlaylistSnapshots() = runBlocking {
        val context = isolatedContext()
        val favoriteSpec = StorageDocumentSpec.FAVORITES
        val files = AndroidStorageFiles(context, favoriteSpec)
        val playlists = AndroidStorageFiles(context)
        playlists.createSynced(spec.primary, "[]".toByteArray())
        val repository = LocalFavoritesRepository(JsonFavoritesDataSource(files))
        repository.add(Favorite("preview-1", 11))
        files.replace(favoriteSpec.primary, favoriteSpec.previous)
        files.createSynced(favoriteSpec.primary, "{".toByteArray())
        val reopened = JsonFavoritesDataSource(files)
        reopened.load()
        assertTrue(reopened.state.value.visible!!.recovered)
        assertEquals(Favorite("preview-1", 11), reopened.state.value.visible!!.entries.single())
        assertEquals(listOf(spec.primary), playlists.names())
        assertArrayEquals("[]".toByteArray(), playlists.read(spec.primary))
    }
}
