# Shutter priority with automatic ISO

## Objective

Allow a fixed shutter speed to be combined with automatic ISO:

| Shutter | ISO | Mode | Implementation |
| --- | --- | --- | --- |
| Auto | Auto | `AUTO` | Native Camera2 auto exposure |
| Manual | Auto | `SHUTTER_PRIORITY` | Fixed `SENSOR_EXPOSURE_TIME`, app-controlled `SENSOR_SENSITIVITY` |
| Manual | Manual | `MANUAL` | Fixed exposure time and fixed ISO |
| Auto | Manual | `ISO_PRIORITY` (deferred) | Would require app-controlled exposure time |

The first release implements the first three rows. `AUTO` and `MANUAL` mostly map to existing upstream behaviour; `SHUTTER_PRIORITY` is new.

## Why an app-controlled loop is required

Android Camera2 has no standard shutter-priority AE mode. `CONTROL_AE_MODE_ON` lets the device choose both shutter and ISO and ignores explicit `SENSOR_*` values. To hold a fixed shutter speed, the app must set `CONTROL_AE_MODE_OFF` and take responsibility for selecting ISO.

Open Camera currently uses `AE_MODE_OFF` only as part of full manual exposure: `Camera2Settings.has_iso` causes both ISO and exposure time to be written together. The fork separates these decisions.

## Request configuration

For `SHUTTER_PRIORITY` preview and still requests:

```text
CONTROL_AE_MODE          = OFF
SENSOR_EXPOSURE_TIME     = fixed shutter in nanoseconds, clamped to device range
SENSOR_SENSITIVITY       = ISO selected by the shutter-priority controller, clamped/quantised
SENSOR_FRAME_DURATION    = existing upstream handling, if configured
FLASH_MODE               = OFF (torch fill is a separate optional case)
```

Still captures use the `TEMPLATE_MANUAL` request template, matching upstream manual-exposure behaviour. `AE_LOCK` and AE exposure compensation are not sent while the loop is active.

## Control loop

### Metering source

- Reuse the existing low-resolution preview bitmap path (`Preview.RefreshPreviewBitmapTask`) that already samples the preview for histograms, zebra stripes, and focus peaking.
- A dedicated 64x48 ARGB bitmap is sampled at roughly 15 Hz while shutter priority is armed or active. Sampling rate naturally drops when the fixed shutter is longer than the frame interval.
- `PreviewLumaMeter` converts sRGB channels to linear light with the sRGB transfer function, applies Rec.709 luminance weights, and computes a centre-weighted average. It also reports centre luma and highlight/shadow coverage for future metering features.
- No YUV `ImageReader` stream is added for metering: that would consume a stream slot and can break supported combinations when RAW and JPEG are also requested.
- Samples are ignored while the capture is frozen, the preview is restarting, or the camera is closing.

### Target calibration from native AE

Using a fixed 18% linear target does not match every device's preview processing, and it can spuriously report under-exposure in dim scenes where native AE itself has already reached maximum ISO. The implemented loop instead calibrates its target from the device's own auto exposure:

1. On entering shutter priority, or after reopening the preview, the camera stays in native AE and the loop collects a 300 ms baseline window (at least 3 luma samples).
2. The mean linear luma of that window becomes `baseline_luma`. The control target is `target = clamp(baseline_luma * 2^ev, 1e-4, 1.0)`.
3. The last capture result's ISO seeds the loop. For the Edge 50 Pro this is the native AE ISO; other devices use the same capture-result path.
4. The shutter is clamped to the device's exposure-time range, then written followed by a switch to manual ISO, which applies shutter, seed ISO and `AE_MODE_OFF` together.
5. Changing EV or shutter while already active keeps the calibrated baseline; only the target and/or fixed shutter changes. A lens switch or preview reopen captures a fresh baseline.

This makes entering shutter priority at the shutter speed native AE was already using converge to the same ISO as native AE. Increasing EV or choosing a faster shutter then asks for ISO beyond that baseline, with range warnings only when the request truly cannot be met.

### Adjustment

The controller works in the log/EV domain so equal brightness ratios produce equal ISO changes.

1. Use the calibrated target above and compute error in stops: `error = log2(target / measured)`.
2. Ignore errors at or below a 0.10 EV deadband to prevent ISO chatter.
3. Apply a damped correction: gain 0.7, capped at ±1.25 EV per update.
4. Quantise the resulting ISO to a 1/3-stop grid anchored at the device minimum, then clamp to the device ISO range.
5. Require at least 2 luma samples between controller decisions, and **wait after every applied ISO change before sampling again**. The implemented cooldown is `min(1000 ms, 500 ms + 4 × shutter_ms)`.
6. Clear the converged flag when ISO changes; it only becomes true again when a fresh post-change sample is within ±0.25 EV of target.

The cooldown is essential on real hardware. On the Edge 50 Pro at a 90-100 ms preview exposure, luma took roughly 600-900 ms to reflect an ISO request. An earlier version that allowed an update every two samples (~130 ms) stacked corrections on stale frames and diverged. With the cooldown, the same scene converges and remains stable.

The controller operates only on ISO. It must never change the user's shutter speed.

### Convergence and capture

- Display both the selected shutter and the ISO currently applied; show a settling indicator until `isShutterPriorityConverged()` is true after a real post-change sample.
- When the user presses the shutter, freeze the last selected ISO, stop applying new loop updates, and build the still request with the fixed shutter and frozen ISO.
- For timer captures, allow the loop to keep running until the final capture moment, then freeze.
- After capture callbacks finish, resume the loop unless the mode changed.
- If focus or capture triggers temporarily change the repeating request, the loop must not write ISO into an unrelated request.

