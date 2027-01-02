# Pocket Observatory: Handover

Written 2026-12-30 by Claude (cloud chat session) for Claude Desktop working on the user's Linux machine.
Everything was planned in one long conversation on 2026-12-29. Nothing has been built, bought or physically tested.
Revised 2026-12-30: the head's payload target was raised from 1 kg to 2 kg so a small telescope tube can replace the monocular later, and the drive ratio from about 10:1 to about 16:1 to match.

## 0. How to use this document

- This is the single source of truth as of its date. Read it fully before acting.
- Three older plan documents hold background, price sweeps and source links. They live in the claude.ai Project "Smart Telescope for iPhone" as `claude/smart-telescope-plan.md`, `claude/pocket-observatory-mount-plan.md` and `claude/pocket-observatory-monocular-plan.md`. Large parts were written when the camera was going to be an iPhone. Where they disagree with this handover, this handover wins.
- Figures marked (calc) are calculations made in that conversation from published specs. Figures marked (est) are estimates. Neither has been measured. Re-derive or measure before relying on them.
- Ask the user before: spending money, changing any decision in section 2, or publishing anything outside the project repo.
- Never report something as working until you have run it. Say "untested" plainly where that is the case.

## 1. The goal

A live-viewing rig for the night sky. A OnePlus 12R sits on a home-built motorised head and looks through a cheap 12x50 monocular. The user taps a target in a browser on an iPad, iPhone or laptop; the rig points itself, tracks, and stacks short exposures live, so the picture builds on the big screen within seconds. Good photos are a bonus, not the purpose.

The reference product is the ZWO Seestar S30 (30 mm smart telescope, about Rs 45,000 to 65,000 in India). The aim is to get as close to that experience as possible for roughly Rs 11,000 to 19,000 all in (est). The user enjoys the building itself and compares the philosophy to their Software-Defined Home Theatre work: software doing what expensive hardware usually does.

## 2. Decisions already made

| Topic | Decision |
|---|---|
| Name and repo | Pocket Observatory. Repo `pocket-observatory` under GitHub account `praveenchandrahas`. Public was proposed and not objected to; confirm before creating. |
| Camera | OnePlus 12R (model confirmed by the user), main camera only. |
| Viewing | Any browser on the same network. The phone runs a small web server; nothing is installed on the viewing device. |
| Purpose | Live viewing with automatic target finding. Frames of 2 to 5 s, live-stacked. |
| Platform | Android (Kotlin, Camera2). Built and installed directly from Linux. The pointing and stacking core must not be tied to Android, so an iPhone version stays possible. |
| Optic | Start with a Cason 12x50 monocular (about Rs 2,399 on Amazon.in) and the phone clip bundled with it. If the rig works well, the planned upgrade is a small telescope tube with an eyepiece (for example a 70 mm refractor), not a costlier monocular. The mount must therefore hold any optic by its 1/4 inch tripod thread. |
| Mount | Two-axis alt-azimuth head, "Stage B": NEMA 17 motors, TMC2209 drivers, belt reduction, ESP32, Bluetooth LE. Carries the phone plus an optic. Sized for 2 kg and a tube up to about 45 cm long (decided 2026-12-30). |
| Stage A | An earlier, smaller head (28BYJ-48 motors, phone only) was designed and then dropped as a build target. Its CAD is kept as reference only. Do not have it printed. |
| Brains | All intelligence in the phone app. The ESP32 firmware only steps motors, counts steps and enforces limits. |
| Pointing | Layered: phone sensors, then a one-tap sync, then motor step counts, then star solving as refinement (section 5). |
| Software base | Written from scratch using published algorithms. Existing apps (AstroShader, Stakka, Nocturne) were reviewed and are not a base. |
| Filters | No optical light-pollution filter for now. Software processing only. |
| Fabrication | Online 3D printing services in India, PETG. The user has no printer. |
| Shopping | Amazon.in for general items; any good Indian retailer for electronics (Robu, Robocraze, Probots, techiesms were used for prices). |
| Timeline | January and February 2027. |

