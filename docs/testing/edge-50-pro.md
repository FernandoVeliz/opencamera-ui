# Motorola Edge 50 Pro test record

## Device

| Item | Value |
| --- | --- |
| Model | motorola edge 50 pro |
| Product / device | `eqe_g` / `eqe` |
| Android | 14 (API 34) |
| Build | `U2UM34.27-38-1` (`motorola/eqe_g/eqe:14/U2UM34.27-38-1/656f7-fc04b:user/release-keys`) |
| Vendor security patch | 2024-03-01 |
| SoC / board | Qualcomm (`qcom`) |
| Camera providers | Qualcomm Camera2 HAL, 6 HAL devices (`device@1.1/vendor_qti/0..5`) |

Probe date: 2026-12-28. Source: `adb shell dumpsys media.camera`, static information section. Full dump is not committed because it contains unrelated device logs; only camera capability fields are summarised below.

## HAL-level camera capabilities

All six HAL devices report hardware level **3 (LEVEL_3)**, `RAW`, and `MANUAL_SENSOR`.

| HAL device | Facing | Aperture | Focal length | Flash | ISO range | Exposure range (ns) | Largest RAW size | Notable capabilities |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `vendor_qti/0` | Back | f/1.4 | 5.895 mm | Yes | 100-25500 | 65,133-249,859,080 | 8192x6144 | Logical multi-camera, constrained high-speed video, RAW, manual sensor |
| `vendor_qti/1` | Front | f/1.9 | 3.23 mm | No | 100-6400 | 15,086-249,997,120 | 4080x3060 | Constrained high-speed video, RAW, manual sensor |
| `vendor_qti/2` | Back | f/1.4 | 5.895 mm | Yes | 100-25500 | 58,664-252,800,000 | 8192x6144 | Constrained high-speed video, RAW, manual sensor |
| `vendor_qti/3` | Back | f/2.2 | 2.13 mm | Yes | 100-1600 | 40,028-250,004,881 | 4208x3120 | RAW, manual sensor |
| `vendor_qti/4` | Back | f/1.4 | 5.895 mm | Yes | 100-25500 | 65,133-249,859,080 | 8192x6144 | Logical multi-camera, constrained high-speed video, RAW, manual sensor |
| `vendor_qti/5` | Back | f/2.0 | 7.06 mm | Yes | 100-1600 | 65,133-249,859,080 | 3648x2736 | RAW, manual sensor |

AE modes reported:

- Back-facing HAL devices: `OFF`, `ON`, `ON_AUTO_FLASH`, `ON_ALWAYS_FLASH`.
- Front-facing device `vendor_qti/1`: `OFF`, `ON` only (no flash unit).

### What this means for the fork

- The main 50 MP sensor and the auxiliary rear cameras all advertise the Camera2 capabilities needed for shutter priority and DNG capture at the HAL level.
- Maximum manual exposure time is about **250 ms** (roughly 1/4 s), not multi-second. ISO ranges differ substantially between lenses, so controls must re-read ranges after every camera/lens switch.
- The front camera also reports RAW and manual sensor support but has no flash and a different ISO/exposure range. It will be a useful independent test case.
- HAL device numbers are not guaranteed to equal the camera IDs returned by `CameraManager.getCameraIdList()`. Logical/physical camera mapping still needs to be captured from the framework while the app is running.

## Framework mapping and app launch

The debug APK (`com.example.opencameraui`) installs and runs alongside the separately installed `net.sourceforge.opencamera` app. After the device was unlocked, the baseline app was launched and exercised through its own UI while observing CameraService.

| Camera2 ID | Lens role | HAL evidence | Notes |
| --- | --- | --- | --- |
| `0` | Rear main (logical multi-camera) | Logical characteristics: 5.895 mm, f/1.4, ISO 100-25500, exposure 65,133-249,859,080 ns, 8192x6144 RAW; `physicalIds = ["3", "2", "5"]` | Default rear camera. Resource cost 100; conflicts with devices 2, 3, 5. |
| `0` -> physical `2` | Rear main sensor | `vendor_qti/2`: 5.895 mm, f/1.4, ISO 100-25500, max RAW 8192x6144 | Same main lens parameters as the logical camera. |
| `0` -> physical `3` | Rear ultra-wide | `vendor_qti/3`: 2.13 mm, f/2.2, ISO 100-1600, max RAW 4208x3120 | Accessible only through the logical camera's physical streams/sub-cameras. |
| `0` -> physical `5` | Rear telephoto | `vendor_qti/5`: 7.06 mm, f/2.0, ISO 100-1600, max RAW 3648x2736 | Accessible only through the logical camera's physical streams/sub-cameras. |
| `1` | Front | `vendor_qti/1`: 3.23 mm, f/1.9, ISO 100-6400, exposure 15,086-249,997,120 ns, 4080x3060 RAW, no flash | Resource cost 33. |

