# OnePlus 12R: what the camera reports

Read on 2026-12-30 over wireless ADB from the user's phone. Everything here is what the phone *reports* through `dumpsys media.camera`. No frame has been captured yet, so none of it is tested in practice.

- Model CPH2585 (India), Android 16 (API 36), build CPH2585_16.0.5.1302, Snapdragon 8 Gen 2 (SM8550).
- Per-camera extract: `data/device/camera-summary.txt`, made with `tools/camera_dump_summary.py`.
- The raw dumps stay on the development machine in `data/device/raw/` (git-ignored: they hold device identifiers).

## The one finding that changes the design

**Open camera ID 2, not ID 0.**

| | ID 0 (what apps get by default) | ID 2 (main sensor on its own) |
|---|---|---|
| Kind | Logical camera: main + ultra-wide (IDs 2 and 3) | Physical main camera |
| Longest exposure | **0.8 s** | **32.0 s** |
| ISO | 100 to 6400 | 100 to 6400 |
| RAW | yes | yes |

The default back camera caps manual exposure at 0.8 s. The 2 to 5 s frames the plan depends on are only reported on ID 2. The phone lists ID 2 as a normal (not system-only) camera, so a third-party app should be able to open it directly. That is the first thing to prove with a test app.

## Cameras

| ID | What | Focal length | Aperture | RAW size | Exposure range | ISO | Open to apps |
|---|---|---|---|---|---|---|---|
| 0 | Back, logical (2 + 3) | 5.59 mm | f/1.8 | 4096 x 3072 | 83 µs to 0.8 s | 100 to 6400 | yes |
| 1 | Front | 3.23 mm | f/2.4 | 2304 x 1728 active | 33 µs to 0.6 s | 100 to 1600 | yes |
| 2 | Back, main (IMX890) | 5.59 mm | f/1.8 | 4096 x 3072 | 83 µs to 32.0 s | 100 to 6400 | yes |
| 3 | Back, ultra-wide | 1.68 mm | f/2.2 | 3264 x 2448 | 73 µs to 0.8 s | 100 to 1600 | yes |
| 4 | Back, macro | 1.77 mm | f/2.4 | 1600 x 1200 | to 1.8 s | 100 to 1500 | no (system only) |
| 5 | Back, logical (2 + 3) | 5.59 mm | f/1.8 | 4096 x 3072 | 83 µs to 0.8 s | 100 to 6400 | no (system only) |

All six report hardware level 3 with the RAW, manual sensor, manual post-processing, read sensor settings and burst capabilities.

## Main camera (ID 2) in detail

| Property | Reported value | Note |
|---|---|---|
| Hardware level | LEVEL_3 | Confirms the handover |
| Sensor area | 8.192 x 6.144 mm | |
| RAW output | 4096 x 3072 (12.5 MP) in RAW16, RAW10 and private RAW | 2.0 µm binned pixels |
| 50 MP RAW | Not offered through the standard interface | A vendor list mentions 8192 x 6144, but the standard full-resolution entries are empty. Treat 50 MP RAW as unavailable until proven otherwise. |
| Bit depth | 10 bit (white level 1023, black level 64) | |
| Colour pattern | BGGR | |
| Focal length | 5.59 mm | Handover estimate was 5.7 mm |
| Aperture | f/1.8, lens opening 3.1 mm (calc) | |
| Exposure | 82.7 µs to 32.0 s | |
| Longest frame duration | 32.0 s | |
| ISO | 100 to 6400, all analogue | |
| Frame-by-frame control | PER_FRAME_CONTROL | Settings take effect on the exact frame requested |
| Timestamps | REALTIME | Same clock as the motion sensors, so frames and sensor readings can be lined up |
| Focus | Minimum 10 dioptres (10 cm); hyperfocal 0.115 dioptres (8.7 m); calibration APPROXIMATE | Infinity focus cannot be trusted from the number. It has to be found on a star. |
| Optical stabilisation | Only "off" is listed | The app cannot switch it; whether the lens still floats is unknown |
| Lens distortion | All zeros | Not calibrated by the maker; the app must measure it |
| Focal length in pixels | 2795, centre 2048, 1536 | Agrees with 5.59 mm / 2.0 µm |
| Lens shading | Already applied to RAW (`lensShadingApplied` true); a shading map is available | Matters for flat-field correction: RAW is not untouched sensor data |
| Hot pixels | Correction modes off / fast / high quality; no hot pixel map | |
| Noise reduction | Can be turned off | |

## Numbers that follow (calc, from the reported values)

| Quantity | Bare phone | Behind 12x monocular | Behind 20x telescope |
|---|---|---|---|
| Effective focal length | 5.59 mm | 67 mm | 112 mm |
| Image scale (12.5 MP) | 73.8 arcsec/px | 6.2 arcsec/px | 3.7 arcsec/px |
| Effective aperture | 3.1 mm | 37 mm | 62 mm |
| Field of view | 72.5 x 57.6 degrees | round, set by the optic | round, set by the optic |
| Sky drift at 15 arcsec/s | 1 px in 4.9 s | 2.4 px/s | 4.1 px/s |

35 mm equivalent focal length: 23.6 mm (published: 24 mm).

These agree with the handover's section 5 to within a few percent. The 36 and 3 arcsec/px "full resolution" figures there assumed 50 MP RAW, which the phone does not offer through the standard interface.

## Motion sensors

Bosch BMI26x accelerometer and gyroscope; Memsic MMC56x3x magnetometer. Calibrated and uncalibrated streams of each are present, plus rotation vector, game rotation vector (no compass), geomagnetic rotation vector and gravity.

## Still to do

1. Prove ID 2 opens from a third-party app and delivers a multi-second RAW frame.
2. Roof frames in the stock Pro mode at 5, 10 and 30 s, pulled over ADB.
3. Find where infinity focus really is, and whether it shifts with temperature.
4. Measure lens distortion from a star field.
