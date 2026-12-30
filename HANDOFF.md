# OpenCam UI — Handoff

_Last updated: 2026-12-29 (after PR #32)_

## Project in one paragraph

OpenCam UI is an independent GPLv3 Android camera app forked from Open Camera `v1.57.1` (upstream base commit `f8e19e4ec2e4069c3802c44fbaf2960872101e98`). The upstream camera engine is kept, while the camera-facing UI and the settings hub are replaced incrementally with Jetpack Compose screens. App name and application ID are still placeholders (`OpenCam UI`, `com.example.opencameraui`).

- Repo: <https://github.com/FernandoVeliz/opencamera-ui> (`origin`)
- Upstream tracking remote: `upstream` → SourceForge Open Camera (read-only tracking)
- Device: Motorola Edge 50 Pro, Android 14, model `motorola_edge_50_pro`, wireless ADB serial `192.168.100.10:5555`

## IMPORTANT operating constraints

- **Ask the user before running any tests on the phone.** Do not run `connectedDebugAndroidTest`, install APKs, or poke the device with `adb` unless they approve. In the 2026-12-29 sessions the user repeatedly approved full verification passes after asking; ask again for each new run.
- **Phone must be unlocked and awake for device tests.** If the screen is locked (`dumpsys window | grep mDreamingLockscreen` → `true`) or asleep, the test activity is paused/stopped, the camera never opens, and Compose tests time out in `normalizeState()` waiting for the camera controller. Ask the user to unlock, verify `mDreamingLockscreen=false` / `mWakefulness=Awake` before running.
- Never delete pre-existing user media. Before tests take a sorted baseline of `/sdcard/DCIM/OpenCamera` and only remove files that appear in the after-minus-before diff (verify with `ls -lt`). The user's current media baseline is **277 files** (includes user files such as `IMG_20261229_161259.dng`).
- Stay-awake is temporary: `adb shell svc power stayon true` before tests, and revert with `adb shell svc power stayon false` afterwards (verify `settings get global stay_on_while_plugged_in` → `0`).
- Restore device state after tests: force-stop app, JPG format (`preference_raw_no`), Auto shutter + ISO, Pause preview off, Auto-level off, Timer `0`, Grid `preference_grid_none`, default quick lenses (`quick_back_lenses_*` absent), white balance `auto`, `preference_show_whats_new=true`, Camera API Camera2, rotation settings unchanged, stay-awake 0.
- Work on short-lived branches; keep `main` buildable; use PR + CI + squash merge as before.

## Current Git state

- `main` is at `bdb179f9` (`docs: update handoff after PR #31 merge (#32)`), matching `origin/main`. Working tree is clean; local feature branches deleted.
- Everything is merged and CI green through PR #32. Recent merged work:
  - PR #17 `8716825d` — photo-mode descriptions/Repeat/Focus/NR steppers/Compose HUD.
  - PR #18 `b5d2c632` — Compose settings hub + `PreferenceSubHostFragment`.
  - PR #20 `fa90543c` — hub Back-to-hub, icon-only flash, background-free stepped sliders with tick/milestone labels, Resolution + White balance steppers in More.
  - PR #22 `9d6a620b` — pinch-zoom lens highlight sync + manual lens selection zooms logical camera (`QuickLensZoom`).
  - PR #23 `e99acaa8` — Compose-native Processing settings.
  - PR #24 `6760678e` — Compose-native On-screen GUI settings (+ docs).
  - PR #26 `172ea299` — legacy Full settings list one-Back fix, photo-mode grid + help sheet, Resolution label fix.
  - PR #27 `4e492cc9` — Compose-native Preview settings (+ ghost chooser hook).
  - PR #29 `f6fc6611` — Compose-native Location settings.
  - PR #31 `4e621381` — Compose-native Settings manager, Open source licences and About & misc screens.
- Latest full verification (2026-12-29, Edge 50 Pro, PR #31 branch): **133 JVM unit tests pass** (100 fork + 28 upstream + 5 `QuickLensZoomTest`), `ModernCameraScreenInstrumentedTest` **4/4 pass**, full fork suite **11/11 pass**. Every other recent branch had the same green device result.

## Build / environment

- Working directory: `C:\OpenCode Projects\OpenCamera UI` (Windows PowerShell).
- JDK 17; Android SDK at `$env:ANDROID_HOME`; adb is not on PATH:
  ```powershell
  $adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
  ```
- Build config: AGP `9.5.3`, Gradle `9.9.3`, Compose compiler plugin `org.jetbrains.kotlin.plugin.compose` `2.4.21`; `compileSdk = 37`, `compileSdkMinor = 1`; `minSdkVersion = 24`; `targetSdk = 37`.
- Compose BOM `2026.12.00` (`ui`, `foundation`, `material3`, `runtime`, `activity-compose 1.13.1`); test deps `ui-test-junit4`, `ui-test-manifest`.
- `gradle.properties`: `org.gradle.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8` (default 512 MB heap thrashed during dexing).
- CI `.github/workflows/android.yml` installs `platforms;android-37.1` and runs `./gradlew testDebugUnitTest assembleDebug`. Docs-only PRs also run CI (~1.5 min).
- `MyDebug.LOG` is `false` in `net.sourceforge.opencamera.MyDebug`; upstream verbose logs are off.

### Wireless ADB connection

```powershell
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
& $adb mdns services
& $adb connect 192.168.100.10:5555
& $adb devices -l
$env:ANDROID_SERIAL = '192.168.100.10:5555'
```

- If `adb connect` reports `actively refused` and `mdns services` is empty, the phone dropped wireless debugging (sleep / Wi-Fi / wireless debugging off). Ask the user to wake/unlock and re-enable Developer options → Wireless debugging on the same Wi-Fi; reconnect.
- `ANDROID_SERIAL` selects the wireless device for both `adb` and Gradle `connectedDebugAndroidTest` when set in the same PowerShell invocation.
- Physical screen coordinates (old notes): 1220×2712 px, density override 502 dpi; verify via fresh screenshot before scripting taps (screenshots cannot be reviewed directly by the agent in this harness; rely on instrumentation tests/logs).

## Build / test commands

```powershell
# Local compile (safe, no device)
.\gradlew.bat assembleDebug assembleDebugAndroidTest --console=plain
# Compile unit tests too (no execution)
.\gradlew.bat compileDebugUnitTestKotlin --console=plain

# Local unit tests + test APK
.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest --console=plain

# Device: Compose class
$env:ANDROID_SERIAL = '192.168.100.10:5555'
.\gradlew.bat connectedDebugAndroidTest `
  "-Pandroid.testInstrumentationRunnerArguments.class=com.example.opencameraui.ui.compose.ModernCameraScreenInstrumentedTest" `
  --console=plain

# Device: full fork suite (11 tests)
$classes = "com.example.opencameraui.ui.compose.ModernCameraScreenInstrumentedTest,com.example.opencameraui.ui.QuickLensControlInstrumentedTest,com.example.opencameraui.ui.CaptureFormatControlInstrumentedTest,com.example.opencameraui.ui.ShutterPriorityControlInstrumentedTest,com.example.opencameraui.exposure.ShutterPriorityInstrumentedTest,com.example.opencameraui.lens.LensProbeInstrumentedTest"
.\gradlew.bat connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=$classes" --console=plain
```

- Results XML: `app/build/outputs/androidTest-results/connected/debug/TEST-motorola edge 50 pro - 14.xml` (note `<testsuites>` root). Logcat per test in the sibling folder.
- Gradle may print non-zero PowerShell exit code even on `BUILD SUCCESSFUL` due to native stderr routing; check the text.
- `ShutterPriorityInstrumentedTest` leaves one new JPG per full-suite run in `/sdcard/DCIM/OpenCamera`; delete only that new file and rescan it. Compose tests clean up their own captures.

## Test quirks

- Compose state is polled every 110 ms by `CameraScreenBridge`; tests wait for enabled semantics (`waitEnabled`) and for polled state before clicking twice. For toggle round-trips (e.g. GUI `preference_show_whats_new`), wait for the semantics `Selected` property to change, not just the pref, before the second click — otherwise the second click resends the stale checked value.
- `normalizeState()` waits for `modern_flash` at the end (fixes a transient full-suite failure where the first control assertion raced camera reconfiguration).
- `ModernCameraScreenInstrumentedTest` has 4 tests: `modernControlsDriveLensSheetExposureSheetAndPopup`, `modernControlsSwitchFormatLensCameraVideoAndCapture`, `pausePreviewShowsComposeTrashActionAndDeletesTheCapture`, `settingsHubOpensLegacyCategoriesAndReturnsToCamera`. The last one opens Processing, GUI (round-trips `preference_show_whats_new`), Preview, Location, Settings manager, Licences, and About & misc (`settings_item_legacy` → `settings_misc`, closed via `onBackPressedDispatcher.onBackPressed()`); it also opens the legacy Photo category through `PreferenceSubHostFragment` and closes it with system Back to the hub (still legacy).
- `LensProbeInstrumentedTest` logs `SWITCHED quick lens id=...` with zoom ratio/supportsZoom; on the Edge 50 Pro logical zoom reaches 0.63x/1.0x/2.73x for the three lenses, all quick-lens taps stay logical (`prefPhysical=null`).
- Phone locked/asleep failure mode: two Compose tests time out at `normalizeState()` (25 s) with no camera connect in logcat; unlock and rerun.

## Architecture / file map

### Compose UI (`app/src/main/java/com/example/opencameraui/ui/compose/`)

- `ModernCameraScreen.kt` — main Compose camera UI and settings hub screens:
  - Top bar (40 dp): icon-only flash button (`modern_flash`, mode in contentDescription/toast), `PHOTO | VIDEO` `ModeSwitch` (`mode_photo`/`mode_video`), inline format cycle pill (`format_cycle`: tap cycles JPG→RAW→JPG+RAW, long-press opens Format sheet), More (`modern_more`), Settings (`modern_settings`).
  - `CameraHud` (`camera_hud`) top-left below bar, honours legacy show-time/free-memory/battery/multi-camera-ID prefs; time 1 s, battery/storage 15 s, storage off UI thread via `MainActivity.getFreeMemoryMBForHud()`.
  - Quick-lens pill (`quick_lens_pill`) with labels from FOV (`0.6x · 1x · 3x`) + Edit → Lens sheet; highlight follows `getSelectedBackLensId()` (zoom-derived on logical camera).
  - Exposure sliders (`exposure_panel`): transparent Column, no background/border, over viewfinder; `SteppedSlider` draws ticks per step (taller quarter ticks); `SliderStepLabels`/`sliderMilestones()` show up to 5 shutter-speed / ISO milestone labels; value labels `S Auto`/`1/60s`/`ISO Auto`; small `AUTO` buttons; warning line only when `statusColor == OcWarning`; tags `shutter_slider`, `iso_slider`, `shutter_auto`, `iso_auto`.
  - Capture bar: gallery thumbnail (`gallery`, reports window bounds → `updateModernThumbnailAnimationTarget`), Canvas shutter (`shutter`), switch camera (`switch_camera`).
  - Pause preview overlay (`pause_actions`, `pause_trash`, `pause_share`, `pause_saving`).
  - Sheets via `SheetPanel` (transparent tap-outside, no scrim): Format (`format_sheet`, `format_option_JPG/RAW/JPG_RAW`, `sheet_done`), Lenses (`lens_sheet`, `lens_row_<id>`, `lens_reset`), More (`more_sheet`, transparent ~72% `OcMoreSheetSurface`), Photo mode help (`photo_mode_help_sheet`, `photo_mode_help_done`).
  - `MoreSheet`: `PHOTO MODE` header with `?` help button (`photo_mode_help`); two-column 40 dp short-label photo-mode grid (`photo_mode_<shortKey>`, contentDescription `<full label>: <description>`, `Selected` semantics); **Resolution** stepper (`resolution`, label `ocui_more_resolution`, values `W x H (MP)`); **White balance** stepper (`white_balance`); NR Mode stepper (`nr_mode`, only in Noise Reduction mode); Timer (`timer`), Focus (`focus`, hidden in Focus Bracketing), Repeat (`repeat`, photo only), Grid (`grid`); Auto-level row (`more_auto_level`); All settings row (`more_all_settings` → hub). `MoreStepperRow` labels use single-line ellipsis.
  - `PhotoModeHelpSheet`: lists supported photo modes with full label + `photo_mode_desc_*` text; rows `photo_mode_help_row_<shortKey>`.
  - Settings hub (`settings_hub`, `settings_back`): opaque `OcHubBackground`; category rows tags `settings_item_photo`, `settings_item_video`, `settings_item_controls`, `settings_item_preview`, `settings_item_gui`, `settings_item_location`, `settings_item_processing`, `settings_item_manager`, `settings_item_licences`, `settings_item_legacy` (title "About & misc").
  - Compose-native settings pages (`settingsPage` enum + BackHandler: Back returns to hub, second Back returns camera):
    - `ProcessingSettingsScreen` (`settings_processing`) — Anti-banding / Edge mode / Noise reduction option lists from Preview supported values with `MainUI` labels; selecting calls `updateForSettings(true, "", true, false)`.
    - `GuiSettingsScreen` (`settings_gui`) — UI placement / immersive mode choices + all `preferences_sub_gui` toggles with capability gating; window group via `MainActivity.applyGuiWindowPreferences()`; others refresh `OnScreenIcons.updateOnScreenIcons()`, `MainUI.layoutUI()`, `DrawPreview.updateSettings()`.
    - `PreviewSettingsScreen` (`settings_preview`) — sections PREVIEW / GUIDES,HUD,OVERLAYS / ON-SCREEN INDICATORS; ghost image + alpha stepper (`preview_ghost_alpha_*`), focus assist (Camera2), rotate preview, histogram, zebra, focus peaking, angle color, grid, crop guide, indicator toggles; tags `preview_choice_<key>_<value>`, `preview_toggle_<key>`. Ghost `preference_ghost_image_selected` calls `MainActivity.openGhostImageChooserDialogSAF(true)`.
    - `LocationSettingsScreen` (`settings_location`) — 4 toggles (`location_toggle_<key>`); geotagging/compass call `MainActivity.initLocation()`; require-location disabled while geotagging off.
    - `SettingsManagerScreen` (`settings_manager`) — Save/Restore/Reset action rows (`settings_manager_action_<key>`) with Compose `AlertDialog`s; uses `MainActivity.getDefaultSettingsFilename()`, `showLoadSettingsFileChooser()`, `resetAllSettingsAndRestart()`.
    - `LicencesScreen` (`settings_licences`) — asset licence dialogs (`licence_dialog_ok`) + online licences (`licences_row_preference_licence_*`).
    - `MiscSettingsScreen` (`settings_misc`) — Camera API choice (`misc_choice_preference_camera_api_*`), Online help (`misc_action_preference_online_help`), Privacy policy dialog (`misc_action_preference_privacy_policy`), About dialog (`misc_action_preference_about`).
- `CameraScreenState.kt` — `CameraScreenState` (fields incl. `SettingsChoice`, `SettingsToggle`, `ProcessingChoice`, `PhotoModeOption(shortLabel,label,description)`, `processingChoices`, `guiChoices/guiToggles`, `previewChoices/previewToggles`, `ghostImageAlpha`, `locationToggles`, `cameraApiChoice`, etc.) and `CameraScreenBridge` (110 ms polling; all actions). Action methods: photo mode, timer/repeat/focus/NR/grid/auto-level, resolution (debounced `updateForSettings(true,"",true,false)` with cached size list), white balance (manual temperature seeding), processing, settings choices/toggles (`setSettingsChoice`, `setSettingsToggle`), preview choices/toggles/ghost alpha, location toggle, settings manager/licences/misc actions, camera API restart, format/lens/exposure.
- `ModernCameraUi.kt` — attach: clears legacy elevations, black cover, brings preview + `ComposeView` (`R.id.modern_camera_ui`) forward, keeps `popup_container` on top.
- `OpenCamTheme.kt` — colors incl. `OcAccent`, `OcBarSurface`, `OcSheetSurface`, `OcMoreSheetSurface`, `OcHubBackground`, etc.

### Fork-owned non-Compose

- `ui/PreferenceSubHostFragment.kt` — framework `android.app.Fragment` (`@file:Suppress("DEPRECATION")`) hosting legacy `PreferenceSub*` screens opened from the hub; child fragment in `R.id.settings_host_container`; opaque background; `OnBackPressedCallback` pops nested child first then parent; `onDestroy` with `isRemoving` calls `MainActivity.settingsClosing()`. Tags `PREFERENCE_FRAGMENT_HOST`, args `ARG_FRAGMENT_CLASS`/`ARG_SETTINGS_ARGS`.
- `ui/QuickLensControlView.kt` — hidden legacy quick-lens controller; `selectLens` calls `MainActivity.selectBackLens` (snaps logical zoom even when already highlighted if logical zoom active), `pendingFallbackLensId` only for hidden active lens in sheet.
- `ui/ShutterPriorityControlView.kt`, `ui/CaptureFormatControlView.kt` — hidden legacy exposure/format controllers + `ExposureUiSnapshot`.
- `lens/QuickLensZoom.kt` + `lens/*` — pure FOV/zoom mapping: `relativeZoom`, `lensForZoom`, `canReachByZoom`; `QuickLensResolver`, `QuickLensSelection`, `QuickLensPreferences`, `BackLensCatalog`.
- `exposure/*`, `capture/CaptureFormat.kt` — pure exposure/capture logic.
- Tests: `app/src/test/java/com/example/opencameraui/**` (unit incl. `QuickLensZoomTest`), `app/src/androidTest/java/com/example/opencameraui/**` (6 device classes; Compose test has 4 tests).

### Upstream files modified by the fork (keep changes small)

- `net/sourceforge/opencamera/MainActivity.java`:
  - attach Compose UI; `updateModernThumbnailAnimationTarget`, `getFreeMemoryMBForHud`, `setPhotoModeForCompose`.
  - settings hub: public `openSettingsSubScreen(className)` (wraps `KeyguardUtils.requireKeyguard`), private `openSettings(subFragmentClassName)` refactor, `settingsClosing()` public, `settingsIsOpen()` checks host tag; `onPreferenceStartFragment` uses `caller.getFragmentManager()` + `R.id.settings_host_container` when nested.
  - pinch/zoom lens: `pendingQuickLensZoomId`, `findQuickLens`, `nearestZoomIndex`, `zoomToQuickLens`, `canZoomToQuickLens`, `selectBackLens` (logical zoom when reachable, physical fallback), `applyPendingQuickLensZoom()` (called from `MyApplicationInterface.cameraSetup()`), `getSelectedBackLensId()` zoom-derived.
  - GUI: `applyGuiWindowPreferences()` (keep-screen-on flag, brightness, `initImmersiveMode`).
  - Preview: `openGhostImageChooserDialogSAF` public; CHOOSE_GHOST_IMAGE_SAF_CODE result calls `DrawPreview.updateSettings()`.
  - Misc/manager: `getDefaultSettingsFilename()`, `showLoadSettingsFileChooser()`, `resetAllSettingsAndRestart()`; `launchOnlineHelp()`, `launchOnlinePrivacyPolicy()`, `launchOnlineLicences()` public.
- `net/sourceforge/opencamera/MyPreferenceFragment.java` — back callback registered on all API levels (fork; root list no longer opened from Compose UI, but fix remains for any legacy entry).
- `net/sourceforge/opencamera/MyApplicationInterface.java` — `cameraSetup()` calls `main_activity.applyPendingQuickLensZoom()`; `isRawOnly` non-RAW guard.
- `net/sourceforge/opencamera/preview/Preview.java` — fork exposure engine, RAW/template handling, `applyRequestedExposureOnPreviewStart`, etc.
- `net/sourceforge/opencamera/cameracontroller/CameraController2.java` — RAW/JPEG targets + `TEMPLATE_MANUAL`.
- `net/sourceforge/opencamera/ui/DrawPreview.java` — hides legacy time/free-memory/battery/camera-ID HUD, thumbnail animation target conversion, etc.
- `res/layout/activity_main.xml` — hidden legacy controllers remain under Compose cover; `res/values/ids.xml` (`modern_camera_ui`, `settings_host_container`), `res/values/strings.xml` (`ocui_*`, `photo_mode_desc_*`).

## Settings hub status

- **Compose-native:** Processing, On-screen GUI, Preview, Location, Settings manager, Open source licences, About & misc (replaces legacy root settings list; hub tag `settings_item_legacy`).
- **Still legacy (hosted via `PreferenceSubHostFragment`):**
  - **Photo** (`PreferenceSubPhoto`, `preferences_sub_photo.xml`) — ~40 prefs incl. resolution (dynamic), quality, image format, RAW options, save options, EXIF tags, photo stamp fields, debugging options.
  - **Video** (`PreferenceSubVideo`, `preferences_sub_video.xml`) — ~20 prefs incl. stabilisation, output format, log/profile, max duration/filesize, audio, capture rate/bitrate/FPS, 4K, flash options.
  - **Camera controls** (`PreferenceSubCameraControlsMore`, `preferences_sub_camera_controls_more.xml`) — touch capture, pause preview, shutter sound, timer beep/speak, volume keys, audio control, remote control sub-screen (`PreferenceSubRemoteCtrl`, `preferences_sub_remote_ctrl.xml`), orientation lock, save location (folder chooser), prefixes, Zulu time, haptics, show when locked, startup focus, long press, calibrate level, gallery, etc.

## Known constraints / gotchas

- Legacy View elevation ghosts: `ModernCameraUi.clearElevation` recursively zeroes elevation/translationZ.
- `ModeSwitch` row must use `fillMaxHeight()` (not `fillMaxSize()`) inside its `Surface`.
- More sheet rows are uniform 40 dp; `MoreStepperRow` label single-line ellipsis; MoreSheet uses `verticalScroll` (not LazyColumn) → tests need `performScrollTo()` for lower controls.
- `OcMoreSheetSurface = 0xB812161C` (~72%); other sheets `OcSheetSurface = 0xE012161C` (~88%); hub `OcHubBackground = 0xFF0E1217`.
- `Preview.getSupportedFocusValues()` can return null; `focusOptions()` handles it; Focus row hidden in Focus Bracketing.
- HUD preferences: legacy filters time/storage/battery/camera-ID off in `DrawPreview`; Compose `CameraHud` shows them when prefs true (defaults true). `camera_hud` node exists only when at least one is enabled/loaded.
- Device prefs inspection:
  ```powershell
  & $adb -s $env:ANDROID_SERIAL shell "run-as com.example.opencameraui cat shared_prefs/com.example.opencameraui_preferences.xml"
  ```
- Media cleanup:
  ```powershell
  & $adb -s $env:ANDROID_SERIAL shell "rm -f /sdcard/DCIM/OpenCamera/<file>"
  & $adb -s $env:ANDROID_SERIAL shell "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/DCIM/OpenCamera/<file>"
  ```
  only for files created by the session; confirm via before/after sorted listing.
- Device state at handoff: JPG, Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, default quick lenses, WB auto, show_whats_new true, Camera API Camera2, stay-awake 0, app force-stopped; installed APK is the PR #31 debug build (same code as `main` at `4e621381`). Wireless ADB connected. Ask the user again before touching the phone.

## Remaining backlog (priority order)

1. **Migrate the last three settings categories to Compose-native UI** (the user asked to continue until every menu uses the new UI):
   - **Photo** (`PreferenceSubPhoto`), **Video** (`PreferenceSubVideo`), **Camera controls** (`PreferenceSubCameraControlsMore`) + nested **Bluetooth remote control** (`PreferenceSubRemoteCtrl`).
   - Large screens with many `ListPreference`/`CheckBoxPreference`/`SwitchPreference`/`EditTextPreference`/`ArraySeekBarPreference` items, dynamic lists from `Preview` (picture sizes, video quality per camera/fps), capability-gated rows, text-entry dialogs (EXIF artist/copyright, prefixes, textstamp), folder chooser (`preference_save_location`), level calibration dialog, and remote-control sub-screen (checkboxes/water type etc.).
   - Keep all preferences reachable; apply effects live like the legacy settings close path (`updateForSettings(true, "", true, false)` for camera/controller reconfiguration, `updateForSettings(false)`/`DrawPreview.updateSettings()`/`MainUI.layoutUI()` for UI-only, restart for camera API). Reuse `SettingsChoice`/`SettingsToggle`/`PreviewChoiceCard`/`SettingsToggleRow`/`SettingsActionRow` patterns; add `ComposeSettingsPage` entries and route hub rows; remove/fold `PreferenceSubHostFragment` usage once none remain (keep file or delete with care).
   - Extend `ModernCameraScreenInstrumentedTest` hub flow to open Photo/Video/Camera controls and return; compile + test on device.
2. **Manual visual/behavior review still pending** (automated tests cover navigation/flow only):
   - Photo grid + help sheet layout, Resolution label clipping confirmation.
   - GUI choices/toggles/window effects (keep display on, max brightness, immersive mode) and visual layout.
   - Preview option changes (ghost image SAF chooser, preview size reconfigure, histogram/zebra/peaking, rotate preview) and visual layout.
   - Location geotagging + permission prompt/GPS/compass flow.
   - Settings manager Save/Restore/Reset dialogs, licence dialogs/links, online help/privacy links, camera API restart, About dialog.
   - Processing option changes actually reconfiguring camera.
   - Real-time pinch gesture highlight (test simulates `zoomTo`), WB stepper behavior, resolution stepper reconfiguring.
   - Earlier items: HUD placement/contrast + each HUD toggle off, hub layout/contrast, nested Remote control screen, NR Mode stepper in Noise Reduction mode, hub while paused/in video, rotation/font scale of hub rows, top-row spacing with `JPG+RAW` at large font scale, Share chooser manual check, landscape/tablet checks.
3. **Legacy controller cleanup + polling → StateFlow/callback**: hidden legacy views `ShutterPriorityControlView`, `CaptureFormatControlView`, `QuickLensControlView` still own prefs/state and poll at 150 ms under the cover; `CameraScreenBridge` polls at 110 ms. Extract pure controller/state objects, remove hidden XML views/polling where safe, introduce StateFlow/callback. High refactor risk; do after full UI parity.
4. **Remove legacy PopupView/legacy root usage** and dead XML/hidden controls once Photo/Video/Camera controls are Compose-native.
5. **Optional polish**: dynamic color/theme, HUD defaults/clutter evaluation, extra unit tests for new pure mapping/spec logic.