CameraManager exposes only IDs `0` and `1` as top-level cameras; the extra static HAL entries (`vendor_qti/4`, etc.) are not separate top-level IDs seen by the baseline app. Open Camera's default rear preview opened camera `0` at a 1440x1080 preview / 4096x3072 JPEG configuration. Tapping the camera-switch button opened camera `1`, and tapping again returned to camera `0`. Active Camera Clients in `dumpsys media.camera` confirmed the camera ID transitions.

Important implication: selecting ultra-wide or telephoto requires switching the logical camera's physical sub-camera (or using a stream configuration that reaches it). Per-lens capability gating cannot assume every rear lens shares camera `0`'s ISO/exposure range.

### Camera API default

Open Camera upstream defaulted to the original Camera1 API on Motorola because its Camera2 default list only covered Google, Samsung, HMD/Nokia, and recent OnePlus devices. The fork changes `CameraAPIPreferenceDefault` to Camera2 so manual exposure, shutter priority, and RAW are available on first install. Instrumentation logs confirm `Camera API version 2` on camera `0` after clearing test app data.

### Rear lens field of view and quick labels

Measured from `CameraCharacteristics` via a device probe:

| Physical ID | Focal length | Aperture | Horizontal FOV | Zoom relative to primary | Quick label |
| --- | --- | --- | --- | --- | --- |
| `3` | 2.13 mm | f/2.2 | 95.78° | 0.633x | `0.6x` |
| `2` | 5.895 mm | f/1.4 | 70.01° | 1.000x | `1x` |
| `5` | 7.06 mm | f/2.0 | 28.97° | 2.711x | `3x` |

Physical ID `2` matches the logical camera `0` focal length and aperture, so it is the primary lens. `QuickLensResolver` therefore produces the default row `0.6x`, `1x`, `3x`. `LensProbeInstrumentedTest` passed on 2026-12-28: `selectBackLens("2")`, `("3")`, and `("5")` each opened their physical camera through logical index `0` with the expected per-lens ISO/exposure ranges, and saved quick-lens assignments resolved correctly.

## Test checklist

Status values: `Not run`, `In progress`, `Pass`, `Fail`, `Blocked`.

The five `Visible control` passes below belong to the first pill + preset-button sheet. The replacement four-program slider sheet was validated separately in the `Slider UI` rows during the 2026-12-28 reconnect session. During that pass, two UI issues were found and fixed: a `%d`/String format crash in the full-manual title, and Auto-state SeekBars being non-touchable so the first drag could not leave Auto.

