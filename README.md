# OpenCam UI

> **OpenCam UI is a placeholder name.** The final app name and application ID will be chosen before release.

OpenCam UI is an independent, GPLv3 Android camera app forked from [Open Camera](https://opencamera.sourceforge.io/). It keeps Open Camera's camera engine and advanced feature set while replacing the camera-facing experience with a simpler, modern interface.

Two capabilities are the focus of the fork:

- **Shutter priority:** choose a manual shutter speed while ISO stays automatic.
- **Explicit capture format:** choose `JPG`, `RAW` (DNG only), or `JPG + RAW` on the camera screen.

## Project status

Early development. The app builds with the placeholder identity. The camera screen is now rendered with **Jetpack Compose** over the real Open Camera preview; the upstream Open Camera controls stay underneath as the engine/UI fallback, hidden by the Compose layer.

- **Top bar (all controls 40 dp tall):** live **flash** icon button (icon only, no text label), `PHOTO / VIDEO` mode switch with the capture-format pill beside it in Photo mode, **More** (Compose quick-options sheet: photo-mode grid + help, resolution, white balance, timer, focus, repeat, grid, auto-level, and **All settings…**), and **Settings** (opens a Compose settings hub: **Photo**, **Video**, **Camera controls** including the nested Bluetooth remote control screen, **Preview**, **On-screen GUI**, **Location**, **Processing**, **Settings manager**, **Open source licences** and **About & misc** are all Compose-native; Back from a category returns to the hub, Back again returns to the camera). The hub has a **search bar** at the top that searches every settings screen plus the main-screen More options; results show breadcrumbs such as `Settings › Camera controls` or `Main screen › More options` so it is clear which menu contains each setting, and tapping a result opens that category/More sheet, scrolls to the matching setting and highlights it. Tapping the empty/focused search bar shows recent searches (persisted across launches, with a clear-history action).
- **Quick lenses:** a `0.6x · 1x · 3x` row above the other controls when a rear camera is active. Labels come from each lens's field of view, and **Edit** opens a sheet to assign which physical rear lenses appear (widest to narrowest, at least one kept). The highlighted lens follows pinch-zoom automatic lens changes, and choosing a lens zooms the logical camera (keeping pinch-to-zoom available) when its zoom range can reach that lens, falling back to the physical camera only when it cannot.
- **Capture format:** a pill next to the `PHOTO / VIDEO` switch (`JPG ›`, `RAW ›`, `JPG+RAW ›`) visible in Photo mode. Tap to cycle the three formats; hold to open a dialog with the three options. It stays visible while lenses reconfigure.
- **More:** a transparent quick-options sheet with a compact two-column photo-mode grid (short labels), an inline **?** help button that opens a sheet explaining what each photo mode does, Resolution in Photo mode and **Video resolution** in Video mode, White balance, Timer, Repeat, Focus, NR sub-mode when using Noise Reduction, Grid, 40 dp Auto-level row, and **All settings…**. Tapping the value of any arrow-controlled option (in More, the Compose settings screens, or the Preview ghost-image opacity) opens a full list of available values so a value can be chosen directly instead of cycling; the arrow buttons still step one at a time.
- **Exposure:** always-visible shutter-speed and ISO sliders directly over the viewfinder (no panel background), each with step ticks and shutter-speed/ISO milestone labels under the track, a compact **AUTO** button next to each slider, and no explanatory copy. Value labels read `S Auto`, `1/60s`, `ISO Auto`, `ISO 400`, etc.; warnings appear only when a range limit is hit. Four programs still work: Auto/Auto native AE, manual shutter + auto ISO (shutter priority), auto shutter + manual ISO (ISO priority), and full manual. A compact HUD pill honours the existing Settings toggles for time, free storage, battery, and multi-camera ID.
- **Capture bar:** gallery thumbnail, shutter (photo / video record / stop), and camera switch. Saved-media thumbnails animate into the bottom-left gallery button. With Pause preview enabled, Compose trash/share actions appear over the paused image. Viewfinder gestures (tap to focus, pinch zoom) stay on the real preview under the overlay.

Advanced features remain reachable through **More** and **Settings**. Every settings category in the Compose hub is now a Compose-native screen; the legacy hub-launch fragment host has been removed.

- [x] Fork imported with full upstream history
- [x] Upstream remote and project remote configured
- [x] Baseline debug build and unit tests pass locally
- [x] Initial Motorola Edge 50 Pro Camera2 capability survey recorded
- [x] Baseline launch, rear preview, front preview, and camera switching verified on the Edge 50 Pro
- [x] Pure shutter-priority ISO controller and unit tests
- [x] Preview luma metering and shutter-priority loop wired into the Camera2 engine
- [x] Shutter-priority baseline, EV transitions, capture freeze/resume, and saved EXIF validated on the Edge 50 Pro
- [x] Camera2 enabled by default in the fork
- [x] Rear lens catalog, field-of-view labels, assignable quick-lens preferences, and selection API
- [x] On-device quick-lens switching verified for physical lenses 2, 3, and 5 (0.6x, 1x, 3x)
- [x] Always-visible Compose shutter and ISO sliders with compact AUTO buttons; legacy Exposure pill/sheet retired on the camera screen
- [x] Engine support for shutter priority (auto ISO), ISO priority (auto shutter), and full manual exposure, with persisted selections
- [x] On-device validation of the slider UI, shutter priority, ISO priority, full manual, Auto toggles, and preference migration on the Edge 50 Pro
- [x] Visible JPG / RAW / JPG+RAW selector; JPG-only, DNG-only, and paired JPG+DNG captures verified on the Edge 50 Pro
- [x] Visible rear quick-lens row (`0.6x · 1x · 3x` + `Edit`) with assignment sheet, active-lens fallback, restart persistence, and live exposure-loop compatibility
- [x] Modern Compose camera screen with flash, photo/video mode, shutter, gallery, camera switch, quick lenses, capture format, always-visible exposure sliders, and reachable advanced options
- [x] Compose settings hub and Compose-native category screens (all hub categories are Compose-native, including Photo, Video, Camera controls and the nested Bluetooth remote control screen; every category returns to the hub, Back again returns to the camera)
- [x] UI follow-ups on `feat/ui-followups`: back-to-hub settings navigation, icon-only flash button, background-free exposure sliders with step ticks and milestone labels, Camera resolution and White balance steppers in More (2026-12-29: 128 unit tests pass, Compose 4/4, full suite 11/11 on Edge 50 Pro; resolution/WB stepper actions and visual appearance still need manual review)
- [x] Pinch-zoom lens sync on `fix/pinch-lens-sync`: quick-lens highlight follows zoom-driven automatic lens changes, and manual lens selection zooms the logical camera so pinch-to-zoom stays enabled (2026-12-29: 133 unit tests pass, Compose 4/4, full suite 11/11 on Edge 50 Pro; logical zoom reaches 0.63x/1x/2.73x for all three lenses)
- [x] Compose-native Processing settings screen on `feat/compose-processing-settings` (stacked on the pinch branch): hub open/Back verified on device 2026-12-29; changing each option still needs manual review
- [x] Compose-native On-screen GUI settings screen on `feat/compose-gui-settings`: 2026-12-29 device pass verified hub open/Back and `preference_show_whats_new` toggle round-trip (133 unit tests, Compose 4/4, full suite 11/11); other toggles/choices and visual layout still need manual review
- [x] Follow-up fixes on `fix/back-grid-resolution`: legacy Full settings list Back now pops to the settings hub on all API levels (single Back), More photo modes back to a compact two-column grid with a **?** help sheet explaining every mode, and the Resolution row label no longer clips (2026-12-29: 133 unit tests, Compose 4/4, full suite 11/11 on Edge 50 Pro)
- [x] Compose-native Preview settings category on `feat/compose-preview-settings`: hub open/Back and presence of ghost-alpha stepper + indicator toggle verified on device 2026-12-29 (133 unit tests, Compose 4/4, full suite 11/11); option changes/visuals still need manual review
- [x] Compose-native Location settings category on `feat/compose-location-settings`: hub open/Back and toggle presence verified on device 2026-12-29 (133 unit tests, Compose 4/4, full suite 11/11); actual geotagging permission/GPS flow still needs manual review
- [x] Compose-native Settings manager, Open source licences and About & misc screens on `feat/compose-misc-settings`: hub open/Back and action-row presence verified on device 2026-12-29 (133 unit tests, Compose 4/4, full suite 11/11); dialogs/actions still need manual review
- [x] Compose-native Photo, Video and Camera controls (+ nested Bluetooth remote control) screens on `feat/compose-remaining-settings`: hub open/Back, nested remote Back to Camera controls, and representative rows verified on device 2026-12-29 (133 unit tests, Compose 4/4, full suite 11/11; media baseline 277 restored, stay-awake 0); individual setting changes, dialogs, folder chooser, level calibration and remote device scanner still need manual review
- [x] Video resolution in the main-screen More sheet (Video mode) and direct value-list pickers for every arrow-stepper option on `feat/video-resolution-value-picker`: 2026-12-29 local 133 unit tests pass, Compose 4/4, full fork suite 11/11 on Edge 50 Pro; media baseline 278 restored, device prefs restored, stay-awake 0; actual video-quality reconfiguration and picker visuals still need manual review
- [x] Settings hub search bar with breadcrumbed results across all Compose settings screens and main-screen More options on `feat/settings-search-breadcrumbs`: 2026-12-29 local 133 unit tests pass, Compose 4/4, full fork suite 11/11 on Edge 50 Pro; verified searching "shutter sound" (breadcrumb `Settings › Camera controls`, opens Camera controls) and "grid" (distinct `Settings › Preview › GUIDES, HUD AND OVERLAYS` and `Main screen › More options` results); clear restores categories; media baseline 278 restored, device prefs restored, stay-awake 0; visual layout/keyboard/long-result-list manual review still pending
- [x] Settings search history + jump-to-section on `feat/settings-search-history-jump`: tapping the search bar shows recent searches (persisted, with clear history); tapping a result (e.g. "Show a histogram") opens the category and scrolls/highlights that setting section instead of the top. 2026-12-29/30 local 133 unit tests pass, Compose 4/4, full fork suite 11/11 on Edge 50 Pro; search history cleared, media baseline 278 restored, device prefs/stay-awake restored; visual highlight/scroll behavior manual review pending.
- [x] Fix choice-card label overlap on `fix/settings-choice-label-overlap`: `PreviewChoiceCard` is now a single vertical Column (title above option card) so the target-wrapper Box cannot stack them; regression assertion checks title bottom <= option top; 2026-12-30 local 133 unit tests, Compose 4/4, full fork suite 11/11 on Edge 50 Pro; media baseline 278 restored, device prefs/stay-awake/rotation restored.
- [x] Customizable quick-controls strip on `feat/quick-controls-strip`: collapsible/expandable horizontal chip strip below the top bar with default shortcuts Histogram (feature off by default), Grid, Timer, Auto-level and Focus peaking (capability-gated), plus opt-in Zebra and Location; one-tap toggles apply live, Timer opens its value picker, Grid long-press opens its style picker; customization lives in Settings › On-screen GUI › Quick controls and is searchable; 2026-12-30 local 133 unit tests pass, Compose 5/5, full fork suite 12/12 on Edge 50 Pro; media baseline 278 restored, device prefs/search history/stay-awake/rotation restored; visual/chip styling manual review pending.
- [x] Visual redesign on `feat/design-system-redesign`: ported the Darkroom instrument design system from the design handoff — new palette tokens (`#0B0C0F` graphite, `#FFB547` safelight amber, `#6FD3E3` manual cyan, `#FF5D5D` record red, `#78D6A5` ready green), Space Grotesk display font + mono numeric values, restyled main camera screen (finder overlay utility bar/HUD/readout + bottom control deck with quick-controls rail, format/lens row, exposure dock, video summary, capture row), sheets, picker sheets, pause overlay, settings hub/search/history and shared settings rows/cards/switches/headers, with a compact landscape side-panel fallback; 2026-12-30 local 133 unit tests pass, Compose 5/5, full fork suite 12/12 on Edge 50 Pro; new capture deleted/rescanned, media baseline 279 (includes pre-existing `IMG_20261230_133331.dng`), device prefs/rotation/stay-awake restored; visual/manual review of the redesign and landscape layout pending.
- [x] Fix obstructed viewfinder on `fix/viewfinder-overlay-transparency`: the redesigned finder container painted opaque graphite/scene backgrounds over the real Preview; removed those fills so the root layout and finder overlay stay transparent while only the bottom control deck and sheets paint surfaces. 2026-12-30 local 133 unit tests pass, Compose 5/5 on Edge 50 Pro, live screenshot confirmed non-uniform preview pixels visible above the deck; media baseline 279 unchanged, device state restored.
- [x] Transparent control overlay over full viewfinder on `fix/transparent-control-overlay`: portrait camera screen now overlays the control deck directly on the full-height live preview with no opaque deck panel; lens/format/exposure/quick-control/capture surfaces use translucent glass, bare exposure/video labels get text shadows, finder readout moved top-left, and compact landscape keeps the scrollable side panel. 2026-12-31 local 133 unit tests pass, Compose 5/5 and full fork suite 12/12 on Edge 50 Pro over Tailscale; screenshot confirmed preview pixels visible behind the deck area (mean 99.4, std 38.9, 0% flat background); new capture deleted/rescanned, media baseline 279 restored, device state restored.
- [x] Compact viewfinder controls from updated design on `feat/compact-viewfinder-controls`: format chip moved into the top row beside flash, added eye toggle to hide/restore secondary controls (quick controls, lens row, exposure/video summary), smaller controls (38 dp top pills/mode switch, 32 dp quick chips, 30 dp lens buttons, inline 32 dp shutter/ISO rows with 26 dp AUTO buttons and mini sliders, 56 dp shutter, 42 dp gallery/switch buttons, compact video summary), translucent gradient deck (minimal gradient when controls hidden) and top-left readout at 88 dp. 2026-12-31 local 133 unit tests pass, Compose suite 5/5 on Edge 50 Pro (includes new eye-toggle assertions); full fork suite 10/12 in this run with `ShutterPriorityInstrumentedTest.shutterPriorityConvergesAndRespondsToEv` failing due to unstable scene luma (see handoff); device cleanup restored media baseline 287 and prefs.
- [x] Per-lens RAW capture routing on `feat/raw-per-lens-capture`: with RAW or JPG+RAW selected, quick lenses 0.6x/3x now open their physical cameras so the DNG comes from that lens's own RAW sensor (1x stays on logical/main camera); JPG keeps logical-camera zoom and pinch-to-zoom; format changes reconcile the lens automatically (`prepareLensForCaptureFormat`), falling back to logical zoom when a physical lens lacks RAW or the photo mode disallows RAW. 2026-12-31 local 138 unit tests pass, new `RawLensRoutingInstrumentedTest` + Compose 5/5 + full fork suite 13/13 on Edge 50 Pro over Tailscale; real RAW captures verified ultra-wide DNG 4208x3120 (2.13 mm), main DNG 4096x3072 (5.89 mm), telephoto DNG 3648x2736 (7.06 mm); test captures deleted/rescanned, media baseline 289 restored, exact prefs snapshot restored, device state restored.
- [x] Landscape Preview on `feat/landscape-preview`: ported the updated design's landscape layout - full-bleed preview behind a movable translucent side rail (Mode switch, Flash/Format/Controls/More/Settings/Control rail tiles, two-column collapsible quick-controls grid), capture cluster anchored beside the rail, main overlay with top HUD/readout and bottom translucent gradient adjusting lens/exposure/video summary, minimal 132 dp rail and centered capture when secondary controls are hidden, and persisted `ocui_landscape_rail_left` side choice. 2026-12-31 local 138 unit tests pass; portrait Compose suite 5/5, landscape `LandscapeCameraScreenInstrumentedTest` 1/1 (on a 2712x1220 landscape display override), portrait full fork suite 12/13 with only the known lighting-sensitive `ShutterPriorityInstrumentedTest.shutterPriorityConvergesAndRespondsToEv` flake; landscape screenshot confirmed preview variance in main; new captures deleted/rescanned, media baseline 289 restored, exact prefs snapshot restored, device state restored.

See [docs/architecture.md](docs/architecture.md), [docs/compose-camera-screen.md](docs/compose-camera-screen.md), [docs/exposure-engine.md](docs/exposure-engine.md), [docs/capture-formats.md](docs/capture-formats.md), and [docs/lens-selection.md](docs/lens-selection.md) for the technical plan and current status.

## Upstream base

- Project: Open Camera `v1.57.1`
- Upstream repository: <https://git.code.sf.net/p/opencamera/code>
- Base commit: `f8e19e4ec2e4069c3802c44fbaf2960872101e98`
- Imported: 2026-12-28

The remote named `upstream` points at the SourceForge repository. The fork's own code lives on `main` and feature branches under `origin`.

## Build

Requirements:

- JDK 17
- Android SDK with platform `android-37.1` and a compatible build-tools package
- Device/emulator running Android 7.0+ (API 24; required by the Compose Material3 UI)

On Windows:

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

On Linux/macOS:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Install it on a connected device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.example.opencameraui/net.sourceforge.opencamera.MainActivity
```

The installable ID is currently the placeholder `com.example.opencameraui`. It is intentionally different from `net.sourceforge.opencamera`, so a development build can be installed alongside an existing Open Camera installation.

## Repository layout

| Path | Purpose |
| --- | --- |
| `app/src/main/java/net/sourceforge/opencamera/` | Upstream camera engine, UI host, and supporting code |
| `app/src/main/java/net/sourceforge/opencamera/cameracontroller/` | Camera1/Camera2 controllers and `Camera2Settings` |
| `app/src/main/java/net/sourceforge/opencamera/preview/` | `Preview`, `ApplicationInterface`, and preview helpers |
| `app/src/main/java/com/example/opencameraui/ui/compose/` | Modern Compose camera screen, state bridge, theme, and host |
| `docs/` | Fork architecture, feature design, and device test records |
| `.github/workflows/` | Build and unit-test CI |

New Kotlin/Compose UI code and other fork-only code will live outside the upstream Java packages where practical. Engine changes will stay small and close to the upstream code they extend.

## Development workflow

- Keep `main` buildable.
- Work on short-lived branches such as `feat/shutter-priority`, `feat/capture-formats`, `feat/quick-lens-ui`, `feat/compose-camera-screen`, or `docs/device-report`.
- Run `testDebugUnitTest` and `assembleDebug` before pushing.
- Pull upstream changes with `git fetch upstream` and merge `upstream/master` deliberately; do not rewrite published history on `main`.
- Physical camera tests use the Motorola Edge 50 Pro running Android 14. Record results in [docs/testing/edge-50-pro.md](docs/testing/edge-50-pro.md).

## Licence

OpenCam UI is licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

Open Camera is Copyright Mark Harman and Open Camera contributors. OpenCam UI is a modified version and is not affiliated with or endorsed by the Open Camera project. The Open Camera name and original artwork are not used as the fork's final branding.