## 3. The user's situation

- Only computer: a Linux machine. No Mac, no Windows.
- Devices: OnePlus 12R (the camera) and an iPhone 16 Pro Max. An iPad or a laptop was named as the viewing screen.
- Home: Hyderabad, Bortle 9 or worse. Dark site: Amrabad Tiger Reserve, about Bortle 2.5 to 3, visited occasionally. Latitude about 16 to 17 degrees north.
- Dark-site windows (new moon): 7 January, 6 February, 8 March 2027.
- Has a home-theatre projector and screen, useful for indoor testing (section 9).
- Current tripod is a cheap one with a spring phone holder and no screw. A tripod with a standard 1/4 inch screw must be bought.
- The user suggested reaching the phone from this machine with ADB over Wi-Fi.
- Budget is tight. Always look for the cheapest thing that works and say what it costs.

## 4. State on 2026-12-30

Done:

- Plans, price sweeps, design reasoning (the three plan documents).
- Stage A head v0.2: parametric OpenSCAD source and eight STL files, checked on screen only. Reference material.
- A seed folder for the repo (delivered with this handover as `pocket-observatory-handover.zip`).

Not done:

- No star-solving code. Live stacking is written (below) but has not seen real stars.
- Nothing has been bought.
- The 12R's camera limits were read from the device on 2026-12-30 (`docs/device-12r.md`). No frame has been captured yet.
- App skeleton (2026-12-30, see `app/README.md`): manual RAW capture on camera ID 2, live preview, sensor logging, recording, replay and the web page. Exposures of 2, 5 and 30 s were proved on the phone, indoors.
- Sky maths, Sun/Moon/planet positions, sensor pointing with one-tap sync, the "Tonight" list (151 deep-sky targets from OpenNGC plus the planets and Moon) and the phone side of the mount link (2026-12-30, `app/core/`). The sky maths is tested against astropy; pointing is tested in code only, not yet under the sky.
- Live stacking (2027-01-02, `app/core/.../core/stack/`, `app/.../stack/Stacker.kt`): hot-pixel fixing, star detection, alignment, a running mean with outlier rejection, the stack in the browser. Written in Kotlin in `app/core`. Tested on the computer with fake stars and with fake stars drawn on real 12R dark frames; never run on real stars, speed on the phone unmeasured.
- Dark frames at ISO 800 and 3200, 2 to 30 s (2026-12-30, `docs/device-12r.md`).
- Mount firmware (2026-12-30, see `firmware/README.md`): written, compiles for the ESP32, and its motion logic passes 13 tests on the computer. Never run on hardware.
- The sky simulator was set aside at the user's request on 2026-12-30.
- Reaching the app (2027-01-01): `http://pocket.local:8080` from any device on the same Wi-Fi or hotspot (the app answers mDNS itself), with the live address and a QR code on the phone's screen as a fallback. Tested from the Linux laptop; untested from the iPad.
- OnePlus freezes the app with the screen off, even with the foreground service, the wake lock and Android's battery exemption. *Allow background activity* in the app's battery settings is the likely fix; see `app/README.md`.
- The GitHub repo was created on 2026-12-30: https://github.com/praveenchandrahas/pocket-observatory (public).
- No monocular in hand, so nothing that depends on its dimensions has been designed.
- Stage B head, draft v0.1 (2027-01-02, `mount/stage-b/`): single-arm layout, 16:1 belt on smooth drums, 608 bearings, 13 parts. Solids and clearances checked on screen (`check.py`, numpy only, a different method from the trimesh routine below) with placeholder optic and phone sizes. Untested; not to be ordered until the monocular, the 12R in its case and the tripod top are measured. The firmware's default pan limit (one turn) must drop to about ±160° for this belt layout.

## 5. Key numbers

