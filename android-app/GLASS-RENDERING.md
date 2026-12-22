# PrivateMusic glass rendering · Phase B.1.7a

This updates the rendering description in [NAVIGATION.md](NAVIGATION.md). The five actions, measured clearance, independent content fade and input shields are unchanged. No device settings, permissions or persistent state are required by the renderer.

## What reaches each surface

| Path | Eligibility | Image source |
|---|---|---|
| Lightweight | API 24–30 or constrained rendering budget | A mesh warps a small version of the selected local artwork. The dock does not record, sample or blur the scrolling page. |
| Standard | API 31+ with hardware acceleration and sufficient memory | The scaffold records its body in a Compose graphics layer. Two aligned local regions can show the moving page through a 13 dp blur. The mini-player remains available on its own in sidebar mode. |
| Advanced | Standard eligible, API 33+, runtime heap at least 384 MiB and at most 3.5 million window pixels | An original AGSL shader remaps the blurred image near rounded edges and varies the reflection with local brightness. |

The theme excludes low-RAM devices, small memory classes and oversized windows with limited memory. The dock also rejects an unknown window size or a runtime heap at or below 192 MiB. These budgets are conservative heuristics. Shader creation or binding failure leaves standard diffusion active. Failure to create the blur skips page sampling.

The source excludes the dock and its controls. An opaque plane under the processed image keeps the original text out. A variable wash transmits more light at the rim than behind the labels. The artwork contribution is shared by both surfaces. A 96 × 36 texture occupies about 13.5 KiB in ARGB8888, excluding overhead. The 16 × 8 mesh and brushes are cached by drawing size. There is no screenshot capture.

Circular controls share a directional rim and inset reflection over their existing background. Only the dock samples the page. The player’s existing blurred cover remains decorative. The glints, mesh and spring deformation approximate optical behavior. Tab movement uses leading and trailing springs, with bounded travel that excludes Create. Reduced motion uses the target immediately and removes press and drag light travel.

## Physical acceptance

1. Scroll dense text and bright covers behind both surfaces in both appearances. Check the gap, rounded corners, contrast, last row and blocked taps on disabled Play.
2. Change tracks, switch tabs quickly in both directions, open Create and cancel. Verify artwork tint, selection, reversible expansion and dismissal. Check idle stillness.
3. Check large text, TalkBack, reduced motion, landscape, keyboard and multi-window. On API 31+ confirm that a changing page changes the sampled surface. On advanced hardware check curved edge displacement and shader binding.
4. With installation approval, compare identical scroll and player gesture runs on each build. Record launch state, frame percentiles, missed deadlines and PSS. Keep background process snapshots separate from controlled trials.

## Verification on 22 December 2026

The Android Studio JDK 25.0.4.1 and Gradle wrapper ran the four debug tasks with `--rerun-tasks`. All 78 JVM tests passed, including the 71 prior tests. Lint returned zero errors and the existing ten warnings. The 31 instrumentation tests compiled. None ran. AGSL is compiled by Android at runtime, so shader compilation and pixel output still require device verification. The debug APK is 15,019,381 bytes.

The connected Galaxy A03 Core reported API 33, low-RAM mode and a 128 MiB heap, which selects Lightweight under the new policy. The installed Phase B.1.7 process recorded 1,860 historical frames, 1,036 janky frames, 162 missed vsyncs and 29/57/150/1,350 ms frame times at p50/p90/p95/p99. Two background snapshots showed PSS of 92,536 and 99,050 KB. These uncontrolled observations apply only to the previous build. The device was locked or asleep and installation was not approved. No new-build performance or visual acceptance result is available.
