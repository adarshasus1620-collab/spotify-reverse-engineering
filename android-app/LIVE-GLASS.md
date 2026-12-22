# PrivateMusic live glass · Phase B.1.7b

This is the current dock design. [GLASS-RENDERING.md](GLASS-RENDERING.md) and [UI-VERIFICATION.md](UI-VERIFICATION.md) describe the previous builds.

## Drawing order

1. The scaffold body records its Compose display list once per body redraw. The bottom slot, snackbar, gap mask and lens controls remain outside the recorded body.
2. The two lens bounds in root pixels define one crop with a 10 dp margin. Only the mini-player contributes in sidebar mode. A reduced offscreen layer draws the translated, scaled body over the theme background. There is no screenshot, bitmap readback, network request or disk cache of the scene.
3. Android 12 and newer use a localized clamped RenderEffect blur. Android 13 and newer attempt a single AGSL program for both rounded surfaces, with one displaced sample per output pixel. Unsupported shader construction or binding retains the blur and switches to magnified edge bands. Android 12 uses those bands directly. API 24–30 and blur creation failures use a nine-tap mean of the small source and the bands.
4. Each lens draws its own aligned part of the same processed strip. An undercoat protects against unfiltered text. A Darken or Lighten blend limits extreme colors behind controls. Only the gap and its immediate edges get the separate fade. Artwork adds a small mini-player accent. Only Advanced mode adds an optional 3.5% artwork texture. Player controls use the shared rim and translucent fills over their existing artwork gradient.
5. The separate controls retain their semantics, pointer shields, five actions and motion settings. The light follows the selection or drag at up to 30 or 60 updates per second. Reduced motion uses a fixed light. The live scene follows source invalidation, with no periodic screen capture.

## Budgets and diagnostics

The normal linear divisor is four. The long edge is capped at 512 pixels. The area limit is 32,768 pixels on a constrained budget and 98,304 otherwise. That corresponds to at most 128 or 384 KiB for **one** 4-byte-per-pixel texture. GPU intermediates, compatibility tap buffers, driver storage, display lists and the rest of the app cost additional memory.

Low-RAM classification retains live sampling on a hardware canvas. A missing hardware canvas, unmeasured window or strip recording failure selects the static safety material. Diagnostics use the debuggable app flag and log configuration changes locally under `PrivateMusicGlass`. Inspect the effective texture and crop sizes, eligibility, selected effects, budget and fallback reason. A configured shader still requires a pixel test on hardware.

Automatic mode counts app-window frame durations locally. First draws and invalid samples are ignored. At least 40 frames over 25 ms in a block of 120 reduce detail to a sixth, then an eighth on a second slow block. The first reduction uses edge bands, the second drops displacement and moving light. Quality never oscillates back up within the same scaffold. No frame history is persisted. This coarse window-wide signal cannot attribute stalls to a specific component.

## Physical comparison protocol

Installation and instrumentation require explicit permission. Preserve existing app data. Record the installed Phase B.1.7a baseline before replacing it. Do not treat a historical process counter as a comparison run.

Use the same device, orientation, theme, brightness, artwork, scroll distance and thermal conditions. On a fresh debug activity launch, the optional string extra `glassTrial` selects a fixed workload. Release builds ignore this extra.

| Mode | Workload |
|---|---|
| `QUARTER` | Reduced source without blur or displacement, for measurement only |
| `BLUR` | Same source plus diffusion |
| `LENS` | Same source plus diffusion and the supported lens |
| `HALF` | Half resolution requested only after sufficient measured headroom. Record actual dimensions because the cap still applies |
| `AUTO` | Production policy with adaptive reductions |

For each mode, record at least three cold and warm starts and three identical scroll and player-transition runs. Collect at least 300 frames per workload, isolate startup, and report the number of frames, p50/p90/p95/p99, jank, missed deadlines and before/after PSS. Compare the number of submitted frames during a stationary 30-second idle period. Keep instrumentation separate from performance runs. Check the Android tests for changing colors, alignment of both lenses, exclusion of overlays, shader binding, gap masking and disabled controls. Inspect light and dark scenes, large text, all accents, rotation, split windows, sidebar and reduced motion. Require user visual acceptance on the A03 Core.

## Host verification · 22 December 2026

Android Studio JDK 25.0.4.1 and the Gradle wrapper ran the four debug tasks with `--rerun-tasks`. All 85 JVM tests passed with zero skips, errors or failures. The 78 baseline cases remain covered, including a renamed policy test that now requires low-RAM sampling. Seven new policy tests cover compatibility, crop bounds, memory, fallbacks, slow-frame adaptation, motion and comparison modes. Debug assembly and compilation of 33 Android tests succeeded. Lint found zero errors and the ten previous warnings. The debug APK measured 15,052,149 bytes.

ADB reported no connected device or emulator during implementation. Installation and instrumentation approval was also pending. No Android tests ran, no device settings changed and no updated-build benchmarks are available. Shader execution, image quality and universal compatibility remain unverified.