OnePlus 12R (published): 163.3 x 75.3 x 8.8 mm, 207 g. Main camera Sony IMX890, 1/1.56 inch, 50 MP, f/1.8, 24 mm equivalent. Reported Camera2 hardware level: LEVEL_3. An open-source camera app tested on a 12R reached 30 s manual exposures with RAW capture. Confirm both on this unit.

Read from this unit on 2026-12-30 (see `docs/device-12r.md`; reported by the phone, no frame captured yet): hardware level 3 confirmed. Exposures up to 32 s and RAW are reported on the main sensor opened by itself as camera ID 2. The default back camera, ID 0, stops at 0.8 s, so the app must open ID 2. RAW is 4096 x 3072 (12.5 MP, 10 bit); 50 MP RAW is not offered through the standard interface, so ignore the "full" image-scale figures below. Focal length is 5.59 mm, not 5.7.

Bare 12R main camera (calc):

| Quantity | Value |
|---|---|
| Real focal length | 5.59 mm (reported) |
| Lens opening | about 3.1 mm |
| Field of view | about 72 x 57 degrees |
| Image scale | about 74 arcsec/px at 12.5 MP binned |
| Longest untracked frame before 1 px of trailing | about 5 s (binned) |

12R behind a 12x50 monocular (calc, before optical losses):

| Quantity | As labelled (12x50) | If inflated (really 8x33) |
|---|---|---|
| Effective aperture | about 38 mm | about 25 mm |
| Effective focal length | about 68 mm | about 45 mm |
| Image scale, binned / full | about 6 / 3 arcsec/px | about 9 / 4.5 arcsec/px |
| Field | round, about 5 degrees across (est) | wider |

Rule used: effective aperture = the smaller of the front lens and magnification x phone lens opening.

Consequences:

- The sky drifts up to 15 arcsec per second. Through the monocular that is about 2.4 binned pixels per second, so untracked frames must stay under about 0.4 s, or the mount must track.
- For live viewing the mount has to hold a target within about one binned pixel (6 arcsec) over a 2 to 5 s frame.
- Payload on the tilt axis: about 0.75 to 1 kg with the Cason (phone, monocular, coupler). The design target is 2 kg, to leave room for the upgrade below.

Possible later optic, as a sizing example: Celestron Travel Scope 70 (published: 70 mm aperture, 400 mm focal length, 20 mm eyepiece giving 20x; tube alone about 0.7 kg and about 43 cm long; Rs 9,390 on Amazon.in on 2026-12-30). With the 12R (calc): effective aperture about 64 mm, effective focal length about 114 mm, about 3.6 arcsec/px binned and 1.8 full. Field about 2.5 degrees (est). Stars would drift about 4 binned pixels per second, so pointing and tracking must be tighter than with the Cason. A cheap lens of this kind shows colour fringes on bright stars. Not to be bought now.
- A 5 degree field needs a star catalogue to about magnitude 10 for star solving; the bare 72 degree field needs only about magnitude 6.
- City sky (est): a 5 s frame from the bare 12R in Hyderabad should still record stars to about magnitude 6, on the order of 100 to 300 in the field. Unverified; it is the first real-sky test.
- Phone cameras cut deep red, so red hydrogen nebulae are expected to be weak (est).

Pointing layers:

1. Sensors give an instant rough direction. Accelerometer tilt is typically good to a fraction of a degree. Compass heading is typically off by 5 to 15 degrees, worse near motors. The gyroscope is good over seconds and drifts. GPS gives place and time only.
2. One sync fixes the compass error: the user centres the Moon, a planet or a bright star and confirms.
3. Motor step counts plus the accelerometer carry the pointing between targets.
4. Star solving corrects automatically and to the pixel when stars are visible. The sensor guess narrows its search.

Sensors alone suffice for the bare phone's wide field. They do not suffice for the 5 degree field or for aligning frames when stacking.

## 6. Architecture

