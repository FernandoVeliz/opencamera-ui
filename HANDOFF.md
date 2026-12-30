# OpenCam UI — Handoff

_Last updated: 2026-12-30 (after PR #45 merge)_

## Project in one paragraph

OpenCam UI is an independent GPLv3 Android camera app forked from Open Camera `v1.57.1` (upstream base commit `f8e19e4ec2e4069c3802c44fbaf2960872101e98`). The upstream camera engine is kept, while the camera-facing UI and the settings hub are replaced incrementally with Jetpack Compose screens. App name and application ID are still placeholders (`OpenCam UI`, `com.example.opencameraui`).

- Repo: <https://github.com/FernandoVeliz/opencamera-ui> (`origin`)
- Upstream tracking remote: `upstream` → SourceForge Open Camera (read-only tracking)
- Device: Motorola Edge 50 Pro, Android 14, model `motorola_edge_50_pro`, wireless ADB (port changes after re-enabling wireless debugging; current run used `192.168.100.10:41365`; rediscover with `adb mdns services`)

## IMPORTANT operating constraints

- **Ask the user before running any tests on the phone.** Do not run `connectedDebugAndroidTest`, install APKs, or poke the device with `adb` unless they approve. In the 2026-12-29 sessions the user repeatedly approved full verification passes after asking; ask again for each new run.
- **Phone must be unlocked and awake for device tests.** If the screen is locked (`dumpsys window | grep mDreamingLockscreen` → `true`) or asleep, the test activity is paused/stopped, the camera never opens, and Compose tests time out in `normalizeState()` waiting for the camera controller. Ask the user to unlock, verify `mDreamingLockscreen=false` / `mWakefulness=Awake` before running.
- Never delete pre-existing user media. Before tests take a sorted baseline of `/sdcard/DCIM/OpenCamera` and only remove files that appear in the after-minus-before diff (verify with `ls -lt`). The user's current media baseline is **278 files** (includes user files such as `IMG_20261229_161259.dng`).
- Stay-awake is temporary: `adb shell svc power stayon true` before tests, and revert with `adb shell svc power stayon false` afterwards (verify `settings get global stay_on_while_plugged_in` → `0`).
- Restore device state after tests: force-stop app, JPG format (`preference_raw_no`), Auto shutter + ISO, Pause preview off, Auto-level off, Timer `0`, Grid `preference_grid_none`, default quick lenses (`quick_back_lenses_*` absent), white balance `auto`, `preference_show_whats_new=true`, Camera API Camera2, rotation settings unchanged, stay-awake 0.
- Work on short-lived branches; keep `main` buildable; use PR + CI + squash merge as before.

## Current Git state

- `main` is at `538f565d` (`feat: add customizable quick-controls strip to camera screen (#45)`), matching `origin/main`. Working tree is clean; feature branch deleted.
- Everything is merged through PR #45. Recent merged work:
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
  - PR #34 `4242ab70` — refresh handoff for current state.
  - PR #35 `83ac1a14` — Compose-native Photo, Video and Camera controls (+ nested Bluetooth remote control) settings; removed `PreferenceSubHostFragment` / `openSettingsSubScreen` / `settings_host_container`; docs + device verification.
  - PR #36 `4e49e4c6` — update handoff after PR #35 merge.
  - PR #37 `b0fd9811` — video resolution in main-screen More sheet (Video mode) + stepper value-list pickers across More/settings/ghost alpha; direct bridge index setters; tests + docs.
  - PR #38 `bbdbd667` — update handoff after PR #37 merge.
  - PR #39 `d7eeee7c` — settings hub search bar with breadcrumbed results across all settings screens + main-screen More options; tests + docs.
  - PR #40 `eb413715` — update handoff after PR #39 merge.
  - PR #41 `fbd442f4` — settings search history (recent searches persisted/clearable) + result tap scrolls/highlights target setting section across settings screens and More sheet; tests + docs.
  - PR #42 `0555d860` — update handoff after PR #41 merge.
  - PR #43 `c49e102b` — fix choice-card label overlap (PreviewChoiceCard single Column root) + layout regression assertion.
  - PR #44 `837c6d0e` — update handoff after PR #43 merge.
  - PR #45 `538f565d` — customizable quick-controls strip (default Histogram/Grid/Timer/Auto-level/Focus peaking, opt-in Zebra/Location, live toggles/pickers, collapse/expand, On-screen GUI customization + search); tests + docs.
- Latest full verification (2026-12-30, Edge 50 Pro, PR #45 branch): **133 JVM unit tests pass** (100 fork + 28 upstream + 5 `QuickLensZoomTest`), local `assembleDebug`/`assembleDebugAndroidTest` pass, `ModernCameraScreenInstrumentedTest` **5/5 pass**, full fork suite **12/12 pass** (XML `tests="12" failures="0" errors="0"`). One earlier full run had `ShutterPriorityInstrumentedTest.shutterPriorityConvergesAndRespondsToEv` fail with `TOO_DARK` at native auto shutter (ambient light flake); that class passed on immediate rerun and the next full suite passed 12/12. Three new captures from those runs (`IMG_20261230_011445.jpg`, `IMG_20261230_011545.jpg`, `IMG_20261230_011909.jpg`) were deleted and rescanned; `/sdcard/DCIM/OpenCamera` back at the 278-file baseline; stay-awake 0; device prefs restored (Histogram off, Grid none / Timer 0, Auto-level off, raw_no, Auto shutter/ISO, pause preview off), rotation 0/0, app force-stopped. No `ocui_quick_*` or search-history prefs remained after tests. Wireless ADB remained `192.168.100.10:41365`.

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
- `ModernCameraScreenInstrumentedTest` has 5 tests: `modernControlsDriveLensSheetExposureSheetAndPopup`, `modernControlsSwitchFormatLensCameraVideoAndCapture`, `pausePreviewShowsComposeTrashActionAndDeletesTheCapture`, `settingsHubOpensLegacyCategoriesAndReturnsToCamera`, `quickControlsStripTogglesCollapsesAndCustomizesFromGui`. The hub test also asserts the Photo Image format choice title sits above its option card via `boundsInRoot` (regression for `PreviewChoiceCard` needing a single vertical root Column; `PreviewChoiceCard` must not emit title and card as sibling roots because target wrappers use `Box`). The quick-controls test resets fresh defaults (`ocui_quick_controls_visible` absent, quick-control per-id keys absent, Histogram off, Grid none, Timer 0, Auto-level off), asserts default chips (`quick_control_histogram`/`grid`/`timer`, no zebra/location), toggles Histogram, Grid and Auto-level live (using `waitSelected` between clicks), long-presses Grid for `quick_grid_picker`, opens `quick_timer_picker` and picks `quick_timer_option_2` (`2s`, then restores via `quick_timer_option_0`; note the picker starts at `selectedIndex - 2`, so using index 2 keeps option 0 visible on reopen), collapses via `quick_controls_collapse` / expands via `quick_controls_expand`, searches `histogram shortcut` (content description `Histogram shortcut. Settings › On-screen GUI › QUICK CONTROLS`), opens `settings_gui`, toggles `gui_toggle_ocui_quick_control_zebra_stripes` when supported, verifies `quick_control_zebra_stripes` appears on the camera, and restores all touched prefs plus `ocui_settings_search_history` in `finally`. Helpers `waitSelected(tag, bool)` and `waitDescription(tag, expected)` cover polled `Selected` and chip content descriptions. `modernControlsDriveLensSheetExposureSheetAndPopup` also opens the Timer value picker and selects 0 → 2s → 0 via `timer_picker`/`timer_option_2`/`timer_option_0`; `modernControlsSwitchFormatLensCameraVideoAndCapture` checks the Video-mode More sheet `video_resolution` row and opens `video_resolution_picker`; the hub test opens Photo quality picker (`photo_step_preference_quality_picker`) and Preview ghost-alpha picker (`preview_ghost_alpha_picker`). The hub test also uses `settings_search`: searching `shutter sound` shows result `settings_search_result_controls_preference_shutter_sound` with breadcrumb content description `Shutter sound. Settings › Camera controls` and opens `settings_controls`; tapping the search bar after returning shows persisted `settings_search_history_0` (`shutter sound`), selecting it reruns the search, and `settings_search_history_clear` empties history; searching `histogram` opens Preview and waits until `Show a histogram` is displayed (proves scroll-to-section); searching `grid` shows both `settings_search_result_preview_preference_grid` (`Show a grid. Settings › Preview › GUIDES, HUD AND OVERLAYS`) and `settings_search_result_more_grid` (`Show a grid. Main screen › More options`); clear (`settings_search_clear`) restores categories. The hub test opens Photo, Video, Camera controls (nested remote control system Back → Camera controls, Back → hub), Processing, GUI (round-trips `preference_show_whats_new`), Preview, Location, Settings manager, Licences, and About & misc (`settings_item_legacy` → `settings_misc`, closed via `onBackPressedDispatcher.onBackPressed()`), returning to the hub/camera with no legacy preference fragment opened. Test tags for new screens: `settings_photo`, `settings_video`, `settings_controls`, `settings_remote_control`, rows `photo_choice_*`/`photo_toggle_*`/`photo_text_*`/`photo_step_*`, `video_choice_*`/`video_toggle_*`/`video_step_*`, `controls_choice_*`/`controls_toggle_*`/`controls_text_*`/`controls_step_*`/`controls_action_*`, `remote_choice_*`/`remote_toggle_*`/`remote_action_*`, value-picker tags `<tag>_picker`/`<tag>_option_<index>`/`<tag>_picker_close` (`timer`, `resolution`, `video_resolution`, `white_balance`, `nr_mode`, `focus`, `repeat`, `grid`, `preview_ghost_alpha`, and `<prefix>_step_<key>`), search tags `settings_search`/`settings_search_clear`/`settings_search_result_<id>`, and text dialog tags `<prefix>_text_input`/`_ok`/`_cancel`.
- `LensProbeInstrumentedTest` logs `SWITCHED quick lens id=...` with zoom ratio/supportsZoom; on the Edge 50 Pro logical zoom reaches 0.63x/1.0x/2.73x for the three lenses, all quick-lens taps stay logical (`prefPhysical=null`).
- Phone locked/asleep failure mode: two Compose tests time out at `normalizeState()` (25 s) with no camera connect in logcat; unlock and rerun.

## Architecture / file map

### Compose UI (`app/src/main/java/com/example/opencameraui/ui/compose/`)

- `ModernCameraScreen.kt` — main Compose camera UI and settings hub screens:
  - Top bar (40 dp): icon-only flash button (`modern_flash`, mode in contentDescription/toast), `PHOTO | VIDEO` `ModeSwitch` (`mode_photo`/`mode_video`), inline format cycle pill (`format_cycle`: tap cycles JPG→RAW→JPG+RAW, long-press opens Format sheet), More (`modern_more`), Settings (`modern_settings`).
  - Quick controls strip (`quick_controls_strip`) at top below the bar: horizontally scrollable 36 dp chips `quick_control_<id>` for enabled/supported shortcuts in order Histogram, Grid, Timer, Auto-level, Focus peaking, Zebra, Location (`QuickControl` model, `quickControls`/`quickControlToggles`/`quickControlsVisible` in state). Active chips use `OcAccent` fill + `OcOnAccent` text and `Selected` semantics; inactive use `OcBarSurface` + border. Tapping calls `bridge.toggleQuickControl(id)` (Histogram/Grid/Focus peaking/Zebra remember last non-off values in `ocui_quick_histogram_last`/`ocui_quick_grid_last`/`ocui_quick_focus_peaking_last`/`ocui_quick_zebra_last`; Auto-level toggles `auto_stabilise`; Location calls `setLocationToggle`/`initLocation`); Timer chip shows `Timer · <value>` and opens `quick_timer_picker`; Grid long-press opens `quick_grid_picker`. Collapse button `quick_controls_collapse` sets `ocui_quick_controls_visible=false` and shows `quick_controls_expand` pill at top-right; HUD top offset is 106 dp while strip shown, 66 dp otherwise. Defaults enabled: Histogram, Grid, Timer, Auto-level, Focus peaking (all except Histogram active-state off by default; Histogram/Focus peaking/Zebra gated by `supportsPreviewBitmaps()`, Auto-level by `supportsAutoStabilise()`); Zebra and Location opt-in.
  - `CameraHud` (`camera_hud`) top-left below bar (or below quick strip when shown), honours legacy show-time/free-memory/battery/multi-camera-ID prefs; time 1 s, battery/storage 15 s, storage off UI thread via `MainActivity.getFreeMemoryMBForHud()`.
  - Quick-lens pill (`quick_lens_pill`) with labels from FOV (`0.6x · 1x · 3x`) + Edit → Lens sheet; highlight follows `getSelectedBackLensId()` (zoom-derived on logical camera).
  - Exposure sliders (`exposure_panel`): transparent Column, no background/border, over viewfinder; `SteppedSlider` draws ticks per step (taller quarter ticks); `SliderStepLabels`/`sliderMilestones()` show up to 5 shutter-speed / ISO milestone labels; value labels `S Auto`/`1/60s`/`ISO Auto`; small `AUTO` buttons; warning line only when `statusColor == OcWarning`; tags `shutter_slider`, `iso_slider`, `shutter_auto`, `iso_auto`.
  - Capture bar: gallery thumbnail (`gallery`, reports window bounds → `updateModernThumbnailAnimationTarget`), Canvas shutter (`shutter`), switch camera (`switch_camera`).
  - Pause preview overlay (`pause_actions`, `pause_trash`, `pause_share`, `pause_saving`).
  - Sheets via `SheetPanel` (transparent tap-outside, no scrim): Format (`format_sheet`, `format_option_JPG/RAW/JPG_RAW`, `sheet_done`), Lenses (`lens_sheet`, `lens_row_<id>`, `lens_reset`), More (`more_sheet`, transparent ~72% `OcMoreSheetSurface`), Photo mode help (`photo_mode_help_sheet`, `photo_mode_help_done`).
  - `MoreSheet`: `PHOTO MODE` header with `?` help button (`photo_mode_help`); two-column 40 dp short-label photo-mode grid (`photo_mode_<shortKey>`, contentDescription `<full label>: <description>`, `Selected` semantics); **Resolution** stepper in Photo mode (`resolution`, label `ocui_more_resolution`, values `W x H (MP)`); **Video resolution** stepper in Video mode (`video_resolution`, entries from `Preview.getSupportedVideoQuality()`/`getCamcorderProfileDescription()`, per-camera/high-speed key, applies via `updateForSettings(true, "", true, false)`); **White balance** stepper (`white_balance`); NR Mode stepper (`nr_mode`, only in Noise Reduction mode); Timer (`timer`), Focus (`focus`, hidden in Focus Bracketing), Repeat (`repeat`, photo only), Grid (`grid`); Auto-level row (`more_auto_level`); All settings row (`more_all_settings` → hub). `MoreStepperRow` labels use single-line ellipsis; its value text is clickable and opens `StepperValuePickerDialog` (`<tag>_picker`, `<tag>_option_<index>`, `<tag>_picker_close`) listing all values; arrows still step one at a time. The picker also backs `SettingsStepperRow` (`<prefix>_step_<key>`) and Preview ghost-image opacity (`preview_ghost_alpha`).
  - `PhotoModeHelpSheet`: lists supported photo modes with full label + `photo_mode_desc_*` text; rows `photo_mode_help_row_<shortKey>`.
  - Settings hub (`settings_hub`, `settings_back`): opaque `OcHubBackground`; category rows tags `settings_item_photo`, `settings_item_video`, `settings_item_controls`, `settings_item_preview`, `settings_item_gui`, `settings_item_location`, `settings_item_processing`, `settings_item_manager`, `settings_item_licences`, `settings_item_legacy` (title "About & misc"). Every row routes directly to a `ComposeSettingsPage` (no legacy fragment launch). A search bar (`settings_search`, clear `settings_search_clear`) filters `buildSettingsSearchEntries()` across all Compose settings screens + main-screen More options; result rows are `settings_search_result_<id>` with title + breadcrumb (`Settings › Category › Section`, `Settings › Camera controls › Bluetooth LE remote control`, or `Main screen › More options`); tapping opens the category/remote screen or closes the hub and opens the More sheet, sets `settingsTarget`, and the target screen/More sheet scrolls to the matching row via a `BringIntoViewRequester` and outlines it in `OcAccent`; no-results text shows the query. Tapping the focused, empty search field shows persisted recent searches (`settings_search_history_<index>`, clear action `settings_search_history_clear`), stored by `CameraScreenBridge.recordSettingsSearch()`/`clearSettingsSearchHistory()` in SharedPreferences key `ocui_settings_search_history` (newline-separated, max 10, deduped case-insensitively); searches record on IME Search and result taps, and history rows rerun the query.
  - Compose-native settings pages (`settingsPage` enum: PHOTO, VIDEO, CONTROLS, REMOTE_CONTROL, PROCESSING, GUI, PREVIEW, LOCATION, SETTINGS_MANAGER, LICENCES, MISC + BackHandler: Back returns to hub, except REMOTE_CONTROL returns to CONTROLS; second Back returns camera):
    - `PhotoSettingsScreen` (`settings_photo`) — full `preferences_sub_photo.xml` parity via a shared `SettingsItemsScreen` renderer (`SettingsItem.Choice/Toggle/Text/Stepper/Action/Section`), tags `photo_choice_*`/`photo_toggle_*`/`photo_text_*`/`photo_step_*`; dynamic resolution list from `Preview.getSupportedPictureSizes(false)` with aspect/MP/burst labels and `PreferenceKeys.getResolutionPreferenceKey()`, Optimise focus, Save preview shots, quality stepper 1–100, image format with JPEG-R fallback, RAW + bracketing toggles, NR save, HDR save/tonemap/contrast, Expo bracketing count/stops, Panorama crop/save, front mirror, remove device EXIF, Compose text dialogs for EXIF artist/copyright/custom text, stamp choices/font-size stepper/colour/style, Camera2 debugging toggles; RAW yes/only shows first-use `raw_info` Compose dialog with Don't show again (`done_raw_info`).
    - `VideoSettingsScreen` (`settings_video`) — full `preferences_sub_video.xml` parity: dynamic video quality (per camera/physical/high-speed key, `getCamcorderProfileDescription`), video stabilization (capability-gated), output format (HEVC filtered pre-N), picture profile + gamma stepper (hidden when unsupported, gamma enabled only for `gamma`), max duration/restart/max filesize/restart-on-max, record audio + source/channels (disabled when audio off), lock video, subtitles (MediaStore/SAF gating), debugging bitrate/dynamic FPS (Camera2 capability query + High Speed labels, per-camera key)/force 4K/low-power check/video flash; tags `video_choice_*`/`video_toggle_*`/`video_step_*`.
    - `ControlsSettingsScreen` (`settings_controls`) — full `preferences_sub_camera_controls_more.xml` parity: touch capture, pause preview, shutter sound (gated), timer beep/speak, volume keys, audio control + sensitivity stepper (enabled only for Loud noise), remote-control action (API 31+), lock orientation, save-location action (`MainActivity.openSaveLocationPicker()` → scoped dialog / SAF tree / folder chooser without closing preview), using SAF toggle (`requestSafSaveLocation()` when enabling), photo/video prefixes (text dialogs), Zulu filename time, milliseconds, haptics, show-when-locked, startup focus, long-press, calibrate-level action (Compose dialog → `calibrateLevelAngle()`/`resetLevelAngleCalibration()`), debugging gallery; tags `controls_choice_*`/`controls_toggle_*`/`controls_text_*`/`controls_step_*`/`controls_action_*`.
    - `RemoteControlSettingsScreen` (`settings_remote_control`, nested under Camera controls) — full `preferences_sub_remote_ctrl.xml` parity: enable BLE remote (starts/stops `BluetoothRemoteControl`), remote type, select remote device action (launches `DeviceScanner`; current address summary), remote video mode (API N+), disconnect screen dim, saltwater depth (`MainActivity.updateWaterDensity()`); non-enable rows disabled while remote control is off; tags `remote_choice_*`/`remote_toggle_*`/`remote_action_*`.
    - `ProcessingSettingsScreen` (`settings_processing`) — Anti-banding / Edge mode / Noise reduction option lists from Preview supported values with `MainUI` labels; selecting calls `updateForSettings(true, "", true, false)`.
    - `GuiSettingsScreen` (`settings_gui`) — UI placement / immersive mode choices + all `preferences_sub_gui` toggles with capability gating; window group via `MainActivity.applyGuiWindowPreferences()`; others refresh `OnScreenIcons.updateOnScreenIcons()`, `MainUI.layoutUI()`, `DrawPreview.updateSettings()`. Adds a `QUICK CONTROLS` section rendering `quickControlToggles` (master `ocui_quick_controls_visible` + per-shortcut `ocui_quick_control_<id>`, tags `gui_toggle_<key>` via `SettingsToggleRow`) through `bridge.setQuickControlToggle` (no camera reconfiguration); these toggles are indexed in settings search under `Settings › On-screen GUI › QUICK CONTROLS` and support target highlight/scroll (`BringIntoViewRequester`).
    - `PreviewSettingsScreen` (`settings_preview`) — sections PREVIEW / GUIDES,HUD,OVERLAYS / ON-SCREEN INDICATORS; ghost image + alpha stepper (`preview_ghost_alpha_*`), focus assist (Camera2), rotate preview, histogram, zebra, focus peaking, angle color, grid, crop guide, indicator toggles; tags `preview_choice_<key>_<value>`, `preview_toggle_<key>`. Ghost `preference_ghost_image_selected` calls `MainActivity.openGhostImageChooserDialogSAF(true)`.
    - `LocationSettingsScreen` (`settings_location`) — 4 toggles (`location_toggle_<key>`); geotagging/compass call `MainActivity.initLocation()`; require-location disabled while geotagging off.
    - `SettingsManagerScreen` (`settings_manager`) — Save/Restore/Reset action rows (`settings_manager_action_<key>`) with Compose `AlertDialog`s; uses `MainActivity.getDefaultSettingsFilename()`, `showLoadSettingsFileChooser()`, `resetAllSettingsAndRestart()`.
    - `LicencesScreen` (`settings_licences`) — asset licence dialogs (`licence_dialog_ok`) + online licences (`licences_row_preference_licence_*`).
    - `MiscSettingsScreen` (`settings_misc`) — Camera API choice (`misc_choice_preference_camera_api_*`), Online help (`misc_action_preference_online_help`), Privacy policy dialog (`misc_action_preference_privacy_policy`), About dialog (`misc_action_preference_about`).
- `CameraScreenState.kt` — `CameraScreenState` (fields incl. `SettingsChoice` with `enabled`, `SettingsToggle`, `SettingsText`/`SettingsStepper`/`SettingsAction`, sealed `SettingsItem`, `ProcessingChoice`, `PhotoModeOption(shortLabel,label,description)`, `processingChoices`, `guiChoices/guiToggles`, `quickControlToggles`/`quickControls`/`quickControlsVisible` + `QuickControl`, `previewChoices/previewToggles`, `ghostImageAlpha`, `locationToggles`, `cameraApiChoice`, `settingsSearchHistory`, `photoItems`, `videoItems`, `controlsItems`, `remoteItems`, `videoResolutionEntries`/`videoResolutionIndex`, etc.) and `CameraScreenBridge` (110 ms polling; all actions). Search history lives in SharedPreferences `ocui_settings_search_history` via `parseSettingsSearchHistory`/`recordSettingsSearch`/`clearSettingsSearchHistory`. Quick-control preferences/constants live at the top of `CameraScreenState.kt` (`QUICK_CONTROLS_VISIBLE_KEY = "ocui_quick_controls_visible"`, `quickControlEnabledKey(id) = "ocui_quick_control_<id>"`, last-mode keys `ocui_quick_*_last`); `toggleQuickControl(id)` reuses `setPreviewChoice`/`setLocationToggle`/`toggleAutoStabilise` for live updates, and `setPreviewChoice` records the last non-off Histogram/Grid/Focus peaking/Zebra value. `setQuickControlsVisible` and `setQuickControlToggle` only write prefs (Compose polls them; no camera reconfigure). New builders cache capability flags, picture sizes, video quality/FPS lists, and save-location display across camera reconfiguration; dynamic resolution/video quality/FPS keys match legacy preference keys. Action methods: photo mode, timer/repeat/focus/NR/grid/auto-level + direct index setters (`selectTimer`, `selectRepeat`, `selectFocus`, `selectNrMode`, `selectResolution`, `selectWhiteBalance`, `selectGrid`), video resolution (`stepVideoResolution`/`selectVideoResolution`; state exposes cached video quality entries/index), white balance (manual temperature seeding), processing, GUI settings (`setSettingsChoice`, `setSettingsToggle`), preview choices/toggles/ghost alpha (`stepGhostImageAlpha`/`setGhostImageAlpha`), location toggle, **photo** (`setPhotoChoice`/`setPhotoToggle`/`setPhotoText`/`stepPhotoStepper`/`setPhotoStepperIndex`, RAW-info dialog helpers, camera reconfig for resolution/quality/format/RAW/bracketing/HDR-save/Expo/Camera2 debug; `updateForSettings(false)` for pre-shots/NR-save/panorama-save/remove-EXIF; UI refresh for stamp/EXIF/mirror), **video** (`setVideoChoice`/`setVideoToggle`/`stepVideoStepper`/`setVideoStepperIndex`; camera update for quality/stabilization/format/log/gamma/bitrate/fps/force-4K; `updateForSettings(false)` for duration/restart/filesize; UI refresh for audio/lock/subtitle/battery/flash), **controls** (`setControlsChoice`/`setControlsToggle`/`setControlsText`/`stepControlsStepper`/`setControlsStepperIndex`/`openSaveLocationPicker`/`calibrateLevelAngle`/`resetLevelAngleCalibration`; SAF toggle requests folder chooser; show-when-locked window flag; orientation refresh; audio listener stop + `updateForSettings(false)`; gallery/haptics/ms/long-press significant refresh), **remote** (`setRemoteChoice`/`setRemoteToggle`/`onRemoteAction`; BLE start/stop, water density, DeviceScanner launch), settings manager/licences/misc actions, camera API restart, format/lens/exposure.
- `ModernCameraUi.kt` — attach: clears legacy elevations, black cover, brings preview + `ComposeView` (`R.id.modern_camera_ui`) forward, keeps `popup_container` on top.
- `OpenCamTheme.kt` — colors incl. `OcAccent`, `OcBarSurface`, `OcSheetSurface`, `OcMoreSheetSurface`, `OcHubBackground`, etc.

### Fork-owned non-Compose

- `ui/PreferenceSubHostFragment.kt` — **removed** in the remaining-settings migration (no hub categories use legacy fragments); `res/values/ids.xml` now only defines `modern_camera_ui`.
- `ui/QuickLensControlView.kt` — hidden legacy quick-lens controller; `selectLens` calls `MainActivity.selectBackLens` (snaps logical zoom even when already highlighted if logical zoom active), `pendingFallbackLensId` only for hidden active lens in sheet.
- `ui/ShutterPriorityControlView.kt`, `ui/CaptureFormatControlView.kt` — hidden legacy exposure/format controllers + `ExposureUiSnapshot`.
- `lens/QuickLensZoom.kt` + `lens/*` — pure FOV/zoom mapping: `relativeZoom`, `lensForZoom`, `canReachByZoom`; `QuickLensResolver`, `QuickLensSelection`, `QuickLensPreferences`, `BackLensCatalog`.
- `exposure/*`, `capture/CaptureFormat.kt` — pure exposure/capture logic.
- Tests: `app/src/test/java/com/example/opencameraui/**` (unit incl. `QuickLensZoomTest`), `app/src/androidTest/java/com/example/opencameraui/**` (6 device classes; Compose test has 5 tests).

### Upstream files modified by the fork (keep changes small)

- `net/sourceforge/opencamera/MainActivity.java`:
  - attach Compose UI; `updateModernThumbnailAnimationTarget`, `getFreeMemoryMBForHud`, `setPhotoModeForCompose`.
  - settings: `openSettingsLegacy()` (renamed private root-open path; public `openSettings()` wraps it for legacy entry points), `settingsClosing()` public, `settingsIsOpen()` checks `getPreferenceFragment()` only; `openSettingsSubScreen` and `PreferenceSubHostFragment` host branch removed; `onPreferenceStartFragment` adds nested legacy fragments to `android.R.id.content` directly.
  - pinch/zoom lens: `pendingQuickLensZoomId`, `findQuickLens`, `nearestZoomIndex`, `zoomToQuickLens`, `canZoomToQuickLens`, `selectBackLens` (logical zoom when reachable, physical fallback), `applyPendingQuickLensZoom()` (called from `MyApplicationInterface.cameraSetup()`), `getSelectedBackLensId()` zoom-derived.
  - GUI: `applyGuiWindowPreferences()` (keep-screen-on flag, brightness, `initImmersiveMode`).
  - Preview: `openGhostImageChooserDialogSAF` public; CHOOSE_GHOST_IMAGE_SAF_CODE result calls `DrawPreview.updateSettings()`.
  - Misc/manager: `getDefaultSettingsFilename()`, `showLoadSettingsFileChooser()`, `resetAllSettingsAndRestart()`; `launchOnlineHelp()`, `launchOnlinePrivacyPolicy()`, `launchOnlineLicences()` public.
  - Photo/Video/Camera controls helpers: `getSaveLocationDisplay()`, `openSaveLocationPicker()` (SAF / scoped-storage dialog / folder chooser without closing preview), `requestSafSaveLocation()`, `applyShowWhenLockedPreference()`, `updateWaterDensity()`, `openRemoteDeviceScanner()`, `isVideoSubtitlePreferenceEnabled()`, `calibrateLevelAngle()`, `resetLevelAngleCalibration()`.
- `net/sourceforge/opencamera/MyPreferenceFragment.java` — back callback registered on all API levels (fork; root list no longer opened from Compose UI, but fix remains for any legacy entry).
- `net/sourceforge/opencamera/MyApplicationInterface.java` — `cameraSetup()` calls `main_activity.applyPendingQuickLensZoom()`; `isRawOnly` non-RAW guard.
- `net/sourceforge/opencamera/preview/Preview.java` — fork exposure engine, RAW/template handling, `applyRequestedExposureOnPreviewStart`, etc.
- `net/sourceforge/opencamera/cameracontroller/CameraController2.java` — RAW/JPEG targets + `TEMPLATE_MANUAL`.
- `net/sourceforge/opencamera/ui/DrawPreview.java` — hides legacy time/free-memory/battery/camera-ID HUD, thumbnail animation target conversion, etc.
- `res/layout/activity_main.xml` — hidden legacy controllers remain under Compose cover; `res/values/ids.xml` (`modern_camera_ui` only; `settings_host_container` removed), `res/values/strings.xml` (`ocui_*`, `photo_mode_desc_*`).

## Settings hub status

- **Compose-native (all hub categories):** Photo, Video, Camera controls + nested Bluetooth remote control, Preview, On-screen GUI, Location, Processing, Settings manager, Open source licences, About & misc (replaces legacy root settings list; hub tag `settings_item_legacy`). No legacy preference fragment is launched from the hub; `PreferenceSubHostFragment` was removed.
- **Legacy code retained but not reached from the hub:** upstream `PreferenceSub*` fragments/XML and `MyPreferenceFragment` root remain for upstream-compatible `MainActivity.openSettings()` legacy entry points (shortcut/legacy paths). If deciding to remove those later, clean up `preferences.xml` and the `PreferenceSub*` classes together.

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
- Device state at handoff (after the 2026-12-30 quick-controls device run): JPG (`preference_raw_no`), Auto shutter + ISO, Pause preview off, Auto-level off, Timer 0, Grid none, Histogram off (`preference_histogram_off`), default quick lenses, WB auto, show_whats_new true, Camera API Camera2, no `ocui_quick_*` or search-history prefs, rotation accelerometer_rotation 0 / user_rotation 0, stay-awake `false` (`settings get global stay_on_while_plugged_in` → `0`), app force-stopped; installed APK is the `feat/quick-controls-strip` debug build (based on `main` at `837c6d0e`). Media baseline `/sdcard/DCIM/OpenCamera` = 278 files. Wireless ADB was connected as `192.168.100.10:41365` (port may change on re-enable). Ask the user again before touching the phone.

## Remaining backlog (priority order)

1. **Manual visual/behavior review of the newly migrated settings screens** (automated tests cover navigation/flow and picker presence only):
   - Quick controls strip: chip/strip visual styling and spacing at different widths/font scales, horizontal scroll affordance (default 5 chips overflow a phone width), collapsed pill placement, HUD offset below the strip, the Location permission prompt from a quick chip, and the highlighted/scrolled Quick controls search target in On-screen GUI.
   - Settings hub search: field styling/keyboard/IME behavior, recent-search list/clear-history visuals, target highlight/scroll animation on each category/More sheet, long result lists and touch targets, breadcrumb wrapping at large font scale/landscape, and search-result navigation into the main-screen More sheet.
   - Main-screen More: actually selecting a different Video resolution in Video mode and observing viewfinder/recording reconfiguration; value-list picker visuals/scroll for long lists (photo/video resolution, quality, Timer, etc.).
   - Photo: each preference change/effect, dynamic resolution list, image format/RAW/bracketing/HDR/Expo/panorama gating, EXIF/text dialog input, RAW first-use dialog + Don't show again, stamp/font controls, debugging toggles, long-list scroll/layout.
   - Video: each preference change/effect, dynamic video quality + fps lists per lens/fps, log/gamma dependency, audio source/channels dependency, subtitle gating, debugging bitrate/fps/4K/battery/flash, long-list scroll/layout.
   - Camera controls: save-location dialog (scoped / folder chooser) and SAF toggle flow, prefix text dialogs, show-when-locked, lock orientation, audio control/sensitivity + listener stop, level calibration dialog actions, gallery option, long-list scroll/layout.
   - Bluetooth remote control: enable start/stop, remote device scanner launch/return, type/video-mode/dim/water dependencies and summary update.
   - Earlier pending items: Photo grid + help sheet layout, Resolution label clipping, GUI choices/toggles/window effects, Preview option changes/visuals, Location geotagging permission/GPS/compass, Settings manager dialogs, licences/links, camera API restart, About dialog, Processing reconfiguration, pinch highlight, WB/resolution steppers, HUD placement/toggles, hub layout/contrast, NR Mode stepper, hub while paused/in video, rotation/font scale, top-row spacing with `JPG+RAW`, Share chooser, landscape/tablet checks.
2. **Legacy controller cleanup + polling → StateFlow/callback**: hidden legacy views `ShutterPriorityControlView`, `CaptureFormatControlView`, `QuickLensControlView` still own prefs/state and poll at 150 ms under the cover; `CameraScreenBridge` polls at 110 ms. Extract pure controller/state objects, remove hidden XML views/polling where safe, introduce StateFlow/callback. High refactor risk; do after full UI parity.
3. **Remove legacy PopupView/legacy root usage** and dead XML/hidden controls. Legacy `PreferenceSub*`/`MyPreferenceFragment` root are no longer reached from the Compose hub but remain for legacy `MainActivity.openSettings()` paths; remove with care if that fallback is retired.
4. **Optional polish**: dynamic color/theme, HUD defaults/clutter evaluation, extra unit tests for new pure mapping/spec logic, and per-setting widget polish (e.g. compact dropdown/slider dialogs for very long option lists on the new Photo/Video screens).
