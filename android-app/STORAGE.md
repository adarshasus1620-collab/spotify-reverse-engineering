# PrivateMusic storage • Phase C.1

## Ownership and scope

`PrivateMusicApplication` owns a single playlist repository and preference repository for the process. All playlist loads, recovery and changes share the same coroutine mutex on `Dispatchers.IO`. Compose observes committed snapshots through the ViewModel. A blocked repository retains its last verified snapshot when available and rejects mutations. Storage errors use typed codes and localized messages without logging playlist contents or media locations.

Preferences stay in the existing `private_music_preferences` DataStore. The string keys `theme_mode` and `accent_color` keep their original enum values. Unknown values fall back independently in memory. A read failure triggers bounded retries and a manual retry option. Loading never writes defaults into the store.

`MusicCatalogRepository` defines lookup by stable track ID or source identity and metadata upsert. `FavoritesRepository` defines observation and idempotent add and remove operations. Both are contracts only. Favorites remain session-only. Import, playback, queue persistence and history are outside C.1.

## Playlist format and migration

The authoritative path stays at `filesDir/playlists.json`. Version 1 uses strict UTF-8 JSON. This example uses synthetic data.

```json
{
  "schemaVersion": 1,
  "revision": 1,
  "playlists": [
    {
      "id": "p2",
      "name": "Mix",
      "createdAtEpochMs": 42,
      "trackIds": ["preview-2", "unresolved:7"]
    }
  ]
}
```

The existing top-level array is read as revision zero. Opening it or adding an already present track leaves the original bytes unchanged. The first actual change saves an exact verified previous copy before publishing version 1. Later changes advance the revision once each. Reopening a migrated file does not migrate it again. After migration, use a reader that understands version 1. An older array-only build cannot safely edit the new format.

The codec preserves playlist order, unique nonblank identifiers, stored names, nonnegative creation timestamps and the complete ordered list of nonblank track IDs, including repetitions and unresolved references. It never filters references against the preview catalog. The revision is a positive signed 64-bit integer. An exhausted revision blocks the write.

Required fields are typed. Duplicate keys, duplicate playlist IDs, invalid Unicode, missing fields and trailing input are rejected. Unrecognized versions or extra fields block replacement. Limits are 4 MiB per file, 10,000 playlists, 150,000 references across all playlists, 4,096 UTF-16 units per string and 40 for a nonblank playlist name. Oversized documents are preserved. Future migrations must add explicit readers and fixtures before writing a new version.

## Transaction protocol

1. Resolve the current snapshot under the mutex. Apply the mutation to that snapshot. Encode and decode the result and check equality before touching storage.
2. Compare the primary bytes with the committed bytes. Refuse stale state. If there is a primary, save its exact bytes to `playlists.json.prev` using the same atomic protocol. Guard against overwriting a newer or unsupported previous copy. Preserve damaged previous bytes first.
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

All files share the app-private directory. One rotating `.prev` holds the preceding verified document, including the original array through the migration commit. A later mutation may rotate that copy. Up to three distinct `.recovery-<uuid>` archives preserve damaged bytes. At most four `.stage-<uuid>` files can coexist, including abandoned stages. The legacy `.tmp` is recognized separately. Failed writes may clean up their own scratch files. Existing remnants and archives are never silently evicted. A full cap can require manual recovery before another write. Recovery files can retain older playlist information after intentional edits or deletion.

The manifest disables backup. The [backup rules](https://developer.android.com/identity/data/autobackup) exclude private files from backup and device transfer. Actual OEM behavior needs device validation. These files rely on the application sandbox and have no additional application-level encryption. Keep secrets out of playlist JSON.

Whole-document validation, readback and previous-copy rotation trade CPU, memory and I/O for recovery. Several byte buffers and decoded objects can coexist. The file limit is not a heap limit. This approach suits infrequent playlist edits. High-rate playback updates and growing history need separate write and retention policies.

## Verification and device acceptance

Run the host checks from `android-app` with the Android Studio JDK.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:compileDebugAndroidTestKotlin
```

JVM tests cover codec validation, original bytes, recovery, synthetic write and sync failures, cancellation and concurrent edits. A temporary host directory exercises atomic moves. Directory sync is modeled there. The two Android storage tests use an isolated temporary directory and exercise the platform file operations. Compilation alone does not validate Android filesystem behavior.

After explicit device approval, run the isolated storage tests and check an in-place upgrade with known legacy data. Verify unchanged playlist order, references, timestamps and preferences on first open, then make an authorized test edit and verify persistence after restart. Exercise malformed data only in synthetic fixtures. Never clear installed application data for migration testing.
