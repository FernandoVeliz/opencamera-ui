# Simplified rear lens selection

## Goal

Replace the long logical/physical camera list with a small row of lens buttons such as **0.6x**, **1x**, **3x** when the back camera is active. The labels come from each lens's field of view rather than a hard-coded per-phone table, and the user can assign which physical lenses appear.

## What the camera exposes

Open Camera addresses cameras by their index in `CameraManager.getCameraIdList()`. On the Edge 50 Pro that is:

- index `0`: the back logical multi-camera, `physicalCameraIds = {2, 3, 5}`;
- index `1`: the front camera.

The physical cameras cannot be opened as top-level cameras. Open Camera's `CameraController2` already supports them by opening the logical camera and attaching the selected physical camera ID to its output configurations. `MainActivity.userSwitchToCamera(logicalIndex, physicalId)` therefore switches lenses while keeping the logical camera session.

## Catalog and labels

`BackLensCatalog` builds one entry per back-facing logical camera that exposes at least two physical lenses. For each physical lens it records:

- physical camera ID;
- focal length and aperture;
- horizontal field of view, computed from sensor physical size, active-array crop, pixel array, and focal length;
- whether it is the primary (1x) lens.

The primary lens is the physical lens matching the logical camera's focal length, aperture and field of view. If none matches within tolerance, the lens with the field of view closest to the logical camera is marked primary.

`QuickLensResolver` computes the optical zoom equivalent relative to the primary lens:

```text
zoom = tan(primaryFov / 2) / tan(lensFov / 2)
```

Labels snap to common camera values (`0.5x`, `0.6x`, `0.7x`, `1x`, `2x`, `3x`, `5x`, `10x`) when within 15% of the computed value; otherwise a one-decimal value such as `1.3x` or `8x` is shown. Labels are derived from geometry, not from motorola-specific constants.

### Edge 50 Pro result

| Physical ID | Lens | Focal / aperture | Horizontal FOV | Relative zoom | Label |
| --- | --- | --- | --- | --- | --- |
| `3` | Ultra-wide | 2.13 mm, f/2.2 | 95.78° | 0.633x | `0.6x` |
| `2` | Main | 5.895 mm, f/1.4 | 70.01° | 1.000x | `1x` |
| `5` | Telephoto | 7.06 mm, f/2.0 | 28.97° | 2.711x | `3x` |

Default quick row: `0.6x`, `1x`, `3x`, in ascending magnification.

## Default selection and user assignment

With no saved assignment, every physical back lens is shown from widest to narrowest.

A saved assignment is an ordered list of physical IDs stored per logical camera in default shared preferences (`quick_back_lenses_<logicalCameraId>`). It controls both membership and display order.

- Unknown or duplicate IDs are ignored.
- An explicitly empty list hides the quick selector without deleting the user's intent.
- A non-empty assignment whose IDs all no longer exist falls back to the default row, so a stale setting does not leave the selector empty.

The MainActivity API used by the quick-lens controls (Compose pill/sheet and the legacy controller view):

| Method | Purpose |
| --- | --- |
| `getQuickBackLenses()` | Quick lenses to show now, honouring the saved assignment |
| `getAvailableBackQuickLenses()` | Every available physical rear lens with its computed label |
| `assignQuickBackLenses(List<String>)` | Save the chosen lenses and order; `null` resets |
| `resetQuickBackLenses()` | Restore the default row |
| `selectBackLens(String physicalId)` | Select that rear lens: zooms the logical back camera to the lens's optical zoom when its zoom range can reach it (keeping pinch-to-zoom available), otherwise falls back to opening the explicit physical camera; also switches from the front camera or a physical camera back to the logical back camera first and applies the zoom when the preview starts |
| `getSelectedBackLensId()` | Selected lens ID: explicit physical ID when a physical camera is active, otherwise the lens whose optical zoom is closest to the logical camera's current zoom ratio (so pinch zoom / automatic HAL lens changes update the selected lens), or the primary lens when zoom is unavailable |

## Pinch zoom and automatic lens switching

On Android 11+ the logical rear camera exposes a zoom range (often down to the ultra-wide lens, e.g. 0.6x) and its HAL automatically switches physical lenses as the zoom ratio crosses lens boundaries.

