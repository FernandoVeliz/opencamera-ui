# Architecture

## Goals

1. Retain Open Camera's mature Camera2 implementation and advanced features.
2. Present a camera-first, modern UI with a small number of primary controls.
3. Add two engine capabilities that upstream does not provide:
   - auto ISO with a fixed, user-selected shutter speed;
   - independent selection of JPG, DNG-only, or JPG + DNG output.
4. Keep merges from upstream practical.

## Non-goals for the first milestone

- Rewriting the camera pipeline or image processors.
- Replacing the gallery with a built-in gallery.
- Supporting iOS.
- Removing advanced settings.

## Current baseline

The repository starts from upstream Open Camera `v1.57.1`. The important existing pieces are:

| Component | Role |
| --- | --- |
| `MainActivity` | Launcher activity, camera lifecycle, permissions, settings, and wiring for the legacy UI |
| `Preview` | Camera session setup, preview, focus/zoom gestures, capture orchestration, timers, and many feature calculations |
| `ApplicationInterface` / `MyApplicationInterface` | Contract between `Preview` and the application for saving images, settings, and UI callbacks |
| `CameraController` / `CameraController2` | Camera abstraction; Camera2 implementation owns capture requests, repeating preview requests, RAW/JPEG targets, and capture callbacks |
| `Camera2Settings` | Writes shared settings into preview and still `CaptureRequest.Builder` instances |
| `ImageSaver` | Persists captured JPEG/RAW data and registers results with MediaStore where applicable |
| Legacy preference screens | Dense settings UI exposing the full Open Camera feature set |

Two baseline facts drive the feature design:

- In `Camera2Settings.setAEMode()`, the manual-ISO flag (`has_iso`) switches the request to `CONTROL_AE_MODE_OFF` and sends **both** `SENSOR_SENSITIVITY` and `SENSOR_EXPOSURE_TIME`. There is no partial-manual mode.
- In `CameraController2.takePicture()`, a JPEG `ImageReader` surface is always attached to the still request. RAW adds a second DNG surface; it is not currently possible to request DNG without JPEG.

## Target structure

The camera engine stays in its upstream packages. The fork adds a UI/state layer around it, then makes targeted engine changes.

```text
                      +-----------------------------------------+
                      | MainActivity (Java, existing host)      |
                      | lifecycle, permissions, engine wiring   |
                      +-------------------+---------------------+
                                          |
             +----------------------------+----------------------------+
             |                                                         |
   +---------v----------+                                  +-----------v-----------+
   | Preview (existing) |                                  | ComposeView (new)     |
   | preview, gestures, |<---- CameraUiBridge / state ---->| camera controls,      |
   | capture flow       |      + intents                   | exposure & format     |
   +---------+----------+                                  | sheets, settings     |
             |                                             +-----------------------+
   +---------v----------+
   | CameraController2  |----> Camera2 / Camera HAL
   | + Camera2Settings  |
   +---------+----------+
             |
   +---------v----------+
   | MyApplicationInterface / ImageSaver ----> MediaStore / files
   +--------------------+
```

### UI layer

- New code lives under fork-owned packages `com.example.opencameraui.*`, separate from the upstream Java packages.
- Jetpack Compose renders the camera controls as an overlay; the existing `Preview` view stays underneath.
- `CameraScreenBridge` polls `Preview`, `MainActivity`, and the three fork controllers into an immutable `CameraScreenState` (`CameraScreenState.kt`); user intents call existing public `MainActivity` / `Preview` / controller methods. Compose does not call camera-controller internals directly.
- `MainActivity` remains the lifecycle and permissions host. Legacy controls remain in the XML hierarchy under an opaque cover (they still drive upstream `MainUI`/`OnScreenIcons` visibility logic and back the fork controls as controllers), while the Compose view is on top of the preview.
- Every category in the Compose settings hub is now a Compose-native screen: **Photo** (`PhotoSettingsScreen`), **Video** (`VideoSettingsScreen`), **Camera controls** (`ControlsSettingsScreen`) with the nested **Bluetooth remote control** subscreen (`RemoteControlSettingsScreen`), **Preview** (`PreviewSettingsScreen`), **On-screen GUI** (`GuiSettingsScreen`), **Location** (`LocationSettingsScreen`), **Processing** (`ProcessingSettingsScreen`), **Settings manager** (`SettingsManagerScreen`), **Licences** (`LicencesScreen`) and **About & misc** (`MiscSettingsScreen`, replacing the legacy root list). The hub also has a top **search bar** (`settings_search`) that filters a client-side index of every setting in these screens plus the main-screen More options; each result row shows a breadcrumb (`Settings › Category › Section` or `Main screen › More options`) and opens the matching screen/More sheet, scrolling to and highlighting the matching row (`BringIntoViewRequester` + accent border). Choice cards (`PreviewChoiceCard`) use a single vertical Column root (title above the option card) so target-wrapper layouts never stack titles behind options. Previously used queries are persisted in SharedPreferences (`ocui_settings_search_history`, max 10) and shown as recent searches when the focused field is empty. The former hub fragment host `PreferenceSubHostFragment` and `MainActivity.openSettingsSubScreen()` have been removed. Legacy `PreferenceSub*` fragments/XML and `MyPreferenceFragment` remain in place only for upstream-compatible legacy entry points (`MainActivity.openSettings()`); they are not opened from the Compose hub. Details: [compose-camera-screen.md](compose-camera-screen.md).
- New Compose code is introduced incrementally so the app stays installable and usable at every step.

