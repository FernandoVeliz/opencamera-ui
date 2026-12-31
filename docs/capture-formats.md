# Capture formats: JPG, RAW, and JPG+RAW

## Goal

Give the camera screen a direct three-choice control for saved still output:

| Choice | Saved files |
| --- | --- |
| `JPG` | One `.jpg` |
| `RAW` | One `.dng` only — no `.jpg` is saved |
| `JPG+RAW` | Paired `.jpg` and `.dng` with the same basename |

## What upstream Open Camera already provides

Open Camera already has a `preference_raw` string preference with three values:

| Upstream value | Upstream meaning | Saved output |
| --- | --- | --- |
| `preference_raw_no` | RAW off | JPG |
| `preference_raw_only` | RAW only | DNG only |
| `preference_raw_yes` | RAW + JPEG | JPG + DNG |

Its RAW pipeline works as follows:

- For both `RAW` and `JPG+RAW`, `CameraController2` requests JPEG + RAW streams; RAW is supported per camera/lens through Camera2 `RAW` capability.
- In RAW-only mode, the JPEG data is still captured internally and decoded for the last-image thumbnail, pause-preview, and save-preview flow, but `ImageSaver.saveSingleImageNow()` skips writing the JPEG file (`raw_only == true`) and marks the JPEG side successful.
- The DNG is written separately by `onRawPictureTaken()` → `ImageSaver.saveImageRaw()`.
- `JPG+RAW` uses one shared timestamp so the JPEG and DNG basenames match.
- HDR/expo-bracketing/focus-bracketing modes use upstream's `isRawAllowed(photo_mode)` rules.

Because this machinery already exists and is well tested upstream, the fork exposes it through a clear format control instead of rewriting the Camera2 target/session lifecycle. A future optional-JPEG refactor could avoid even the internal thumbnail JPEG capture in RAW-only mode.

## Fork implementation

### Pure format model

`app/src/main/java/com/example/opencameraui/capture/CaptureFormat.kt`:

- `CaptureFormat`: `JPG`, `RAW`, `JPG_RAW`, each with the upstream preference value, display label, and `savesJpeg` / `savesRaw` flags.
- `CaptureFormat.fromPref(value)` maps upstream preference values; unknown/null values fall back to `JPG`.
- `CaptureFormat.effective(requested, rawSupported, rawAllowed)` returns the format actually saved: RAW requests fall back to `JPG` when the lens lacks RAW or the photo mode disallows RAW.
- `CaptureFormat.requiresRawPipelineChange(previous, next)` is true when RAW output is being turned on/off (`JPG ↔ RAW` and `JPG ↔ JPG+RAW`), false for `RAW ↔ JPG+RAW`.

Unit coverage: `CaptureFormatTest` (10 tests).

### Visible selector

`CaptureFormatControlView` lives in `activity_main.xml` and is attached in `MainActivity.onCreate()`. It is hidden under the Compose cover and acts as the format controller: the top-bar Compose format button (`ModernCameraScreen`) calls `selectFormat()` through `CameraScreenBridge`, reads `getRequestedFormat()`, `getEffectiveFormat()`, and `isRawAvailable()`, and polls the same upstream preference.

Compose interaction (2026-12-29):

- The top pill sits next to the `PHOTO / VIDEO` switch (no caption label), shows the current format as `JPG ›`, `RAW ›`, or `JPG+RAW ›`, and is visible only in Photo mode (independent of camera-controller readiness).
- **Tap cycles** `JPG → RAW → JPG+RAW → JPG`. The bridge caches the last effective format and RAW availability while the controller is momentarily absent during lens/mode reconfiguration, so the label does not disappear or flash `JPG`.
- **Hold (long press)** opens a translucent **Capture format** sheet containing the three-segment `JPG / RAW / JPG+RAW` selector (the previous always-visible pill look). RAW options are dimmed and explain themselves when the active lens or photo mode disallows RAW. Tapping an accepted option applies it and closes the sheet.
- The legacy `CaptureFormatControlView` pill described below remains in the XML layout under the cover as the controller/persistence owner; its rules are shared by both surfaces.

