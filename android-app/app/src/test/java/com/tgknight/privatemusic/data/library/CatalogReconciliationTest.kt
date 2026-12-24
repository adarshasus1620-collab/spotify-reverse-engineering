package com.tgknight.privatemusic.data.library

import com.tgknight.privatemusic.core.model.*
import com.tgknight.privatemusic.data.local.Discovered
import com.tgknight.privatemusic.domain.library.*
import org.junit.Assert.*
import org.junit.Test

class CatalogReconciliationTest {
    private val a = MusicSource(SourceKind.DEVICE, "device")
    private val b = MusicSource(SourceKind.FILE, "content://fixture/2")
    private val hit = Discovered(
        Track("local:a", "title", "artist", "album", 3, 2, TrackOrigin.LOCAL),
        "audio/mpeg", Location(a, "content://fixture/1", "first", "sample")
    )
    private val other = hit.copy(track = hit.track.copy(id = "local:b"), link = Location(b, b.root, "second", "sample"))
    private val full = CatalogSnapshot().reconcile(listOf(Scan(a, listOf(hit))))
    private val absent = full.reconcile(listOf(Scan(a, emptyList())))
    private val device = hit.link.copy(
        uri = "content://media/external_primary/audio/media/77",
        identity = "content://media/external_primary/audio/media/77",
        stamp = "9000:100:3|prefix", fileKey = "1:27:9000:100"
    )
    private val picked = other.link.copy(
        identity = "content://documents/document/example",
        stamp = "9000:100000:null|prefix", fileKey = device.fileKey
    )

    @Test fun deniedDeviceThenPickerAndRestorationKeepOneIdAndOriginalTags() {
        val first = CatalogSnapshot().reconcile(listOf(Scan(a, listOf(hit.copy(link = device)))))
        val denied = device.refreshAccess(TrackAvailability.PERMISSION_REQUIRED, false) { error("Denied read") }
        val unavailable = first.copy(entries = listOf(first.entries.single().withLocations(listOf(denied))))
        val saf = other.copy(link = picked, track = other.track.copy(title = "Different provider label"))
        val scans = listOf(Scan(b, listOf(saf)))
        val merged = unavailable.reconcile(scans)
        val song = merged.entries.single()
        assertEquals(hit.track, song.track)
        assertEquals(listOf(picked), song.accessible)
        assertEquals(1, scanResult(unavailable, merged, scans).existing)
        val restored = denied.refreshAccess(null, false) { device }
        assertEquals(device, restored)
        val rescan = merged.reconcile(listOf(Scan(a, listOf(hit.copy(link = restored)))))
        assertEquals(hit.track.id, rescan.entries.single().track.id)
        assertEquals(2, rescan.entries.single().accessible.size)
        assertEquals(rescan, rescan.reconcile(scans))
    }

    @Test fun returningPermissionCannotByItselfMakeAChangedFileAvailable() {
        val denied = device.copy(status = TrackAvailability.PERMISSION_REQUIRED)
        val restored = denied.refreshAccess(null, false) { it.copy(status = TrackAvailability.UNVERIFIED) }
        assertEquals(TrackAvailability.UNVERIFIED, restored.status)
    }

    @Test fun mediaFilesAndAudioUrisRequireSameConcreteVolumeAndRow() {
        val mapped = picked.copy(identity = "content://media/external_primary/file/77", fileKey = "")
        assertTrue(mapped.sameRecording(device))
        assertFalse(mapped.copy(identity = "content://media/sdcard/file/77").sameRecording(device))
        assertFalse(mapped.copy(identity = "content://media/external/file/77").sameRecording(device))
        assertFalse(mapped.copy(identity = "content://media/external_primary/file/78").sameRecording(device))
    }

    @Test fun identicalTagsAndAudioPrefixOnSeparateFilesNeverJustifyRepair() {
        val left = full.entries.single().copy(locations = listOf(device))
        val right = CatalogEntry(other.track, other.mime, listOf(picked.copy(fileKey = "1:28:9000:100")))
        val both = CatalogSnapshot(listOf(a, b), listOf(left, right))
        assertEquals(both, both.repairDuplicates())
        assertFalse(device.sameRecording(picked.copy(stamp = "9000:100:null|replacement")))
        assertFalse(device.sameRecording(picked.copy(stamp = "12000:100:null|prefix")))
    }

    @Test fun legacyCopiesWaitForVerificationAndKeepOldIdAfterRepair() {
        val left = full.entries.single().copy(locations = listOf(device.copy(fileKey = "")))
        val right = CatalogEntry(other.track, other.mime, listOf(picked.copy(fileKey = "")))
        val both = CatalogSnapshot(listOf(a, b), listOf(left, right))
        assertEquals(both, both.repairDuplicates())
        val verified = both.entries.map { row ->
            row.withLocations(row.locations.map { link ->
                link.refreshAccess(null, true) { if (it.source == a) device else picked }
            })
        }
        val fixed = both.copy(entries = verified).repairDuplicates()
        assertEquals(hit.track.id, fixed.entries.single().track.id)
        assertEquals(hit.track, fixed.byId.getValue(other.track.id).track)
        assertEquals(other.track, fixed.entries.single().aliases.single().track)
        assertEquals(fixed, fixed.repairDuplicates())
        assertEquals(fixed, fixed.reconcile(listOf(Scan(b, listOf(other.copy(link = picked))))))
    }

