# Modern Compose camera screen

## Goal

Replace Open Camera's camera-facing controls with a modern, camera-first Compose UI while keeping the existing camera engine, viewfinder gestures, and every advanced feature reachable.

## Result

The main camera screen is now a Compose overlay on top of the real upstream `Preview` view:

```text
Top bar:    [ Flash pill ]      [ PHOTO | VIDEO ]      [ More ] [ Settings ]
            ...undimmed viewfinder with tap-to-focus, pinch-zoom, guides and ISO/shutter readout...
Bottom:     [ 0.6x · 1x · 3x | Edit ]
            [ JPG · RAW · JPG+RAW ]
            [ A  Auto exposure / Tap to adjust shutter and ISO  ▾ ]
            [ Gallery thumbnail ]   [ Shutter / Record ]   [ Switch camera ]
```

- **Flash pill** shows the live flash mode (`Off`, `Auto`, `On`, `Torch`, `Red eye`) from `Preview.getCurrentFlashValue()` and cycles through `Preview.cycleFlash(true, true)`.
- **PHOTO / VIDEO** calls `MainActivity.clickedSwitchVideo(null)`. In video mode the lens, format, and exposure controls hide; the shutter becomes a red record button with a `Recording` chip and stop square while recording. Switching mode is disabled while a capture is in progress or while recording.
- **More** opens Open Camera's existing quick-options popup (`clickedPopupSettings`): photo modes (STD, NR, DRO, HDR, Pano, Exposures, Focus bracket, X-NIGHT), timer, repeat, auto-level, resolution, grid, and the other quick toggles. `popup_container` is kept above the Compose view.
- **Settings** calls `clickedSettings(null)` and opens the full upstream `SettingsActivity`, so every advanced Open Camera preference remains reachable.
- **Quick lenses** uses the same `getQuickBackLenses()` / `selectLens()` / `setLensIncluded()` / `resetLensDefaults()` actions as the earlier overlay. **Edit** opens a translucent Compose **Quick lenses** sheet with lens labels, role + field of view, checkboxes, at-least-one rule, and **Reset to all lenses**.
- **Capture format** uses `CaptureFormatControlView.selectFormat()`, `getRequestedFormat()`, `getEffectiveFormat()`, and `isRawAvailable()`; RAW segments dim when the active lens/photo mode cannot save RAW.
- **Exposure** renders the same four programs. Tapping the pill opens a translucent Compose sheet with two **AUTO** toggles and custom third-stop sliders. Slider drags, Auto toggles, persistence, range limits, and status text all come from `ShutterPriorityControlView.snapshot()` and its action methods.
- **Capture bar:** the gallery button opens the upstream gallery (`clickedGallery`), with a thumbnail copied from `MainActivity.gallery_bitmap`; the Canvas-drawn shutter calls `clickedTakePhoto(null)`; the camera-switch button calls `clickedSwitchCamera(null)`.

All sheets are modal only via a transparent tap-outside layer (no dim scrim or backdrop) and **Done** / Back dismiss them. While a sheet is open the top bar, pills, and capture bar are hidden so they cannot ghost through the translucent panel.

## How the host is layered

`ModernCameraUi.attach(activity)` runs in `MainActivity.onCreate()` after the legacy fork controllers are attached:

1. Clear `elevation` / `translationZ` recursively on all existing root children. The legacy overlay pills use View elevation, which otherwise lifts them in Z order above any later sibling and makes them bleed through the cover.
2. Add an opaque black full-screen `View` cover above the existing legacy controls. The legacy controls are **not** removed or set `GONE`; upstream `MainUI`, `OnScreenIcons`, and the three fork views keep finding them by ID and toggling them normally, but they stay underneath the cover and cannot receive touches.
3. `bringToFront()` the existing `R.id.preview` container so the real TextureView/CanvasView and all its gestures are above the cover. Empty areas around the preview show the black cover.
4. Add the `ComposeView` (`R.id.modern_camera_ui`) above the preview.
5. `bringToFront()` `R.id.popup_container` so the legacy quick-options popup and any Android dialogs render above Compose. When closed it is an empty wrap-content `ScrollView` and does not block touches.

Tap-to-focus and pinch-to-zoom on the preview work because empty Compose regions do not consume pointer input; verified manually on the Edge 50 Pro by tapping the viewfinder and observing the focus brackets.

Legacy controls remain in the hierarchy as **controllers** for the Compose screen:

- `ShutterPriorityControlView` owns exposure preferences/migration and the `Preview.setExposureControl()` plumbing. Added public methods: `snapshot()`, `toggleShutterAuto()`, `toggleIsoAuto()` (the last two were private), and the public `ExposureUiSnapshot` data class. The legacy `UiState` mapping (badge/title/status/color/limits) is reused unchanged.
- `CaptureFormatControlView` keeps format preference sync and camera reconfiguration. Added public `isRawAvailable()`.
- `QuickLensControlView` keeps lens selection, assignment persistence, toast/guard behaviour, and live fallback switching.

### State polling

`CameraScreenBridge.readState()` builds an immutable `CameraScreenState` (camera ready, video/recording/busy flags, flash, quick/available/selected lenses, format flags, exposure snapshot, popup state). `ModernCameraScreen` polls it every 110 ms in a `LaunchedEffect` and copies `gallery_bitmap` when its reference changes (catching recycled-bitmap races). This keeps the first Compose iteration simple and avoids a new engine API surface; a future state-flow refactor can push updates from the existing callbacks instead of polling.

User actions call existing `MainActivity` methods (`clickedTakePhoto`, `clickedSwitchVideo`, `clickedSwitchCamera`, `clickedGallery`, `clickedSettings`, `clickedPopupSettings`) and the three controllers. No camera-controller internals are called from Compose.

### Viewfinder HUD

The legacy `CanvasView` stays on the preview, so focus brackets, Rule-of-Thirds/other guides, focus peaking, zebra stripes, and face detection remain visible and controllable from More/Settings.

In `DrawPreview.updateSettings()`, the fork hides the legacy time, free-memory, battery, and multi-camera HUD lines by forcing those four flags false. The live yellow `ISO … 1/…s` line, the `RAW ONLY` badge, and the zoom text remain. The saved HUD preferences are untouched; a Compose HUD that reads them is a follow-up.

## Build changes

- `app/build.gradle`: Compose compiler plugin (`org.jetbrains.kotlin.plugin.compose` 2.4.21), `buildFeatures.compose = true`, Compose BOM `2026.12.00` with `ui`, `foundation`, `material3`, `runtime`, and `activity-compose 1.13.1`.
- `compileSdk = 37` with `compileSdkMinor = 1` (Compose 1.13.1 requires the Android 37.1 SDK).
- `minSdkVersion` raised from 23 to **24** (Compose Material3 1.5.0 requires API 24).
- `gradle.properties`: `org.gradle.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=768m` (the default 512 MB daemon heap thrashed during dexing with Compose).
- `settings.gradle`: `pluginManagement` repositories for the Compose compiler plugin.
- `androidTestImplementation` Compose BOM + `androidx.compose.ui:ui-test-junit4`, `debugImplementation androidx.compose.ui:ui-test-manifest`.
- CI `android.yml` installs `platforms;android-37.1`.
- `res/values/ids.xml`: `modern_camera_ui` view ID.

## Verification

### Automated (Motorola Edge 50 Pro, Android 14, 2026-12-28/29)

- **JVM unit tests:** 100 pass (unchanged; the new UI is covered on-device).
- **Instrumented tests:** 9 pass across the fork suite, including the new `ModernCameraScreenInstrumentedTest` (2 tests):
  - `modernControlsDriveLensSheetExposureSheetAndPopup`
    - asserts the Compose controls (flash, mode switch, More, Settings, gallery, switch camera, lens labels, format labels) exist over the preview;
    - opens the lens sheet, hides `3x`, resets all lenses, closes the sheet;
    - opens the exposure sheet, swipes the custom shutter slider out of Auto, waits for shutter-priority activation, taps AUTO to restore Auto, toggles ISO AUTO into ISO priority and back, closes the sheet;
    - opens and closes the legacy More popup above Compose.
  - `modernControlsSwitchFormatLensCameraVideoAndCapture`
    - switches format `JPG → RAW → JPG` and waits for camera reconfiguration each time;
    - switches lenses `1x → 0.6x → 1x` from the quick row;
    - clicks the Compose shutter, waits for a new file in `/sdcard/DCIM/OpenCamera`, then deletes it and rescans;
    - switches `PHOTO → VIDEO` and back, verifying photo-only pills hide in video;
    - switches to the front camera (lens row hides) and back.
- Existing device suites (`QuickLensControlInstrumentedTest`, `CaptureFormatControlInstrumentedTest` ×2, `ShutterPriorityControlInstrumentedTest`, `ShutterPriorityInstrumentedTest` ×2, `LensProbeInstrumentedTest`) all still pass on top of the Compose overlay.