### Engine changes (planned)

| Area | Change |
| --- | --- |
| Exposure state | Independent shutter/ISO modes: `ExposureMode` = `AUTO`, `SHUTTER_PRIORITY`, `ISO_PRIORITY`, `MANUAL` |
| Request building | `AE_MODE_OFF` with fixed/loop-controlled exposure time and ISO; calls existing `Camera2Settings` manual path |
| Metering | Reuse the existing downscaled preview-bitmap path in `Preview` to feed luma samples to the ISO or shutter controller; no extra Camera2 output stream |
| Capture | Freeze the loop-controlled value at capture; use the manual request template for manual/loop stills; resume afterwards |
| Format state | `CaptureFormat` = `JPG`, `RAW`, `JPG_RAW`, mapped onto upstream `preference_raw` values (`raw_no`, `raw_only`, `raw_yes`) |
| Saving | Reuse upstream `ImageSaver`: RAW-only captures a lower-quality JPEG internally for thumbnail/preview but saves only the DNG; JPG+RAW uses a shared basename; raw-only preference is ignored on lenses/modes without RAW |
| Capabilities | Probe `supportsRaw()` / `isRawAllowed(photoMode)` and per-lens ranges; gate formats and exposure modes in the visible controls |

Detailed shutter-priority design: [exposure-engine.md](exposure-engine.md).

### Implementation snapshot