- **Pinch zoom updates the quick-lens selection.** While the logical camera is zoomed (by pinch or by QuickLens), `getSelectedBackLensId()` maps `Preview.getZoomRatio()` to the closest optical lens through `QuickLensZoom.lensForZoom()` (log-space distance to each lens's FOV-derived relative zoom). Tapping a lens when the current zoom is between lenses (for example 1.5x while the 1x lens is highlighted) zooms to that lens's exact optical zoom. The Compose `QuickLensPill` highlight updates on `CameraScreenBridge`'s 110 ms poll, so the selection follows the zoom without a camera reopen.
- **Manual lens choice keeps pinch zoom.** Instead of always opening a physical camera (which upstream `CameraController2` intentionally disables zoom for), `selectBackLens()` zooms the logical camera to the lens's optical zoom when `QuickLensZoom.canReachByZoom()` says the current logical zoom range can reach it within ~12%. Switching from a physical camera or the front camera reopens the logical back camera and applies the pending zoom in `MainActivity.applyPendingQuickLensZoom()` (called from `MyApplicationInterface.cameraSetup()`). Only when zoom cannot represent a lens (for example an ultra-wide lens outside the logical camera's minimum zoom, or modes where zoom is disabled such as Panorama) does it fall back to the old explicit physical-camera switch.
- **Hidden active lens fallback** is now driven by an explicit pending fallback id set when the active lens is hidden in the assignment sheet, so pinch-zooming into a lens that is not in the quick row no longer forces the zoom back to a quick-row lens.
- **RAW per-lens routing (2026-12-31):** when the requested format is `RAW` or `JPG+RAW`, `selectBackLens()` opens a non-primary lens as its physical camera if that physical camera reports Camera2 `RAW` (the DNG then comes from that lens's own sensor and has its own focal length/size). The primary 1x lens stays on the logical camera. `JPG` keeps the logical-zoom path above, and lenses whose physical camera lacks RAW (or photo modes where RAW is disallowed) fall back to logical zoom. `LensCapturePolicy` holds the pure decision. Changing format calls `MainActivity.prepareLensForCaptureFormat(rawRequested)` after `preference_raw` is written and before the session is reconfigured: `JPG -> RAW/JPG+RAW` switches a selected non-primary lens to physical, `RAW/JPG+RAW -> JPG` reopens the logical camera with a pending zoom to the selected lens (restoring pinch-to-zoom), and when no lens switch is needed the normal `updateForSettings()` reconfigure handles the session once. Verified on the Edge 50 Pro 2026-12-31 by `RawLensRoutingInstrumentedTest` and real DNG captures from all three rear lenses (`.dng` dimensions 4208x3120 for 0.6x / physical `3`, 4096x3072 for 1x logical/main, 3648x2736 for 3x / physical `5`; focal lengths 2.13 mm / 5.89 mm / 7.06 mm). Pinch-to-zoom is disabled while a physical RAW lens is active, by design; switch to 1x or JPG to zoom.

## Visible quick-lens controls

The camera screen is now the Compose screen (`com.example.opencameraui.ui.compose`, see [compose-camera-screen.md](compose-camera-screen.md)). It renders the quick-lens pill and a Compose **Quick lenses** sheet (same labels, roles/FOV text, checkbox rows, Reset, at-least-one rule, and active-lens fallback); `QuickLensControlView` is kept in the XML layout under the cover as the controller that performs those actions. The behavior below is shared by both surfaces.

`QuickLensControlView` (`app/src/main/java/com/example/opencameraui/ui/QuickLensControlView.kt`) is placed above the format selector and exposure pill in `activity_main.xml` and attached to the preview in `MainActivity.onCreate()`.

### Quick row

- Translucent dark rounded pill showing one button per `getQuickBackLenses()` entry, then a divider and a teal **Edit** action. The selected lens uses the teal accent fill with dark bold text.
- Labels and order come from `QuickLensResolver`: widest to narrowest (`0.6x`, `1x`, `3x` on the Edge 50 Pro).
- Tapping a lens calls `selectBackLens()` (logical-zoom selection when reachable, physical-camera fallback otherwise). The selected highlight follows the logical zoom ratio during pinch zoom and snaps to a lens's exact optical zoom when its quick button is tapped. The legacy row dims while a camera reopens and restores when the new preview starts; taps are ignored for the short transition window. A tap during a capture shows `Wait for the current capture to finish`.
- The row is hidden in video mode, on the front camera, and until a rear lens/controller is available.

### Assignment sheet

Tapping **Edit** opens a translucent bottom sheet (no dim scrim or shadow) listing every available rear lens from `getAvailableBackQuickLenses()` with:

- the derived zoom label (`0.6x`, `1x`, `3x`, …);
- its role and horizontal field of view (`Ultra-wide lens · 96° view`, `Main camera · 70° view`, `Telephoto lens · 29° view`);
- a checkbox showing whether it is in the quick row.

Changes apply immediately and save through `QuickLensPreferences`:

- Toggling a lens calls `assignQuickBackLenses()` with the remaining lens IDs in widest-to-narrowest order.
- Removing the last checked lens is rejected with `Keep at least one quick lens.` so the row (and the **Edit** entry point) never disappears.
- **Reset to all lenses** calls `resetQuickBackLenses()` and restores the default full set.
- Hiding the lens that is currently active switches to the primary (1x) lens if it is still shown, otherwise to the widest remaining lens. This can happen immediately when the preview is ready, or as soon as the sheet is dismissed if a switch was already in progress.
- While the sheet is open the row is hidden so it does not ghost through the translucent panel; it reappears when the sheet is dismissed. **Done**, Back, or tapping outside closes the sheet.

The pure assignment rules (ordering, last-lens rule, unknown IDs, fallback choice) live in `QuickLensSelection` (`com.example.opencameraui.lens`) with 8 JVM tests in `QuickLensSelectionTest`.

## Status

- Pure label/selection logic and tests are implemented and pass (12 unit tests in `QuickLensResolverTest`, 8 in `QuickLensSelectionTest`).
- **Zoom/lens sync (`fix/pinch-lens-sync`, verified on the Edge 50 Pro 2026-12-29):** `QuickLensZoom` + `QuickLensZoomTest` (5 unit tests) added for lens/zoom mapping and reachability; `MainActivity.selectBackLens()/getSelectedBackLensId()` and `QuickLensControlView` updated as described above. On the Edge 50 Pro the logical camera's zoom range reaches all three lenses (`zoomRatio` 0.63 for 0.6x, 1.0 for 1x, 2.73 for 3x), so every quick-lens tap stays on the logical camera (`prefPhysical=null`, `supportsZoom=true`, ISO max 25500) and pinch-to-zoom remains available after manual selection. `LensProbeInstrumentedTest` passed and logged:
  - `SWITCHED quick lens id=2 -> selectedLens=2 prefPhysical=null cameraIndex=0 supportsZoom=true zoomRatio=1.0`
  - `SWITCHED quick lens id=3 -> selectedLens=3 prefPhysical=null cameraIndex=0 supportsZoom=true zoomRatio=0.63`
  - `SWITCHED quick lens id=5 -> selectedLens=5 prefPhysical=null cameraIndex=0 supportsZoom=true zoomRatio=2.73`
  - `zoomTo telephoto lens 5 index=119` and `zoomTo primary lens 2 index=34` both updated `getSelectedBackLensId()` accordingly.
  - Local unit tests: 133 pass (128 + 5 `QuickLensZoomTest`); device: Compose class 4/4, full fork suite 11/11, including `QuickLensControlInstrumentedTest` with shutter priority, RAW persistence and active-lens hide fallback.
- Previous behavior verified on the Edge 50 Pro before the zoom-based change (historical):
  - default quick lenses resolve to IDs `[3, 2, 5]` with labels `[0.6x, 1x, 3x]`;
  - assigning `[5, 3]` produces `[3x, 0.6x]`; an explicit empty assignment hides the selector; reset restores defaults;
  - `selectBackLens()` opened physical cameras `2`, `3`, and `5` through logical camera `0`, with previews starting successfully and `getSelectedBackLensId()` reporting the chosen lens;
  - the lens ranges reported after switching matched the HAL data: physical `2` has max ISO 25500 and max exposure 252.8 ms; physical `3` and `5` have max ISO 1600 and max exposure about 250 ms.
- `QuickLensControlInstrumentedTest` passed on the Edge 50 Pro (2026-12-28 for the physical-switch implementation, and again 2026-12-29 on the zoom-based implementation) and covers the visible controls end to end:
  - the row becomes visible on the back camera and lists `[0.6x, 1x, 3x]` for IDs `[3, 2, 5]`;
  - opening the sheet hides the row; hiding every non-active lens leaves only the active lens, and removing the last lens is rejected; **Reset** restores all lenses;
  - switching to a non-primary lens through the row updates `getSelectedBackLensId()` and the highlighted button;
  - hiding the active lens from the sheet removes it from the assignment and falls back to the primary lens (`3 → 2` observed);
  - with a live 1/60 s shutter-priority loop, switching `1x → 0.6x → 1x` through the row re-arms and converges the loop on each lens: `0.6x` uses max ISO 1600 and active ISO 1600, returning to `1x` restores max ISO 25500;
  - selecting `RAW` then switching `1x → 0.6x` keeps `preference_raw_only` and the selector reports effective `RAW`;
  - switching to the front camera hides the row; returning to the back camera restores it.
- Manual UI checks on the Edge 50 Pro:
  - the row, selected highlight, and **Edit** action render above the format selector and exposure pill;
  - the assignment sheet shows all three lenses with labels, roles, FOV, and checkboxes; hiding `3x` and tapping **Done** removes it from the row;
  - after `force-stop` and relaunch, the row still showed only `0.6x` and `1x` (`quick_back_lenses_0=3<unit-separator>2`); **Reset to all lenses** restored all three and removed the saved key;
  - the sheet is translucent with the viewfinder visible behind it and has no dim scrim.

## Follow-ups

- **Zoom-based lens selection** is verified on the Edge 50 Pro (2026-12-29) by `LensProbeInstrumentedTest`, `QuickLensControlInstrumentedTest` and the full Compose suite. A manual pinch gesture check of the highlight following the zoom in real time is still worth doing on the next visual pass; on other devices, a lens outside the logical camera's zoom range falls back to its physical camera automatically (`QuickLensZoom.canReachByZoom`).
- The sheet lists lenses widest to narrowest and does not offer drag-to-reorder, although `assignQuickBackLenses()` preserves custom order. A future reorder affordance can use that API without engine changes.
- The row is intentionally hidden in video mode; lens choice there remains the legacy camera switcher.
- A logical rear camera with only one physical lens shows a single quick button plus **Edit**; a dedicated/simplified single-lens case has not been checked on another device.
