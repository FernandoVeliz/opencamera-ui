# OpenCam UI — Handoff

_Last updated: 2026-12-29_

## Project in one paragraph

OpenCam UI is an independent GPLv3 Android camera app forked from Open Camera `v1.57.1` (upstream base commit `f8e19e4ec2e4069c3802c44fbaf2960872101e98`). The upstream camera engine is kept, while the camera-facing UI is replaced incrementally with a Jetpack Compose screen. Current fork features: independent Auto/manual shutter speed and ISO, JPG / RAW / JPG+RAW selection, a FOV-derived quick rear-lens row with assignment sheet, a modern Compose camera screen, and a Compose quick-options More sheet. App name and application ID are still placeholders (`OpenCam UI`, `com.example.opencameraui`).

- Repo: <https://github.com/FernandoVeliz/opencamera-ui> (`origin`)
- Upstream tracking remote: `upstream` → SourceForge Open Camera (read-only tracking)
- Device: Motorola Edge 50 Pro, Android 14, model `motorola_edge_50_pro`, wireless ADB serial `192.168.100.10:5555`

## IMPORTANT operating constraints

- **Ask the user before running any tests on the phone.** The user explicitly requested this after 2026-12-29. Do not run `connectedDebugAndroidTest`, install APKs, or poke the device with `adb` unless they approve. The user approved one device test run on 2026-12-29 ("Run tests on my device") for `feat/compose-settings-hub` (which includes `feat/photo-mode-descriptions`); ask again before the next run. The user later approved tests for `feat/ui-followups` ("Run tests", 2026-12-29): local unit tests + Compose class + full fork suite were run on the phone, test capture removed, device restored. The same 2026-12-29 session later approved a full pass over `fix/pinch-lens-sync` + `feat/compose-processing-settings` ("Phone is connected, run tests and continue development"): 133 unit tests, Compose 4/4 and full suite 11/11 passed; phone must be awake/unlocked (first attempt failed 2 Compose tests while the phone was locked — activity paused/stopped, camera never opened; reconnected + unlocked, then all passed). Later in the same session the user unlocked the phone again for the same full pass over `feat/compose-gui-settings` (133 unit tests, Compose 4/4, full suite 11/11 pass).
- Never delete pre-existing user media. In `/sdcard/DCIM/OpenCamera`, the known pre-existing photos include:
  - `IMG_20261228_195149.jpg`, `IMG_20261228_191553.jpg`, `IMG_20261228_181710.jpg`
  - Older Dec 25 / Dec 24 / earlier photos and videos. Only remove test files created during your session, and verify with timestamp / before-after listing.
- Stay-awake must be reverted with `adb shell svc power stayon false` (verify `settings get global stay_on_while_plugged_in` → `0`) after device testing.
- Restore device state after tests: force-stop test app, default JPG format, Auto exposure, Pause preview off, Auto-level off, Timer `0`, Grid `preference_grid_none`, default quick lenses, rear camera, rotation settings unchanged. (`svc power stayon true` and wireless settings are temporary.)
- Work on short-lived branches; keep `main` buildable; use PR + CI + squash merge as before.

## Current Git state (main merged through PR #30; active local branch `feat/compose-misc-settings`, VERIFIED on device 2026-12-29, ready to push/PR/merge)

