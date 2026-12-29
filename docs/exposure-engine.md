# Exposure control: automatic and manual shutter speed + ISO

## Objective

Shutter speed and ISO can each be automatic or fixed, giving four exposure programs:

| Shutter | ISO | Mode | Implementation |
| --- | --- | --- | --- |
| Auto | Auto | `AUTO` | Native Camera2 auto exposure |
| Manual | Auto | `SHUTTER_PRIORITY` | Fixed `SENSOR_EXPOSURE_TIME`; app loop selects `SENSOR_SENSITIVITY` |
| Auto | Manual | `ISO_PRIORITY` | Fixed `SENSOR_SENSITIVITY`; app loop selects `SENSOR_EXPOSURE_TIME` |
| Manual | Manual | `MANUAL` | Fixed exposure time and fixed ISO |

All four are implemented in `Preview` and exposed to the visible control through `setExposureControl(autoShutter, shutterNs, autoIso, iso)`.

## Why app-controlled loops are required

Android Camera2 has no standard shutter-priority or ISO-priority AE mode. `CONTROL_AE_MODE_ON` lets the device choose both shutter and ISO and ignores explicit `SENSOR_*` values. Whenever either control is manual, the app sets `CONTROL_AE_MODE_OFF` and takes responsibility for the automatic control.

Shutter priority and ISO priority both use the same preview metering path and the same native-AE baseline calibration. They differ only in which quantity their controller changes.

## Request configuration

For any program with a manual shutter or manual ISO:

```text
CONTROL_AE_MODE          = OFF
SENSOR_EXPOSURE_TIME     = fixed or loop-selected shutter, clamped to the device range
SENSOR_SENSITIVITY       = fixed or loop-selected ISO, clamped to the device range
SENSOR_FRAME_DURATION    = existing upstream handling, if configured
FLASH_MODE               = OFF (torch fill is a separate optional case)
```

Still captures use the manual request template through upstream's existing `has_iso` path. AE lock and native exposure compensation are not sent while the app controls exposure.

## Shared measurement and stability layer

### Metering source

- `Preview` reuses the existing preview-bitmap task (`RefreshPreviewBitmapTask`) that also feeds histograms, zebra stripes, and focus peaking.
- A dedicated 64×48 ARGB bitmap is sampled at roughly 15 Hz while either loop is armed or active.
- `PreviewLumaMeter` linearises sRGB channels, applies Rec.709 luminance weights, and computes a centre-weighted average. It also reports centre luma and highlight/shadow fractions for future metering features.
- No extra YUV `ImageReader` stream is used, so RAW/JPEG stream combinations are unaffected.
- Negative or non-finite luma samples are ignored. A valid zero sample is clamped to the darkest measurable value and can converge or report a range limit.

### Target calibration from native AE

A fixed 18% target does not match every device's preview processing and can report false under-exposure in dim scenes where native AE is already at maximum ISO. Both loops therefore calibrate against the device's own auto exposure:

1. On entering a loop program, or after camera/preview reopen, the camera initially remains in native AE.
2. While armed, the loop collects a 300 ms baseline window (at least 3 luma samples).
3. The mean linear luma becomes `baseline_luma`. The target is `clamp(baseline_luma * 2^ev, 1e-4, 1.0)`; the visible control always uses `ev = 0`.
4. The last capture result seeds the controlled quantity (shutter-priority ISO from `SENSOR_SENSITIVITY`, ISO-priority shutter from `SENSOR_EXPOSURE_TIME`, snapped to the allowed shutter grid).
5. The fixed value and seed value are applied together by setting exposure time first and then switching to manual ISO.

Changing a slider while that loop is already active keeps the calibrated baseline and reapplies the loop from the current controlled value, so dragging does not trigger repeated baseline captures.

### Reconfiguration while a program is active

Some settings changes — switching capture format between `JPG` and RAW via `MainActivity.updateForSettings()`, for example — call `Preview.setupCamera()` and re-run `setupCameraParameters()` on the **same** controller instead of closing and reopening the camera. That upstream path resets the controller's ISO/exposure to the saved legacy prefs, which can clear the loop's manual ISO while the fork still marks the loop active.

