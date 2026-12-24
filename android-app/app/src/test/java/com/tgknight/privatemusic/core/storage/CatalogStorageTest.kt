package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.data.library.LocalFavoritesRepository
import com.tgknight.privatemusic.data.library.LocalPlaylistRepository
import com.tgknight.privatemusic.data.library.repairDuplicates
import com.tgknight.privatemusic.domain.library.*
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CatalogStorageTest {
    private val source = MusicSource(SourceKind.DEVICE, "device")
    private fun catalog(count: Int) = CatalogSnapshot(listOf(source), List(count) { i ->
        val song = Track("local:$i", "test", "A", "B", 20, 0xFF364653, TrackOrigin.LOCAL, importedAt = 4)
        CatalogEntry(song, "audio/mpeg", listOf(Location(source, "content://test/$i", "key$i", "v1")))
    })

    private suspend fun Fixture.reload() = AtomicCatalogStore(this).apply { load() }.state.value

    private fun copies(): CatalogSnapshot {
        val picked = MusicSource(SourceKind.FILE, "content://test/picked")
        val rows = catalog(2).entries
        val first = rows.first().copy(locations = listOf(rows.first().locations.single().copy(fileKey = "1:2:3:4")))
        val second = rows.last().copy(track = rows.last().track.copy(title = "File title", artworkRevision = 8),
            locations = listOf(Location(picked, picked.root, "doc", "v1", fileKey = "1:2:3:4")))
        return CatalogSnapshot(listOf(source, picked), listOf(first, second))
    }

    @Test fun versionOneIsReadableAndChangesOnlyOnActualUpdate() = runBlocking {
        val page = """{"schemaVersion":1,"revision":1,"tracks":[{"id":"local:0","tags":{"title":"test","artist":"A","album":"B","duration":20,"mime":"audio/mpeg"},"added":4,"version":0,"locations":[{"source":0,"uri":"content://test/0","key":"key0","stamp":"v1","status":"AVAILABLE"}]}]}""".toByteArray()
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(page).joinToString("") { "%02x".format(it) }
        val name = "segment-$hash.json"
        val manifest = """{"schemaVersion":1,"revision":4,"catalog":{"sources":[{"kind":"DEVICE","root":"device"}],"segments":["$name"]}}""".toByteArray()
        val disk = Fixture("manifest.json" to manifest, name to page)
        val store = AtomicCatalogStore(disk)
        store.load()
        assertEquals(catalog(1), store.state.value.visible!!.entries.single())
        store.update { it }
        assertEquals(0, disk.writes)
        store.update { copies().repairDuplicates() }
        assertArrayEquals(manifest, disk.disk["manifest.json.prev"])
        val restored = disk.reload().visible!!.entries.single()
        assertEquals(copies().repairDuplicates(), restored)
        assertEquals("local:0", restored.byId.getValue("local:1").track.id)
        assertEquals(8L, restored.entries.single().aliases.single().track.artworkRevision)
    }

    @Test fun interruptedRepairLeavesBothReferencesRecoverable() = runBlocking {
        val disk = Fixture()
        val store = AtomicCatalogStore(disk)
        store.update { copies() }
        disk.hook = { if (it == "before:manifest.json") throw IOException() }
        try { store.update { it.repairDuplicates() }; error("Unexpected publication") } catch (_: IOException) {}
        disk.hook = {}
        assertEquals(copies(), disk.reload().visible!!.entries.single())
        store.update { it.repairDuplicates() }
        assertEquals(copies().repairDuplicates(), disk.reload().visible!!.entries.single())
    }

    @Test fun collectionWritesHonorAliasesWithoutRewritingExistingReferences() = runBlocking {
        var aliases = emptyMap<String, String>()
        val favorites = LocalFavoritesRepository(JsonFavoritesDataSource(Fixture())) { aliases }
        val playlists = LocalPlaylistRepository(JsonPlaylistDataSource(Fixture())) { aliases }
        val playlist = playlists.create("test")
        playlists.addTrack(playlist.id, "local:1")
        favorites.add(Favorite("local:1", 10))
        favorites.add(Favorite("local:0", 20))
        aliases = copies().repairDuplicates().aliases
        playlists.addTrack(playlist.id, "local:0")
        assertEquals(listOf("local:1"), playlists.state.value.visible!!.entries.single().trackIds)
        assertEquals(listOf(10L, 20L), favorites.state.value.visible!!.entries.map { it.addedAtEpochMs })
        favorites.remove("local:0")
        assertTrue(favorites.state.value.visible!!.entries.isEmpty())
    }

    @Test fun segmentedRoundTripAndPageReuse() = runBlocking {
        val disk = Fixture()
        val store = AtomicCatalogStore(disk)
        store.update { catalog(251) }
        assertEquals(catalog(251), disk.reload().visible!!.entries.single())
        store.update { catalog(252) }
        assertEquals(3, disk.disk.keys.count(StorageDocumentSpec.segmentName::matches))
    }

    @Test fun failedManifestPreservesPriorRevision() = runBlocking {
        val disk = Fixture()
        val store = AtomicCatalogStore(disk)
        store.update { catalog(2) }
        disk.hook = { if (it == "before:manifest.json") throw IOException() }
        try { store.update { catalog(3) }; error("write succeeded") } catch (_: IOException) {}
        disk.hook = {}
        assertEquals(catalog(2), disk.reload().visible!!.entries.single())
    }

    @Test fun missingSegmentRestoresVerifiedPrevious() = runBlocking {
        val disk = Fixture()
        val store = AtomicCatalogStore(disk)
        store.update { catalog(2) }
        val previous = disk.disk.keys.toSet()
        store.update { catalog(3) }
        disk.disk.remove((disk.disk.keys - previous).single(StorageDocumentSpec.segmentName::matches))
        assertEquals(catalog(2), disk.reload().visible!!.entries.single())
    }

    @Test fun unsupportedManifestBlocksEvenWithBackup() = runBlocking {
        val disk = Fixture()
        val store = AtomicCatalogStore(disk)
        store.update { catalog(1) }
        store.update { catalog(2) }
        disk.disk["manifest.json"] = """{"schemaVersion":9}""".toByteArray()
        assertEquals(StorageProblem.UNSUPPORTED, (disk.reload() as DocumentState.Blocked).problem)
    }
}
