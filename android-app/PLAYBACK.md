# Foreground offline playback · C.4

Select an imported track to request playback. The current collection supplies an in-memory sequence in display order. Queue shows the remaining available local entries. Previous restarts a seekable track after three seconds or goes to the preceding entry near the start. Next and natural completion advance without wrapping. Selecting a preview stops the local player and leaves preview controls disabled.

## Ownership and lifetime

- The activity ViewModel retains one PlaybackCoordinator across resizing and rotation. Its Media3PlaybackEngine lazily owns one ExoPlayer on the main looper. Audio focus and noisy-route handling are delegated to Media3.
- The coordinator invalidates preparation tokens before changing sources, stopping or releasing. It detaches listeners and ignores obsolete callbacks. Backgrounding or screen-off releases the player. Returning requires an explicit Play.
- The mini-player and Now Playing observe the same transport state. Only the expanded progress control reads the actual running position every 250 ms. Seeking commits on release and requires a known duration and player support.

## C.4.9a — Persistent playback state

PrivateMusic saves one selection in the app-private Preferences DataStore file `files/datastore/playback_resume.preferences_pb`. Version 1 holds `version`, `track_id` and `position_ms` as a single atomic update. The record excludes content URIs, audio, artwork, metadata, queue order, history and playback intent. Appearance settings remain in their existing store.

The coordinator samples ExoPlayer on the main looper every 15 seconds only while audio is playing. It also requests saves on selection, seeking, pause, interruption, completion, activity pause and release. An application-scoped IO writer coalesces pending changes and skips identical committed values. The timer does not publish Compose updates.

After process death, force-stop or reboot, the next launch restores the last committed selection **paused**. A newer user selection wins over a slow restore. Local IDs resolve through the ready catalog, including historical aliases. Both player surfaces use current metadata and cached artwork. Play revalidates access and recording identity before opening the source. An explicit preview selection restores a silent preview at zero. A completed recording or position at or beyond its known duration restarts at zero on explicit Play.

A missing catalog row leaves the default preview and displays a message. Unavailable catalog entries keep their identity and position. Restore access or relink as appropriate. Invalid data and unsupported checkpoint versions are ignored with feedback. Write failures leave playback usable. No saved position exists until this version records a selection.

Abrupt termination can lose changes since the last committed checkpoint, including a recent track switch or seek. A pending asynchronous save may not finish. The 15-second interval is a target, not a durability guarantee. Exact resume precision depends on the format and provider.

## Roadmap after host verification

1. **C.4.9a — Persistent playback state.** Verify paused restoration and data preservation on the Galaxy A03 Core after relaunch, force-stop and reboot. After manual acceptance, record the approved C.4 GitHub checkpoint.
2. **C.4.10 — Secure In-App Updater.** Immediately after that checkpoint, implement version checks and release notes through GitHub Releases, verify the downloaded APK's application identity and trusted signing certificate, and require Android installation confirmation. This is planned work and a mandatory pre-release requirement.
3. **C.5 — Background playback.** Move player ownership to MediaSessionService and connect notifications and lock-screen controls.
4. **C.6 — Queue and history.** Add persistent and editable queues, shuffle, repeat and listening history.

## Authorization and failure handling

Playback uses the ready catalog and canonical local IDs, including reconciled historical aliases. Each candidate must have a matching MediaStore row or SAF grant. Preflight runs on the IO dispatcher. At every open the loader rechecks access and verifies the bounded C.3 recording evidence on the same read-only stream it will deliver to the extractor. A buffered reset preserves the sampled bytes. This evidence detects common replacements, without guaranteeing full-file equality.

The progressive source operates on an opaque content token. It has no network handler. Provider failures are sanitized. Alternate locations for the same catalog entry are attempted at most once each per request, capped at the catalog limit of 32. Playback never removes unresolved IDs or rewrites a playlist, favorite or catalog. Restore access, rescan or use Relink if a file moves.

Media3 version 1.11.2 uses its normal transitive modules, including media3-database. PrivateMusic creates no database, download manager or audio cache. Platform playback diagnostics are disabled. Both app manifests exclude the library's network state and wake lock requests. Local-only SAF selection does not control third-party provider internals.

## Verification boundary

Run the repository's four Gradle verification tasks. JVM tests exercise the coordinator with a recording adapter and synthetic catalog. PlaybackDeviceTest uses a foreground test activity, an in-memory silent WAV and malformed bytes to exercise the actual decoder and controls without personal media or repository access. Compilation alone does not validate audio output.

After separate approval, test audible local MP3, AAC, M4A, PCM WAV and FLAC samples on the Galaxy A03 Core. Check MediaStore and SAF separately, historical IDs, revoked access, seeking, completion, rotation, screen lock, headset disconnection, focus interruptions and explicit resume. Older Android versions, codecs, formats and provider seek behavior need individual verification.