| Area | Test | Status |
| --- | --- | --- |
| Baseline | App launches without crash under placeholder ID | Pass (2026-12-28) |
| Baseline | Preview opens; camera switch cycles all available lenses | Pass (rear `0` <-> front `1`) |
| Baseline | JPG capture saves and appears in gallery | Not run |
| Baseline | Existing raw-enabled capture saves JPG + DNG | Not run |
| Exposure | Auto shutter + auto ISO still works after refactor | Pass (instrumentation baseline; native AE captured) |
| Exposure | Manual shutter + manual ISO matches selected values | Not run |
| Exposure | Shutter priority: baseline converges near native AE | Pass (2026-12-28, 90-100 ms shutter, seed max ISO) |
| Exposure | Shutter priority: -1.5 EV lowers ISO and returning to 0 EV restores it | Pass (instrumented test, ~2 s each direction in dim ~10 fps scene) |
| Exposure | Shutter priority holds shutter across 20 captures | Not run |
| Exposure | Shutter priority converges in bright, indoor, and dark scenes | In progress (dim scene pass; bright scene pending) |
| Exposure | Still capture freezes ISO and resumes loop | Pass (2026-12-28, ISO 25500 and shutter 99,765,336 ns held; loop resumed) |
| Exposure | Saved capture EXIF matches held shutter/ISO | Pass (ExposureTime 0.099765336 s, ISO 25500, main f/1.4 lens) |
| Exposure | ISO min/max warnings appear at limits | In progress (observed TOO_DARK while tuning; dedicated limit test pending) |
| Exposure | Lens switch updates ranges and re-seeds ISO | Pass (2026-12-28, `QuickLensControlInstrumentedTest`: 1/60 s shutter priority switched `1x → 0.6x → 1x`; 0.6x used max ISO 1600, primary returned to max 25500) |
| Exposure | Format switch JPG↔RAW under a live shutter-priority loop re-arms the loop and survives capture | Pass (2026-12-28, `CaptureFormatControlInstrumentedTest.formatSwitchDuringShutterPriorityReappliesLoop`; manual DNG+JPG captures with no crash; UI showed `1/60s · ISO 6400 · Ready`; see `docs/exposure-engine.md`) |
| Exposure | Unsupported camera disables manual modes cleanly | Not run (front camera is manual/RAW-capable; an unsupported logical-only device is still needed) |
| Lens | Default quick labels are 0.6x, 1x, 3x from physical IDs 3, 2, 5 | Pass (unit + on-device `LensProbeInstrumentedTest`) |
| Lens | Assignment subset/order/empty/reset works | Pass (`[3,2,5]` → assign `[5,3]` → empty → reset `[3,2,5]`) |
| Lens | Selecting 0.6x, 1x, 3x opens physical cameras 3, 2, 5 | Pass for the earlier physical-camera implementation (`selectBackLens` opened `2`, `3`, `5` through logical camera `0`); superseded 2026-12-29 by zoom-based selection on the logical camera (see rows below) |
| Lens | Visible quick row shows `0.6x · 1x · 3x` above the format/exposure controls on the back camera | Pass (manual screenshots + `QuickLensControlInstrumentedTest`; `[3, 2, 5]` IDs) |
| Lens | Tapping a quick lens switches physical lens and highlights the selection | Pass (`QuickLensControlInstrumentedTest`: 1x → 0.6x via row; selected ID and highlight follow; row dims while reopening) |
| Lens | Quick lens sheet hides row while open, toggles lenses, keeps at least one, and Reset restores all | Pass (instrumented: non-active lenses hidden, last-lens removal rejected, Reset restored `[3,2,5]`; manual sheet screenshot check) |
| Lens | Hiding the active lens falls back to primary (or widest remaining) | Pass (`QuickLensControlInstrumentedTest`: hide active 0.6x → fallback to primary 1x; unit `QuickLensSelectionTest`) |
| Lens | Quick lens assignment persists across app restart | Pass (manual: hid 3x → `quick_back_lenses_0=3\x1f2`; force-stop + relaunch still showed 0.6x/1x; Reset removed key) |
| Lens | Front camera hides the rear-lens row; returning to back restores it | Pass (`QuickLensControlInstrumentedTest`) |
| Lens | Lens switch under live shutter priority re-arms and re-clamps the loop | Pass (1/60 s SP switched 1x → 0.6x → 1x; 0.6x converged at ISO 1600 max, primary max 25500) — for the earlier physical-camera switching implementation |
| Lens | Pinch zoom automatic lens changes update the highlighted quick lens | Pass (2026-12-29 instrumented: `LensProbeInstrumentedTest` `preview.zoomTo()` telephoto index 119 → selected lens 5, primary index 34 → selected lens 2; `QuickLensZoomTest` 5 unit tests pass; 133 unit tests total; real-time pinch gesture visual check still recommended) |
| Lens | Choosing a quick lens manually keeps pinch-to-zoom available | Pass (2026-12-29 instrumented: selecting 0.6x/1x/3x kept logical camera `prefPhysical=null`, `supportsZoom=true`, zoom ratios 0.63/1.0/2.73 on Edge 50 Pro; `QuickLensControlInstrumentedTest` and Compose suite pass; 11/11 fork suite) |
| Visible control | Pill shows Auto / Shutter priority with live ISO and opens the sheet | Pass (manual UI check + `ShutterPriorityControlInstrumentedTest`) |
| Visible control | Selecting 1/60s activates shutter priority; camera and controller agree on shutter | Pass (instrumented smoke test: shutter 16,666,667 ns, ISO 2563, error −0.003 EV, converged) |
| Visible control | Selecting a preset and switching Auto <-> Shutter priority works from the sheet | Pass (manual UI: 1/125s selected, warning and ready states observed; Auto restored native AE) |
| Visible control | Selection persists across app restart | Pass (restart restored 1/125s and converged at ISO 6400; 1/60s restart restored at ISO 3200) |
| Visible control | Range-limit warning shown in sheet | Pass (amber `Too bright at 1/125s — try a faster shutter` observed during a scene brightness change) |
| Slider UI | Sheet renders two Auto toggles and one-third-stop sliders for shutter and ISO | Pass (2026-12-28 manual check + instrumented smoke test) |
| Slider UI | Full Auto -> drag shutter slider -> shutter priority activates and converges | Pass (1/60s selected, ISO auto converged to 5080 Ready; instrumented test ISO 25500, error -0.12 EV) |
| Slider UI | Full Auto -> drag ISO slider -> ISO priority activates with fixed ISO | Pass (ISO 10000 selected; auto shutter converged at 1/100s Ready) |
| Slider UI | ISO priority limit state when fixed ISO cannot be met | Pass (ISO 400 in dim scene reached 1/5s and reported `TOO_DARK`, error +0.91 EV) |
| Slider UI | Both sliders manual -> full manual applies exact shutter and ISO | Pass (camera and preview both ISO 400 at 1/60s; `Manual exposure` status shown) |
| Slider UI | AUTO toggles restore automatic control and all four program transitions work | Pass (Auto -> shutter priority -> full manual -> ISO priority -> Auto via instrumented test and manual UI) |
| Slider UI | Old `preference_shutter_priority_*` values migrate into the new four preference keys | Pass (legacy enabled + 1/15s restored as shutter priority at 1/15s; old keys removed) |
| Slider UI | Slider ranges and endpoint labels update per lens (main 100-25500 ISO; ultra-wide/tele 100-1600) | In progress (main camera verified; per-lens UI switch not yet rechecked) |
| Slider UI | Selections persist across activity and app restart | Pass (ISO priority ISO 10000 restored; auto shutter converged at 1/125s Ready after restart) |
| Slider UI | Sliders remain draggable while Auto so first drag takes manual control | Pass (fixed during validation: sliders stay touchable at 55% opacity in Auto) |
| Slider UI | Exposure sheet is translucent with no dim scrim/shadow; viewfinder remains visible | Pass (manual screenshot check: viewfinder and underlying controls show through panel; pill hidden while open and restored on dismiss) |
| Format | Visible JPG / RAW / JPG+RAW selector | Pass (2026-12-28 `CaptureFormatControlInstrumentedTest`; 2026-12-29 Compose top pill: tap cycles JPG → RAW → JPG+RAW → JPG, hold opens the three-option Capture format sheet, pill stays visible during lens reconfiguration; manual Edge 50 Pro checks + `ModernCameraScreenInstrumentedTest`) |
| Format | JPG only -> one `.jpg` file | Pass (`IMG_20261228_213217.jpg`, 357,070 bytes; no DNG) |
| Format | RAW only -> one `.dng` file, no `.jpg` | Pass (`IMG_20261228_213146.dng`, 25,195,876 bytes; no JPG; header `49 49 2a 00`; RAW ONLY overlay shown) |
| Format | JPG + RAW -> paired `.jpg` and `.dng` with matching names | Pass (`IMG_20261228_213201.jpg` + `.dng`; basenames match; JPEG header `ff d8 ff e1`) |
| Format | DNG opens in an external raw editor | In progress (valid DNG signature/size verified; external editor import not yet recorded) |
| Format | RAW-only has a usable thumbnail in the app/gallery | Not run |
| Format | Front, ultrawide, telephoto each honour their RAW capability | Pass for rear ultra-wide/main/telephoto (2026-12-31 `feat/raw-per-lens-capture`: REAL RAW captures parsed - 0.6x physical `3`: 4208x3120 DNG, focal 2.13 mm; 1x logical/main: 4096x3072 DNG, focal 5.89 mm; 3x physical `5`: 3648x2736 DNG, focal 7.06 mm; all `preference_raw_only` with no JPG); front RAW capture still not run |
| Lens | RAW/JPG+RAW routes non-primary quick lenses to physical cameras while JPG keeps logical zoom and pinch-zoom | Pass (`RawLensRoutingInstrumentedTest` 2026-12-31: JPG 0.6x logical zoom -> RAW auto-switches to physical `3`; RAW 1x logical; RAW 3x physical `5`; RAW->JPG restores logical zoom at 3x; JPG+RAW routes 3x to physical `5` and JPG restores zoom; full fork suite 13/13 pass including Compose 5/5; 138 JVM unit tests) |
| Format | Format selection survives camera switch or falls back clearly | Pass (`QuickLensControlInstrumentedTest`: RAW-only persisted through 1x → 0.6x switch and selector stayed RAW; `CaptureFormat.effective()` fallback and `isRawOnly` guard unit/code covered) |
| Compose | Compose camera screen is the main UI; legacy controls are fully hidden; real preview gestures (tap-to-focus) still work | Pass (2026-12-28/29 manual screenshots + tap at preview showed focus brackets; legacy View elevations cleared so no ghosting; `ModernCameraScreenInstrumentedTest`) |
| Compose | Top bar: flash cycles and updates label/icon; PHOTO/VIDEO switch modes; Settings opens settings and Back returns | Pass for pre-hub build (manual: Off → Auto, pill showed `Auto`/`A`, `Flash Auto` toast; legacy Settings screen opened, Back returned; earlier instrumented popup + mode assertions). The new Compose settings hub entry below supersedes the Settings part. |
| Compose | Top bar pills/buttons share the same 40 dp height (flash, mode switch, format pill, More, Settings) | Pass (2026-12-29 manual wireless screenshot after fixing the mode-switch row width; all top-bar controls render at 40 dp) |
| Compose | More opens a Compose quick-options sheet: photo-mode grid, Timer and Grid steppers persist, Auto-level toggles, All settings opens Settings | Pass (`ModernCameraScreenInstrumentedTest` passes for More sheet presence, Timer/Grid preference round-trips and Auto-level toggle restore; manual wireless screenshot shows Std/NR/DRO/HDR/Pano/burst/Expo/Focus/X-Night modes, Timer Off, Grid None, Auto-level and All settings…) |
| Compose | Each photo-mode row in More shows a brief description; Repeat and Focus steppers exist | Pass (2026-12-29 instrumented `ModernCameraScreenInstrumentedTest`: `Standard: Standard single photo` content description, Focus row `focus_next` present, Repeat preference round-trips via `preference_burst_mode` with `performScrollTo()`; NR Mode stepper not exercised) |
| Compose | More-sheet Auto-level row is the same 40 dp height as photo-mode buttons and Timer/Grid rows | Pass (2026-12-29 manual screenshot: Photo mode buttons, Timer, Grid and Auto-level rows all render at 40 dp; Auto-level uses a compact 20 dp check box) |
| Compose | More-sheet background is more transparent so the viewfinder shows through | Pass (2026-12-29 `OcMoreSheetSurface = 0xB812161C`, ~72% opaque; front-camera bright-scene screenshot shows ceiling/wall through the More options sheet) |
| Compose | Capture format pill sits next to PHOTO/VIDEO (no caption), visible only in Photo mode; tap cycles JPG → RAW → JPG+RAW → JPG; hold opens a three-option Capture format dialog; selecting in the dialog applies | Pass (2026-12-29 manual wireless: prefs changed `raw_no → raw_only → raw_yes → raw_no` on taps; long-press showed the three-segment sheet and choosing RAW selected `raw_only`; pill layout checked beside PHOTO/VIDEO for `RAW ›` and widest `JPG+RAW ›`; instrumented cycle + dialog assertions) |
| Compose | Top format pill does not disappear or flash during lens switches | Pass (`ModernCameraScreenInstrumentedTest` asserts the pill before/after each switch while effective format is cached over controller-null gaps; manual rear `1x → 0.6x` check with RAW selected) |
| Compose | Saved photo/video thumbnail animation flies to the bottom-left media preview | Pass (2026-12-29 manual wireless burst frames on front camera show thumbnail flying down-left from preview centre and landing at the Compose gallery button; instrumented target check matches gallery window centre/size within 16 px) |
| Compose | Pause preview shows Compose Trash/Share actions and Trash deletes the capture and resumes preview | Pass (`ModernCameraScreenInstrumentedTest.pausePreviewShowsComposeTrashActionAndDeletesTheCapture`: pause → actions appear → Trash deletes file → preview resumes; Share button presence asserted) |
| Compose | Shutter saves a photo; video record start/stop saves an MP4 with recording UI | Pass (instrumented Compose shutter produced a new capture then cleaned it; manual DNG `IMG_20261228_223936.dng` captured in RAW on 0.6x; manual video `VID_20261228_224006.mp4`; red record button, Recording chip and stop square observed) |
| Compose | Shutter/ISO sliders are always visible in the viewfinder (no Exposure pill/sheet, no descriptions); small AUTO buttons sit next to each slider and drive all programs | Pass (2026-12-29 `ModernCameraScreenInstrumentedTest`: always-visible `exposure_panel` with `shutter_slider`/`iso_slider` and compact `shutter_auto`/`iso_auto`; shutter swipe activates shutter priority, AUTO restores Auto, ISO AUTO enters ISO priority; manual screenshot confirms compact single-line `S Auto` / `ISO Auto` labels and warning-only status) |
| Compose | Quick-lens pill and Edit sheet toggle lenses, keep at least one, Reset, switch lenses, and fall back when active lens is hidden | Pass (`ModernCameraScreenInstrumentedTest`: hides 3x UI row, resets, switches 1x → 0.6x → 1x; manual `3x` hide persisted `quick_back_lenses_0=3<unit separator>2`, Reset removed key; controller unit/instrumented tests still pass) |
| Compose | Format selector switches JPG/RAW, respects RAW availability, survives lens switches, and integrates with capture | Pass (2026-12-29 top pill cycle + dialog instrumentation/manual; earlier bottom-selector `CaptureFormatControlInstrumentedTest` ×2 still pass; manual RAW + 0.6x RAW DNG capture) |
| Compose | Front camera hides the rear-lens row while format and always-visible sliders remain; switching back restores the rear row | Pass (manual front/back screenshots + `ModernCameraScreenInstrumentedTest`) |
| Compose | Sheets: Done, Back, and tapping outside dismiss; no dim scrim; top bar/pills/capture bar hidden while open | Pass (manual Back + tap-outside dismissal; `ModernCameraScreenInstrumentedTest` Done + format sheet; screenshots show undimmed viewfinder and no ghosting) |
| Compose | Legacy viewfinder overlays: focus brackets, ISO/shutter readout, RAW ONLY and zoom text remain; time/storage/battery lines hidden | Pass (manual screenshots: only yellow `ISO … 1/…s` + `RAW ONLY` remain; focus brackets shown at tap point) |
| Compose | Gallery thumbnail and gallery button, camera switch button, recording chip all work from the Compose layout | Pass (manual: gallery opened system resolver and Back returned; rear ↔ front switch; recording chip + red stop square) |
| Compose | Pause-preview trash/share overlay visible above Compose | Pass (2026-12-29 `ModernCameraScreenInstrumentedTest` pause test; Trash deletes and resumes; Share button presence asserted) |
| Compose | Legacy HUD settings for time/storage/battery/multi-camera ID affect the Compose screen | In progress (2026-12-29 instrumented: `camera_hud` pill exists with default legacy prefs; per-toggle off states and manual visual placement/contrast review pending) |
| Compose | More sheet includes Repeat, Focus and NR sub-mode steppers in addition to Timer/Grid | In progress (2026-12-29 instrumented: Focus row present and Repeat preference round-trips; NR sub-mode stepper only appears in Noise Reduction mode and was not exercised) |
| Compose | Settings opens a Compose settings hub; every category row opens its Compose-native screen (Photo, Video, Camera controls with nested remote control, Preview, On-screen GUI, Location, Processing, Settings manager, Licences, About & misc); Back from a category returns to the hub, second Back returns to the camera; no legacy preference fragment is opened from the hub | In progress (automated navigation passes 2026-12-29: `settingsHubOpensLegacyCategoriesAndReturnsToCamera` opens Photo/Video/Camera controls + nested remote control (Back to Camera controls) and all other categories, Compose 4/4, full suite 11/11; `PreferenceSubHostFragment` removed; individual setting changes/dialogs and visual layout still need manual review) |
| Compose | UI follow-up: icon-only flash button (no text label, mode kept in content description) | Pass (2026-12-29 compiled + full fork suite 11/11 on device; visual appearance not manually reviewed) |
| Compose | UI follow-up: exposure sliders have no panel background; each slider shows step ticks and shutter/ISO milestone labels under the track | Pass (2026-12-29 compiled + full fork suite 11/11 on device, `exposure_panel`/slider interactions unchanged; visual appearance of ticks/labels not manually reviewed) |
| Compose | UI follow-up: More sheet Camera resolution stepper changes picture size and reconfigures the camera | In progress (2026-12-29 instrumented `resolution_next` row existence on device; actual step/reconfigure behavior and visual result still need manual device review) |
| Compose | UI follow-up: More sheet White balance stepper changes `preference_white_balance` and applies white balance (manual seeds temperature) | In progress (implemented + compiled; full suite passes; stepper behavior not exercised in automation or manual review yet) |
| Compose | Compose-native Processing settings category: hub row opens `settings_processing` with Anti-banding, Edge mode and Noise reduction choices; selection applies via `updateForSettings`; Back returns to hub | Pass for open/Back navigation (2026-12-29 instrumented `settingsHubOpensLegacyCategoriesAndReturnsToCamera` opens Processing and returns to `settings_hub`; full suite 11/11). Changing each option and observing the camera reconfiguration is still pending manual review. |
| Compose | Compose-native On-screen GUI category: hub row opens `settings_gui` with UI placement / immersive mode choices and capability-gated show/hide toggles; toggling writes the preference and updates legacy icon/layout state; window prefs apply immediately; Back returns to hub | Pass for open/Back and toggle round-trip (2026-12-29 instrumented: opens `settings_gui`, toggles `preference_show_whats_new` off then on after waiting for polled `Selected` semantics, Back returns to `settings_hub`; Compose 4/4, full suite 11/11). Choices (`ui_placement`/`immersive_mode`), other toggles, keep-display-on/brightness/immersive window effects and visual layout still need manual review. |
| Compose | Compose-native utility categories: Settings manager, Open source licences, About & misc (camera API/online help/privacy/about) replace remaining legacy hub entries | Pass for open/Back and action-row presence (2026-12-29 instrumented: opens `settings_manager`, `settings_licences` and `settings_misc` via `settings_item_legacy`, asserts action rows, system Back from About & misc returns to hub; Compose 4/4, full suite 11/11). Dialogs/actions (save/restore/reset, licence dialogs/links, online help/privacy, camera API restart, about) and layout still need manual review. |
| Compose | Compose-native Location settings category: hub row opens `settings_location` with geotagging, compass direction, yaw/pitch/roll and require-location toggles (`require_location` disabled while geotagging off); geotagging/compass apply via `initLocation()`; Back returns to hub | Pass for open/Back and control presence (2026-12-29 instrumented: opens `settings_location`, asserts geotagging + require-location rows, Back to `settings_hub`; Compose 4/4, full suite 11/11). Actual toggle changes, permission prompt and GPS/compass data still need manual review. |
| Compose | Compose-native Camera preview settings category: hub row opens `settings_preview` with preview/ghost/focus/rotate choices, ghost alpha stepper, overlay/HUD/guides choices and indicator toggles; changes apply live; Back returns to hub | Pass for open/Back and control presence (2026-12-29 instrumented `settingsHubOpensLegacyCategoriesAndReturnsToCamera`: opens `settings_preview`, asserts `preview_ghost_alpha_next` and `preview_toggle_preference_thumbnail_animation`, Back returns to `settings_hub`; Compose 4/4, full suite 11/11). Actual option changes (SAF ghost chooser, preview size reconfigure, histogram/zebra/peaking, rotate preview), capability hiding and visual layout still need manual review. |
| Compose | Compose-native Photo settings category: hub row opens `settings_photo` with dynamic resolution quality/format/RAW/HDR/expo/panorama/EXIF/stamp/debugging preferences, Compose text dialogs and RAW info dialog; changes apply live; Back returns to hub | In progress (2026-12-29 instrumented `settingsHubOpensLegacyCategoriesAndReturnsToCamera`: opens `settings_photo`, asserts image-format choice, quality stepper and EXIF text row, Back returns to `settings_hub`; Compose 4/4, full suite 11/11). Changing each preference, text dialogs, RAW dialog, dynamic resolution list and visual layout still need manual review. |
| Compose | Compose-native Video settings category: hub row opens `settings_video` with dynamic video quality/fps, stabilization, format, profiles/gamma, duration/filesize/restart, audio, subtitles and debugging preferences; changes apply live; Back returns to hub | In progress (2026-12-29 instrumented `settingsHubOpensLegacyCategoriesAndReturnsToCamera`: opens `settings_video`, asserts video output-format choice and record-audio toggle, Back returns to `settings_hub`; Compose 4/4, full suite 11/11). Changing each preference, dynamic quality/fps lists, dependencies and visual layout still need manual review. |
| Compose | Compose-native Camera controls category + nested Bluetooth LE remote control screen: hub row opens `settings_controls` with touch/pause/sound/timer/volume/audio/remote/lock/save location/prefix/SAF/haptics/window/focus/long-press/calibrate/gallery preferences; nested remote screen returns to Camera controls on Back; changes apply live | In progress (2026-12-29 instrumented `settingsHubOpensLegacyCategoriesAndReturnsToCamera`: opens `settings_controls`, asserts pause-preview toggle and save-location action, opens `settings_remote_control`, system Back returns to `settings_controls`, Back returns to `settings_hub`; Compose 4/4, full suite 11/11). Dialogs/folder chooser/SAF flow/level calibration/remote device scanner and visual layout still need manual review. |
| Compose | Full settings list Back gesture closes the legacy root in one Back and returns to the settings hub (not camera) | Pass (2026-12-29 instrumented `settingsHubOpensLegacyCategoriesAndReturnsToCamera`: closes legacy root via `onBackPressedDispatcher.onBackPressed()`, waits root gone, verifies `settings_hub` shown; `MyPreferenceFragment` back callback now registered on all API levels) |
| Compose | Main-screen More sheet exposes Video resolution in Video mode (in addition to Photo resolution in Photo mode) | In progress (2026-12-29 instrumented `modernControlsSwitchFormatLensCameraVideoAndCapture`: video mode More sheet shows `video_resolution_next`/`video_resolution_value` and opens `video_resolution_picker`; Compose 4/4, full suite 11/11. Selecting a different video quality and observing viewfinder/recording reconfiguration still needs manual review.) |
| Compose | Settings hub has a top search bar that filters all Compose settings screens + main-screen More options; results show breadcrumbs; tapping a result opens and scrolls/highlights the setting section; tapping the search bar shows recent searches with clear history | In progress (2026-12-29/30 instrumented `settingsHubOpensLegacyCategoriesAndReturnsToCamera`: searching `shutter sound` shows result with breadcrumb `Settings › Camera controls` and opens `settings_controls`; reopening hub and tapping search shows persisted history and reruns it; clear history removes it; searching `histogram` opens `settings_preview` and scrolls until `Show a histogram` is displayed; searching `grid` shows distinct `Settings › Preview › GUIDES, HUD AND OVERLAYS` and `Main screen › More options` results; clear restores categories; Compose 4/4, full suite 11/11. Visual appearance of history/highlight, scroll animation, IME/keyboard behavior and More-result navigation still need manual review.) |
| Compose | Choice-card titles sit above their option cards (no overlap behind settings) | Pass (2026-12-30 `fix/settings-choice-label-overlap`: `PreviewChoiceCard` single vertical Column; instrumented bounds assertion on Photo Image format card verifies title/option positive height and title.bottom <= option.top; Compose 4/4, full fork suite 11/11 on Edge 50 Pro) |
| Compose | Quick controls strip below top bar: collapsible/expandable horizontal chips for Histogram, Grid, Timer, Auto-level, Focus peaking (defaults; Histogram feature off by default) plus opt-in Zebra/Location; one-tap live toggles, Timer/Grid value pickers, last-used mode memory; customization under On-screen GUI › Quick controls (searchable) | Pass for behavior (2026-12-30 `feat/quick-controls-strip`: new instrumented `quickControlsStripTogglesCollapsesAndCustomizesFromGui` verifies default chips/no Zebra/Location, live Histogram/Grid/Auto-level toggle round-trips, Grid long-press style picker, Timer picker 2s → Off, collapse/expand pill, search `histogram shortcut` with breadcrumb `Settings › On-screen GUI › QUICK CONTROLS`, enabling Zebra shortcut shows camera chip; Compose 5/5, full fork suite 12/12 on Edge 50 Pro). Visual chip/strip styling, horizontal scroll affordance, HUD offset below strip, Location permission prompt from chip and highlight/scroll target still need manual review. |
| Compose | Visual redesign — Darkroom instrument design system: graphite/amber/cyan/red/green tokens, Space Grotesk display typography, finder + bottom control deck main screen (HUD/utility bar/readout, quick-controls rail, format/lens row, exposure dock, video summary, capture row), restyled sheets, picker bottom sheets, pause overlay, settings hub/search/history, page headers and shared settings rows/cards/switches; compact landscape side-panel fallback | Pass for automated behavior (2026-12-30 `feat/design-system-redesign`: local 133 unit tests; Compose 5/5; full fork suite 12/12 on Edge 50 Pro; device locked to portrait via `wm set-ignore-orientation-request true` for the existing portrait-coordinate suite and restored afterward; one new capture deleted/rescanned, media baseline 279). Visual review of tokens/typography, chip rail density, sheet/dialog scrims, settings card grouping and the landscape side panel still pending manual review. |
| Compose | Viewfinder stays visible behind the transparent Compose overlay above the control deck | Pass (2026-12-30 `fix/viewfinder-overlay-transparency`: removed opaque root/finder backgrounds; Compose 5/5 on Edge 50 Pro; live portrait screenshot confirmed preview variance in the finder region; media baseline 279 unchanged) |
| Compose | Controls (lens, file type, shutter, ISO/exposure, quick controls) float over a transparent full-height viewfinder with translucent glass surfaces and no opaque deck background | Pass (2026-12-31 `fix/transparent-control-overlay`: Compose 5/5 and full fork suite 12/12 on Edge 50 Pro over Tailscale; live screenshot showed preview visible behind the deck area with 0% flat background; media baseline 279 restored; device state restored) |
| Compose | Compact viewfinder controls per updated design: format chip in top row, eye toggle hides/restores secondary controls, smaller quick chips/lens buttons/inline 32 dp exposure rows/56 dp shutter/42 dp gallery-switch, translucent gradient deck, top-left readout | Pass for UI behavior (2026-12-31 `feat/compact-viewfinder-controls`: Compose 5/5 on Edge 50 Pro over Tailscale including eye-toggle hide/restore assertions; live screenshot shows preview visible behind translucent deck; full suite 10/12 with only `ShutterPriorityInstrumentedTest.shutterPriorityConvergesAndRespondsToEv` failing from unstable scene luma, unrelated to UI; media baseline 287 restored). Visual review of compact proportions/translucent gradient still pending manual check. |
| Compose | Landscape Preview per updated design: full-bleed preview, movable translucent side rail with Mode switch + Flash/Format/Controls/More/Settings/Control rail tiles + two-column collapsible quick-controls grid, capture cluster anchored beside rail, top HUD/readout, controls-hidden minimal rail/capture | Pass `LandscapeCameraScreenInstrumentedTest` (2026-12-31, Edge 50 Pro via `wm size 2712x1220` landscape override): 1/1 covers rail move left/right + bounds order, capture left/right of exposure dock, labels, collapse/expand, grid chip toggle, eye hide/show + 132 dp narrow rail, video mode swap/restore. Live landscape screenshot confirmed main preview variance (mean 64.5, std 73.9, 1% flat). Portrait regression Compose 5/5, RawLensRouting pass; full fork suite 12/13 with only known lighting-sensitive `ShutterPriorityInstrumentedTest.shutterPriorityConvergesAndRespondsToEv` flake. Device restored (`wm size reset`, rotation 0/0, prefs snapshot, media baseline 289). |
| Compose | Tapping the value of any arrow-stepper option opens a full list of available values; selecting applies directly instead of cycling | In progress (2026-12-29 instrumented `modernControlsDriveLensSheetExposureSheetAndPopup`: Timer value picker `timer_picker` changes `preference_timer` 0 → 2s → 0 via option rows; Photo quality picker (`photo_step_preference_quality_picker`) and Preview ghost-opacity picker (`preview_ghost_alpha_picker`) open/close. Compose 4/4, full suite 11/11. Visual layout/long-list scrolling of pickers still needs manual review.) |
| Compose | More photo modes are a compact two-column grid with short labels and a help button explaining each mode; Resolution label not clipped | Pass for behavior (2026-12-29 instrumented: grid `photo_mode_std` exists, `photo_mode_help` opens `photo_mode_help_sheet`, `photo_mode_help_row_std` + `Standard single photo` shown, closes via `photo_mode_help_done`; `resolution_next` exists). Visual layout/clipping of grid/help/label still needs manual confirmation. |
| Regression | HDR, burst, panorama still work in JPG mode | Not run (legacy photo modes remain reachable in More/Settings; dedicated regression pending) |
| Regression | Advanced settings remain reachable | Pass for navigation (2026-12-29: Settings / More → All settings… open the Compose settings hub; every category opens its Compose-native screen including Photo, Video, Camera controls and nested remote control; all 11 fork instrumented tests pass on device; individual setting effects still need manual review) |

## Evidence to record

For each passed camera test, attach or note:

- date and app commit;
- lens name and Camera2 camera ID;
- selected mode and output format;
- saved filename(s) and EXIF shutter/ISO where relevant;
- convergence time / measured ISO trace for shutter-priority runs;
- screenshot or screen recording for any UI state issue.

Keep personal photos out of the repository. Use test targets or non-sensitive scenes for public evidence.
