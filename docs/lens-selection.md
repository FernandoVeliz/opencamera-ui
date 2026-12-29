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

The MainActivity API for the future Compose UI:

| Method | Purpose |
| --- | --- |
| `getQuickBackLenses()` | Quick lenses to show now, honouring the saved assignment |
| `getAvailableBackQuickLenses()` | Every available physical rear lens with its computed label |
| `assignQuickBackLenses(List<String>)` | Save the chosen lenses and order; `null` resets |
| `resetQuickBackLenses()` | Restore the default row |
| `selectBackLens(String physicalId)` | Switch directly to that rear lens (also from the front camera) |
| `getSelectedBackLensId()` | Selected physical ID, or the primary ID while the logical camera uses auto lens selection |

The assignment sheet will use `getAvailableBackQuickLenses()` as choices and `assignQuickBackLenses()` to save. Selecting a quick button calls `selectBackLens()`.

## Status

- Pure label/selection logic and tests are implemented and pass (12 unit tests in `QuickLensResolverTest`).
- The Edge 50 Pro characteristics probe confirmed the physical ID/FOV table above.
- `LensProbeInstrumentedTest` passes on the Edge 50 Pro:
  - default quick lenses resolve to IDs `[3, 2, 5]` with labels `[0.6x, 1x, 3x]`;
  - assigning `[5, 3]` produces `[3x, 0.6x]`; an explicit empty assignment hides the selector; reset restores defaults;
  - `selectBackLens()` opens physical cameras `2`, `3`, and `5` through logical camera `0`, with previews starting successfully and `getSelectedBackLensId()` reporting the chosen lens;
  - the lens ranges reported after switching match the HAL data: physical `2` has max ISO 25500 and max exposure 252.8 ms; physical `3` and `5` have max ISO 1600 and max exposure about 250 ms.