- Three segments in a translucent rounded bar: `JPG`, `RAW`, `JPG+RAW`.
- Selected segment uses the teal accent fill; unselected segments are light text on the dark translucent bar.
- Hidden in video mode and before the camera controller is available; shown in photo mode with polling at 150 ms.
- Reads/writes upstream `preference_raw`, so the legacy **Photo settings → RAW** option and the quick selector always agree.

Interaction rules:

- Selecting `RAW` or `JPG+RAW` when the active lens/mode cannot save RAW is rejected with a short message; those segments are dimmed.
- `JPG ↔ RAW` and `JPG ↔ JPG+RAW` change the Camera2 output targets, so the selector reconciles the active lens with `MainActivity.prepareLensForCaptureFormat()` and, unless that already reopened the camera (RAW physical-lens switch), calls `MainActivity.updateForSettings(true, "", true, false)` to reconfigure the preview session without dimming.
- `RAW ↔ JPG+RAW` only changes save policy; no camera restart is needed and the change is immediate.
- Reconfiguring the camera without closing it (for example `JPG ↔ RAW` via `updateForSettings()`) while a shutter/ISO priority loop is active is handled by resetting loop state at the end of `Preview.setupCameraParameters()` and re-arming on preview start; see [exposure-engine.md](exposure-engine.md#reconfiguration-while-a-program-is-active).
- During a format transition, a 1-second guard prevents overlapping reconfigurations and the preview-in-progress/capture-busy states reject or wait safely.
- The upstream raw preference is applied automatically when switching back to a RAW-capable lens or photo mode.

### RAW-only fallback fix

Upstream `MyApplicationInterface.isRawOnly(photo_mode)` did not verify that the current camera supports RAW. If a RAW-only preference remained while using a lens/mode without RAW, `ImageSaver` could skip the JPEG while no DNG was produced, saving nothing. The fork adds:

```java
if (!main_activity.getPreview().supportsRaw())
    return false;
```

The view also displays the effective format (`JPG`) with dimmed RAW segments in that case.

## Per-lens RAW routing (2026-12-31)

Previously every rear quick lens (`0.6x`, `1x`, `3x`) stayed on the logical camera and applied zoom, so the RAW stream always came from the main logical sensor and a `3x` or `0.6x` RAW saved a ~1x DNG. Now:

- `LensCapturePolicy.shouldUsePhysicalCamera(rawRequested, rawAllowed, isPrimaryLens, physicalSupportsRaw)` decides routing: JPG always uses logical zoom; RAW/JPG+RAW use the physical camera for non-primary RAW-capable lenses (primary 1x stays on the logical/main camera).
- `MainActivity.selectBackLens()` opens the physical camera for those lenses when RAW is requested; `MainActivity.prepareLensForCaptureFormat(rawRequested)` reconciles the selected lens on format changes (JPG -> RAW/JPG+RAW switches to physical; RAW/JPG+RAW -> JPG reopens the logical camera with a pending zoom so pinch-to-zoom returns). `CaptureFormatControlView.selectFormat()` calls it before deciding whether to call `updateForSettings()`, avoiding a double camera reopen.
- Physical lenses without RAW, and photo modes where `isRawAllowed()` is false, fall back to logical zoom.
- Tradeoff: physical cameras have zoom disabled in `CameraController2`, so pinch-to-zoom is unavailable while a non-primary RAW lens is active; use 1x or JPG to zoom.

Unit coverage: `LensCapturePolicyTest` (5 tests). Device coverage: `RawLensRoutingInstrumentedTest` (routing across JPG/RAW/JPG+RAW and all three rear lenses), plus real RAW captures parsed for dimensions/focal length: `0.6x` physical `3` -> 4208x3120 DNG (2.13 mm); `1x` logical/main -> 4096x3072 DNG (5.89 mm); `3x` physical `5` -> 3648x2736 DNG (7.06 mm). Full fork suite 13/13 passed on the Edge 50 Pro on 2026-12-31.

## On-device verification (Motorola Edge 50 Pro, 2026-12-28)

Manual UI + file checks on the main rear lens:

| Selected format | Captured file(s) | Notes |
| --- | --- | --- |
| `RAW` | `IMG_20261228_213146.dng` (25,195,876 bytes) | No `.jpg` written. Header `49 49 2a 00` (little-endian TIFF/DNG). Legacy overlay showed RAW ONLY. |
| `JPG+RAW` | `IMG_20261228_213201.jpg` (214,571 bytes) + `IMG_20261228_213201.dng` (25,195,876 bytes) | Matching basename pair. JPEG header `ff d8 ff e1`. |
| `JPG` | `IMG_20261228_213217.jpg` (357,070 bytes) | No `.dng` written. |

Automated instrumentation:

- `CaptureFormatControlInstrumentedTest` passed (2 tests):
  - JPG selected → upstream `preference_raw_no`;
  - JPG → RAW reconfigured the session and persisted `preference_raw_only`;
  - RAW → JPG+RAW persisted `preference_raw_yes` without a pipeline restart;
  - RAW → JPG+RAW → RAW → JPG returned to `preference_raw_no` with the preview running;
  - `formatSwitchDuringShutterPriorityReappliesLoop`: with a live 1/60 s shutter-priority loop, JPG → RAW → JPG each re-armed the loop on the reconfigured controller (manual ISO, positive ISO, shutter held) and Auto still restored native AE.
- Format switching under a live loop was also checked manually on the Edge 50 Pro: `RAW` capture `IMG_20261228_220757.dng` and `JPG` capture `IMG_20261228_220812.jpg` both saved while shutter priority stayed at 1/60 s, with no crash. This closed the stale-ISO crash described in [exposure-engine.md](exposure-engine.md#reconfiguration-while-a-program-is-active).
- Existing device tests still pass after the change:
  - `ShutterPriorityControlInstrumentedTest`
  - `ShutterPriorityInstrumentedTest` (2 tests)
  - `LensProbeInstrumentedTest`
- All test captures listed above were removed from the device afterwards.

Screenshot checks:

- Format bar renders above the exposure pill and selected segment is clearly highlighted.
- Selecting RAW changes the legacy RAW overlay to RAW ONLY and the quick selector shows RAW selected.
- The format selector animates/recovers cleanly after the session reconfiguration for JPG ↔ RAW.

## Remaining limitations and follow-ups

- **External DNG editor:** file signature and size were verified, and the DNG is created by Camera2's `DngCreator`, but opening the test DNG in a desktop/mobile raw editor has not been recorded yet.
- **Non-RAW lens fallback:** all Edge 50 Pro rear lenses report RAW at the HAL, so the dimmed-RAW fallback was not exercised on-device. `CaptureFormat.effective()`, `LensCapturePolicy`, and the `isRawOnly` guard are unit/code covered.
- **Front-camera RAW:** the front camera reports RAW and the logical path was exercised previously, but the per-lens routing test only covers the three rear lenses; front RAW capture remains unverified.
- **Physical RAW zoom:** pinch-to-zoom is disabled while a physical 0.6x/3x RAW lens is active; switch to 1x or JPG to zoom.
- **Photo-mode conflicts:** HDR/expo-bracketing/focus-bracketing RAW rules rely on upstream `isRawAllowed`; quick-selector dimming while in those modes has not been manually checked.
- **RAW-only internal JPEG:** the camera still captures a low-quality JPEG internally for thumbnail/pause preview, which is not saved. This is intentional reuse of upstream behavior, not a saved `.jpg` output.
- **Video mode:** the selector is hidden; video snapshot still saves JPG only.
- **File format state in legacy Settings:** changing RAW from legacy settings while the quick selector is visible is synchronized through polling; if both are changed while camera is restarting, the selector's one-second guard applies.
