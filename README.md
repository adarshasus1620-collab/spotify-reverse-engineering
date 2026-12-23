<img src="documentation/branding/privatemusic-logo.png" width="112" height="112" alt="PrivateMusic logo">

# PrivateMusic

PrivateMusic is a local-first Android music app in development. The current build lets you explore five bundled preview tracks, search their metadata, manage playlists and try the adaptive player interface. **This build has no audio playback.** It does not connect to Spotify or any other music service.

## What works today

- Home organizes the preview catalog by artist and album. Search filters songs, albums, artists and local playlists.
- Your Library supports sorting, lists and grids. Create opens a validated playlist dialog. You can edit names and descriptions, add or remove individual tracks, reorder them by dragging or using arrows, and confirm playlist deletion. Favorites persist independently.
- The floating mini-player, Now Playing and Queue share the selected preview. Tap or drag to expand, swipe down to dismiss, or use the buttons. Transport, seeking and volume are unavailable. Queue selection changes the displayed track.
- Settings supports Light, Dark and System appearance with five accent choices. The Privacy dashboard explains local storage and current limitations.
- Compact windows use a five-item floating dock. Wider layouts can show a sidebar, playlist details, Privacy or Queue alongside the main pane. Layout decisions use the current window, insets and text scale. Glass rendering has a lighter path for constrained hardware.

## Implementation and privacy

The app uses Kotlin, Jetpack Compose and Material 3 in a single Android activity. An Android ViewModel exposes StateFlow for navigation and UI state. Repositories provide separate app-private JSON documents for playlists and favorites and Preferences DataStore for appearance. Artwork uses a size-aware, bounded memory cache.

| Data | Lifetime |
|---|---|
| Playlists and track IDs | Versioned app-private `playlists.json` with a previous snapshot |
| Theme and accent | Preferences DataStore |
| Favorites | Versioned app-private `favorites.json` with track IDs and dates added |
| Current preview | Session memory |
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

Phase C.2 extends [atomic storage and recovery](android-app/STORAGE.md) with persistent favorites and playlist editing. Legacy arrays and version 1 playlists migrate on the first actual playlist change. Device acceptance for C.2 remains pending. Phase C.3 will cover authorized local music discovery. Media3 is planned for C.4. Listening history, offline support, recommendations, privacy filtering and optional peer synchronization remain future work.

A secure in-app updater is required before public release. It must check versions and release notes through GitHub Releases, verify signed APKs against the application identity and trusted signer, and require Android installation confirmation. This feature is planned.

## Independent research

The separate educational research workstream studies Android packaging, application architecture, native libraries and media behavior in authorized environments. PrivateMusic uses original implementation and artwork. Keep proprietary APKs, decompiled code, credentials and private captures outside version control. Provider integrations must respect authorization, entitlements and DRM. This project is independent of Spotify and Apple.