    @Test fun overlappingTreeAndFileRemainIndependentWhenMediaAndTreeAreRevoked() {
        val folder = MusicSource(SourceKind.TREE, "content://fixture/tree")
        val child = picked.copy(source = folder, uri = "content://fixture/tree/child")
        val merged = CatalogSnapshot().reconcile(listOf(
            Scan(a, listOf(hit.copy(link = device))),
            Scan(b, listOf(other.copy(link = picked))),
            Scan(folder, listOf(other.copy(link = child)))
        ))
        assertEquals(3, merged.entries.single().locations.size)
        assertEquals(listOf(picked), merged.disconnect(a).disconnect(folder).entries.single().accessible)
    }

    @Test fun rescanReportsUnchangedSongsAsExisting() {
        val scans = listOf(Scan(a, listOf(hit)), Scan(b, listOf(other)))
        val result = scanResult(full, full.reconcile(scans), scans)
        assertEquals(1, result.imported)
        assertEquals(1, result.existing)
        assertEquals(0, result.failed)
    }

    @Test fun twoGrantsForOneTrackCountOnce() {
        val same = other.copy(link = other.link.copy(identity = "first"))
        val scans = listOf(Scan(a, listOf(hit)), Scan(b, listOf(same)))
        val empty = CatalogSnapshot()
        val result = scanResult(empty, empty.reconcile(scans), scans)
        assertEquals(1, result.imported)
        assertEquals(0, result.existing + result.failed)
    }

    @Test fun reportsOnlyFailuresFromCurrentScan() {
        val changed = hit.copy(link = hit.link.copy(stamp = "replacement"))
        val first = listOf(Scan(a, listOf(changed)))
        val conflict = full.reconcile(first)
        assertEquals(1, scanResult(full, conflict, first).failed)
        val next = listOf(Scan(b, listOf(other), mapOf("bad" to TrackAvailability.UNREADABLE)))
        val result = scanResult(conflict, conflict.reconcile(next), next)
        assertEquals(1, result.imported)
        assertEquals(1, result.failed)
    }

    @Test fun failedProviderIsOneFailureEvenWithManyAffectedReferences() {
        val inaccessible = listOf(Scan(a, emptyList(), mapOf(
            "a" to TrackAvailability.PERMISSION_REQUIRED, "b" to TrackAvailability.PERMISSION_REQUIRED
        ), complete = false))
        assertEquals(1, scanResult(full, full, inaccessible).failed)
    }

    @Test fun sameTagsAndSampleDoNotMergeLocations() {
        assertEquals(2, full.reconcile(listOf(Scan(b, listOf(other)))).entries.size)
    }
    @Test fun unchangedScanIsIdempotent() {
        assertEquals(full, full.reconcile(listOf(Scan(a, listOf(hit, hit)))))
    }
    @Test fun partialScanCannotRemoveSongs() {
        assertEquals(full, full.reconcile(listOf(Scan(a, emptyList(), complete = false))))
    }
    @Test fun completeScanPreservesMissingId() {
        assertEquals(TrackAvailability.MISSING, absent.byId.getValue("local:a").track.availability)
    }
    @Test fun reappearingSourceRestoresIdentity() {
        assertEquals(full, absent.reconcile(listOf(Scan(a, listOf(hit)))))
    }
    @Test fun overlappingGrantsKeepOtherAccess() {
        val same = other.copy(link = other.link.copy(identity = "first"))
        val merged = full.reconcile(listOf(Scan(b, listOf(same))))
        assertEquals(2, merged.entries.single().locations.size)
        assertEquals(TrackAvailability.AVAILABLE, merged.disconnect(a).entries.single().track.availability)
    }
    @Test fun changedFileRequiresExplicitDecision() {
        val replaced = hit.copy(link = hit.link.copy(stamp = "changed"))
        val state = full.reconcile(listOf(Scan(a, listOf(replaced))))
        assertEquals(TrackAvailability.UNVERIFIED, state.entries.single().track.availability)
    }
    @Test fun manualRelinkRetainsOriginalId() {
        val result = absent.reconcile(listOf(Scan(b, listOf(other))), absent.entries.single())
        assertEquals(b.root, result.byId.getValue("local:a").locations.single().uri)
    }
    @Test(expected = StorageException::class) fun cannotRelinkToAnotherSavedTrack() {
        val pair = absent.reconcile(listOf(Scan(b, listOf(other))))
        pair.reconcile(listOf(Scan(b, listOf(other))), absent.entries.single())
    }
    @Test(expected = StorageException::class) fun staleRelinkRejected() {
        full.reconcile(listOf(Scan(b, listOf(other))), absent.entries.single())
    }
}