### Long exposures and preview limits (follow-up)

On the Edge 50 Pro the maximum manual exposure is about 250 ms, below Open Camera's 1/5 s preview cap, so this case does not arise there. It remains a requirement for devices with longer supported exposures.

Upstream caps preview exposure at 1/5 s to keep the on-screen preview responsive, while stills use the requested exposure time. In shutter-priority mode the required ISO therefore depends on which exposure is being metered.

For a shutter longer than the preview cap:

```text
preview exposure = min(user shutter, preview cap)
preview ISO      ~= still ISO * (user shutter / preview exposure)
```

The controller meters the preview exposure/ISO pair. At capture time it converts the converged result back to the ISO for the full still exposure. The preview is an approximation when either ISO hits a clamp or when the preview cap applies, and the UI should not claim full WYSIWYG for those shutter speeds.

Initial camera-screen quick choices can stay within the device's responsive range; longer device-supported values remain selectable with a clear preview-approximation note.

### Range limits

If the computed ISO is clamped and the brightness error remains significant for several samples, surface a non-blocking state:

- At minimum ISO and still too bright: **over-exposed at 1/8000 s** (with the selected shutter).
- At maximum ISO and still too dark: **under-exposed at 1/30 s**; optionally offer the nearest slower shutter as a one-tap suggestion.

No automatic shutter change is allowed in `SHUTTER_PRIORITY`.

## Mode transitions

- `AUTO -> SHUTTER_PRIORITY`: keep native AE running briefly to capture the 300 ms baseline, then switch to the fixed shutter and seed ISO from the capture result.
- `MANUAL -> SHUTTER_PRIORITY`: the baseline is captured under the current manual exposure rather than native AE, so switching from manual exposure should explicitly exit manual mode first. The UI will use `AUTO` as the source state for arming; this edge case remains to be tightened when the modern controls replace legacy manual exposure.
- `SHUTTER_PRIORITY -> AUTO`: stop metering, clear loop state and call `setManualISO(false, 0)` to restore native AE.
- Lens switch, returning from settings, or video -> photo: the stored shutter selection stays requested; preview start re-arms baseline capture against the new camera and re-applies only if that camera supports manual shutter/ISO.
- The fork defaults to the Camera2 API (`CameraAPIPreferenceDefault = preference_camera_api_camera2`); Camera1 is only used where Camera2 is unavailable, since none of these controls exist in Camera1.

## Capability and fallback rules

Shutter priority is enabled only when the active camera reports:

- `REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR`;
- non-null `SENSOR_INFO_SENSITIVITY_RANGE` and `SENSOR_INFO_EXPOSURE_TIME_RANGE`;
- usable flash state for the selected flash mode (torch or off).

Otherwise the mode is disabled with an explanation. Full manual mode follows the same capability gate.

## Flash and OEM processing

- With `AE_MODE_OFF`, native auto-flash precapture is unavailable. Shutter priority does not advertise auto-flash; off and torch fill are valid.
- Manual exposure bypasses the OEM's automatic exposure/HDR/night pipeline. Output may differ from the stock camera's JPEG processing. This is an accepted trade-off of manual sensor control and is documented for users.

## Verification

Unit tests (42 tests currently passing in the fork's `com.example.opencameraui.*` packages):

- controller convergence from dark to bright and bright to dark, deadband, rate limiting, quantization, EV, explicit calibrated targets, clamping, warnings, and invalid inputs;
- luma metering conversion from ARGB sRGB pixels including centre weighting, highlight/shadow coverage, alpha handling, and validation;
- quick-lens labels, default ordering, assigned subsets/order, duplicate/unknown IDs, empty assignment, stale assignment fallback, and primary fallback.

On-device status (Motorola Edge 50 Pro):

- **Passed:** baseline capture from native AE at shutter 90-100 ms, seed ISO 25500, converged in ~0.5 s with error within 0.04 EV (trace run).
- **Passed:** a -1.5 EV change lowered ISO 25500 → 12800 → 10159 with two cooldown-separated updates, converging in ~2.0 s at ~10 fps preview; returning to 0 EV raised ISO back to 25500 in ~2.0 s; stable error < 0.13 EV and no oscillation (trace run).
- **Passed:** automated `ShutterPriorityInstrumentedTest` against real Camera2:
  - `shutterPriorityConvergesAndRespondsToEv` (baseline, -1.5 EV, return to 0 EV; final run at 1/11 s shutter: ISO 25500 → 8063 → 25500, steady errors 0.03-0.07 EV);
  - `stillCaptureHoldsIsoAndKeepsShutterPriorityActive` (capture froze ISO at 25500 with shutter 99,765,336 ns; shutter priority stayed active, loop resumed, and frozen cleared).
- **Passed:** saved capture EXIF check for the freeze test photo: `ExposureTime = 0.099765336 s`, `ISO = 25500`, main f/1.4 lens, matching the held shutter and ISO. The test photo was removed from the device afterwards.
- **Pending:** shutter priority across a physical lens switch (preview start should re-arm the baseline and apply the per-lens ISO/exposure ranges), 20-capture EXIF audit across bright/indoor/dark scenes, and deliberate limit-warning tests.

Follow-up tuning after those tests:

- Evaluate whether the cooldown can be shortened in bright 30 fps scenes without losing stability.
- Add brightness-target offset only if real-world tests show the native-AE baseline is consistently too dark/bright for user expectations.
- Implement long-exposure preview/still ISO conversion for cameras with >1/5 s support.
- Decide whether SP should be rejected when HDR/expo-bracketing/burst modes are selected; the modern UI will disable incompatible modes while shutter priority is active.
