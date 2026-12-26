# PrivateMusic storage • Phase C.3

## Ownership and scope

`PrivateMusicApplication` owns one repository each for playlists, favorites and preferences. Each JSON document serializes loads, recovery and mutations with its own coroutine mutex on `Dispatchers.IO`. Compose observes committed snapshots through the ViewModel. A blocked repository retains its last verified snapshot when available and rejects mutations. Storage errors use typed codes and localized messages without logging playlist contents or media locations.

Preferences stay in the existing `private_music_preferences` DataStore. The string keys `theme_mode` and `accent_color` keep their original enum values. Unknown values fall back independently in memory. A read failure triggers bounded retries and a manual retry option. Loading never writes defaults into the store.

## Local music catalog

`AtomicCatalogStore` reads catalog schema 1 and 2. The next effective catalog update writes schema 2. The private `filesDir/catalog/manifest.json` contains a revision, source table and ordered list of immutable, checksum-named JSON pages. Each page contains up to 250 tracks with stable IDs, metadata, import times, artwork revisions and authorized locations. The 10,000-ID limit includes historical IDs. A schema 1 build cannot use a schema 2 catalog.

Cross-source matching uses a provider identity scoped to its volume or a whole regular file descriptor's device, inode, size and modification time. These private fields can be unavailable or change across mounts. Conflicting sizes or prefix digests prevent consolidation. A matching prefix alone, an unqualified media row number or similar tags never prove equivalence. A restored grant is rechecked before use. Older entries with matching prefixes can be rechecked on resume when access permits. Unavailable evidence can leave separate entries pending another scan.

Confirmed duplicates keep the first catalog ID. The same atomic publication saves all source grants as references and retains previous IDs as aliases with their tags, timestamps and artwork cache coordinates. Existing playlists keep the exact original IDs and order. Favorites display once using the earliest saved date. Explicitly removing a favorite removes its equivalent IDs in one favorites transaction. Repair does not rewrite either collection or alter any audio file.

Page names derive from their bytes. Changed pages are exclusively staged, synced, read back, renamed and directory-synced before the manifest transaction. Unchanged pages are reused. Loading and publication verify each referenced page, its checksum, schema, IDs and location references. The manifest uses the same primary, previous, stage, uncertainty and recovery safeguards described below. Retained manifests keep their pages. Before a later update the single writer collects unreachable pages and page stages, deferring cleanup when manifest reachability is uncertain. The limit is 10,000 entries, 512 sources, 32 links per track and 12 MiB of encoded pages per snapshot, with the existing 4 MiB per-document limit. A limit failure preserves the committed catalog. Multiple revisions, scratch buffers and recovery copies require additional space.

OS URI grants and catalog transactions are separate operations. Access is checked on resume and scan. Android can revoke or evict a grant independently, and a process exit between acquiring and committing access can leave a grant without a catalog entry. Never infer authorization from a JSON record. These files fall within the existing file backup and transfer exclusions. No playlist, favorites or preferences migration is required. C.4.9a stores a single [playback checkpoint](PLAYBACK.md) in a separate private Preferences DataStore. History and queue persistence remain deferred.

## Favorites

`filesDir/favorites.json` has its own revision, previous copy, staging files and recovery limits. The version 1 document contains at most 50,000 distinct nonblank IDs within the same 4 MiB byte limit. Timestamps are nonnegative integer milliseconds. Example with synthetic data

```json
{"schemaVersion":1,"revision":1,"favorites":[{"trackId":"preview-1","addedAtEpochMs":42}]}
```

Adding an existing entry preserves its original timestamp. Removing an absent ID performs no write. Removing a playlist or an occurrence never removes a favorite. Each collection can be read, restored and written independently. There is no cross-document transaction. Pre-C.2 session favorites were never stored and cannot be recovered after process death.

## Playlist format and migration

The authoritative path stays at `filesDir/playlists.json`. Version 2 uses strict UTF-8 JSON. This example uses synthetic data.

```json
{
  "schemaVersion": 2,
  "revision": 1,
  "playlists": [
    {
      "id": "p2",
      "name": "Mix",
      "description": "For the drive home",
      "createdAtEpochMs": 42,
      "trackIds": ["preview-2", "unresolved:7"]
    }
  ]
}
```

Read the original array at revision zero and version 1 at its existing revision. Missing descriptions default to empty. A nonempty description is stored only in version 2, with a 500 UTF-16 unit limit. Loading, no-op edits and independent favorite changes leave playlist bytes unchanged. The first effective playlist change saves the exact preceding bytes and publishes version 2 with one revision increment. Older builds cannot edit upgraded documents. Future schemas block rollback and writes.