- `main` is at `057a63ea` (`docs: update handoff after PR #29 merge (#30)`), matching `origin/main`. Earlier merged commits: `f6fc6611` (#29 Location settings category), `8453eb64` (#28 handoff), `4e492cc9` (#27 Preview settings category), `172ea299` (#26 back/grid/resolution fixes), `e260351b` (#25 handoff), `6760678e` (#24 GUI verification docs), `e99acaa8` (#23 Processing settings category), `9d6a620b` (#22 pinch lens sync), `23e2177f` (#21 handoff), `fa90543c` (#20 UI follow-ups), `828ad1cb` (#19 handoff), `b5d2c632` (#18 settings hub), `8716825d` (#17 photo modes/HUD), `d8ec9d9e` (#16).
- **Active local branch `feat/compose-misc-settings`** (from `057a63ea`, not pushed; compiled + VERIFIED on device 2026-12-29): remaining utility categories migrated to Compose — **Settings manager**, **Open source licences**, **About & misc** (replaces legacy root settings list).
  1. `SettingsManagerScreen` (`settings_manager`): Save settings Compose dialog (`OutlinedTextField` filename, prefilled via new `MainActivity.getDefaultSettingsFilename()`, saves `<name>.xml`), Restore confirmation → new `MainActivity.showLoadSettingsFileChooser()` (existing `FolderChooserDialog`), Reset confirmation → new `MainActivity.resetAllSettingsAndRestart()` (clear prefs + first-time/version + `setDeviceDefaults()` + restart).
  2. `LicencesScreen` (`settings_licences`): asset licence rows (`gpl-3.0.txt`, `androidx_LICENSE-2.0.txt`, `google_material_design_icons_LICENSE-2.0.txt`) open scrollable Compose AlertDialog with OK (`licence_dialog_ok`); Online licences calls `launchOnlineLicences()` (made public).
  3. `MiscSettingsScreen` (`settings_misc`, still opened via hub row tag `settings_item_legacy`, title changed to "About & misc"): Camera API choice (`misc_choice_preference_camera_api_*`; values old/Camera2 when supported) → write pref + `restartOpenCamera()`; Online help (`launchOnlineHelp()`, made public); Privacy policy dialog (HTML-stripped text) with Online privacy policy button (`launchOnlinePrivacyPolicy()`, made public); About dialog with version/package. `cameraApiChoice` built in state when both APIs supported.
  4. Tests/docs updated: hub test opens Settings manager, Licences, and About & misc (replacing old legacy-root Back assertion), asserts action rows, closes About & misc with system Back to hub. Device results 2026-12-29: 133 unit tests pass, Compose 4/4, full suite 11/11; capture `IMG_20261229_215002.jpg` deleted + rescanned; media matches 277-file baseline; device restored (JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default lenses, WB auto, show_whats_new true, Camera API Camera2, stay-awake 0, app force-stopped). Manual review still needed for dialogs/actions.
- **Merged branch `feat/compose-location-settings`** (PR #29 squash `f6fc6611`; compiled + VERIFIED on device 2026-12-29): fourth Compose-native settings category — **Location**.
  1. `LocationSettingsScreen` (`settings_location`): Geotagging, Store compass direction, Store yaw/pitch/roll (`PreferenceKeys.AddYPRToComments`), Require location data toggles (`location_toggle_<key>`). `SettingsToggle` gained `enabled` (disabled styling + non-clickable; `preference_require_location` follows `preference_location`). `SettingsToggleRow`/`PreviewChoiceCard` generalized with tag prefixes.
  2. Bridge: `locationToggles` state + `setLocationToggle()` writes pref; geotagging/compass direction call `MainActivity.initLocation()` (public; requests location permission when needed) + `updateOnScreenIcons()`/`DrawPreview.updateSettings()`; other toggles refresh DrawPreview. Back returns to hub.
  3. Tests/docs updated: hub test opens Location, asserts geotagging/require-location rows, Back to hub. Device results 2026-12-29: 133 unit tests, Compose 4/4, full suite 11/11; capture `IMG_20261229_213521.jpg` deleted + rescanned; media matches 277-file baseline; prefs at defaults, device restored (JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default lenses, WB auto, show_whats_new true, location prefs defaults false, stay-awake 0, app force-stopped). Manual review still needed for actual geotagging permission/GPS flow.
- **Merged branch `feat/compose-preview-settings`** (PR #27 squash `4e492cc9`; compiled + VERIFIED on device 2026-12-29): third Compose-native settings category migration — **Camera preview**.
  1. **Compose-native Preview screen (`PreviewSettingsScreen`, testTag `settings_preview`):** hub row `settings_item_preview` opens it instead of legacy `PreferenceSubPreview`. Sections: PREVIEW (preview size, ghost image + alpha stepper `MoreStepperRow` tag `preview_ghost_alpha` with tags `preview_ghost_alpha_prev/next/value`, focus assist when Camera2, rotate preview), GUIDES/HUD/OVERLAYS (angle highlight color, histogram, zebra stripes + foreground/background colors, focus peaking + color — only when `supportsPreviewBitmaps()`, grid, crop guide), ON-SCREEN INDICATORS (show zoom/angle/angle line/pitch lines/geo direction/geo direction lines/battery/time/camera ID multi-cam/free memory/ISO Camera2/video max amp/thumbnail animation/take-photo border). Choices tagged `preview_choice_<key>_<value>`, toggles `preview_toggle_<key>`.
  2. **State/bridge:** generalized `GuiChoice`/`GuiToggle` data classes to `SettingsChoice`/`SettingsToggle` (rename also renamed bridge methods `setGuiChoice`/`setGuiToggle` → `setSettingsChoice`/`setSettingsToggle` — call sites updated); added `previewChoices`, `previewToggles`, `ghostImageAlpha` state and bridge `setPreviewChoice()`, `setPreviewToggle()`, `stepGhostImageAlpha()`. Effects: preview size → `updateForSettings(true, "", true, false)`; rotate preview → `Preview.setCameraDisplayOrientation()` + `MainUI.layoutUI()`; geo direction keys → `updateForSettings(false, ...)` after `DrawPreview.updateSettings()`; ghost image `preference_ghost_image_selected` → `MainActivity.openGhostImageChooserDialogSAF(true)` (made public; SAF result handler now also calls `DrawPreview.updateSettings()`); ghost alpha steps by 5 in 5..80% and refreshes DrawPreview; everything else refreshes DrawPreview.updateSettings(). Back returns to hub.
  3. **Tests/docs:** hub test opens Preview, asserts `preview_ghost_alpha_next` + `preview_toggle_preference_thumbnail_animation`, Back returns hub. Device results 2026-12-29: 133 unit tests pass, Compose 4/4, full suite 11/11. Capture `IMG_20261229_211459.jpg` deleted + rescanned; media matches pre-run baseline (277 files); device restored (JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, WB auto, show_whats_new true, preview prefs at defaults, stay-awake 0, app force-stopped). Manual option/visual review still pending.
- **Merged branch `fix/back-grid-resolution`** (PR #26 squash `172ea299`; verified 2026-12-29): user-reported follow-up fixes:
  1. **Full settings list Back:** root cause was `MyPreferenceFragment` registering its `OnBackPressedCallback` only on API 36+ (`BAKLAVA`); on Android 14 the Compose hub's BackHandler underneath consumed the first Back (hiding the hub without closing the legacy root) and the second Back surfaced the camera. Fix: `MyPreferenceFragment` now always registers `PreferenceFragmentOnBackPressedCallback` (pops back stack), and since it's added after the Compose hub callback it wins while the legacy root is open. Result: one Back closes Full settings list and returns to `settings_hub`; hub Back returns to camera. Test closes legacy root via `activity.onBackPressedDispatcher.onBackPressed()` (previously `popBackStackImmediate()`) and asserts hub shown.
  2. **More photo modes grid + help:** reverted full-width described rows to the two-column 40 dp short-label grid (`PhotoModeOption.shortLabel` added; `PhotoModeDef.shortLabelRes` maps short strings; contentDescription stays `<full label>: <description>`). Added 28 dp `?` button (`photo_mode_help`, contentDescription "Explain photo modes") in the `PHOTO MODE` header opening `PhotoModeHelpSheet` (`photo_mode_help_sheet`, Done tag `photo_mode_help_done`, rows `photo_mode_help_row_<key>`) listing each supported mode's full name + `photo_mode_desc_*` explanation. Back closes help first; `SheetHeader` got optional `doneTag` param.
  3. **Resolution label clipping:** More row label changed from `Camera resolution` to `Resolution` (`ocui_more_resolution`), and `MoreStepperRow` label Text now `maxLines = 1` + `TextOverflow.Ellipsis`.
  4. **Tests updated:** `modernControlsDriveLensSheetExposureSheetAndPopup` opens help, checks `photo_mode_help_row_std` + `Standard single photo`, closes via `photo_mode_help_done`, continues existing assertions; hub test now verifies system Back on legacy root. New strings: `ocui_more_resolution`, `ocui_more_photo_mode_help_cd`, `ocui_photo_mode_help_title`, `ocui_photo_mode_help_subtitle`.
  5. **Verified 2026-12-29 (Edge 50 Pro, unlocked):** `testDebugUnitTest` → 133 pass; Compose class 4/4 pass; full fork suite 11/11 pass. New capture `IMG_20261229_210328.jpg` deleted + rescanned; media matches pre-run baseline (277 files; user's own files untouched). Device restored (JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, WB auto, `preference_show_whats_new=true`, stay-awake 0, app force-stopped).
  6. **Still manual visual review:** grid/help layout and Resolution label clipping confirmation; GUI choices/toggles/window effects; etc.
- **Merged branch `feat/compose-gui-settings`** (PR #24 squash `6760678e`; compiled + VERIFIED on device 2026-12-29): second Compose-native settings category migration — **On-screen GUI**.
  1. **Compose-native GUI screen (`GuiSettingsScreen`, testTag `settings_gui`):** hub row `settings_item_gui` opens it in place instead of legacy `PreferenceSubGUI`. Shows `preference_ui_placement` and `preference_immersive_mode` radio cards (`gui_choice_<key>_<value>`) plus capability-gated show/hide toggles (`gui_toggle_<key>`, custom 20 dp checkbox, title + summary). On-screen note explains that some show/hide options control classic Open Camera controls while every preference stays reachable.
  2. **State/bridge:** `GuiChoice`, `GuiToggle` data classes + `guiChoices`/`guiToggles` in `CameraScreenState`; bridge builds UI placement/immersive entries from arrays and toggles in `preferences_sub_gui.xml` order with same gating as `PreferenceSubGUI` (`supportsFaceDetection`, `supportsFlash`, `supportsPreviewBitmaps`, `supportsAutoStabilise`, `supportsRaw`, `supportsWhiteBalanceLock`, `supportsExposureLock`, `supportsPreShots`, `isMultiCam || hasPhysicalCameras`). `setGuiChoice()`, `setGuiToggle()` in `CameraScreenBridge` write prefs and call `applyGuiPreferenceChange()`.
  3. **Effects:** `keep_display_on`/`max_brightness`/`immersive_mode` call new `MainActivity.applyGuiWindowPreferences()` (keep-screen-on flag, `setBrightnessForCamera(false)`, `initImmersiveMode()`; immersive also refreshes `DrawPreview.updateSettings()`). Other toggles refresh `OnScreenIcons.updateOnScreenIcons()`, `MainUI.layoutUI()`, `DrawPreview.updateSettings()` without reopening the camera.
  4. **Navigation/test:** `ComposeSettingsPage.GUI` + BackHandler returns to hub; hub Back returns camera. `settingsHubOpensLegacyCategoriesAndReturnsToCamera` extended: opens GUI, round-trips `preference_show_whats_new` off/on, Back to hub. **Test quirk:** must wait for polled Compose `Selected` semantics (and pref change) before the second click; clicking immediately after the pref change race resent the stale checked value (first GUI test attempt failed, then passed `waitUntil(... Selected == !before)` fix). Test-only.
  5. **Verification (2026-12-29, Edge 50 Pro, unlocked):** `testDebugUnitTest` → 133 pass; Compose class 4/4 pass; full fork suite 11/11 pass. New capture `IMG_20261229_204337.jpg` deleted + rescanned; media matches pre-run baseline (277 files, pre-existing user files untouched). Pref `preference_show_whats_new` restored to `true` (previous failed run had left it false); device restored (JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, WB auto, stay-awake 0, app force-stopped).
  6. **Still manual review:** GUI choices/toggles other than show_whats_new, visual layout, window effects (keep display on/brightness/immersive mode).
- **Merged branch `fix/pinch-lens-sync`** (PR #22 squash `9d6a620b`): addresses the user's 2026-12-29 pinch-zoom/lens report:
  1. **Pinch zoom updates the quick-lens highlight:** new `com.example.opencameraui.lens.QuickLensZoom` (pure lens-for-zoom / relative-zoom / `canReachByZoom` mapping, plus 5 unit tests in `QuickLensZoomTest`). `MainActivity.getSelectedBackLensId()` now derives the selected lens from `Preview.getZoomRatio()` when the logical camera is active (and returns explicit physical pref when a physical camera is active, primary when zoom unavailable), so automatic HAL lens switches while pinching change the Compose pill's highlighted lens.
  2. **Manual quick-lens choice keeps pinch zoom:** `MainActivity.selectBackLens()` validates the lens; on a ready logical camera, if `preview.supportsZoom()` and `QuickLensZoom.canReachByZoom(lens, minZoomRatio, maxZoomRatio)` it computes `nearestZoomIndex()` for the lens's relative optical zoom and calls `preview.zoomTo(index, false, allowTransition=true)` instead of opening a physical camera. From a physical camera or the front camera it sets `pendingQuickLensZoomId` and switches to logical `(cameraIndex, null)`; `MainActivity.applyPendingQuickLensZoom()` (called right after `main_activity.cameraSetup()` in `MyApplicationInterface.cameraSetup()`) applies the zoom once preview starts, or falls back to the physical camera if zoom cannot reach the lens. If the logical camera is already active but zoom cannot represent the lens (e.g. ultra-wide outside logical min zoom, Panorama, no zoom), it keeps the legacy physical-camera switch.
  3. **QuickLensControlView:** when the highlighted lens is tapped while logical zoom is active, it now calls `selectBackLens()` anyway so the zoom snaps to that lens's exact optical zoom (physical cameras / no-zoom modes still return true if already selected). The hidden-lens fallback was changed from "selected lens not in quick row" (which would fight pinch zoom into an unassigned lens) to an explicit `pendingFallbackLensId` set only when the active lens is hidden in the assignment sheet; `updateNow()` selects it once the switch window clears.
  4. **Tests updated and VERIFIED (2026-12-29):** `LensProbeInstrumentedTest` checks `selectBackLens()` results via selected-lens waits (zoom or physical fallback), simulates `preview.zoomTo()` to telephoto/primary and asserts `getSelectedBackLensId()` follows the zoom, and checks `preview.supportsZoom()` after selection; `QuickLensZoomTest` has 5 unit tests (133 unit tests total pass). Docs updated: `docs/lens-selection.md` (pinch-zoom section + status), `docs/compose-camera-screen.md` (on-device verification), `docs/testing/edge-50-pro.md` (2 Pass rows), README.
  5. **Device evidence (2026-12-29, Edge 50 Pro):** all three quick-lens taps stayed on the logical camera (`prefPhysical=null`, `supportsZoom=true`, zoom ratios 0.63/1.0/2.73, ISO max 25500); `preview.zoomTo()` telephoto index 119 → selected lens 5, primary index 34 → selected lens 2. `ModernCameraScreenInstrumentedTest` 4/4, full fork suite 11/11 (includes `QuickLensControlInstrumentedTest` shutter priority/RAW/fallback and `LensProbeInstrumentedTest`).
  6. **Still pending manual visual check:** real-time pinch gesture highlight on screen (test simulates via `zoomTo`).
- **Merged branch `feat/compose-processing-settings`** (PR #23 squash `e99acaa8`; verified 2026-12-29): first Compose-native settings category migration.
  - Tapping Processing in the settings hub now opens `ProcessingSettingsScreen` (`settings_processing`, in `ModernCameraScreen.kt`) in place instead of the legacy `PreferenceSubProcessing` fragment. Shows Anti-banding, Edge mode algorithm and Noise reduction algorithm as radio-style option lists with upstream labels (`MainUI.getEntryForAntiBanding` / `getEntryForNoiseReductionMode`).
  - `CameraScreenState.kt`: new `ProcessingChoice` data class + `processingChoices` state; `CameraScreenBridge.setProcessingChoice(key, value)` writes the pref and calls `activity.updateForSettings(true, "", true, false)` immediately (camera reconfigures, Compose page stays open); cached supported option lists keep rows visible during the brief controller-null gap; mirrors `PreferenceSubProcessing` hide-unsupported rule when the list is empty.
  - Back in Processing returns to the hub (`settingsPage` state + BackHandler); hub Back then returns to camera. New string `ocui_settings_processing_unavailable`.
  - `ModernCameraScreenInstrumentedTest.settingsHubOpensLegacyCategoriesAndReturnsToCamera` extended: open Processing → wait `settings_processing` → click `settings_back` → back at `settings_hub` → existing flows unchanged.
  - Docs updated (README, compose-camera-screen verification + limitations, architecture). **Verified 2026-12-29:** Compose 4/4 (includes open Processing → `settings_back` → hub) and full suite 11/11; Processing option changes / visual layout still need manual review. Cleanup done: new capture `IMG_20261229_201627.jpg` deleted + rescanned, media matches pre-run baseline (277 files), device restored (JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, WB auto, stay-awake 0, app force-stopped). Remaining categories (Photo, Video, Camera controls, Preview, On-screen GUI, Location, Settings manager, Licences, Full settings list) still legacy fragments — next up is **On-screen GUI** (user chose it).
- **PR #20 merged** (CI green, squash `fa90543c`) from `feat/ui-followups`, implementing the 2026-12-29 user requests:
  1. **Settings Back returns to the hub:** hub stays as Compose state underneath the hosted legacy fragment (`onOpenCategory`/`onOpenLegacySettings` no longer set `showSettingsHub = false`); Back from a legacy category or Full settings list closes the fragment and returns to `settings_hub`; Back again returns to camera. Host `OnBackPressedCallback` is added after the hub BackHandler so it still wins while the fragment is open. Test `settingsHubOpensLegacyCategoriesAndReturnsToCamera` updated for this two-step Back flow.
  2. **Flash button label removed:** `modern_flash` is now a 40 dp icon-only circle (no `Text(state.flashLabel)`); mode remains in content description (`Flash: <mode>. Tap to cycle.`) and toast.
  3. **Exposure sliders without background + step guidance:** `ExposureSlidersPanel` is a transparent Column (no Surface/background/border, 24 dp side padding). `SteppedSlider` draws a tick under the track for every step (taller quarter ticks); `SliderStepLabels` + `sliderMilestones()` draw up to five evenly spaced milestone labels (shutter `1/8000s … 1/5s`, ISO `ISO 100 … 25500`) aligned to option positions. Test tags unchanged (`exposure_panel`, `shutter_slider`, `iso_slider`, `shutter_auto`, `iso_auto`).
  4. **Camera resolution stepper in More:** new `CameraScreenState.resolutionEntries/resolutionIndex`, `CameraScreenBridge.stepResolution()`; lists supported picture sizes low→high via `Preview.getSupportedPictureSizes(true)` (cached across controller-null gaps), labels `W x H (MP)`, persists `PreferenceKeys.getResolutionPreferenceKey(cameraId, cameraIdSPhysical)` as `"W H"`, applies with debounced `updateForSettings(true, "", true, false)` (400 ms, 800 ms in camera extension mode, guarded by `isFinishing/isDestroyed`). Hidden in video and Panorama. MoreStepperRow tag `resolution`.
  5. **White balance stepper in More:** new `whiteBalanceEntries/whiteBalanceIndex`, `stepWhiteBalance()`; supported non-extension white balances via `Preview.getSupportedWhiteBalances()` + `MainUI.getEntryForWhiteBalance()`, pref key `preference_white_balance`, calls `CameraController.setWhiteBalance()`, and when stepping to `manual` seeds `preference_white_balance_temperature` from `captureResultWhiteBalanceTemperature()` + `setWhiteBalanceTemperature()` + `MainActivity.setManualWBSeekbar()` (mirrors `PopupView.switchToWhiteBalance`). MoreStepperRow tag `white_balance`.
  6. **Tests updated and verified on device:** More-sheet test asserts `resolution_next` exists; hub test expects `settings_hub` after closing a category/root and then clicks `settings_back` to return to camera.
- **Verified on device 2026-12-29 (after user said "Run tests"):** local `testDebugUnitTest assembleDebug assembleDebugAndroidTest` → `BUILD SUCCESSFUL`, **128 JVM unit tests pass**; `ModernCameraScreenInstrumentedTest` **4/4 pass** (hub Back-to-hub flow + `resolution_next` assertions included); full fork suite **11/11 pass** on the first run. New capture `IMG_20261229_154556.jpg` from `ShutterPriorityInstrumentedTest` deleted + rescanned; media matches pre-run baseline (275 files); device restored (JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, white balance `auto`, rotation settings unchanged 0/0, stay-awake 0, app force-stopped).
- **Still pending manual review:** visual check of icon-only flash, background-free slider ticks/milestone label alignment, resolution stepper reconfiguration after a step, white-balance stepper behavior, nested Remote control screen, HUD toggles off.
- **PR #18 merged** (squash `b5d2c632`, CI green): Compose settings hub (`SettingsHub` in `ModernCameraScreen.kt`), `MainActivity.openSettingsSubScreen()` + `PreferenceSubHostFragment`, 29 hub strings, `settingsHubOpensLegacyCategoriesAndReturnsToCamera` test, test hardening (`normalizeState()` waits for `modern_flash`; Compose test asserts `camera_hud` and `focus_next`), docs/handoff updates.
- **PR #17 merged** earlier (squash `8716825d`, CI green): photo-mode descriptions, Repeat/Focus/NR sub-mode steppers, Compose HUD support, updated More-sheet test assertions, handoff docs.
- **Local build (2026-12-29):** `.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest` → `BUILD SUCCESSFUL`; **128 JVM unit tests pass** (100 fork + 28 upstream), debug app APK and androidTest APK compile.
- **On-device verification done (2026-12-29, user approved):** debug build of the hub branch (same code now on `main`) on the Edge 50 Pro (wireless `192.168.100.10:5555`): `ModernCameraScreenInstrumentedTest` **4/4 pass** and the full fork suite **11/11 pass** on the final run. First full-suite run had 1 transient failure (`modern_flash` race right after `normalizeState()`); fixed by waiting for `modern_flash` in `normalizeState()`. Details in `docs/compose-camera-screen.md` and `docs/testing/edge-50-pro.md`.
- **Manual visual review still pending** (automated coverage exists but visual/edge checks were not done): HUD placement/contrast and each HUD toggle off, hub visual layout/contrast, nested Remote control screen inside Camera controls, NR Mode stepper in Noise Reduction mode, hub while paused/in video, rotation/font scale of hub rows, top-row spacing with `JPG+RAW` at large font scale.

## Build / environment

- Working directory: `C:\OpenCode Projects\OpenCamera UI` (Windows PowerShell).
- JDK 17; Android SDK at `$env:ANDROID_HOME`; adb is not on PATH:
  ```powershell
  $adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
  ```
- Build config:
  - AGP `9.5.3`, Gradle `9.9.3`, built-in Kotlin / Compose compiler plugin `org.jetbrains.kotlin.plugin.compose` `2.4.21`
  - `compileSdk = 37`, `compileSdkMinor = 1`; `minSdkVersion = 24` (Compose Material3 requires 24); `targetSdk = 37`
  - Compose BOM `2026.12.00` (`ui`, `foundation`, `material3`, `runtime`, `activity-compose 1.13.1`); test deps `ui-test-junit4`, `ui-test-manifest`
  - `gradle.properties`: `org.gradle.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8` (default 512 MB heap thrashed during dexing)
  - CI `.github/workflows/android.yml` installs `platforms;android-37.1`, runs `./gradlew testDebugUnitTest assembleDebug`
- `MyDebug.LOG` is `false` in `net.sourceforge.opencamera.MyDebug`; upstream verbose logs are off.

### Wireless ADB connection

USB is normally not connected. Use wireless debugging:

```powershell
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
& $adb mdns services
& $adb connect 192.168.100.10:5555
& $adb devices -l
$env:ANDROID_SERIAL = '192.168.100.10:5555'
```

Notes:
- If `adb connect` reports `actively refused` and `mdns services` is empty, the phone dropped wireless debugging (sleep / Wi-Fi / wireless debugging toggled off). Ask the user to wake/unlock the phone and re-enable Developer options → Wireless debugging on the same Wi-Fi; then reconnect. Ping `192.168.100.10` may still work when ADB port is closed.
- `ANDROID_SERIAL` selects the wireless device for both `adb` and Gradle `connectedDebugAndroidTest` when set in the same PowerShell invocation.
- `adb shell input` coordinates below are **physical 1220×2712** pixels (screenshots shown scaled to 900×2000; multiply displayed coords by ~1.356). Density override is 502 dpi.

## Build/test commands (local build/unit-test commands are safe; phone commands ONLY after the user approves phone testing)

```powershell
# Compile app only (no tests) — safe-ish local check
.\gradlew.bat assembleDebug --console=plain

# Full local compile + unit tests + test APK
.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest --console=plain

# Compose camera tests on the phone (wireless)
$env:ANDROID_SERIAL = '192.168.100.10:5555'
.\gradlew.bat connectedDebugAndroidTest `
  "-Pandroid.testInstrumentationRunnerArguments.class=com.example.opencameraui.ui.compose.ModernCameraScreenInstrumentedTest" `
  --console=plain
```

Full on-device suite used previously:

```text
com.example.opencameraui.ui.compose.ModernCameraScreenInstrumentedTest
com.example.opencameraui.ui.QuickLensControlInstrumentedTest
com.example.opencameraui.ui.CaptureFormatControlInstrumentedTest
com.example.opencameraui.ui.ShutterPriorityControlInstrumentedTest
com.example.opencameraui.exposure.ShutterPriorityInstrumentedTest
com.example.opencameraui.lens.LensProbeInstrumentedTest
```

History before the current branches: **128 JVM unit tests pass** (100 fork tests + 28 upstream `UnitTest`; earlier handoff called this "100" by counting only fork tests), **10/10 instrumentation tests pass** (3 Compose + 7 existing) on `main` at `d8ec9d9e`. CI green for PRs through #16. On 2026-12-29 (local + approved device run on Motorola Edge 50 Pro, wireless `192.168.100.10:5555`): 128 unit tests pass, `ModernCameraScreenInstrumentedTest` **4/4 pass**, full fork suite **11/11 pass** on the final run (after `normalizeState()` waits for `modern_flash`). Run logs in `app/build/outputs/androidTest-results/connected/debug/`.

Test results XML: `app/build/outputs/androidTest-results/connected/debug/TEST-motorola edge 50 pro - 14.xml` (device value may be `192.168.100.10_5555` when wireless). Logcat per test: `app/build/outputs/androidTest-results/connected/debug/motorola edge 50 pro - 14/logcat-*.txt`.

### Known test quirks / things likely needing updates on next test run

- Compose state is polled every 110 ms by `CameraScreenBridge`; tests wait for semantics-enabled state (`waitEnabled`) before tapping mode/auto controls to avoid stale disabled clicks. Keep this pattern.
- `ModernCameraScreenInstrumentedTest` test method name `modernControlsDriveLensSheetExposureSheetAndPopup` is now a misnomer (exposure sheet was removed); keeping the name avoids churn.
- `ModernCameraScreenInstrumentedTest` (verified on device 2026-12-29) uses `performScrollTo()` before clicking items in the longer More sheet, checks the description content description `Standard: Standard single photo`, asserts the Focus row (`focus_next`) exists, and round-trips Repeat preference. More sheet is a scrollable `Column` (not LazyColumn).
- `normalizeState()` now also waits for `modern_flash` at the end: during camera reopen after `userSwitchToCamera(0, null)` / format reset the polled state can briefly report no flash support, and the first control assertion raced that (one flaky full-suite failure in `modernControlsDriveLensSheetExposureSheetAndPopup`). Keep this wait if the layout/state ordering changes.
- `CameraHud` testTag `camera_hud` is asserted present in `modernControlsDriveLensSheetExposureSheetAndPopup` with default legacy HUD prefs (`show time`, `free memory`, `battery` default true). Per-toggle-off behavior and visual placement/contrast were not manually reviewed yet.
- `ShutterPriorityInstrumentedTest` leaves a captured JPG in `/sdcard/DCIM/OpenCamera`; delete only the newly created file after the run; check `ls -lt /sdcard/DCIM/OpenCamera | head` before/after.
- `ModernCameraScreenInstrumentedTest` cleans up its own captures; pause-preview test deletes its capture via Trash. It also temporarily sets `preference_pause_preview` true then resets it to false.
- `connectedDebugAndroidTest` may report `tests="0"` with an offline wireless device; verify `adb devices -l` shows `device` first.
- `ModernCameraScreenInstrumentedTest.normalizeState()` resets format to JPG, exposure Auto, quick lenses default, and returns to rear camera. It does not reset Timer/Repeat/Grid/Auto-level globally, so the More-sheet test round-trips their current values and restores them.
- `settingsHubOpensLegacyCategoriesAndReturnsToCamera` (passing on device 2026-12-29) uses `performScrollTo()` for hub rows, asserts `PreferenceSubHostFragment.TAG` (`PREFERENCE_FRAGMENT_HOST`) in `activity.fragmentManager`, closes the hosted sub-screen via `activity.onBackPressedDispatcher.onBackPressed()`, closes legacy root via `fragmentManager.popBackStackImmediate()`, then waits for `previewReady()`. If host Back/close misbehaves later, inspect `settingsClosing()` restore and `PreferenceSubHostFragment` `isRemoving` path first.
- `PreferenceSubHostFragment` uses deprecated framework `android.app.Fragment` (same as upstream `MyPreferenceFragment`/`PreferenceSubScreen`); file-level `@Suppress("DEPRECATION")` silences Kotlin warnings. It cannot use `requireActivity()`/`requireArguments()` (AndroidX-only); uses `activity`/`arguments` null checks.
- In `MainActivity.onPreferenceStartFragment`, container ID is `R.id.settings_host_container` when `caller.getParentFragment() != null` (i.e. caller is a child of `PreferenceSubHostFragment`), else `android.R.id.content`; the transaction uses `caller.getFragmentManager()` so nested screens live in the host child manager.
- `settingsClosing()` was package-private and is now `public` so `PreferenceSubHostFragment` (in `com.example.opencameraui.ui`) can call it.

### Useful manual UI coordinates (physical px, current Compose layout)

- Top row: flash pill `(122,209)`, PHOTO `(415,209)`, VIDEO `(680,209)` approx, format pill `(786,209)` when inline, More `(969,209)`, Settings `(1105,209)`.
- Bottom: quick-lens pill `0.6x` `(393,1900)`, `1x` `(530,1900)`, `3x` `(670,1900)`, Edit `(778–825,1900)`.
- Exposure slider panel: Shutter slider around y≈? (below quick lens); AUTO buttons to the right; verify from screenshot before tapping.
- Shutter `(610,2560)`, switch camera `(1063,2560)`, gallery `(131,2570)`.
- Coordinates shift with font scale and layout tweaks — always verify via fresh screenshot before scripting taps.

## Fork architecture / file map

### Fork-owned code

| Path | Role |
| --- | --- |
| `app/src/main/java/com/example/opencameraui/ui/compose/ModernCameraScreen.kt` | Main Compose camera UI: top bar, format cycle pill, More sheet, lens sheet, format sheet, Compose settings hub (`SettingsHub`), always-visible exposure sliders, pause overlay, HUD, capture bar, sheets |
| `app/src/main/java/com/example/opencameraui/ui/PreferenceSubHostFragment.kt` | Fork-owned framework-fragment host that mounts one legacy `PreferenceSub*` screen opened from the Compose settings hub, handles nested screens + Back, calls `MainActivity.settingsClosing()` |
| `.../ui/compose/CameraScreenState.kt` | `CameraScreenState`, `PhotoModeOption`, `CameraScreenBridge` (polls engine, actions for format/lens/exposure/photo mode/timer/repeat/focus/NR/grid/auto-level/HUD) |
| `.../ui/compose/ModernCameraUi.kt` | `attach(MainActivity)`: clears legacy elevations, adds black cover, brings preview forward, adds `ComposeView` (`R.id.modern_camera_ui`), keeps `popup_container` on top |
| `.../ui/compose/OpenCamTheme.kt` | Colors: `OcAccent`, `OcBarSurface` 85%, `OcSheetSurface` 88%, `OcMoreSheetSurface` 72%, etc. |
| `.../ui/ShutterPriorityControlView.kt` | Legacy hidden exposure controller/sheet; exposes `snapshot()`, `toggleShutterAuto()`, `toggleIsoAuto()`, selectAuto/selectShutterSpeed/selectIso/setShutterAuto/setIsoAuto; owns prefs + migration |
| `.../ui/CaptureFormatControlView.kt` | Legacy hidden format controller; `selectFormat`, `getRequestedFormat`, `getEffectiveFormat`, `isRawAvailable` |
| `.../ui/QuickLensControlView.kt` | Legacy hidden lens controller/sheet; `selectLens`, `setLensIncluded`, `resetLensDefaults`, `getSelectedLensId` |
| `.../capture/CaptureFormat.kt` | Enum JPG/RAW/JPG_RAW; pref mapping (`preference_raw_no/only/yes`), `effective()`, `requiresRawPipelineChange()` |
| `.../lens/*.kt` | `BackLensCatalog`, `QuickLensResolver`, `QuickLensPreferences`, `QuickLensSelection` |
| `.../exposure/*.kt` | `ShutterPriorityIsoController`, `AutoShutterController`, `PreviewLumaMeter`, `ShutterSpeedOptions`, `IsoOptions`, `ExposureMode`, `ExposureLimit` |
| `app/src/androidTest/java/com/example/opencameraui/ui/compose/ModernCameraScreenInstrumentedTest.kt` | 4 Compose on-device tests (controls/sheets, format/lens/video/capture, pause preview, settings hub) |
| `app/src/androidTest/java/com/example/opencameraui/ui/QuickLensControlInstrumentedTest.java` | Visible legacy lens controller smoke test |
| `app/src/androidTest/java/com/example/opencameraui/ui/CaptureFormatControlInstrumentedTest.java` | 2 tests: format selector persistence + format switch during shutter priority |
| `app/src/androidTest/java/com/example/opencameraui/ui/ShutterPriorityControlInstrumentedTest.java` | Four-program UI smoke test |
| `app/src/androidTest/java/com/example/opencameraui/exposure/ShutterPriorityInstrumentedTest.java` | 2 tests: EV convergence + still capture freeze/resume |
| `app/src/androidTest/java/com/example/opencameraui/lens/LensProbeInstrumentedTest.java` | Lens catalog/assignment/switching |
| `docs/compose-camera-screen.md` | Main Compose screen design/status/limitations |
| `docs/exposure-engine.md` | Exposure controller/Preview behavior, reconfiguration fix, verification |
| `docs/capture-formats.md`, `docs/lens-selection.md`, `docs/architecture.md`, `docs/testing/edge-50-pro.md` | Feature docs + device checklist/evidence |

### Upstream files modified by the fork (keep changes small)

- `net/sourceforge/opencamera/MainActivity.java`
  - attaches `ModernCameraUi.attach(this)` after preview/fork controls
  - `updateModernThumbnailAnimationTarget(x, y, size)` for DrawPreview
  - `getFreeMemoryMBForHud()` for Compose HUD
  - `setPhotoModeForCompose(PhotoMode)` mirrors `PopupView.changePhotoMode` prefs + `updateForSettings` (does not show first-use HDR/Panorama info dialogs)
- `net/sourceforge/opencamera/preview/Preview.java`
  - fork exposure engine fields/methods: `setExposureControl`, `snapshot`-related getters, shutter/ISO priority loops, baseline calibration, capture freeze/resume
  - `setupCameraParameters()` calls `deactivateExposureModes(false)` at end so preview-start re-arms exposure program after same-controller reconfiguration (RAW format switch fix)
  - luma handlers guard non-positive values and deactivate stale state
- `net/sourceforge/opencamera/ui/DrawPreview.java`
  - forces legacy HUD time/free-memory/battery/multi-camera-ID flags false (Compose HUD replaces them); keeps ISO/exposure line, RAW badge, guides, focus peaking, zebra, focus brackets, zoom text
  - `setModernThumbnailAnimationTarget(x,y,size)` + getters; `doThumbnailAnimation()` converts window-space Compose gallery center to Preview canvas local coordinates (`preview.getView().getLocationInWindow`) and uses it as target, falling back to legacy `R.id.gallery`
- `net/sourceforge/opencamera/MyApplicationInterface.java`
  - `isRawOnly(photoMode)` returns false when `!preview.supportsRaw()` (RAW-only pref cannot suppress JPEG on unsupported lens/mode)
- `net/sourceforge/opencamera/cameracontroller/CameraController2.java`
  - RAW/JPEG targets + `TEMPLATE_MANUAL` handling from fork
- `app/src/main/res/layout/activity_main.xml`
  - legacy `QuickLensControlView` (marginBottom 232dp), `CaptureFormatControlView` (186dp), `ShutterPriorityControlView` (132dp) remain in hierarchy under the Compose cover. Compose owns the visible UI now.
- `app/src/main/res/values/ids.xml` → `modern_camera_ui`
- `app/src/main/res/values/strings.xml` → `ocui_*` + new `photo_mode_desc_*` strings.

### Compose screen behavior summary

- **Z-order:** legacy controls → black cover `View` (clickable) → real `Preview` container brought to front → `ComposeView` → `popup_container` on top (legacy popup no longer opened from camera screen). Legacy `View.elevation` cleared recursively so elevated hints do not bleed through cover.
- **Top bar (40 dp controls):** flash pill (`Preview.cycleFlash`), `PHOTO | VIDEO` mode switch (`clickedSwitchVideo`), inline format pill beside it only in Photo mode (`JPG ›` / `RAW ›` / `JPG+RAW ›`; tap cycles JPG→RAW→JPG+RAW→JPG, long-press opens Capture format sheet with 3 options), More (Compose sheet), Settings (opens Compose **settings hub**; no `SettingsActivity` exists in this upstream base — legacy settings is `MyPreferenceFragment`).
- **Settings hub:** full-screen opaque Compose home; category rows call `MainActivity.openSettingsSubScreen(className)` → `PreferenceSubHostFragment` mounting the existing `PreferenceSubPhoto`/`Video`/`CameraControlsMore`/`Preview`/`GUI`/`Location`/`Processing`/`SettingsManager`/`Licences` fragment with the normal `openSettings()` bundle; nested `PreferenceSubRemoteCtrl` opens in the host child manager; Back pops nested first then closes host → `settingsClosing()` resumes camera. `Full settings list` opens legacy root `MyPreferenceFragment` via `openSettings()`. Back in hub returns to camera without stopping preview.
- **Format stability:** `CameraScreenBridge` caches last effective format/RAW availability while `getCameraController() == null` and returns requested raw format during the gap, so the pill neither disappears nor flashes during lens switches. `formatVisible = !isVideo`.
- **Exposure:** always-visible slider panel (`exposure_panel`) in Photo mode with two rows: `S Auto`/`1/60s` + custom slider + small `AUTO` button; `ISO Auto`/`ISO 400` + slider + `AUTO`. No header/description; amber warning line only when `statusColor == OcWarning`. Uses `ExposureUiSnapshot` from `ShutterPriorityControlView.snapshot()`.
- **Quick lenses:** pill from `MainActivity.getQuickBackLenses()`; Edit opens lens sheet using `getAvailableBackQuickLenses()` / `setLensIncluded()` / `resetLensDefaults`; `QuickLensSelection` keeps at least one and falls back to primary.
- **More options sheet:** transparent (~72% `OcMoreSheetSurface`), 40 dp rows:
  - photo modes full-width list with full label + brief description; selected row teal; calls `MainActivity.setPhotoModeForCompose`; only in Photo mode
  - `NR Mode` stepper only in Noise Reduction photo mode (`getNRMode`/`setNRMode` + `preview.setupBurstMode`)
  - `Timer` stepper (`preference_timer`), `Focus` stepper (`Preview.updateFocus`), `Repeat` stepper (`preference_burst_mode`, Photo mode), `Grid` stepper (`preference_grid`, calls `DrawPreview.updateSettings()`), `Auto-level` row (40 dp, custom 20 dp check box; `preference_auto_stabilise`, `DrawPreview.updateSettings()`), `All settings…` → Compose settings hub (not the legacy root directly).
- **Capture bar:** gallery thumbnail copied from `MainActivity.gallery_bitmap` (reference-change copy), Canvas shutter (white disc/red video; record/stop), switch camera. Gallery button reports `onGloballyPositioned` bounds for thumbnail animation target.
- **Pause preview:** when `Preview.isPreviewPaused()` true, normal controls hidden; Compose overlay shows `Tap the preview to continue` + Trash (`clickedTrash`) / Share (`clickedShare`) once `getNRealImagesToSave() == 0`, else `Saving…`.
- **HUD:** `CameraHud` pill top-left just below top bar (`padding(start=12, top=66)`), testTag `camera_hud`, reads legacy prefs `preference_show_time`, `preference_free_memory`, `preference_show_battery`, `preference_show_camera_id` (multi-cam only). Time updates every 1 s; battery via sticky `ACTION_BATTERY_CHANGED` every 15 s; free storage via `MainActivity.getFreeMemoryMBForHud()` on `Dispatchers.IO` every 15 s. Hidden with sheet/paused.
- **Preview canvases:** fake toast messages from upstream (e.g. Flash Auto) still draw on preview. Legacy yellow `ISO … 1/…s` / `RAW ONLY` line still drawn by DrawPreview on preview top-left; Compose HUD sits above it in black gap.
- **Threading:** `CameraScreenBridge.readState()` polled every 110 ms on main via `LaunchedEffect`; no StateFlow yet.

## Feature history (merged to main)

| PR | Commit | Summary |
| --- | --- | --- |
| #1–#7 | earlier | repo/license/docs, CI, exposure controller + loops, lens engine, visible exposure pill/sheet with Auto toggles + one-third-stop sliders, translucent no-dim exposure sheet, on-device validation |
| #8 | `3ef24555` | visible JPG / RAW / JPG+RAW selector; RAW-only reuses upstream internal JPEG thumbnail but saves only DNG; paired names; `isRawOnly` non-RAW guard |
| #9 | `9ecdd4c1` | re-arm exposure loops after `setupCameraParameters` reconfiguration (RAW format switch during shutter priority crash fix) |
| #10 | `43a37738` | visible quick rear-lens row (`0.6x · 1x · 3x` + Edit) + assignment sheet, active-lens fallback, persistence, compatibility with shutter priority, RAW survival across lens switch |
| #11 | `df1f1332` | modern Compose camera screen over real preview (cover/clear elevations), quick lens/format/exposure controls as Compose, legacy views become controllers, viewfinder gestures pass through, HUD trim, minSdk 24 / compileSdk 37.1 |
| #12 | `b56e8bfb` | top `CAPTURE FORMAT` cycle pill / long-press dialog; stable across lens switches; thumbnail animation target bottom-left; Compose pause preview Trash/Share |
| #13 | `077ad9c8` | removed `CAPTURE FORMAT` caption; placed format pill beside PHOTO/VIDEO; tightened spacing |
| #14 | `7640c05e` | 40 dp top bar controls; Compose More sheet (photo modes, Timer, Grid, Auto-level, All settings); `setPhotoModeForCompose` |
| #15 | `4c860ee1` | fix mode-switch row `fillMaxSize()`→`fillMaxHeight()` width regression; More Auto-level live pref toggle; test waits; verified 10/10 device tests |
| #16 | `d8ec9d9e` | always-visible exposure sliders (retire pill/sheet), single-line labels + small AUTO buttons + warning-only status; More Auto-level 40 dp (custom checkbox); More 72% transparent; 10/10 device tests pass |

## Merged changes — PR #17 (`feat/photo-mode-descriptions`, squash `8716825d`)

- Photo modes in More become full-width 40 dp rows with **full labels** and **brief descriptions** (`photo_mode_desc_*` strings). Rows still have `testTag("photo_mode_<short key>")` and content description `"<label>: <description>"`.
- More sheet expanded with **Repeat** (Photo mode), **Focus** (filtered supported focus modes; hidden in Focus Bracketing), and **NR Mode** (only when Noise Reduction photo mode active) steppers, all 40 dp.
- New `CameraHud` Compose pill + `MainActivity.getFreeMemoryMBForHud()`; legacy HUD prefs now honored in Compose.
- `ModernCameraScreenInstrumentedTest` updated (verified on device 2026-12-29): More sheet uses `performScrollTo()` before clicks, checks `Standard: Standard single photo` content description, asserts `focus_next` exists, round-trips Repeat through `preference_burst_mode`, uses `performScrollTo` for `sheet_done`; also asserts `camera_hud` exists with default legacy HUD prefs; `normalizeState()` waits for `modern_flash`.
- Docs updated (README, compose doc, architecture, edge-50-pro testing checklist rows updated with 2026-12-29 device results).

## Merged changes — PR #18 (`feat/compose-settings-hub`, squash `b5d2c632`, verified on device 2026-12-29)

- **Settings / More → All settings now open a Compose settings hub** (`SettingsHub`, testTag `settings_hub`) instead of directly opening the legacy root settings list. Hub has Back button (`settings_back`), section headers, rows: Photo (`settings_item_photo`), Video (`settings_item_video`), Camera controls (`settings_item_controls`), Preview (`settings_item_preview`), On-screen GUI (`settings_item_gui`), Location (`settings_item_location`), Processing (`settings_item_processing`), Settings manager (`settings_item_manager`), Open source licences (`settings_item_licences`), Full settings list (`settings_item_legacy`). Opaque `OcHubBackground` surface; camera UI is removed from composition while the hub is open; Back/Back button returns to camera without stopping preview.
- Category rows call `CameraScreenBridge.openSettingsSubScreen(className)` → `MainActivity.openSettingsSubScreen(className)` (new public method that wraps `openSettings(className)` in `KeyguardUtils.requireKeyguard()` like `clickedSettings()`; `openSettings()` refactored to `openSettings(String subFragmentClassName)` with `null` meaning legacy root). Preamble/bundle building is unchanged: popup close, timer/repeat cancel, stop video/panorama/audio, disable back callbacks, build settings bundle, `preferencesListener.startListening()`, `showPreview(false)`, `setWindowFlagsForSettings()`.
- New `com.example.opencameraui.ui.PreferenceSubHostFragment` (framework `android.app.Fragment`, `@file:Suppress("DEPRECATION")`): added to `android.R.id.content` with tag `PREFERENCE_FRAGMENT_HOST`, hosts the chosen legacy `PreferenceSub*` fragment as a child fragment in a `FrameLayout` with id `R.id.settings_host_container` (added to `values/ids.xml`), opaque theme background, and registers an `OnBackPressedCallback` in `onStart`/removes in `onStop` that pops a nested child back stack first (`childFragmentManager.popBackStackImmediate()`) then `fragmentManager.popBackStack()`. `onDestroy()` with `isRemoving` calls `MainActivity.settingsClosing()` (now `public`).
- `MainActivity.onPreferenceStartFragment` now uses `caller.getFragmentManager()` and `caller.getParentFragment() != null ? R.id.settings_host_container : android.R.id.content`, so nested legacy screens inside a hosted sub-screen (only `PreferenceSubRemoteCtrl` under Camera controls) are added to the host child manager. `settingsIsOpen()` also checks the host tag `PREFERENCE_FRAGMENT_HOST`.
- `ModernCameraScreenInstrumentedTest` has 4 tests (added `settingsHubOpensLegacyCategoriesAndReturnsToCamera`: hub rows, hub back, opens Photo sub-screen via host, closes with `onBackPressedDispatcher.onBackPressed()`, waits preview ready, opens legacy root via Full settings list, pops it with `fragmentManager.popBackStackImmediate()`, waits preview ready). **Verified on device 2026-12-29** (class 4/4 pass; full fork suite 11/11 pass after the `modern_flash` wait fix).
- Docs updated: README, `docs/compose-camera-screen.md` (hub bullet, local + on-device verification, limitations), `docs/architecture.md`, `docs/testing/edge-50-pro.md` (hub row Pass; HUD/NR rows In progress with specifics).

**Next steps (feat/compose-misc-settings):**
1. Tests done 2026-12-29: 133 unit tests, Compose 4/4, full suite 11/11, cleanup + restore done, docs updated.
2. Commit docs, push `feat/compose-misc-settings` → PR → CI → squash merge → pull `main`.
3. Remaining legacy Compose settings categories: **Photo**, **Video**, **Camera controls** (includes Bluetooth remote sub-screen + folder chooser). These are the large dynamic-list screens; all other hub entries are now Compose-native.
4. Remaining manual review items: utility dialogs/actions (save/restore/reset, licence dialogs/links, online links, camera API restart, about); Location geotagging permission/GPS flow; Preview option changes/visuals; More grid/help/label visuals; GUI choices/toggles/window effects; real-time pinch highlight; Processing option changes; earlier visual checks.

**Next steps (post-PR #20):**
1. On-device tests done 2026-12-29 (128 unit tests, Compose 4/4, full suite 11/11, cleanup + restore done); PR #20 and docs PR #21 merged after CI passed.
2. Remaining manual checks when a visual pass is possible: flash button icon-only and cycles; exposure sliders no background + ticks/labels alignment; resolution stepper actually reconfigures camera and persists (only row presence is asserted); white-balance stepper applies values and manual selection; More sheet scrolling with the two added rows; plus earlier HUD/hub/NR visual checks.

**Next steps (previous hub/manual review):**
1. Remaining manual review of still-unreviewed visuals/states — HUD pill placement/contrast and each HUD toggle off, hub row layout/contrast, nested Remote control screen inside Camera controls (open/pop and return), NR Mode stepper in Noise Reduction photo mode, hub while paused/in video, rotation/font scale of hub rows, More sheet descriptions/contrast, top-row spacing with `JPG+RAW` at large font scale.
2. Test artifacts already cleaned (3 new JPGs from `ShutterPriorityInstrumentedTest` deleted + rescanned; media diff vs pre-run baseline empty); prefs restored (JPG, Auto shutter/ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, rotation settings unchanged 0/0, stay-awake 0, app force-stopped).

## Remaining backlog (priority order)

1. **Verify local branches on phone and merge** — PRs through #29 (`f6fc6611`) merged 2026-12-29 after CI passed; device passes green (133 unit tests, Compose 4/4, full suite 11/11), device restored. **`feat/compose-misc-settings` verified on device 2026-12-29 (133 unit tests, Compose 4/4, full suite 11/11) and ready to push/PR/merge.**
2. **Compose-native Settings home** — *hub done in PR #18, Back-to-hub flow updated in PR #20; Processing migrated in PR #23; On-screen GUI in PR #24; Preview in PR #27; Location in PR #29; Settings manager / Licences / About & misc migrated and verified on `feat/compose-misc-settings` (pending PR)*: Compose settings hub lists all categories; **Processing**, **On-screen GUI**, **Preview**, **Location**, **Settings manager**, **Open source licences** and **About & misc** (hub tag `settings_item_legacy`) are Compose-native; remaining legacy categories are **Photo**, **Video** and **Camera controls** (opened through `PreferenceSubHostFragment`). Back from a category returns to the hub, second Back returns to camera.
3. **Remaining More-sheet parity** — *partly done in PR #20*: Camera resolution and White balance steppers added to the More sheet (tested for row presence in the Compose suite; manual action review pending); ISO has no separate shortcut because the always-visible ISO slider covers it. Remaining legacy popup-only controls (scene modes, color effects, aperture, video quality/capture rate, fast-burst/focus-bracketing counts) stay Settings-only unless later requested. (`PopupView.java` has resolution ~line 434, WB ~1049, scene mode ~1067, color effect ~1095.)
4. **Legacy controller cleanup + polling → StateFlow/callback** — hidden legacy views `ShutterPriorityControlView`, `CaptureFormatControlView`, `QuickLensControlView` still own prefs/state and poll at 150 ms under the cover; `CameraScreenBridge` polls at 110 ms. Extract pure controller/state objects, remove hidden XML views/polling where safe, or introduce StateFlow exposed from a shared controller. High refactor risk; do after UI parity.
5. **Landscape / tablet layout checks** — device default orientation is `SCREEN_ORIENTATION_SENSOR` (doesn't follow locked rotation when flat), so rotating via adb settings did not test landscape previously. Needs physical rotation or a way to force orientation; check top bar/second row and bottom stack fit/scroll.
6. **Share chooser manual check** — pause preview Trash is instrumented-tested; Share button presence is asserted but the system chooser was not manually exercised.
7. **Optional polish** — expose full legacy `PopupView` removal cleanup/code deletion if desired, evaluate HUD defaults/clutter, possible dynamic color/theme adjustments. HUD presence + description semantics tests were added in PR #18; per-toggle HUD tests and manual visual review remain.

## Known constraints / gotchas

- `MainActivity` uses `SCREEN_ORIENTATION_SENSOR` when `lock_to_landscape == false` (default); adb `settings put system user_rotation`/`wm user-rotation lock` did not rotate the app while physically flat. Restore `settings put system user_rotation 0` & `accelerometer_rotation 0` if changed.
- Legacy View elevation caused ghost overlays until `ModernCameraUi.clearElevation` recursively sets `elevation=0`, `translationZ=0`; keep this if touching root views.
- `ModeSwitch` row must use `fillMaxHeight()` (not `fillMaxSize()`) inside its `Surface`; `fillMaxSize` caused it to stretch full width and cover format/flash pills (found in PR #15).
- Compose `height(...)` rows containing 2-line stacked Text clipped at device font scale in the earlier exposure sheet; exposure slider rows use single-line labels (`S Auto`, `ISO Auto`) and warning-only second line. Keep text layouts single-line in fixed-height chips.
- More sheet row heights are intentionally uniform 40 dp (photo mode rows, Timer, Focus, Repeat, NR, Grid, Auto-level, All settings). Don't let Material Checkbox/Switch force taller rows unless updating all rows consistently.
- `MoreSheet` uses `verticalScroll`; Compose tests need `performScrollTo()` on lower controls.
- More sheet background `OcMoreSheetSurface = 0xB812161C` (~72%); other sheets `OcSheetSurface = 0xE012161C` (~88%) — do not confuse.
- `Preview.getSupportedFocusValues()` can return null; `focusOptions()` handles it. Focus row hidden in `FocusBracketing`.
- `CameraHud` `onNodeWithTag("camera_hud")` exists only when at least one legacy HUD pref is true; defaults are true in upstream preferences. If user/device prefs had been changed, check `shared_prefs/com.example.opencameraui_preferences.xml`.
- Device prefs inspection:
  ```powershell
  & $adb -s $env:ANDROID_SERIAL shell "run-as com.example.opencameraui cat shared_prefs/com.example.opencameraui_preferences.xml"
  ```
- Captured media cleanup:
  ```powershell
  & $adb -s $env:ANDROID_SERIAL shell "rm -f /sdcard/DCIM/OpenCamera/<file>"
  & $adb -s $env:ANDROID_SERIAL shell "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/DCIM/OpenCamera/<file>"
  ```
  (only for files created by your session; confirm with `ls -lt`).
- Gradle may print a nonzero exit code in PowerShell even when `BUILD SUCCESSFUL` due to native stderr routing in this shell; check actual `BUILD SUCCESSFUL` text/result.
- Device state at handoff (after 2026-12-29 device test cleanup): JPG (`preference_raw_no`), Auto shutter + ISO, Pause preview off, Auto-level off (`preference_auto_stabilise=false`), Timer 0, Grid `preference_grid_none`, default quick lenses, rotation settings unchanged (`accelerometer_rotation=0`, `user_rotation=0`), stay-awake 0, app force-stopped. Installed APK is the debug build containing PR #20 changes (built from `feat/ui-followups`; code identical to `main` at `fa90543c`). The 2026-12-29 follow-up test pass left `IMG_20261229_154556.jpg` (deleted + rescanned, baseline 275 files); prefs before that pass had auto shutter/ISO off and were restored to Auto. Wireless ADB was connected (`192.168.100.10:5555`). Ask the user again before touching the phone.
- Device prefs inspection, capture cleanup, and manual UI coordinates in this file remain valid for the next approved phone session. During the 2026-12-29 pass three JPGs created by `ShutterPriorityInstrumentedTest` (`IMG_20261229_143918.jpg`, `IMG_20261229_144321.jpg`, `IMG_20261229_144606.jpg`) were deleted and rescanned; no pre-existing media was touched.