To keep the two in sync, `Preview.setupCameraParameters()` calls `deactivateExposureModes(false)` at the end of setup. The preview-start hook then re-arms the requested program from scratch: priority loops sample a fresh native-AE baseline and reapply their controlled value, full manual reapplies its fixed shutter/ISO, and Auto stays native AE. As defense in depth, the luma handlers ignore non-positive loop values and deactivate stale state, and capture freeze keeps its last valid value if the controller reports 0 during reconfiguration.

This was found during format validation: switching `JPG+RAW → JPG` while shutter priority was active (1/125 s) wiped the controller ISO to auto, and an immediate capture froze ISO 0 and crashed the next metering update (`currentIso must be positive`). After the fix, the regression test `CaptureFormatControlInstrumentedTest.formatSwitchDuringShutterPriorityReappliesLoop` switches `JPG → RAW → JPG` under a live 1/60 s shutter-priority loop and checks that the controller stays manual with positive ISO and the shutter held. Manual captures during the same pass (`IMG_20261228_220757.dng` in RAW and `IMG_20261228_220812.jpg` in JPG) completed without a crash; the UI showed `1/60s · ISO 6400 · Ready` after the RAW switch.

### Adjustment

Both controllers work in the log/EV domain, so equal brightness ratios produce equal corrections:

1. `error = log2(target / measured)` (positive means too dark, so ISO or shutter must increase).
2. Errors inside a 0.10 EV deadband are ignored.
3. Apply a damped correction: gain 0.7, capped at ±1.25 EV per update.
4. Snap to a one-third-stop grid:
   - ISO is snapped relative to the device minimum and clamped to `SENSOR_INFO_SENSITIVITY_RANGE`.
   - Shutter time is snapped to the allowed one-third-stop shutter list and clamped to the preview-safe range.
5. At least 2 valid luma samples are required between decisions.
6. **Cooldown:** after every applied change in the controlled value, `Preview` waits `min(1000 ms, 500 ms + 4 × shutter_ms)` before accepting another correction. On a 90–100 ms preview exposure the Edge 50 Pro took roughly 600–900 ms to reflect an ISO change; updating every ~130 ms stacked corrections on stale frames and diverged. With the cooldown, both controllers are stable.
7. A convergence flag is cleared whenever the controlled value changes and only becomes true again after a fresh post-change sample is within ±0.25 EV.

### Range limits

A limit warning is reported when:

- the needed ISO or shutter lies outside the allowed range and the error exceeds 0.5 EV (early warning); or
- the controlled value is pinned at its minimum/maximum and the remaining error exceeds the 0.25 EV settled tolerance.

The second condition prevents the UI from showing "Adjusting…" forever when saturation makes further correction impossible.

### Capture freeze

- Before a still capture, shutter priority freezes its selected ISO and ISO priority freezes its selected shutter time. Both loops resume in `onCompleted()` / error recovery.
- Full manual and native Auto need no freeze because no loop is changing exposure.
- Shutter-priority capture freeze/resume was verified on-device. ISO-priority capture freeze uses the same hooks but has not yet been device-tested.

### Long exposures (follow-up)

Upstream caps preview exposure at 1/5 s. Both the slider grid and the ISO-priority loop are currently limited to 1/5 s so preview and capture agree. On the Edge 50 Pro the device maximum is ~250 ms, so only a small amount of range is excluded. Cameras supporting multi-second exposures still need preview/still ISO conversion.

## Program details

### Shutter priority — manual shutter, automatic ISO

- Controlled by `ShutterPriorityIsoController`.
- Shutter is fixed to the user's slider value.
- The loop selects ISO from the device range and rounds to a one-third-stop grid anchored at the device minimum.
- Capture freezes the selected ISO.
- Slider range: standard third-stop shutter values from 1/8000 s to 1/5 s, filtered to the active camera.

### ISO priority — automatic shutter, fixed ISO

- Controlled by `AutoShutterController`.
- ISO is fixed to the user's slider value.
- The loop selects shutter time from the allowed one-third-stop shutter list for the active camera, capped at 1/5 s.
- The same cooldown, deadband, step limit, baseline, and limit rules apply.
- Capture freezes the selected shutter.
- Slider range: standard one-third-stop ISO values; the active camera's minimum and maximum are always included even when not on the standard scale (for example ISO 25500 on the Edge 50 Pro main lens).