Editing, removal, deletion from the UI and reordering compare the original playlist snapshot with the committed target while holding the lock. Reopen a stale draft against current data. Removal verifies the original index and ID. A reorder uses a permutation of original positions including repeated and unavailable IDs. Dragging and arrow actions update a draft. Only Save requests one playlist transaction. The ViewModel keeps drafts across configuration changes. Process death discards unsaved drafts.

The codec preserves playlist order, unique nonblank identifiers, stored names, nonnegative creation timestamps and the complete ordered list of nonblank track IDs, including repetitions and unresolved references. It never filters references against the preview catalog. The revision is a positive signed 64-bit integer. An exhausted revision blocks the write.

Required fields are typed. Duplicate keys, duplicate playlist IDs, invalid Unicode, missing fields and trailing input are rejected. Unrecognized versions or extra fields block replacement. Limits are 4 MiB per file, 10,000 playlists, 150,000 references across all playlists, 4,096 UTF-16 units per string and 40 for a nonblank playlist name. Oversized documents are preserved. Future migrations must add explicit readers and fixtures before writing a new version.

## Transaction protocol

1. Resolve the current snapshot under the mutex. Apply the mutation to that snapshot. Encode and decode the result and check equality before touching storage.
2. Compare the primary bytes with the committed bytes. Refuse stale state. If there is a primary, save its exact bytes to that document’s `.prev` path using the same atomic protocol. Guard against overwriting a newer or unsupported previous copy. Preserve damaged previous bytes first.
3. Create a unique stage exclusively with mode 0600 in the destination directory. Write all bytes, sync and close the file, verify its contents and recheck the destination. Observe caller cancellation before replacing the primary.
4. Use [Android Os.rename](https://developer.android.com/reference/android/system/Os) within that directory. Sync the parent directory and compare the destination with the intended bytes. There is no copy-over or delete-then-rename fallback.
5. Publish the verified state before unlocking. Once replacement begins, reconciliation and publication finish even if the caller cancels. Cancellation alone cannot tell a caller whether the change committed. Read the current snapshot before taking further action.

On a replacement error, reread the destination under the same lock. Matching new bytes require successful directory sync before publication. Matching prior bytes indicate the old state survived. An unreadable or unexpected result, or persistent sync failure, blocks further writes. Retry syncs the directory and reloads storage without replaying the mutation.

[Atomic replacement](https://man7.org/linux/man-pages/man2/rename.2.html) gives a single publication point for each file. The previous copy and primary are separate operations. [File and directory synchronization](https://man7.org/linux/man-pages/man2/fsync.2.html) request durability of data and directory entries respectively. Filesystem support, device caches and power-loss behavior still matter. Byte comparisons and schema validation cannot detect every valid-looking change. This design assumes a single application process owns the files. The comparison checks do not provide cross-process locking.

## Recovery and retention

| Observed state | Application behavior |
|---|---|
| Valid primary | Use it. An abandoned stage cannot supersede it. |
| No primary, previous copy, stages, recovery evidence or prior committed bytes | Start empty in memory. No file is created on read. |
| Inaccessible, unsupported or oversized primary | Block writes and keep the file. No rollback. |
| Missing or malformed primary and valid nonempty previous copy | Archive damaged primary bytes first, restore the verified previous copy atomically and report recovery. The latest change may be unavailable. |
| Empty previous copy or only one distinct valid staged candidate | Ask for confirmation. Warn specifically for an empty copy. Recheck candidate bytes before restoring. |
| Conflicting candidates, unrecoverable corruption or exhausted retention space | Preserve evidence and stop. Retry only after the underlying condition is resolved. |

All files share the app-private directory. The following limits apply separately to each JSON document. One rotating `.prev` holds the preceding verified document, including the original array through the migration commit. A later mutation may rotate that copy. Up to three distinct `.recovery-<uuid>` archives preserve damaged bytes. At most four `.stage-<uuid>` files can coexist, including abandoned stages. The legacy `.tmp` is recognized separately. Failed writes may clean up their own scratch files. Existing remnants and archives are never silently evicted. A full cap can require manual recovery before another write. Recovery files can retain older playlist information after intentional edits or deletion.

The manifest disables backup. The [backup rules](https://developer.android.com/identity/data/autobackup) exclude private files from backup and device transfer. Actual OEM behavior needs device validation. These files rely on the application sandbox and have no additional application-level encryption. Keep secrets out of playlist JSON.

Whole-document validation, readback and previous-copy rotation trade CPU, memory and I/O for recovery. Several byte buffers and decoded objects can coexist. The file limit is not a heap limit. This approach suits infrequent playlist edits. High-rate playback updates and growing history need separate write and retention policies.

## Verification and device acceptance

Run the host checks from `android-app` with the Android Studio JDK.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:compileDebugAndroidTestKotlin
```

JVM tests cover codec validation, original bytes, recovery, synthetic write and sync failures, cancellation and concurrent edits. A temporary host directory exercises atomic moves. Directory sync is modeled there. The Android storage tests use an isolated temporary directory and exercise the platform file operations. Compilation alone does not validate Android filesystem behavior.

After explicit device approval, run the isolated storage tests and check an in-place upgrade with known legacy data. Verify unchanged playlist order, references, timestamps and preferences on first open, then make an authorized test edit and verify persistence after restart. Verify favorite add and removal, both metadata fields, removal of a single occurrence, drag and arrow ordering, draft cancellation and restart. Exercise malformed data only in synthetic fixtures. Never clear installed application data for migration testing.

## Phase C.2 host verification

23 December 2026 · baseline `22e86cb` · Android Studio JDK · debug variant

The shared storage checkpoint passed all 115 baseline JVM cases before the favorites or schema changes. Favorites added 17 cases, migration and playlist edits added 17, and library integration added 15. The final four-task rerun passed 164 JVM tests with zero failures, errors or skips. All 115 baseline case names were present. The two future-schema fixtures now use version 3 because version 2 has a reader. The favorite toggle regression now exercises the persisted add and remove operations.

Lint reported zero errors and ten existing warnings. The 15,249,760-byte debug APK passed host signature verification. All 41 instrumentation cases compiled. No Android tests ran during C.2. See [device acceptance](UI-VERIFICATION.md#phase-c2-device-acceptance).

### Phase C.2 changed files

Paths in the table use source sets relative to `android-app/app/src`. Kotlin paths omit `java/com/tgknight/privatemusic`. The two pre-existing untracked technical reports are excluded.

| Area | Files |
|---|---|
| Repository root | `README.md` |
| android-app | `DISCOVERY.md`, `NAVIGATION.md`, `STORAGE.md`, `UI-VERIFICATION.md` |
| androidTest | `LibraryManagementDeviceTest.kt` (new), `PlaylistStorageDeviceTest.kt` |
| main | `PrivateMusicApplication.kt` |
| main/core/model | `Track.kt` |
| main/core/storage | `AtomicJsonDocumentStore.kt` (new), `AtomicJsonFile.kt`, `FavoritesJsonCodec.kt` (new), `JsonPlaylistDataSource.kt`, `PlaylistJsonCodec.kt`, `StorageDocumentSpec.kt` (new), `StorageFiles.kt`, `StrictJson.kt` (new) |
| main/data/library | `LocalFavoritesRepository.kt` (new), `LocalPlaylistRepository.kt` |
| main/domain/library | `DocumentState.kt` (new), `FavoritesRepository.kt` (new), `MusicCatalogRepository.kt`, `PlaylistEdits.kt` (new), `PlaylistRepository.kt`, `PlaylistRules.kt` |
| main/feature/discovery | `CollectionComponents.kt`, `Collections.kt`, `TrackResolver.kt` (new) |
| main/feature/home | `HomeScreen.kt` |
| main/feature/library | `LibraryActions.kt` (new), `LibraryScreen.kt`, `PlaylistDetailsScreen.kt`, `PlaylistDialog.kt`, `PlaylistReorder.kt` (new) |
| main/feature/navigation | `AppViewModel.kt`, `MusicSidebar.kt`, `PrivateMusicApp.kt` |
| main/feature/player | `PlayerControls.kt`, `PlayerScreen.kt`, `QueueScreen.kt` |
| main/feature/search | `SearchScreen.kt` |
| main/res/values | `settings.xml`, `strings.xml` |
| test/core/storage | `FavoritesStorageTest.kt` (new), `PlaylistEditsTest.kt` (new), `PlaylistFilesystemTest.kt`, `PlaylistJsonCodecTest.kt`, `PlaylistRecoveryTest.kt`, `PlaylistTestFiles.kt` (new), `PlaylistTransactionTest.kt` |
| test/feature/library | `LibraryManagementTest.kt` (new) |
| test/feature/navigation | `AppUiStateTest.kt`, `PlaylistDialogTest.kt` |