| Folder | What | Notes |
|---|---|---|
| `sim/` | Sky simulator (Python) | Renders what the camera would see for any direction, time and place, with ground truth. |
| `core/` | Star detection, star solving, frame alignment and stacking, sky maths, mount model | Portable. Prototype in Python against the simulator, then port. Port target (Kotlin, or C++ through the NDK) is an open decision. |
| `app/` | Android app | Camera2 manual capture with RAW, sensor logging, live stack, embedded web server with a WebSocket image feed and controls, Bluetooth LE mount link, record and replay, target list. |
| `firmware/` | ESP32, PlatformIO | One Bluetooth LE service. Commands: MOVE (axis, steps, speed), RATE (pan speed, tilt speed), STOP, SET_LIMITS. Reports: step counts, moving flag, supply voltage, fault. Limits and a stop-on-silence timeout live here. |
| `mount/stage-b/` | Head CAD | To be designed (section 8). |
| `mount/stage-a-v0.2/` | Old head CAD | Reference only. |
| `optics/` | Phone-to-eyepiece coupler, dew shield, focusing mask | To be designed once the monocular is measured. |
| `data/` | Device readouts, test frames | Keep large files out of git. |
| `docs/` | This handover, the three plan documents, findings | |

The app must stay active while capturing; use a foreground service and a dimmed, red-tinted screen. In the field the viewer joins the phone's hotspot or a shared network; this is untested.

## 7. Work plan

Each task has a "done when". Tell the user what was actually run and what was not.

### Phase 1: foundations (early January)