### Manual checks on the Edge 50 Pro

- Main layout: flash `Off` pill, `PHOTO | VIDEO` switch, More, Settings, quick-lens pill, format pill, exposure pill, gallery thumbnail, white ring/disc shutter, switch-camera button render over the preview; legacy controls are completely hidden (no ghosting or shadows).
- Tap on the viewfinder shows focus brackets at the tap point (Compose touch passthrough).
- Exposure sheet: drag shutter slider from Auto to `1/60s` → shutter priority begins, legacy readout shows `ISO 25500 1/60s`, sheet shows `ISO 25500 · Too dark at 1/60s — try a slower shutter.` in amber; tapping Shutter AUTO restores Auto. Dragging ISO while shutter manual gives full manual (`1/8s · ISO 1000`, status `Manual exposure — shutter and ISO are fixed.`). Tapping Shutter AUTO in full manual moves to ISO priority (`Auto shutter 1/20s · ISO 1000 · Ready`); tapping ISO AUTO restores full Auto.
- Lens sheet: three lens rows with roles/FOV and checkboxes; hiding `3x` persists `quick_back_lenses_0=3<unit separator>2`, hides `3x` from the row; **Reset to all lenses** restores all three and removes the key.
- Format + lens: selecting `RAW` then `0.6x` shows `RAW ONLY`, `ISO 1600 1/20s`, and `RAW`/`0.6x` highlighted; shutter capture on the ultra-wide saved `IMG_20261228_223936.dng` (26,288,356 bytes) with no JPG.
- Video: `VIDEO` mode shows a red shutter and no photo-only pills; start/stop saved `VID_20261228_224006.mp4` (927,375 bytes); returning to `PHOTO` restored all pills and the selected lens/format.
- Flash: tapping the flash pill cycled `Off → Auto`; the pill updated to `Auto` with the `A` flash icon and the upstream `Flash Auto` toast was shown.
- More: opens the legacy quick-options panel above Compose; tapping More again closes it.
- Settings: opens the full upstream settings screen; Back returns to the Compose camera screen with state intact.
- Gallery: opens the system resolver (upstream `StorageUtils.openGallery()`), Back returns to the camera.
- Back button: closes the open sheet without leaving the app.
- Front camera: lens row hides, format/exposure pills remain; switching back restores the rear lens row and primary lens.
- Legacy HUD after the DrawPreview change shows only the yellow `ISO … 1/…s` line (plus `RAW ONLY` when applicable and zoom text while zooming); time/storage/battery lines are gone.

All manually captured DNG/JPG/MP4 test files were removed afterwards; only pre-existing user photos remain in `DCIM/OpenCamera`, and stay-awake was reset.

## Limitations and follow-ups

- **Legacy panels still used:** More opens the upstream `PopupView` (legacy look and anchor, upper-left area of the preview) and Settings opens the legacy preferences. Replacing those with Compose screens is the next UI milestone.
- **Pause preview overlay:** with `Pause preview` enabled in legacy settings (default off), upstream pauses the preview and shows its trash/share buttons on the legacy overlay, which is under the cover. It has not been adapted to Compose yet.
- **Legacy HUD preferences:** the Settings toggles for on-screen time, storage, battery, and multi-camera ID are currently ignored by the Compose screen; ISO/exposure, RAW-only badge, and zoom text remain. A Compose HUD can read those preferences later.
- **Hidden controllers remain in the XML layout:** `QuickLensControlView`, `CaptureFormatControlView`, and `ShutterPriorityControlView` still do useful state/controller work while hidden under the cover. A cleanup pass can extract their state logic into non-view controllers and remove the XML views and polling from the legacy classes.
- **Polling:** the Compose state bridge polls every 110 ms; it is cheap on the Edge 50 Pro but should become callback/StateFlow-driven as more screens are added.
- **Orientation/layout:** the Compose layout is verified in portrait; it fills width/height and should adapt, but dedicated landscape layouts and tablets were not checked.
- **Mode-switch test timing:** `ModernCameraScreenInstrumentedTest` waits for the semantics-enabled state before tapping the photo/video switch because the bridge polls; this also protects against stale busy state right after a capture.
- **Legacy viewfinder info position:** the ISO readout is still drawn at the preview's top-left by `DrawPreview`; a Compose HUD would allow consistent styling.