### Full manual — manual shutter, manual ISO

- No loop runs and no metering is required.
- `setExposureTime(shutter)` and `setManualISO(true, iso)` are applied directly, clamped to the device ranges.
- The 1/5 s preview-safe shutter cap still applies to the slider.

### Full auto — automatic shutter, automatic ISO

- Native Camera2 AE; no app loop.
- If legacy preferences left the camera in manual ISO when the fork control takes ownership, the engine explicitly restores `setManualISO(false, 0)`.

## Program transitions

`Preview.setExposureControl()` updates requested state first, then reconciles it with the open camera:

- **Auto -> loop mode:** arm a fresh native-AE baseline, then apply the fixed value and seed.
- **Loop mode -> full manual:** stop the loop and metering, then apply both fixed values immediately.
- **Full manual -> loop mode:** restore native AE, arm a fresh baseline, then apply.
- **Shutter priority <-> ISO priority:** stop the old loop, restore native AE, arm a fresh baseline for the new loop.
- **Slider change inside the active loop:** keep the baseline and reapply the loop from the current controlled value.
- **Loop/manual -> Auto:** stop metering and call `setManualISO(false, 0)`.
- **Camera close:** active loops stop and the metering bitmap is released, but requested flags and manual values persist.
- **Preview start:** if the fork control has claimed exposure, the requested program is applied again. Full manual applies immediately; loop modes arm a baseline first.
- **Video mode:** software loops and manual still exposure are deactivated when preview starts in video mode; the requested still program is restored when returning to photo mode.

## Visible controls on the camera screen

The camera screen is the Compose screen described in [compose-camera-screen.md](compose-camera-screen.md). Its exposure controls are **always visible** in the viewfinder rather than a pill/sheet: two compact rows with a single-line value label (`S Auto` / `1/60s`, `ISO Auto` / `ISO 400`), a custom one-third-stop slider, and a small `AUTO` button next to the slider. There is no header, explanatory copy, or persistent status line; an amber warning line appears only when a range limit is reached. The sliders read `ShutterPriorityControlView.snapshot()` and call the same `selectShutterSpeed`, `selectIso`, `toggleShutterAuto`, `toggleIsoAuto`, and `setShutterAuto`/`setIsoAuto` actions, so all four programs below are identical. The original `ShutterPriorityControlView` pill/sheet described in this section remains in the XML layout under the Compose cover and acts as the exposure controller/persistence owner (it still polls its hidden pill and holds the preference migration).

### Legacy pill (hidden controller view)

The upstream/fork legacy overlay still draws this pill on `ShutterPriorityControlView` under the Compose cover; it is retained for controller/state compatibility, while the Compose screen shows the always-visible sliders above.

Centered above the shutter controls:

- **A — Auto exposure:** `Auto exposure` / `Tap to adjust shutter and ISO`.
- **S — Shutter priority:** title is the fixed shutter (`1/125s`); status is `ISO 6400 · Ready`, `ISO 6400 · Adjusting…`, `ISO 25500 · Too dark`, or `ISO 100 · Too bright`.
- **I — ISO priority:** title is the fixed ISO (`ISO 400`); status is `1/60s · Ready`, `1/60s · Adjusting…`, `1/5s · Too dark`, or `1/8000s · Too bright`.
- **M — Full manual:** title is `1/125s · ISO 400`; status is `Manual exposure`.
- Unsupported cameras show `Manual controls unavailable` in the warning colour.
- The pill is hidden in video mode and polled at 150 ms while its window is visible.

### Exposure sheet

Tapping the pill opens a bottom-sheet dialog:

- **Shutter speed:** `AUTO` toggle, current value (`Auto` or `1/125s`), and a one-third-stop SeekBar from 1/8000 s to 1/5 s filtered to the active camera. Endpoint labels show the available range.
- **ISO:** `AUTO` toggle, current value (`Auto` or `ISO 400`), and a one-third-stop SeekBar over the camera's ISO range (device min/max always included). Endpoint labels show the available range.
- Each control's slider is dimmed and disabled while that control is AUTO. Its thumb follows the live automatic value (native AE value in full Auto, loop value in a priority mode).
- Dragging a slider takes that control out of Auto. For example, dragging Shutter from full Auto enters shutter priority.
- Tapping `AUTO` hands that control back. Turning Auto off seeds the slider from the current automatic value.
- The four programs emerge from the two toggles: both on = Auto; shutter off + ISO on = shutter priority; shutter on + ISO off = ISO priority; both off = full manual.
- The status line shows live ISO/shutter values, convergence, or a range-limit message with guidance.
- The sheet background is translucent (about 87% opaque) so the viewfinder shows through without being darkened. There is no dim scrim, dim amount, or shadow backdrop behind the sheet. The pill is hidden while the sheet is open so it does not ghost through the translucent panel, and returns when the sheet is dismissed.
- **Done**, Back, or tapping outside dismisses the sheet.

### Persistence

Default shared preferences:

| Key | Type | Default | Meaning |
| --- | --- | --- | --- |
| `preference_exposure_auto_shutter` | boolean | `true` | Shutter is automatic |
| `preference_exposure_auto_iso` | boolean | `true` | ISO is automatic |
| `preference_exposure_shutter_ns` | long | 1/60 s | Last manual shutter selection |
| `preference_exposure_iso` | int | 400 | Last manual ISO selection |

Migration from the first shutter-priority prototype reads `preference_shutter_priority_enabled` and `preference_shutter_priority_shutter_ns` once, converts an enabled shutter-priority selection to shutter manual + ISO auto, and removes the old keys. Settings selected at any time survive activity and app restarts.

### Code

- `ShutterPriorityControlView.kt` — pill, sheet, sliders, Auto toggles, live state binding, persistence/migration, and actions.
- `ShutterSpeedOptions.kt` — 33-position one-third-stop shutter scale, device/preview filtering, labels, default/nearest selection.
- `IsoOptions.kt` — standard one-third-stop ISO scale with device endpoints, labels, default/nearest selection.
- `ShutterPriorityIsoController.kt` — pure ISO-loop logic.
- `AutoShutterController.kt` — pure shutter-loop logic.
- `Preview.setExposureControl()` plus program state getters; legacy `startShutterPriority()` / `stopShutterPriority()` remain as wrappers over the unified engine.
- `ShutterPriorityControlInstrumentedTest` — updated on-device smoke test covering Auto -> shutter priority -> full manual -> ISO priority -> Auto (not yet executed after the slider update).

## Capability and fallback rules

Any manual shutter or ISO program is available only when the active camera reports:

- Camera2 API in use;
- not a vendor extension session and not video mode;
- `REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR`;
- non-null `SENSOR_INFO_SENSITIVITY_RANGE` and `SENSOR_INFO_EXPOSURE_TIME_RANGE`.

Per-lens ranges are re-read after every physical camera switch. Unsupported cameras show a warning state and reject manual requests rather than silently changing ISO/shutter.

## Flash and OEM processing

- With `AE_MODE_OFF`, native auto-flash precapture is unavailable. The fork controls do not advertise auto-flash in manual programs; off and torch fill remain valid.
- Manual exposure bypasses the OEM's automatic exposure/HDR/night pipeline. JPEG output may differ from the stock camera's processing; DNG output is unaffected.

## Verification

### JVM unit tests

JVM unit tests pass across `com.example.opencameraui.*` (100 tests including the capture-format and quick-lens assignment tests):

- ISO controller: convergence both directions, deadband, cadence, quantization, EV, explicit calibrated targets, early and boundary limit warnings, zero luma, invalid inputs, reset.
- Auto-shutter controller: both convergence directions, step limit, one-third-stop snapping, deadband, cadence/reset, early and boundary limits, non-grid current shutter, invalid inputs.
- Luma meter: sRGB linearisation, Rec.709 weights, centre weighting, highlight/shadow coverage, alpha handling, validation.
- Shutter options: 33-position grid, preview cap filtering, device-range filtering, unusual-range fallback, labels, default/nearest.
- ISO options: standard scale, non-standard device endpoints, log-distance nearest, default/nearest, labels, monotonicity.
- Quick-lens resolver tests unchanged.

