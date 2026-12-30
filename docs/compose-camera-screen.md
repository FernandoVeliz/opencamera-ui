# Modern Compose camera screen

## Goal

Replace Open Camera's camera-facing controls with a modern, camera-first Compose UI while keeping the existing camera engine, viewfinder gestures, and every advanced feature reachable.

## Result

The main camera screen is now a Compose overlay on top of the real upstream `Preview` view:

```text
Top bar:    [ Flash pill ]      [ PHOTO | VIDEO ] [ JPG › ]      [ More ] [ Settings ]
            ...undimmed viewfinder with tap-to-focus, pinch-zoom, guides and ISO/shutter readout...
Bottom:     [ 0.6x · 1x · 3x | Edit ]
            [ S Auto   ──────●───  AUTO ]
            [ ISO Auto ────●─────  AUTO ]
            [ Gallery thumbnail ]   [ Shutter / Record ]   [ Switch camera ]
```

- **Top bar (all pills and buttons are 40 dp tall):** live **flash** icon button (40 dp circle, icon only — no text label; the mode stays in its content description and upstream flash toast), `PHOTO / VIDEO` mode switch with the capture-format pill beside it in Photo mode, **More**, and **Settings**.
- **Flash button** shows the live flash mode (`Off`, `Auto`, `On`, `Torch`, `Red eye`) from `Preview.getCurrentFlashValue()` via its icon and content description, and cycles through `Preview.cycleFlash(true, true)`.
- **PHOTO / VIDEO** calls `MainActivity.clickedSwitchVideo(null)`. In video mode the lens, format, and exposure controls hide; the shutter becomes a red record button with a `Recording` chip and stop square while recording. Switching mode is disabled while a capture is in progress or while recording.
- **More** opens the Compose **More options** sheet (more transparent background, ~72% opaque, so the viewfinder shows through): a full-width list of supported 40 dp photo-mode rows (full mode name plus a brief one-line description, e.g. `Standard — Standard single photo`, `HDR — Multi-exposure HDR`, `Noise Reduction — Low-light noise reduction`) selectable via `MainActivity.setPhotoModeForCompose()`; 40 dp **Camera resolution** (Photo mode, hidden in Panorama; lists supported picture sizes low→high as `W x H (MP)`, writes `PreferenceKeys.getResolutionPreferenceKey()` and debounces `MainActivity.updateForSettings(true, "", true, false)` by 400/800 ms like the legacy popup), **White balance** (supported non-extension white-balance values with upstream entry labels, writes `PreferenceKeys.WhiteBalancePreferenceKey` and applies `CameraController.setWhiteBalance()`; switching to `manual` seeds the temperature from the live capture result like `PopupView.switchToWhiteBalance`), **Timer**, **Focus** (supported focus modes), **Repeat** (Photo mode), **NR Mode** (Normal / Low light, shown only in Noise Reduction mode), and **Grid** steppers; a 40 dp **Auto-level** row (custom 20 dp check box) when supported; and an **All settings…** row that opens the Compose settings hub. Timer/repeat/focus/NR/grid/auto-level update the shared preferences or call `Preview.updateFocus()` / `MyApplicationInterface.setNRMode()` / `DrawPreview.updateSettings()`; the legacy `PopupView` is no longer opened from the camera screen. ISO shortcuts are intentionally redundant because the always-visible ISO slider already covers ISO selection.
- **Settings hub (Compose):** the top-bar **Settings** button and More → **All settings…** open a full-screen Compose settings home (`SettingsHub`, test tag `settings_hub`) instead of dropping straight into the legacy preference list. It keeps an opaque hub background, a Back button, and category rows for **Photo**, **Video**, **Camera controls**, **Preview**, **On-screen GUI**, **Location**, **Processing**, **Settings manager**, **Open source licences**, plus a **Full settings list** row. Tapping a category calls `CameraScreenBridge.openSettingsSubScreen(className)` → `MainActivity.openSettingsSubScreen()`, which reuses the same settings-bundle/`preferencesListener`/`showPreview(false)`/`setWindowFlagsForSettings()` preamble as `openSettings()` and mounts the existing legacy `PreferenceSub*` fragment inside a minimal `PreferenceSubHostFragment` (child fragment, opaque host background). The hub stays the Compose state underneath the fragment, so Back pops an optional nested legacy screen (e.g. Bluetooth remote control) first, then closes the host and returns to the **settings hub** (not straight to the camera); `settingsClosing()` resumes the preview underneath. Pressing Back again in the hub (or the hub's Back button) returns to the camera. **Full settings list** calls the unchanged root `openSettings()` so everything else (online help, camera API, privacy policy, about) remains reachable, and closing it also returns to the hub.
- **Quick lenses** uses the same `getQuickBackLenses()` / `selectLens()` / `setLensIncluded()` / `resetLensDefaults()` actions as the earlier overlay. **Edit** opens a translucent Compose **Quick lenses** sheet with lens labels, role + field of view, checkboxes, at-least-one rule, and **Reset to all lenses**. On the logical back camera the highlighted lens is derived from the current zoom ratio (`QuickLensZoom.lensForZoom()`), so pinch-zoom automatic lens changes update the pill; tapping a lens zooms the logical camera to that lens's optical zoom when reachable (keeping pinch-to-zoom enabled), falling back to an explicit physical camera only when zoom cannot represent the lens. See `docs/lens-selection.md`.
- **Capture format** sits next to the `PHOTO | VIDEO` switch as a compact `JPG ›` / `RAW ›` / `JPG+RAW ›` pill (no caption label) and is shown only while Photo mode is selected. Tapping it cycles `JPG → RAW → JPG+RAW → JPG` via `CaptureFormatControlView.selectFormat()`; holding it (long press with haptic feedback) opens a translucent **Capture format** sheet showing the same three-segment selector (`JPG`, `RAW`, `JPG+RAW`) with RAW dimmed when unavailable. The pill is shown whenever not in video mode (not tied to controller readiness) and the bridge caches the last effective format/RAW availability across camera reconfiguration, so the pill neither disappears nor flashes `JPG` while switching lenses. Choosing an option in the sheet closes it only if `selectFormat()` accepted the change.
- **Exposure sliders (always visible, no pill or sheet):** in Photo mode the two slider rows sit directly over the viewfinder below the quick-lens pill and above the capture bar — **no panel background or border** (`exposure_panel` is just the two-row Column with 24 dp side padding). Each row has a left value label (`S Auto` / `1/60s` for shutter, `ISO Auto` / `ISO 400` for ISO), a custom one-third-stop slider, and a small **AUTO** pill (26 dp) next to the slider. The track shows a tick for every selectable step (taller ticks at the quarter positions) and a row of up to five evenly spaced milestone labels beneath it — shutter speeds (first, quarter, half, three-quarter, last) or ISO levels — so it is clear where to slide. There is no header, subtitle, note, or persistent status description; only when a range limit is reached does an amber warning line appear. Slider drags, AUTO toggles, persistence, range limits, and live values come from `ShutterPriorityControlView.snapshot()` and its action methods. The legacy Exposure pill/sheet on `ShutterPriorityControlView` remains only in the hidden legacy layout as controller/state owner and is not used by the Compose screen.
- **Capture bar:** the gallery button opens the upstream gallery (`clickedGallery`), with a thumbnail copied from `MainActivity.gallery_bitmap`; the Canvas-drawn shutter calls `clickedTakePhoto(null)`; the camera-switch button calls `clickedSwitchCamera(null)`.
- **Saved-media thumbnail animation:** the gallery button reports its window center/size via `onGloballyPositioned`; `CameraScreenBridge.updateThumbnailAnimationTarget()` forwards it to `MainActivity.updateModernThumbnailAnimationTarget()` → `DrawPreview.setModernThumbnailAnimationTarget()`. `DrawPreview.doThumbnailAnimation()` converts that window point into `Preview` canvas coordinates and animates the saved thumbnail from the preview center to the **bottom-left** gallery button (falling back to the legacy `R.id.gallery` view only when no modern target has been reported).
- **Pause preview:** when `Preview.isPreviewPaused()` is true the normal top/bottom controls are hidden and `PausedPreviewOverlay` shows `Tap the preview to continue` with Compose **Trash** (`clickedTrash`) and **Share** (`clickedShare`) actions once `ImageSaver.getNRealImagesToSave() == 0` (a `Saving…` label is shown meanwhile). The paused image itself is still drawn on the real preview canvas by `DrawPreview`, and tapping the preview unpauses through upstream `Preview.touchEvent()`.

All sheets (Quick lenses, Capture format, More options) are modal only via a transparent tap-outside layer (no dim scrim or backdrop) and **Done** / Back dismiss them. While a sheet is open the top bar, quick-lens pill, exposure sliders, and capture bar are hidden so they cannot ghost through the translucent panel.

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

`CameraScreenBridge.readState()` builds an immutable `CameraScreenState` (camera ready, video/recording/busy flags, pause-preview/action flags, flash, quick/available/selected lenses, format flags, exposure snapshot, popup state). `ModernCameraScreen` polls it every 110 ms in a `LaunchedEffect` and copies `gallery_bitmap` when its reference changes (catching recycled-bitmap races). The bridge caches the last effective capture format and RAW availability while `getCameraController() == null` and reports the requested raw format for that gap, avoiding format-label flicker during lens/mode reconfiguration. This keeps the first Compose iteration simple and avoids a new engine API surface; a future state-flow refactor can push updates from the existing callbacks instead of polling.

User actions call existing `MainActivity` methods (`clickedTakePhoto`, `clickedSwitchVideo`, `clickedSwitchCamera`, `clickedGallery`, `clickedSettings`, `clickedPopupSettings`) and the three controllers. No camera-controller internals are called from Compose.

### Viewfinder HUD

The legacy `CanvasView` stays on the preview, so focus brackets, Rule-of-Thirds/other guides, focus peaking, zebra stripes, and face detection remain visible and controllable from More/Settings.

In `DrawPreview.updateSettings()`, the fork hides the legacy time, free-memory, battery, and multi-camera HUD lines so the legacy HUD does not duplicate Compose. Those four Settings preferences are now honoured by the Compose `CameraHud` pill (top-left, just below the top bar): it shows local time, free storage (computed off the UI thread), battery percentage, and multi-camera ID when each corresponding preference is enabled, refreshing time every second and battery/storage every 15 seconds. The live yellow `ISO … 1/…s` line, `RAW ONLY` badge, and zoom text remain on the preview canvas. The Compose HUD hides while a sheet is open or pause preview is active.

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

### Local build verification (2026-12-29)

- `.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest` → `BUILD SUCCESSFUL`: **128 JVM unit tests pass** (100 fork + 28 upstream, 0 failures/errors/skipped) and both the debug app APK and the androidTest APK compile.
- `ModernCameraScreenInstrumentedTest` now has **4 tests**: the existing 3 plus `settingsHubOpensLegacyCategoriesAndReturnsToCamera`, which asserts the hub rows, hub Back button, opening `PreferenceSubPhoto` through `PreferenceSubHostFragment` and closing it with system Back, and opening/closing the legacy root list via **Full settings list**.

### On-device verification — UI follow-ups (branch `feat/ui-followups`, 2026-12-29)

User approved tests ("Run tests"); results on the Edge 50 Pro (wireless `192.168.100.10:5555`):

- **JVM unit tests:** 128 pass.
- **Local build:** `.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest` → `BUILD SUCCESSFUL`.
- **Compose test class:** `ModernCameraScreenInstrumentedTest` **4/4 pass** (includes the updated settings-hub Back-to-hub two-step flow and the `resolution_next` assertion).
- **Full fork suite:** **11/11 pass** on the first run (no failures).
- Cleanup: the one new capture left by `ShutterPriorityInstrumentedTest` (`IMG_20261229_154556.jpg`) was deleted and rescanned; media listing matches the pre-run baseline (275 files). Device restored: JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, white balance `auto`, rotation settings unchanged, stay-awake 0, app force-stopped.
- Not visually inspected in this pass (no working screenshot review): flash icon-only appearance, background-free slider ticks/milestone label alignment, resolution reconstruction flow after a stepper click (only row presence asserted), white-balance stepper behavior.

Implemented in this batch:

- **Settings hub Back returns to the hub:** the hub stays the Compose state underneath the hosted legacy preference fragment. Back from a category (or nested Remote control) closes the fragment and returns to `settings_hub` with the preview resuming; a second Back (hub Back button or system Back) returns to the camera. Full settings list also returns to the hub when closed.
- **Flash button is icon-only:** the top-left flash control is a 40 dp circle with just the flash icon (no text label); flash mode remains in the content description (`Flash: <mode>. Tap to cycle.`) and upstream flash toast.
- **Exposure sliders without panel background + step guidance:** `exposure_panel` is now a transparent two-row Column over the viewfinder (no Surface, background, or border). Each slider draws a tick for every selectable step (taller quarter ticks) and up to five milestone labels under the track (shutter speeds such as `1/8000s … 1/5s`; ISO levels such as `ISO 100 … 25500`) aligned to option positions.
- **Resolution stepper in More:** lists supported picture sizes low→high as `W x H (MP)`, persisted to the upstream resolution preference key and applied via debounced `updateForSettings(true, "", true, false)`; hidden in video and Panorama.
- **White-balance stepper in More:** supported non-extension WB values with upstream labels; writes `preference_white_balance`, calls `CameraController.setWhiteBalance()`, and seeds manual temperature from the live capture result when switching to `manual` (mirrors `PopupView.switchToWhiteBalance`).

### Pending verification — zoom/lens sync (`fix/pinch-lens-sync`, compiled only, tests NOT yet run)

- **Pinch zoom/quick-lens sync:** `getSelectedBackLensId()` now maps the logical camera's current zoom ratio to the nearest lens via `QuickLensZoom` (`QuickLensZoomTest`, 5 new JVM unit tests) instead of always returning the primary lens; the Compose quick-lens pill therefore follows automatic lens changes while pinching.
- **Manual lens choice keeps zoom:** `MainActivity.selectBackLens()` zooms the logical camera to the chosen lens's optical zoom when the logical zoom range can reach it (applying it after reopening the logical camera when coming from a physical camera/front camera via `applyPendingQuickLensZoom()` in `cameraSetup()`); falls back to the legacy physical-camera switch only when zoom cannot represent the lens (e.g. outside logical zoom range or modes without zoom).
- **Hidden-lens fallback safety:** `QuickLensControlView` no longer forces a fallback lens merely because the active lens is absent from the quick row (which could fight pinch zoom into a hidden lens); fallback is driven by an explicit pending id when hiding the active lens in the sheet.
- Updated `LensProbeInstrumentedTest` to assert zoom-based quick-lens selection, zoom-derived selected lens, and zoom support after selection. Not run yet — user said "Let's run tests later". Only `assembleDebug`, `assembleDebugAndroidTest`, and `compileDebugUnitTestKotlin` were run.

### On-device verification (Motorola Edge 50 Pro, Android 14, 2026-12-29, wireless debugging `192.168.100.10:5555`)

- Phone testing was approved on 2026-12-29; the APK under test was the debug build of `feat/compose-settings-hub` (stacked on `feat/photo-mode-descriptions`).
- **JVM unit tests:** 128 pass (100 fork + 28 upstream; the UI is covered on-device).
- **Compose test class:** `ModernCameraScreenInstrumentedTest` **passed 4/4** when run alone, and passed 4/4 again after adding the HUD/focus assertions.
- **Full fork suite:** **11/11 pass** (4 Compose + `QuickLensControlInstrumentedTest` + `CaptureFormatControlInstrumentedTest` ×2 + `ShutterPriorityControlInstrumentedTest` + `ShutterPriorityInstrumentedTest` ×2 + `LensProbeInstrumentedTest`) on the final run. The first full-suite run had one transient failure in `modernControlsDriveLensSheetExposureSheetAndPopup` (`modern_flash` not found immediately after `normalizeState()`, while the reopened camera still reported no flash support); `normalizeState()` now waits for `modern_flash` before returning, which is consistent with the existing polled-state waiting pattern. The two full-suite runs after that hardening passed 11/11.
- Coverage added to `modernControlsDriveLensSheetExposureSheetAndPopup` and verified on device:
  - Compose HUD pill exists (`camera_hud`) with the default legacy HUD preferences (time, battery, free storage);
  - the More sheet scrolls with `performScrollTo()`, exposes the Standard photo-mode description (`Standard: Standard single photo`), has the Focus row (`focus_next`), round-trips Repeat via `preference_burst_mode`, and still round-trips Timer/Grid/Auto-level.
- Coverage added to `settingsHubOpensLegacyCategoriesAndReturnsToCamera` and verified on device:
  - all 10 hub rows exist (Photo, Video, Camera controls, Preview, On-screen GUI, Location, Processing, Settings manager, Open source licences, Full settings list);
  - hub Back returns to the camera;
  - the Photo category opens the legacy `PreferenceSubPhoto` screen through `PreferenceSubHostFragment`, and system Back closes it and resumes the preview/camera;
  - Full settings list opens the legacy root `MyPreferenceFragment`, and popping it returns to the camera.
- The other Compose tests cover: control presence + thumbnail animation target matching the bottom-left gallery button; the format cycle pill (`JPG → RAW → JPG+RAW → JPG`), long-press Capture format sheet, and lens sheet hide/reset; the always-visible shutter/ISO slider AUTO toggles; capture through the Compose shutter with cleanup; `PHOTO ↔ VIDEO` hide/restore of photo-only controls; front/back camera switch; and the pause-preview Trash/Share overlay deleting its capture.
- Not exercised by the automated run (manual visual review still pending): HUD pill position/contrast and each HUD toggle off, hub row layout/contrast, the nested Remote control screen inside Camera controls, and the NR Mode stepper (only visible in Noise Reduction photo mode).
- Test artifacts: `ShutterPriorityInstrumentedTest` left one new JPG per full-suite run (`IMG_20261229_143918.jpg`, `IMG_20261229_144321.jpg`, `IMG_20261229_144606.jpg`); all three were deleted and rescanned, leaving the 275 pre-existing files in `DCIM/OpenCamera` unchanged. Device state was restored afterwards (stay-awake 0, JPG format, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, rotation settings unchanged, app force-stopped).

### Manual checks on the Edge 50 Pro

- Format pill placement (2026-12-29 follow-up): `JPG/RAW` pill moved next to the `PHOTO | VIDEO` switch in the same top row with the `CAPTURE FORMAT` caption removed; it shows `JPG ›`, `RAW ›`, or `JPG+RAW ›` only while Photo mode is selected, and fits beside the switch without overlapping More/Settings even for the widest `JPG+RAW ›` label on the Edge 50 Pro (screenshots checked for `RAW ›` and `JPG+RAW ›`).
- Format top pill cycle/dialog (previous pass): tapping cycled `JPG → RAW → JPG+RAW → JPG` (verified `preference_raw` each step); holding opened the translucent **Capture format** sheet; choosing `RAW` selected `preference_raw_only`. With RAW selected, switching `1x → 0.6x` kept the pill visible throughout the lens reconfiguration.
- Saved-media animation: burst screenshots around a front-camera capture captured the flying thumbnail mid-flight heading down-left from the preview centre; the following frame showed it settled into the bottom-left gallery thumbnail (previously it flew to the old legacy gallery position, now occupied by the Compose switch-camera button).
- Main layout (2026-12-29): flash `Off` pill, `PHOTO | VIDEO` switch with the inline format pill beside it, More, Settings, quick-lens pill, always-visible shutter/ISO slider panel (`S Auto` / `ISO Auto` + small `AUTO` buttons), gallery thumbnail, white ring/disc shutter, and switch-camera button render over the preview; legacy controls are completely hidden (no ghosting or shadows). The old Exposure pill/sheet is gone.
- **Top-bar heights, More sheet layout and transparency (2026-12-29):** all top-bar controls (flash, `PHOTO | VIDEO`, format pill, More, Settings) render at 40 dp. The More-sheet photo-mode buttons, Timer/Grid steppers and Auto-level row all share the same 40 dp height (Auto-level uses a compact 20 dp custom check box instead of a Material Checkbox), and the More sheet background is ~72% opaque (`OcMoreSheetSurface`); with the front camera pointed at a bright ceiling, the scene is clearly visible through the sheet. The first run caught the mode-switch width regression; after fixing it, `ModernCameraScreenInstrumentedTest` (3 tests) and the full 10-test on-device suite pass over wireless debugging (`192.168.100.10:5555`), with screenshots confirming the uniform top bar, the Compose More options sheet, and the always-visible compact slider panel.
- Tap on the viewfinder shows focus brackets at the tap point (Compose touch passthrough).
- Exposure sliders (always visible): dragging the shutter slider to `1/60s` shows `1/60s` on the left and activates shutter priority (legacy readout `ISO 25500 1/60s`; amber limit warning appears only when needed); tapping the small `AUTO` button restores Auto. ISO and shutter AUTO buttons drive shutter priority, ISO priority, full manual, and full Auto as covered by the instrumented slider/AUTO checks. The compact panel uses single-line `S Auto` / `ISO Auto` labels so it stays readable at larger font scales.
- Lens sheet: three lens rows with roles/FOV and checkboxes; hiding `3x` persists `quick_back_lenses_0=3<unit separator>2`, hides `3x` from the row; **Reset to all lenses** restores all three and removes the key.
- Format + lens: selecting `RAW` then `0.6x` shows `RAW ONLY`, `ISO 1600 1/20s`, and `RAW`/`0.6x` highlighted; shutter capture on the ultra-wide saved `IMG_20261228_223936.dng` (26,288,356 bytes) with no JPG.
- Video: `VIDEO` mode shows a red shutter and no photo-only pills; start/stop saved `VID_20261228_224006.mp4` (927,375 bytes); returning to `PHOTO` restored all pills and the selected lens/format.
- Flash: tapping the flash pill cycled `Off → Auto`; the pill updated to `Auto` with the `A` flash icon and the upstream `Flash Auto` toast was shown.
- Settings (pre-hub pass): opened the full upstream settings screen and Back returned to the Compose camera screen. Since 2026-12-29 the Settings button and More → All settings… open the Compose settings hub; its category/Back flows are covered by `settingsHubOpensLegacyCategoriesAndReturnsToCamera` on the Edge 50 Pro.
- Gallery: opens the system resolver (upstream `StorageUtils.openGallery()`), Back returns to the camera.
- Back button: closes the open sheet without leaving the app.
- Front camera: lens row hides, format pill and visible sliders remain; switching back restores the rear lens row and primary lens.
- Legacy HUD after the DrawPreview change shows only the yellow `ISO … 1/…s` line (plus `RAW ONLY` when applicable and zoom text while zooming); time/storage/battery lines are gone.

All manually captured DNG/JPG/MP4 test files were removed afterwards; only pre-existing user photos remain in `DCIM/OpenCamera`, and stay-awake was reset.

## Limitations and follow-ups

- **Compose settings hub:** Settings and More → **All settings…** open a Compose hub; each category row launches the existing legacy preference sub-screen via `PreferenceSubHostFragment` (no legacy `SettingsActivity` exists in this upstream version — the root is `MyPreferenceFragment` added to `android.R.id.content`). Verified on-device 2026-12-29 by `settingsHubOpensLegacyCategoriesAndReturnsToCamera`, including the `feat/ui-followups` behavior: Back from a category or Full settings list returns to the settings hub (not directly to the camera), and a second Back returns to the camera. Not yet manually reviewed: visual layout/contrast, nested Remote control screen inside Camera controls. Replacing category screens with Compose-native pages remains future work.
- **Quick-options parity:** the Compose More sheet covers photo modes with descriptions, Camera resolution, White balance, timer, repeat, focus mode, NR sub-mode, grid, auto-level, and All settings. Resolution and white balance are included on `feat/ui-followups`; the Compose test asserts the Resolution row exists, while resolution reconfiguration and white-balance/Manual-temperature behavior await manual device review. ISO has no separate shortcut because the always-visible ISO slider already covers it. Less-used legacy popup controls (scene modes, color effects, aperture, video-specific entries) remain available through Settings.
- **2026-12-29 device pass (photo-mode descriptions, Repeat/Focus/NR sub-mode steppers, Compose HUD, Compose settings hub):** the full fork suite passed 11/11 after hardening `normalizeState()` to wait for `modern_flash`; automated coverage confirms the More-sheet descriptions/Focus row/Repeat round-trip, HUD pill existence with default preferences, and the settings hub flows. Still pending manual visual/behavior review: HUD position/contrast and each toggle off, hub visual layout, nested Remote control screen, and the NR Mode stepper (Noise Reduction mode only).
- **Legacy PopupView:** the upstream `PopupView` is no longer opened from the camera screen, but its code and `popup_container` remain in place for upstream compatibility.
- **Legacy viewfinder info position:** the ISO readout is still drawn at the preview's top-left by `DrawPreview`; the Compose HUD pill sits just below the top bar and uses the existing time/storage/battery/multi-camera-ID preferences. The pill's existence with default HUD preferences is asserted by the instrumented test; manual visual review of its placement/contrast and of each HUD toggle being off is still pending.
- **Pause preview Share action:** the Compose overlay invokes `clickedShare`/`shareLastImage` like the legacy button, and the instrumentation test asserts the Share button is present alongside Trash; the system share chooser itself was not exercised in automation.
- **Hidden controllers remain in the XML layout:** `QuickLensControlView`, `CaptureFormatControlView`, and `ShutterPriorityControlView` still do useful state/controller work while hidden under the cover, and the legacy `R.id.gallery` view is still used as the animation fallback when the Compose target is unavailable. A cleanup pass can extract their state logic into non-view controllers and remove the XML views/polling from the legacy classes.
- **Polling:** the Compose state bridge polls every 110 ms; it is cheap on the Edge 50 Pro but should become callback/StateFlow-driven as more screens are added.
- **Orientation/layout:** the Compose layout is verified in portrait; it fills width/height and should adapt, but dedicated landscape layouts and tablets were not checked.
- **Mode-switch test timing:** `ModernCameraScreenInstrumentedTest` waits for the semantics-enabled state before tapping the photo/video switch because the bridge polls; this also protects against stale busy state right after a capture.
- **Camera-facing controls in the More sheet** trigger existing upstream behaviours: photo modes call the same preference keys/`updateForSettings()` as `PopupView.changePhotoMode` (minus the first-use HDR/Panorama info dialogs), grid styles update `DrawPreview`, auto-level writes `preference_auto_stabilise`, timer writes `preference_timer`, and All settings opens the Compose settings hub.
- **Wireless debug transport:** all 2026-12-29 follow-up runs used `adb connect 192.168.100.10:5555` with `ANDROID_SERIAL=192.168.100.10:5555` (no USB attached).
