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
SENSOR_SENSITIVITY       = ISO selected by IosController, clamped/quantised
SENSOR_FRAME_DURATION    = existing upstream handling, if configured
FLASH_MODE               = OFF (torch fill is a separate optional case)
```

Still captures use the `TEMPLATE_MANUAL` request template, matching upstream manual-exposure behaviour. `AE_LOCK` and AE exposure compensation are not sent while the loop is active.

## Control loop

### Metering source

- Reuse the existing low-resolution preview bitmap path (`Preview.RefreshPreviewBitmapTask`) that already samples the preview for histograms, zebra stripes, and focus peaking.
- Request a small bitmap (for example 64x48) at roughly 10-15 Hz while shutter priority is active. Sampling rate can drop when the fixed shutter is longer than the frame interval.
- Compute relative luminance from sRGB values and a centre-weighted average, with optional tap-to-meter weighting later.
- Do not add a YUV `ImageReader` stream just for metering: that would consume a stream slot and can break supported combinations when RAW and JPEG are also requested.
- Ignore samples while the capture is in progress, the preview is restarting, or the camera is switching lenses.

### Adjustment

The controller works in the log/EV domain so equal brightness ratios produce equal ISO changes.

1. Convert the EV setting into a target luminance: `target = base_target * 2^ev`.
2. Compute error in stops: `error = log2(target / measured)`.
3. Ignore errors inside a deadband (initial value around 0.08 EV) to prevent ISO flicker.
4. Apply a damped correction, limited per update (initial values around gain 0.6 and a maximum of 1 EV per update), then convert to `nextIso = roundToSensitivityStep(currentIso * 2^correction)`.
5. Clamp to `SENSOR_INFO_SENSITIVITY_RANGE` and update at most every second or third sample to avoid oscillating against the sensor pipeline.
6. Quantise to a 1/3 EV-like step or a simple integer step that is stable for the sensor; tuning constants are device-verifiable and belong in a pure Kotlin/Java class with unit tests.

The controller operates only on ISO. It must never change the user's shutter speed.

### Convergence and capture

- Display both the selected shutter and the ISO currently applied; a small settling state can be shown while the loop converges.
- When the user presses the shutter, freeze the last selected ISO, stop applying new loop updates, and build the still request with the fixed shutter and frozen ISO.
- For timer captures, allow the loop to keep running until the final capture moment, then freeze.
- After capture callbacks finish, resume the loop unless the mode changed.
- If focus or capture triggers temporarily change the repeating request, the loop must not write ISO into an unrelated request.

### Long exposures and preview limits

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

- `AUTO -> SHUTTER_PRIORITY`: seed ISO from the last capture result / current preview ISO, then begin loop updates. Avoid starting from a stale manual value.
- `MANUAL -> SHUTTER_PRIORITY`: keep the shutter; replace the manual ISO with the loop-controlled value.
- `SHUTTER_PRIORITY -> AUTO`: stop loop updates and send the normal native AE request.
- Lens switch or session recreation: reset convergence state, re-read ranges for the new camera, and reset invalid selections to supported values.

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

Unit tests (synthetic luma sequences, no device required):

- convergence from dark to bright and bright to dark without overshoot beyond tolerance;
- no ISO changes inside the deadband;
- monotonic response to EV target changes;
- clamping at minimum/maximum ISO and range-warning emission;
- long-exposure preview/still ISO conversion;
- no updates while frozen for capture.

On-device acceptance (Motorola Edge 50 Pro first):

- For a fixed shutter, EXIF `ExposureTime` matches the selection across 20 consecutive captures in all light levels.
- Steady scene converges to the target within the tuning target (initial target: under 0.5 s where the shutter/frame rate permits, within ±0.25 EV).
- No sustained ISO oscillation in a steady scene after convergence.
- No exposure jump when switching lenses, starting video, or returning from settings.
- Capture does not change shutter or use a stale ISO.
- Saturation warnings appear correctly at both ISO limits.
