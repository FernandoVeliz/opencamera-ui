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

Status: **pending device unlock**.

The debug APK (`com.example.opencameraui`) installed successfully on the phone. At the time of testing, the phone was on its secure lock screen, so no camera client could open and the framework camera-ID/lens mapping could not yet be recorded. No preview or capture tests have been run.

Next steps once unlocked:

1. Launch `com.example.opencameraui/net.sourceforge.opencamera.MainActivity`.
2. Record Open Camera's camera IDs, physical camera IDs, and which lens each maps to.
3. Verify camera permissions and confirm the baseline preview runs.

## Test checklist

Status values: `Not run`, `In progress`, `Pass`, `Fail`, `Blocked`.

| Area | Test | Status |
| --- | --- | --- |
| Baseline | App launches without crash under placeholder ID | Blocked (device locked) |
| Baseline | Preview opens; camera switch cycles all available lenses | Not run |
| Baseline | JPG capture saves and appears in gallery | Not run |
| Baseline | Existing raw-enabled capture saves JPG + DNG | Not run |
| Exposure | Auto shutter + auto ISO still works after refactor | Not run |
| Exposure | Manual shutter + manual ISO matches selected values | Not run |
| Exposure | Shutter priority holds shutter across 20 captures | Not run |
| Exposure | Shutter priority converges in bright, indoor, and dark scenes | Not run |
| Exposure | ISO min/max warnings appear at limits | Not run |
| Exposure | Lens switch updates ranges and re-seeds ISO | Not run |
| Exposure | Unsupported camera disables manual modes cleanly | Not run |
| Format | JPG only -> one `.jpg` file | Not run |
| Format | RAW only -> one `.dng` file, no `.jpg` | Not run |
| Format | JPG + RAW -> paired `.jpg` and `.dng` with matching names | Not run |
| Format | DNG opens in an external raw editor | Not run |
| Format | RAW-only has a usable thumbnail in the app/gallery | Not run |
| Format | Front, ultrawide, telephoto each honour their RAW capability | Not run |
| Format | Format selection survives camera switch or falls back clearly | Not run |
| Regression | HDR, burst, video, panorama still work in JPG mode | Not run |
| Regression | Advanced settings remain reachable | Not run |

## Evidence to record

For each passed camera test, attach or note:

- date and app commit;
- lens name and Camera2 camera ID;
- selected mode and output format;
- saved filename(s) and EXIF shutter/ISO where relevant;
- convergence time / measured ISO trace for shutter-priority runs;
- screenshot or screen recording for any UI state issue.

Keep personal photos out of the repository. Use test targets or non-sensitive scenes for public evidence.
