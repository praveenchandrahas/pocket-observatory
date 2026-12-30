# OnePlus 12R: what the camera reports

Read on 2026-12-30 over wireless ADB from the user's phone. Most of this is what the phone *reports* through `dumpsys media.camera`. The section "Proved with the app" lists what has actually been tried.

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

The default back camera caps manual exposure at 0.8 s. The 2 to 5 s frames the plan depends on are only reported on ID 2. The phone lists ID 2 as a normal (not system-only) camera, so a third-party app should be able to open it directly. This was proved the same day: see below.

## Proved with the app (2026-12-30, indoors, daylight)

The project's own app opened camera ID 2 and took single RAW frames with manual settings at ISO 100:

| Asked for | Exposure the phone reported | Frame duration reported |
|---|---|---|
| 0.1 s | 0.100 s | 0.100 s |
| 2 s | 2.000 s | 2.000 s |
| 5 s | 5.000 s | 5.000 s |
| 30 s | 30.000 s | 30.000 s |

- Frames were 4096 x 3072 RAW and grew brighter with exposure until fully saturated, as expected in a lit room, so the sensor really was integrating for longer.
- Continuous capture ran at about 35 frames a second at 20 ms exposure.
- Rolling-shutter read-out time is reported as 28 ms.
- After the 30 s frame, the next request took about 9 s to be answered and requests sent sooner were dropped. The camera seems to stay on the slow rhythm for a while.
- With white balance off, the phone reports colour gains and neutral point of 1.

Not yet tried: anything under a night sky, dark frames with the lens covered, and whether camera ID 0 really refuses exposures over 0.8 s.

## Dark frames (2026-12-30, lens covered, indoors, afternoon)

Camera ID 2, RAW, phone face down on a cloth. Session `data/sessions/20261230-140413` (kept on the development machine, not in git), analysed with `tools/analyse_darks.py`. Values are in raw units (DN) on the 10-bit scale, where the black level is 64 and white is 1023.

| ISO | Exposure | Frames | Median | Noise between frames | Pixels >10 sigma in one frame | Hot in every frame |
|---|---|---|---|---|---|---|
| 800 | 2 s | 4 | 64 | 1.2 | 193 | 46 |
| 800 | 5 s | 4 | 64 | 1.3 | 554 | 186 |
| 800 | 30 s | 5 | 67 | 1.9 | 4,332 | 1,576 |
| 3200 | 2 s | 4 | 64 | 3.6 | 460 | 106 |
| 3200 | 5 s | 4 | 65 | 4.0 | 906 | 288 |
| 3200 | 30 s | 4 | 76 | 6.5 | 6,066 | 1,992 |

What this says:

- At the exposures the plan uses (2 to 5 s) the sensor is clean: noise barely above the read noise, and a few hundred hot pixels out of 12.6 million. A hot-pixel map made from darks will remove them.
- At 30 s the dark signal and the hot pixels grow several-fold. Another reason to stack short frames rather than take long ones.
- Noise roughly triples from ISO 800 to 3200, as gain does, so the sensor's read noise in electrons is about the same at both: no hidden benefit to very high ISO beyond keeping faint stars above the 10-bit steps.
- The 30 s frames have a median above their mean, so part of the frame sits darker than the rest. Possibly glow or an uneven correction applied by the phone; not yet looked at.
- Asked for ISO 800 and 3200 at 1 ms, the phone reported 814 and 3251: it rounds the gain to its own steps at short exposures.
- The phone was warm from use; dark current rises with temperature, so a cool night will be better than this.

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

1. Dark frames again on a cool night, to see how much the noise and hot pixels drop.
2. Roof frames in the stock Pro mode at 5, 10 and 30 s, pulled over ADB.
3. Find where infinity focus really is, and whether it shifts with temperature.
4. Measure lens distortion from a star field.