1. **Tooling check.** git, GitHub CLI signed in as `praveenchandrahas`, Python 3, OpenSCAD, adb, Android SDK with Gradle, PlatformIO. Install what is missing with the user's agreement. Done when each tool reports a version.
2. **Create the repo.** Unpack the seed zip, add this file as `docs/HANDOVER.md`, copy the three plan documents into `docs/`, confirm visibility with the user, create `praveenchandrahas/pocket-observatory`, push. Done when the repo is on GitHub with the seed content.
3. **Read the 12R.** Connect over ADB (USB or Wi-Fi). Save `adb shell dumpsys media.camera` to `data/device/`. Extract: which cameras third-party apps can open, exposure time range, sensitivity range, RAW support, hardware level, focal length, aperture, pixel array size, focus calibration. Have the user take RAW frames of the night sky from the roof in the stock Pro mode at 5, 10 and 30 s and pull them over ADB. Done when `docs/device-12r.md` states the real limits and section 5 of this file is corrected.
4. **Sky simulator.** Open star catalogue to about magnitude 10 (record its licence); camera model (focal length, pixel size, distortion, star blur, noise, sky glow, the monocular's round vignetted field); time and place; drift between frames; cloud and aircraft; frames plus ground truth. Done when it renders bare and monocular frames for Hyderabad and Amrabad, and a test shows star positions agree with an independent astronomy library to under one pixel.
5. **Core prototype in Python.** Star detection; star solving for the wide field and the narrow field, each with and without a sensor hint; frame alignment and live stacking with outlier rejection; automatic brightening for display. Done when it passes agreed success rates on simulated sets and solves the real roof frame from task 3.
6. **Indoor planetarium.** The simulator full-screen with tangent-plane geometry for a given screen size and viewing distance, with the sky drifting at real speed or faster. Done when the 12R photographs the screen and the core recovers the simulated pointing.

### Phase 2: the app on a tripod (late January)

1. App skeleton: Camera2 manual capture, RAW frames, sensor log, record and replay.
2. Live stacking on the phone and the remote web view.
3. Sensor pointing with one-tap sync and on-screen arrows; then star-solve refinement.
4. "Tonight" list ranked by altitude and by what the current optic can show.

Done when, from the roof, the user picks the Moon, Jupiter or Orion, the arrows lead there, and the live stack shows on the iPad. First field test: the 6 February window, plain tripod.

### Phase 3: the monocular (early February)

1. Arrival tests: torch through the eyepiece should give a disc near 50 mm at the front lens (under 40 mm, return it); exit pupil about 4 mm; a distant light should focus to a tight point.
2. Measure it (list in section 8).
3. App monocular mode: lens lock, round mask, flat-field correction, automatic scale calibration, deeper catalogue.
4. Decide on the printed coupler: take 50 frames of one star field over ten minutes with the bundled clip. If the bright circle wanders or one edge dims, design the coupler.

### Phase 4: the Stage B head (February)

1. Freeze requirements and collect measurements.
2. CAD and STL files, with the verification routine in section 8.
3. Parts list with live prices; user approval; order.
4. Firmware and a bench test with one motor. This can start as soon as an ESP32, one NEMA 17 and one TMC2209 arrive.
5. Mount self-calibration, pointing loop (move, frame, solve, correct, repeat), tracking loop, settle detection from the gyroscope. Develop against a simulated mount first.
6. Tour mode: visit the night's best targets in turn.

Done when a tapped target is centred automatically and held for ten minutes. Field test: the 8 March window.

## 8. Stage B head: design brief

Requirements:

- Two axes, alt-azimuth. Electronics and power ride on the rotating platform so no cable crosses the pan axis.
- Tilt axis carries 2 kg, with an optic up to about 45 cm long. A saddle holds the optic by a 1/4 inch-20 screw on a sliding rail for balance; make the rail at least 200 mm long, give the optic a second contact point so a long tube cannot twist on one screw, and leave room to fit a dovetail clamp later. The phone hangs from the eyepiece through the coupler; add a strut from the saddle to the phone side.
- A long tube must be able to swing through the whole tilt range without its eyepiece end and the phone hitting the base. Consider a single-arm layout with the optic beside the arm, as ready-made heads of this kind use, in place of the Stage A two-arm fork.
- The Cason (about 0.4 kg, short) must balance on the same saddle, so the rail needs enough travel for both.
- Drive per axis: plain NEMA 17, GT2 belt onto a large printed pulley or sector, TMC2209 with fine microstepping. Use about 16:1 rather than the 10:1 first planned: with a telescope tube at 3.6 arcsec per binned pixel, 10:1 gives about 2.5 arcsec per microstep (0.7 px), while 16:1 gives about 1.6 (0.45 px) (calc: 200 x 256 x ratio). A 16-tooth pinion with a 256-tooth ring is about 163 mm across, which fits a 200 mm bed.
- Tracking tolerance (calc): to stay within one binned pixel over a 3 s frame, the tracking rate may be off by about 2 arcsec per second with the Cason and about 1.2 with the telescope tube, against a sky rate of up to 15. The app should correct from the stars on every frame, and may shorten frames to 1 to 2 s when tracking is rough.
- A belt drive can be turned by hand, so it does not hold position when unpowered and an unbalanced load will swing. Balance on the rail is therefore essential, the motors stay energised at a reduced holding current, and the tilt axis needs a friction brake or a parking position so the optic cannot drop when power is cut.
- Pin-selected microstepping on the TMC2209 stops well short of 256; the finest setting needs its serial interface. Check the datasheet.
- Printed belt teeth are a risk. An alternative is a belt clamped teeth-inward round a smooth printed drum, with a toothed metal pinion on the motor.
- Avoid planetary-geared NEMA 17 motors: about Rs 5,400 to 5,600 each in India and up to 1 to 1.5 degrees of backlash.
- Bearings: start from the Stage A idea (loose 6 mm steel balls in a printed V groove for pan) or use standard ball bearings. Plain sliding plastic was rejected for friction.
- Keepers so the head cannot lift off its base.
- Tilt range -5 to 90 degrees. Software avoids targets above about 80 degrees, where pan speed runs away.
- Software limits in firmware are mandatory. Limit switches are optional.
- Base: a plate that traps a 1/4 inch-20 nut for a tripod, and feet for standing on a table.
- Stiff enough to settle within about 2 s of a move. The Stage A arms were plain 6 mm plates and are a known weak point; use ribbed or boxed sections.
- All parts printable in PETG without supports, within a 200 x 200 mm bed, each STL in its print orientation.
- Print settings used so far: black PETG, 0.2 mm layers, 4 walls, 40 % infill.

Measurements to collect before drawing:

- Monocular: body diameter, length, weight, front lens outer diameter, eyecup outer diameter twisted in and out, eyecup length, eye relief, position of the 1/4 inch thread.
- 12R as it will be used (bare or in its case): width, height, thickness, and the position of the main lens centre from the top and side edges. OnePlus publishes no accessory drawings, so this must be measured.
- The top plate of whichever tripod is bought.

Lessons from Stage A v0.1 and v0.2:

- Check every screw tip against the gap it protrudes into.
- Check shaft engagement depth after every thickness change.
- Anything fixed that reaches over a rotating part must be checked against everything on that part, not just the nearest piece.
- Decide print orientation first; it dictates which features can exist on which face.
- M4 x 12 screws are missing from common assortment kits, which carry 6, 8, 10, 16 and longer. Design for those lengths.
- Include a small fit-test coupon for every critical socket in the same print order.

Verification routine (this is what "checked on screen" has meant):

1. One parametric `.scad` with a `part` variable; one STL per part in print orientation.
2. Every STL is a closed solid, a single body, and sits on z = 0.
3. Export the fixed assembly and the tilting assembly at altitudes from -5 to 95 degrees in steps of 15 or less. The intersection volume must be zero and the smallest gap at least 1 mm.
4. Compare the rotating group against the fixed group by radius and height.
5. Include stand-in solids for motors, screw heads, nuts, a phone in a thick case, the monocular, and a 45 cm telescope tube with the phone on its eyepiece.
6. Render preview images and look at them.
7. Report size, weight, print settings and a hardware table, and state that the parts are untested until printed.

On Linux, export with the real OpenSCAD, for example:

```
for p in base tripod_plate turntable arm_motor arm_pivot cradle keeper coupon; do
  openscad -o stl/$p.stl -D "part=\"$p\"" pocket_mount.scad
done
```

Python with trimesh, manifold3d and scipy was used for the solid and clearance checks.

## 9. Testing without dark skies

1. **Simulator at the desk.** Where most development happens.
2. **Indoor planetarium.** The simulated sky on a flat screen in a dark room, photographed by the real phone on the real mount. A flat screen seen square-on reproduces sky angles exactly. On the user's projector, grey blacks act as city sky glow; keep exposures at 1/15 s or longer because of its colour wheel.
3. **Record once, replay forever.** The app saves every raw frame and sensor reading from each real session.
4. **The city sky.** Stars, the Moon and planets are available from Hyderabad for pointing tests.

## 10. Shopping (India, prices seen 2026-12-29)

Nothing has been bought. Recheck every price and ask the user before any purchase.

| Item | Where | Price |
|---|---|---|
| Cason 12x50 monocular with phone clip | Amazon.in | Rs 2,399 |
| Tripod, cheapest that should work: Amazon Basics 60 inch | Amazon.in | Rs 814 to 899 |
| Tripod, sturdier: Digitek DTR 550 LW | Amazon.in | Rs 1,600 to 1,800 |
| NEMA 17 motor | Robocraze, Robu, others | Rs 369 to 869 each |
| TMC2209 driver | novo3D, Robu | Rs 469 to 557 each |
| ESP32 development board | techiesms, Robocraze | Rs 360 to 550 |
| 6 mm steel balls, pack of 200 | Flipkart | Rs 315 |
| M4 screw and nut assortment | Zbotic and others | about Rs 300 to 600 |
| PETG printing | several services | Rs 5 to 9 per gram typical, up to Rs 12 to 20 |

Estimated totals: Stage B head Rs 7,000 to 13,000; with a sturdier tripod Rs 9,000 to 17,000; plus the monocular. Plus or minus 30 %, since the head is not designed. These totals were made for a 1 kg head. The 2 kg target may add roughly Rs 1,000 to 2,000 of printing (est) and makes the sturdier tripod the minimum; the Amazon Basics tripod is then only for early work with the bare phone. Assumes the user owns a USB-C power bank that can supply 12 V; this has not been confirmed.

Suggested order: tripod and monocular first; then an ESP32, one motor and one driver for bench work; the rest after the CAD is frozen.

## 11. Things to keep honest

- Best case, this matches a Seestar S30 on light gathering with softer images. Planets stay tiny. Red nebulae will be weak.
- A budget monocular may not have the aperture on its label. The arrival tests decide.
- **Sun safety.** Never let the monocular or the phone camera point at or near the Sun without a certified solar filter over the front lens. It can destroy the phone's sensor and injure eyes. The app must refuse solar targets by default, and daytime tests must keep the Sun well out of the field.
- The head will sit on a tripod in a forest at night. Design so that a knock does not send the phone to the ground.

## 12. Open questions for the user

1. Repo visibility: public or private?
2. Core port target: Kotlin, or C++ through the NDK?
3. Is there a USB-C power bank that can supply 12 V?
4. Will the 12R be used bare or in a case?
5. Is the iPad the main viewing screen? It decides the layout of the remote page.
6. Which tripod?

## 13. Seed files in the zip

| Path | What |
|---|---|
| `README.md` | Project front page |
| `.gitignore` | For Python, Android, PlatformIO and capture data |
| `docs/HANDOVER.md` | This document |
| `mount/stage-a-v0.2/pocket_mount.scad` | Parametric source of the old head |
| `mount/stage-a-v0.2/stl/` | Its eight STL files |
| `mount/stage-a-v0.2/README.md` | Its print notes, parts and hardware tables |
| `mount/stage-a-v0.2/mount-preview.png` | Rendered preview |
| `sim/`, `core/`, `app/`, `firmware/`, `mount/stage-b/`, `optics/`, `data/` | Empty folders for the work ahead |

## 14. Source links

- OnePlus 12R specifications: https://www.oneplus.com/ie/12r/specs
- 12R camera interface level: https://www.notebookcheck.net/OnePlus-12R-5G-Smartphone-Review-A-compelling-alternative-to-the-Motorola-Edge-50-Pro-and-Nothing-Phone-2.853352.0.html
- 30 s RAW on a 12R (open-source app): https://github.com/Om-Talaviya/OnePlus-Ultimate-Camera
- Seestar S30 Pro specifications: https://www.skyatnightmagazine.com/reviews/zwo-seestar-s30-pro
- Seestar S30 price in India: https://www.tejraj.com/product/seestar-s30-all-in-one-smart-telescope
- Amazon.in monoculars: https://www.amazon.in/Monoculars-%E2%82%B91-900-%E2%82%B93-000/s?rh=n%3A1389165031%2Cp_36%3A190000-300000
- NEMA 17 and TMC2209 prices: https://robu.in/product/nema17-4-2-kgcm-stepper-motor/ and https://robu.in/product/bigtreetech-tmc2209-v1-3-stepper-motor-driver/
- Geared NEMA 17 price and backlash: https://www.indiamart.com/proddetail/nema17-planetary-geared-stepper-motor-2849491823688.html
- PETG printing rates in India: https://makemeproto.com/3d-printing-cost-india.html and https://www.uncalledinnovators.com/blog/3d-printing-cost-india
- Sky-Watcher AZ-GTi, the ready-made head, for comparison: https://www.tejraj.com/product/skywatcher-az-gti-mount
- Open-source telescope controller considered as a fallback: https://github.com/mcells/OnStepX
- New moon dates 2027: https://aa.usno.navy.mil/calculated/moon/phases?year=2027
- Celestron Travel Scope 70 specifications and price: https://www.celestron.com/products/travel-scope-70-portable-telescope and https://www.amazon.in/Celestron-Speciality-Travel-Scope-Telescope/dp/B001TI9Y2M
