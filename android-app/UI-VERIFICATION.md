# PrivateMusic UI verification · Phase B.1.7

**22 December 2026 · Debug build · Baseline `90f2307`**

The host checks passed. Physical acceptance and performance comparison remain open. The app still browses preview metadata without playing audio.

## Results

| Check | Baseline | Phase B.1.7 |
|---|---:|---:|
| JVM tests passed | 66 | 71 |
| Lint errors / warnings | 0 / 18 | 0 / 10 |
| Debug APK, bytes | 14,986,889 | 14,986,613 |

Gradle 9.6.0 used Android Studio's bundled JDK 25.0.4.1 with the wrapper and `--rerun-tasks`. The unit test, debug assembly, lint and Android test Kotlin compilation tasks succeeded. All 66 baseline JVM test names were present. No JVM failures, errors or skips. All 28 instrumentation tests compiled, including two new dock tests. None ran on a device. Installation approval and an unlocked screen are required for that run.

Removing unused template colors and the duplicate activity label resolved eight warnings. Nine version notices and one incompatible lifecycle lint registry remain. Lint skipped `UnsafeLifecycleWhenUsage` and `RepeatOnLifecycleWrongUsage`. Gradle packaged the graphics path and DataStore counter native libraries without stripping symbols.

The merged debug manifest keeps backup disabled and requests only the generated app-specific receiver permission. All five original covers were present. No APK entry matched any of the seven local reference image hashes.

## Device evidence and limits

ADB found a Galaxy A03 Core running Android 13 (API 33), 720 × 1600 px, 320 dpi, 60 Hz, font scale 1.0, with the low-RAM flag set. The installed APK hash matched the baseline. The phone remained locked during the benchmark attempt. No APK was installed, no device settings were changed and no data was cleared.

| Baseline observation | Result |
|---|---|
| Existing process frame history | 474 frames, 393 janky (82.91%), 393 missed frame deadlines, 55 missed vsyncs |
| Android gfxinfo frame times | p50 38 ms, p90 65 ms, p95 85 ms, p99 1,450 ms |
| Two background memory snapshots | PSS 85,800 and 90,613 KB, RSS 126,918 and 132,779 KB |

These figures describe earlier, uncontrolled activity on the installed build. Janky frames are not a count of dropped display frames. The snapshots cannot establish a memory trend. Cold and warm launch, isolated scroll and transition timing, dropped frames and updated-build memory are unmeasured. There is no measured speedup or sustained 60 FPS result.

## Changes and coverage

- A shared fade shields the dock gap. The lightweight path avoids live blur. Render layers observe visibility thresholds, release velocity is bounded, and the existing spring remains interruptible.
- Completed artwork cache hits render without launching a decode coroutine. Mosaic lookup stops at four known tracks. Search reuses preview groups, sorting reuses entries and the playlist directory lookup runs on the IO dispatcher.
- Layout policy tests cover 12 compact, landscape, tablet and wider sizes from 280 × 480 to 1600 × 1000 dp at 100%, 150% and 200% text. Insets, 48 dp target budgets, reduced motion, appearance decoding, accent choices, contrast tokens and artwork palette stops have JVM coverage. This is layout logic coverage only.
- Regression checks cover navigation and Back state, preview selection, Queue order, gesture thresholds, search filters, sorting, playlist validation and deletion failure paths. Disk persistence across a process restart and full UI transactions require runtime checks.
- API 24 remains the configured minimum. Runtime checks on API 24, larger screens, hinges, real cutouts, multi-window, TalkBack and keyboard traversal are pending.

## Physical acceptance procedure

1. Use an unlocked, authorized device. Preserve the installed baseline until its controlled measurements are recorded. Compare matching debug builds, refresh rate and appearance. Keep private data out of reports.
2. Collect at least three cold and warm launches using `am start -W`. Record the reported launch state. Separate hot resumes. Sample `dumpsys meminfo` at the same points before and after each run.
3. Reset only the app's gfxinfo counters between scenarios. Repeat vertical and horizontal scrolling, Search typing and 20 player expansion/dismissal cycles, including interruptions and Queue. Capture frame percentiles and missed deadlines. Investigate repeated stalls over 100 ms. Compare against the goal of 95% of frames within deadline.
4. After explicit approval, update in place with matching signatures and run the Android test APK without clearing app data. Verify the dock gap over text and bright artwork. Test all tabs, Create, validation, adding tracks, removal of a disposable test playlist, Back, Queue and selected artwork.
5. Check all themes and accents, rotation, resizing, large fonts, TalkBack, reduced motion and a process restart. Expect playlists and preferences to persist. Favorites and preview selection are session state. Change device-wide settings only with permission and restore them afterward.

The procedure above records the earlier UI milestone. Phase C.2 supersedes its session-only favorites expectation.

## Phase C.2 device acceptance

Pending explicit approval. Preserve the installed app and user data. Stop on a signing conflict.

1. Update in place. Check playlist IDs through the isolated tests, then verify existing playlist names, order, selected theme and accent in the app.
2. Run the isolated `PlaylistStorageDeviceTest` and `LibraryManagementDeviceTest` classes. Keep corruption fixtures in the temporary cache directory.
3. Toggle a favorite from Home, Search, Player, Queue and a playlist. Check the Library, sort order and expanded sidebar where available. Restart and verify additions and removals.
4. Use a disposable playlist to check invalid names, description limits, editing, search, single removal and duplicate prevention. Confirm playlist changes leave favorites intact.
5. Reorder with a long press and drag, including edge scrolling. Cancel first, then repeat with the arrow buttons and Save. Rotate during editing. Reopen after process restart to check saved order.
6. Check light and dark appearances, large text, screen reader labels and short landscape windows. Verify that loading or blocked storage is distinguishable from an empty collection.