### On-device status (Motorola Edge 50 Pro, 2026-12-28)

Passed after reconnecting the device:

- **Instrumented four-program UI test:** `ShutterPriorityControlInstrumentedTest` passed.
  - Auto -> `selectShutterSpeed(1/60 s)` activated shutter priority, converged (`ISO 25500`, error -0.12 EV in the dim scene), and camera/controller shutter matched at 16,666,667 ns.
  - Selecting `ISO 400` while shutter was manual entered full manual: camera exposure stayed 16,666,667 ns and camera ISO became 400.
  - `setShutterAuto(true)` entered ISO priority with ISO fixed at 400; the shutter loop reached its 1/5 s maximum and reported `TOO_DARK`, which is correct for ISO 400 in that scene.
  - `setIsoAuto(true)` restored full Auto and `isManualISO()` became false.
- **Existing engine tests:** both tests in `ShutterPriorityInstrumentedTest` passed (shutter-priority baseline/EV transitions and still-capture freeze/resume), as did `LensProbeInstrumentedTest`.
  - Recorded shutter-priority run in a brighter scene: native auto ISO 2213 at 39.4 ms shutter; shutter priority converged at ISO 2194; -1.5 EV converged at ISO 1008; returning to 0 EV at ISO 2540, all with error within ±0.14 EV.
  - Still capture froze ISO 2244 at 40,000,000 ns shutter and resumed afterwards.
- **Manual UI checks with screenshots:**
  - Migration from legacy preferences restored shutter priority at 1/15 s and populated the new preference keys.
  - Dragging the Shutter slider while in Auto switched to shutter priority at 1/60 s; the loop converged to ISO 5080 and showed `Ready`.
  - Dragging the ISO slider while shutter was manual switched to full manual at ISO 400 / 1/60 s; both sliders became active and the status showed `Manual exposure — shutter and ISO are fixed.`
  - Tapping ISO AUTO while shutter remained manual restored shutter priority (ISO 1600 Ready observed).
  - Tapping Shutter AUTO and then dragging the ISO slider to 10000 entered ISO priority; the shutter loop converged at 1/100 s and showed `Auto shutter 1/100s · ISO 10000 · Ready`.
  - Restarting the app restored ISO priority (`I  ISO 10000`, `1/125s Ready` after fresh baseline); tapping ISO AUTO returned native Auto exposure (`ISO 2281 1/25s` observed).

Fixes made during this device pass:

- **Manual title format crash:** the full-manual title string expected an integer with `%d` for ISO while receiving the formatted `ISO 400` label. Changed to `%2$s`; the UI smoke test caught this before release.
- **Sliders must be draggable while Auto:** the first slider build disabled SeekBars in Auto, which prevented the intended "drag to take manual control" gesture. Sliders now stay touch-enabled in Auto at 55% opacity and only dim; the first user drag switches that control to manual.
- **Scene-adaptive device test helper:** the older EV direction test now accepts convergence or an ISO boundary limit, because room lighting changed mid-run. The engine behavior was correct (ISO hit 100 and reported `TOO_BRIGHT`).

- **Format and settings reconfiguration under a live loop:** fixed the stale ISO-0 crash described under [Reconfiguration while a program is active](#reconfiguration-while-a-program-is-active). `CaptureFormatControlInstrumentedTest` now has two passing on-device tests, including `formatSwitchDuringShutterPriorityReappliesLoop`.
- **Physical lens switch under shutter priority:** `QuickLensControlInstrumentedTest` switches `1x → 0.6x → 1x` while a 1/60 s shutter-priority loop is active; the loop re-arms on each lens, ISO is capped to the new lens range (max 1600 on 0.6x, 25500 on 1x) and returns to `Ready`.

Still pending:

- ISO-priority capture freeze/resume has the same code path as shutter priority but is not separately asserted by an on-device capture test.
- Baseline re-arming and program persistence across a Settings round-trip and video -> photo transition.
- 20-capture EXIF audit across bright/indoor/dark scenes and lens switches.
- Evaluating cooldown/step tuning in bright 30 fps scenes, and deciding whether HDR/expo-bracketing/burst modes should be disabled while a loop program is active.