- `Preview` owns the active shutter-priority state, baseline capture, metering path, ISO cooldown, and freeze/resume hooks around still capture. The pure controller and luma meter live under `com.example.opencameraui.exposure`.
- `CameraController2` itself did not need a new capture API yet: `setExposureTime()` followed by `setManualISO()` and per-step `setISO()` already produce the required `AE_MODE_OFF` requests. The fork's change is who decides ISO and when.
- Rear quick-lens support is implemented as `BackLensCatalog`, `QuickLensResolver`, `QuickLensPreferences`, and `MainActivity` methods under `com.example.opencameraui.lens`. See [lens-selection.md](lens-selection.md).
- The fork defaults to Camera2 via `PreferenceKeys.CameraAPIPreferenceDefault`.
- Capture formats are implemented as `CaptureFormat` plus `CaptureFormatControlView`, a visible `JPG / RAW / JPG+RAW` selector above the exposure pill. It writes upstream's `preference_raw`; `JPG ↔ RAW`-capable changes reconfigure the camera session, while `RAW ↔ JPG+RAW` changes only the save policy. See [capture-formats.md](capture-formats.md).
- The camera screen is now the modern Compose screen (`com.example.opencameraui.ui.compose`) using the Darkroom instrument design system (`OpenCamTheme.kt`: graphite/amber/cyan/red/green tokens, bundled Space Grotesk display type, mono numerals): finder overlay (HUD, flash pill, format chip, PHOTO/VIDEO switch, eye visibility toggle, More, Settings, readout, recording badge) over a compact translucent-gradient control deck — customizable collapsible quick-controls rail (32 dp chips; default Histogram/Grid/Timer/Auto-level/Focus peaking, opt-in Zebra/Location; live toggles, Timer/Grid pickers, On-screen GUI customization and search), 30 dp quick-lens row, inline 32 dp exposure dock (program label, SHUTTER/ISO rows with mini sliders and cyan AUTO / amber manual), compact video summary, 42/56 dp capture row; the eye toggle persists `ocui_camera_controls_hidden` and hides quick controls/lens/exposure/video summary leaving only top row + capture; compact landscape is the dedicated Landscape Preview: full-bleed preview behind a movable translucent side rail (224 dp; 132 dp when controls are hidden) holding the mode switch, six quick-option tiles (Flash, Format, Controls, More, Settings, Control rail move-left/right) and a two-column collapsible quick-controls grid, with the main area showing HUD/readout at top and a translucent bottom gradient containing lens/exposure/video summary and the capture cluster anchored beside the rail (or centered when controls are hidden); the side choice persists in `ocui_landscape_rail_left`. More opens a Compose quick-options sheet with described photo modes/photo or video resolution/white balance/Timer/Focus/Repeat/NR mode/Grid/auto-level/All settings, Settings opens the Compose settings hub. Optional Compose HUD pill driven by the legacy time/storage/battery/multi-camera-ID preferences; bottom stack (quick lenses, always-visible shutter/ISO sliders with compact AUTO buttons and no descriptions), capture bar (gallery thumbnail, Canvas shutter, camera switch), and translucent no-scrim Compose sheets for lens/format/More editing. Every stepper row's value is clickable and opens a full-value-list Compose dialog (`StepperValuePickerDialog`), with arrow buttons still stepping one value at a time. The settings hub (`SettingsHub` in `ModernCameraScreen.kt`) routes every category directly to a Compose-native page via `ComposeSettingsPage`; the Photo, Video, Camera controls and nested Bluetooth remote control screens are built from `SettingsItem` lists in `CameraScreenState.kt` with dynamic Preview lists, capability gating, Compose dialogs for text/RAW-info/level calibration, and live preference effects. `PreferenceSubHostFragment` and `MainActivity.openSettingsSubScreen()` are removed; `ModernCameraUi.attach()` adds an opaque cover above the legacy views, clears legacy View elevations so elevated pills cannot bleed through, brings the real preview and a `ComposeView` to the front, and keeps `popup_container` above Compose for the legacy quick-options popup.
- The Compose gallery button reports its window bounds to `DrawPreview` so saved-media thumbnail animations fly to the bottom-left media preview; with Pause preview enabled, a Compose overlay provides Trash/Share over the paused image. Details: [compose-camera-screen.md](compose-camera-screen.md).
- The legacy XML views stay in the hierarchy under the cover. The three fork overlay views still act as controllers for the Compose screen: `ShutterPriorityControlView` (exposure prefs/migration + `snapshot()`, `toggleShutterAuto()`, `toggleIsoAuto()`), `CaptureFormatControlView` (format prefs + `isRawAvailable()`), and `QuickLensControlView` (lens switching/assignment). The backing engine implements all four Auto/manual combinations; the exposure class name is kept from the first shutter-priority-only iteration.
- `DrawPreview` keeps the live ISO/shutter line, `RAW ONLY` badge, focus brackets, grid guides, peaking/zebra, and zoom text on the preview, but hides the legacy time/storage/battery/multi-camera HUD lines for the Compose screen. See [compose-camera-screen.md](compose-camera-screen.md).
- Per-lens RAW routing (`LensCapturePolicy`, `MainActivity.selectBackLens` / `prepareLensForCaptureFormat`): JPG selects rear lenses by zooming the logical camera so pinch zoom stays available; RAW and JPG+RAW open non-primary RAW-capable lenses as physical cameras so the DNG comes from that sensor, while 1x stays on the logical/main camera and lenses without RAW fall back to logical zoom. Changing format JPG to RAW/JPG+RAW (and back) reconciles the active lens without double-reopening the session.

## Upstream merge policy

- Keep `upstream` as a read-only remote fetched from SourceForge.
- Leave upstream Java package names, resource names, and preference keys intact where possible. The fork changes `applicationId`, not `namespace`, so Android resolves existing code and resources unchanged.
- New UI code should extend or observe upstream classes instead of copying them. If an upstream class must expose a hook, make the smallest possible addition and document why.
- Avoid mass formatting or renaming of upstream files.
- Resolve conflicts in favour of retaining upstream behaviour unless the fork intentionally changed that behaviour.
- Run unit tests and the Edge 50 Pro smoke test after an upstream merge.

## Known constraints

- Shutter priority and full manual exposure require a camera with the Camera2 `MANUAL_SENSOR` capability and valid sensitivity/exposure ranges.
- When the app controls exposure (`AE_MODE_OFF`), the OEM's automatic exposure and flash precapture do not run. JPEGs may therefore look different from the stock camera in those modes; DNGs are unaffected as raw captures.
- Automatic flash is not available in shutter-priority mode. Manual/torch fill can be supported separately.
- RAW requires the Camera2 `RAW` capability and is gated per camera/lens. RAW is unavailable in video mode and vendor extension sessions.
- The Compose Material3 UI requires `minSdkVersion 24` (Android 7.0) and `compileSdk 37.1`. The legacy Pause-preview overlay is not yet rendered above the Compose screen (the preference defaults off).
