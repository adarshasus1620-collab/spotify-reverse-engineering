<img src="documentation/branding/privatemusic-logo.png" width="112" height="112" alt="PrivateMusic logo">

# PrivateMusic

PrivateMusic is a local-first Android music app in development. Import local music by reference, explore five bundled previews, and organize both in playlists and favorites. Phase C.4 adds foreground playback of imported music using AndroidX Media3. Bundled previews remain silent. PrivateMusic does not connect to Spotify or any other music service.

## What works today

- Home shows recently imported music, albums, artists and bundled previews. Search filters songs, albums, artists and playlists.
- Your Library supports sorting, lists and grids. Create opens a validated playlist dialog. You can edit names and descriptions, add or remove individual tracks, reorder them by dragging or using arrows, and confirm playlist deletion. Favorites persist independently.
- The floating mini-player, Now Playing and Queue share the selected track. Tap or drag to expand and swipe down to dismiss. Use Play, Pause, Previous and Next within the displayed collection, and seek where the file supports it. Backgrounding or locking pauses playback. Use the device volume controls.
- Settings supports Light, Dark and System appearance with five accent choices. The Privacy dashboard explains local storage and current limitations.
- Compact windows use a five-item floating dock. Wider layouts can show a sidebar, playlist details, Privacy or Queue alongside the main pane. Layout decisions use the current window, insets and text scale. Glass rendering has a lighter path for constrained hardware.

## Resume playback

PrivateMusic restores the last saved track and position **paused** on the next launch, including after a force-stop or device restart. Tap Play to recheck local access and continue. Artwork and metadata come from the catalog. Selecting a bundled preview saves that silent preview at zero. Completed tracks restart from the beginning.

During playback the app checkpoints approximately every 15 seconds and also saves on selection, pause, seek and lifecycle changes. Abrupt termination can lose progress or a selection change since the last completed save. Resume precision depends on the audio format. No queue or listening history is saved.

## Import local music

Open **Import music** from Home, Your Library or Settings.

- **Scan device** reads indexed music through Android MediaStore. It requests `READ_EXTERNAL_STORAGE` on API 24–32 or `READ_MEDIA_AUDIO` on API 33 and newer when you choose to scan.
- **Choose files** and **Choose folder** use the Android system picker. PrivateMusic requests persistent read access to the selected documents or folder tree. These options work without broad media permission.
- **Rescan** checks a source for changes. If a file moves or access expires, reconnect the source or use **Relink** on the unavailable entry to select the same recording and preserve its saved ID.

PrivateMusic stores references and metadata without copying or modifying the original audio. Choose locally available files. Third-party document providers may use their own network connections. Metadata and embedded cover support depend on Android and the provider. See [discovery and device checks](android-app/DISCOVERY.md).

## Implementation and privacy

The app uses Kotlin, Jetpack Compose and Material 3 in a single Android activity. An Android ViewModel exposes StateFlow for navigation and UI state. Repositories provide separate app-private JSON documents for playlists and favorites and Preferences DataStore for appearance. Artwork uses a size-aware, bounded memory cache.

| Data | Lifetime |
|---|---|
| Playlists and track IDs | Versioned app-private `playlists.json` with a previous snapshot |
| Theme and accent | Preferences DataStore |
| Favorites | Versioned app-private `favorites.json` with track IDs and dates added |
| Local music catalog | Private, versioned JSON manifest and verified segments under `filesDir/catalog/` |
| Imported covers | Bounded memory cache and up to 32 MiB of private thumbnail storage |
| Last selection and position | Separate private Preferences DataStore, one stable ID and position |
| Current collection order | Session memory only |
| Preview artwork and metadata | Bundled with the app |

No account, centralized backend or application database is required. This build has no Internet permission, analytics, telemetry or advertising SDK. Backup is disabled in the manifest and transfer exclusions are configured. Actual device transfer behavior needs device-specific verification.

A basic HTTPS address validator exists for future provider adapters. There is no active request interception, tracker blocking or network statistics collection.

## Build and verify on Windows

Use Android Studio with its bundled JDK, Android SDK Platform 37 and the existing Gradle wrapper. Minimum Android version is 7.0 (API 24). The project targets API 37. The checked-in version catalog and wrapper specify the build versions.

Open `android-app/` in Android Studio or run these commands in PowerShell from the repository root. Adjust the JDK path if Android Studio is installed elsewhere. The environment assignment lasts for this shell only.

```powershell
Set-Location .\android-app
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:compileDebugAndroidTestKotlin --no-daemon "-Dorg.gradle.java.installations.paths=$env:JAVA_HOME" "-Dorg.gradle.java.installations.auto-detect=false" "-Dorg.gradle.java.installations.auto-download=false"
```

The debug APK is `android-app/app/build/outputs/apk/debug/app-debug.apk`. Test and lint reports are under `android-app/app/build/reports/`. Compiling instrumentation tests does not run them.

## Install a debug build

Use an authorized Android test device with USB debugging enabled. From `android-app/` with exactly one authorized device connected, use the SDK Platform Tools.

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices
& $adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

The package is `com.tgknight.privatemusic`. An in-place update requires compatible signing keys. If Android reports a signature conflict, stop and check the key. Uninstalling or clearing storage removes local playlists and preferences. Run connected tests only on a device approved for test APK installation and test cleanup.

## Progress

Phase B.1.7 covers the adaptive interface, rendering efficiency and verification. See [verification and device coverage](android-app/UI-VERIFICATION.md), [navigation](android-app/NAVIGATION.md), [discovery](android-app/DISCOVERY.md) and [artwork](android-app/ARTWORK.md).

Phase C.2 passed physical-device acceptance for persistent favorites and playlist management. Legacy arrays and version 1 playlists migrate on the first actual playlist change. Phase C.3 adds local music import with [atomic catalog storage and recovery](android-app/STORAGE.md). Phase C.3 passed physical acceptance on the Galaxy A03 Core.

## Roadmap

1. **C.4.9a — Persistent playback state.** Verify [paused restoration](android-app/PLAYBACK.md) after process death, force-stop and reboot on the Galaxy A03 Core. After manual acceptance, record the approved C.4 GitHub checkpoint.
2. **C.4.10 — Secure In-App Updater.** Immediately after the checkpoint and before C.5, implement version checks and release notes through GitHub Releases. Verify each APK against the application identity and trusted signer, and require Android installation confirmation. The updater remains mandatory before public release.
3. **C.5 — Background playback.** Add MediaSessionService, notifications and lock-screen controls.
4. **C.6 — Queue and history.** Add advanced queue controls, shuffle, repeat and listening history.
5. **Phase D** covers equalizer controls. **Phase E** covers independent ad and tracker filtering. Recommendations and optional peer synchronization remain planned.

## Independent research

The separate educational research workstream studies Android packaging, application architecture, native libraries and media behavior in authorized environments. PrivateMusic uses original implementation and artwork. Keep proprietary APKs, decompiled code, credentials and private captures outside version control. Provider integrations must respect authorization, entitlements and DRM. This project is independent of Spotify and Apple.
