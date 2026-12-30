> **Older background document.** Kept for its reasoning, price sweeps and source links. Where it disagrees with [HANDOVER.md](HANDOVER.md), the handover wins.

# Pocket Observatory: Motorised Mount Plan (v1)

Goal: a motorised, phone-controlled mount for the OnePlus 12R (changed from the iPhone 16 Pro Max on 2026-12-29).
Use: mainly dark-sky sites such as Amrabad Tiger Reserve; occasionally Hyderabad (Bortle 8 or worse) for the Moon and planets. No optical filters for now, software only.
Status: plan only. Written 2026-12-29. Companion to smart-telescope-plan.md.

## 1. What the mount is for, and what it is not for

The 12R allows exposures up to 30 s, but how long a frame can be depends on the mount (my calculations, bare main camera, 12.5 MP binned, about 72 arcsec per pixel):

- Fixed tripod or the Stage A head, which re-centres between frames: about 5 s before stars trail by a pixel.
- Stage B smooth tracking: up to 30 s. Because this is an alt-az head, the field also rotates: at this latitude (about 17 degrees north) a 30 s wide-field frame can trail by several pixels at the corners when the target is near due north or south, and hardly at all toward east or west. Shorter frames, cropping, or shooting toward east and west avoid it.

What it does buy:

- Automatic GoTo: pick a target, the mount points there.
- The target stays centred for hours, so the whole frame keeps stacking and nobody has to re-aim.
- Unattended nights: a list of targets, shot one after another.
- Slightly sharper stars at 5x once tracking is smooth (removes up to about 1 pixel of drift per frame).
- Readiness for longer lenses later.

Because each exposure is short and the field is 12 to 16 degrees wide, the mount only has to keep the target roughly centred. Pointing errors of a fraction of a degree are fine. That is why very cheap parts are enough to start.

## 2. Design choice

A two-axis alt-azimuth head (pan and tilt) on top of the tripod, steered in a closed loop by the phone's plate solving. This is the same layout a Seestar uses.

Why not an equatorial or barn-door tracker:

- It needs polar alignment every session.
- One axis gives tracking but no GoTo.
- Its main benefit, no field rotation, matters little here: every frame is re-aligned in software anyway.

Known limits of alt-az:

- Near the zenith the pan axis has to spin very fast. Avoid targets above about 80 degrees altitude.
- The field slowly rotates, so the corners of a long stack get cropped.

## 3. Who does what

| Job | Phone | Microcontroller |
|---|---|---|
| Location, time | GPS, clock | none |
| Tilt and level | Accelerometer | none |
| Shake and settle detection | Gyroscope | none |
| Rough heading | Compass (seed only; motor magnets disturb it) | none |
| True pointing | Camera + plate solve | none |
| Sky maths, mount model, decisions | Yes | none |
| Stepping motors, counting steps | none | Yes |
| Limits, stop on lost link | none | Yes |

The board needs no GPS, no motion sensor, no clock and no display.

Consequence: the tripod does not have to be level or pointed north. At the start of a session the app makes three or four small moves, plate-solves after each, and works out the axis directions, steps per degree and backlash by itself.

## 4. Hardware in two stages

### Stage A: "step and stare" prototype

- **ESP32 dev board.** Bluetooth LE is built in. iPhone apps talk to hobby boards over Bluetooth LE, which rules out classic-Bluetooth Arduino add-ons such as the HC-05.
- **Two 28BYJ-48 geared steppers with ULN2003 driver boards.** 4096 half-steps per turn, so one step is about 316 arcsec (0.088 degrees, roughly 4 binned pixels on the 12R's main camera). Too coarse to track smoothly, fine for moving between exposures. About 240 mA each at 5 V.
- **Pan-tilt frame.** 3D printed, see section 10. Pan axis on loose steel balls in a printed race. Tilt axis passing through the phone's centre of mass.
- **Phone cradle** and a 1/4 inch nut plate for a tripod. The head also stands on a table by itself.
- **USB power bank** for the board, the motors and the phone.

Behaviour:

- GoTo: move, wait until the gyroscope says the phone is still, plate solve, correct, repeat.
- Tracking: shoot a batch of frames; when the target has drifted about a degree, nudge it back between frames.

Balance matters. The phone and clamp weigh about 330 g. If their centre of mass sits 1 cm off the tilt axis, that is about 330 gf·cm, which is around the motor's rated torque (figures quoted range from 300 to 800 gf·cm). Balance to within a few millimetres, or add a gear stage on the tilt axis.

### Stage B: smooth tracking

Only if Stage A results justify it.

- **NEMA 17 steppers** (or lighter NEMA 14) with **TMC2209 drivers**, which run quietly with fine microstepping.
- **Gear reduction** so one microstep is about 5 arcsec or less, a third of a pixel. Example: 200 steps x 16 microsteps x 100:1 = 320,000 microsteps per turn = about 4 arcsec. The 100:1 can be a planetary gearbox, a worm gear, or belt stages.
- **12 V supply**, for example a USB-PD trigger board on a power bank.
- The phone sends pan and tilt speeds every few seconds; plate solving trims them.
- Heavier head, so the tripod needs help: legs short, centre column down, a weight hung underneath.

Stage B is now the target (2026-12-29): the user wants automatic pointing and tracking, and the head must carry the phone plus a monocular (about 0.75 to 1 kg). Stage A printing is skipped; wide-field work with the bare phone needs only a tripod.

Payload target raised to 2 kg on 2026-12-30, with room for an optic up to about 45 cm long. Reason: if the rig works well, the planned upgrade is a small telescope tube with an eyepiece (example: Celestron Travel Scope 70, 70 mm, Rs 9,390 on Amazon.in), which the 12R would use at about 64 mm effective aperture (my calculation), not a costlier monocular. The saddle needs a rail of at least 200 mm, a second contact point for long tubes, and clearance for the tube to swing through the full tilt range; a single-arm layout is worth considering. The cost table below was made for a 1 kg head; allow roughly Rs 1,000 to 2,000 more printing, and treat the sturdier tripod as the minimum. Full brief: pocket-observatory-handover.md.

Preferred drive, chosen for cost in India: plain NEMA 17 motors, TMC2209 drivers set to fine microstepping, and a single belt stage of about 10:1 onto a large printed pulley on each axis. That gives roughly 2.5 arcsec per microstep with almost no backlash (my calculation: 200 steps x 256 microsteps x 10). Planetary-geared NEMA 17 motors are avoided: about Rs 5,400 to 5,600 each in India, with up to 1 to 1.5 degrees of backlash.

Cost estimate, not yet designed, so treat as plus or minus 30 %:

| Item | Estimate |
|---|---|
| Two NEMA 17 motors | Rs 740 to 1,740 |
| Two TMC2209 drivers | Rs 940 to 1,120 |
| ESP32 board | Rs 360 to 550 |
| Belts, pulleys, bearings, limit switches | Rs 550 to 1,100 |
| 12 V supply from a USB-PD power bank, wiring | Rs 250 to 400 |
| Screws, shafts, misc | Rs 400 to 800 |
| 3D printing, 600 to 900 g including the monocular saddle | Rs 4,000 to 7,000 |
| Head total | about Rs 7,000 to 13,000 |
| Sturdier tripod (Digitek DTR 550 LW or better) | Rs 1,600 to 4,000 |
| With tripod | about Rs 9,000 to 17,000 |

Belt, bearing, power and tripod-upgrade lines are my estimates, not checked prices. Allow for one round of reprints.

For comparison, the ready-made equivalent is the Sky-Watcher AZ-GTi (motorised alt-az GoTo head, Wi-Fi, 5 kg load): Rs 33,600 plus 18 % GST at Tejraj, about Rs 39,650.

## 5. Firmware and link

- ESP32, Arduino framework, built with PlatformIO (works on Linux). A standard stepper library handles acceleration.
- One Bluetooth LE service:
  - Commands: MOVE (axis, steps, speed), RATE (pan speed, tilt speed), STOP, SET_LIMITS.
  - Reports: step counts, moving flag, supply voltage, fault.
- Safety in the firmware, not the app: tilt limits, a pan limit of about +/-270 degrees so cables cannot wind up, and a stop if the phone goes quiet.
- The firmware stays dumb on purpose. All intelligence is in the app, so the mount improves without reflashing.

Alternative considered: OnStepX, an open-source telescope controller that supports alt-az mounts and runs on ESP32. It brings its own alignment model and command set, which duplicates what the phone already does. Kept as a fallback for Stage B; whether its Bluetooth mode works with an iPhone is unchecked.

## 6. App side

- MountLink: Bluetooth LE connection to the board.
- Mount model: fitted from the calibration moves.
- GoTo loop and tracking loop, both closed on plate solving.
- Settle detection from the gyroscope, gating each exposure.
- A simulated mount, so all of this can be developed before hardware exists.

## 7. Build order

| Step | What | Depends on |
|---|---|---|
| M0 | Bench test: ESP32 + one motor, jogged from a generic Bluetooth LE test app | Nothing |
| M1 | Two-axis frame on the tripod, manual jog | M0, frame parts |
| M2 | Closed-loop GoTo from the app | App Phase 3 (plate solving) |
| M3 | Step-and-stare tracking for a full night | M2 |
| M4 | Stage B upgrade | M3 results |

M0 and M1 can run in parallel with app Phases 0 to 2.

## 8. Risks

1. Tripod wobble after each move. Mitigation: settle detection, short legs, hanging weight.
2. Tilt-axis balance and torque (section 4).
3. Compass readings near the motors are unreliable. Only plate solving is trusted.
4. 28BYJ-48 motors are sold with different gear ratios under one name. Calibration measures steps per degree, so this does not matter.
5. Cable drag from the charging cable. Route it along the axes.
6. Stage B motor vibration during exposures. TMC2209 quiet mode, and gyro checks.

## 9. Answers so far

1. Fabrication: online 3D printing services.
2. Current tripod: cheap, spring phone holder, no screw. Not usable for the head. The head stands on any flat surface for now. A tripod can be bought later; it needs a standard 1/4 inch screw on top (flat plate or removable head), a rated load of 2 kg or more, and ideally a hook under the centre column for a weight.
3. Shopping (India, seen 2026-12-29; check live prices):
   - Tripod, cheapest that should work: Amazon Basics 60 inch, about Rs 814 to 899 on Amazon.in, ball head, listed load 4.5 kg. Sturdier: Digitek DTR 550 LW, about Rs 1,600 to 1,800, listed load 5 kg. Confirm the 1/4 inch screw in the listing. Treat load figures on cheap tripods as optimistic.
   - 28BYJ-48 with ULN2003 driver: Rs 139 (Probots) to Rs 190 (Robocraze) each; Robu.in sells motor (Rs 74) and driver (Rs 40) separately.
   - ESP32 board: about Rs 360 to 550. 6 mm steel balls: Rs 315 for 200. M4 assortment kit: about Rs 300 to 600.
   - 3D printing in PETG: published rates run from about Rs 5 to 9 per gram at several services, up to Rs 12 to 20 at others. The parts need roughly 300 to 350 g at 40 % infill (my estimate), so about Rs 2,000 to 3,500.
   - Stage A total (estimate, 2026-12-29): about Rs 3,400 to 5,700 for the head; about Rs 4,200 to 6,600 with the Amazon Basics tripod; add about Rs 2,400 for the Cason monocular. Assumes a power bank is already owned. Printing is the largest and least certain line; an uploaded-STL quote settles it.

## 10. Frame v0.2 for the OnePlus 12R (designed 2026-12-29, untested)

Source: `mount/pocket_mount.scad` (OpenSCAD) with STL files, in the repo folder and in the print pack sent in chat (`pocket-observatory-mount.zip`). v0.1 was the same head sized for the iPhone.

- Material: PETG, black, FDM, 0.2 mm layers, 4 walls, 40 % infill, no supports.
- Ten prints: base, turntable, motor arm, pivot arm, cradle, three keepers, tripod plate, fit-test coupon. About 500 g if solid, less at 40 % infill. Largest part 168 x 156 mm.
- Cradle sized for the 12R (163.3 x 75.3 x 8.8 mm, 207 g), 84 mm wide inside so it also takes a case.
- Keepers: three hooks bolted to the base feet reach over the rim of the turntable (now 144 mm across), so the head cannot lift off the base in the field.
- Pan: the pan motor sits on the turntable, shaft down into a socket in the base. The turntable rolls on about 55 loose 6 mm steel balls in a V groove. A plain sliding ring was rejected: its friction would need more torque than the motor has.
- Tilt: fork with two arms 108 mm apart; phone held with its short side along the tilt axis, screen against the cradle plate, camera end overhanging. Tilt axis 112 mm above the turntable.
- Electronics and a small power bank ride on the turntable, so no cable crosses the pan axis.
- Screws: M4 x 8 (4), M4 x 12 (7), M4 x 16 (4), M4 nuts (5), one 1/4 inch nut.
- Checked on screen: all parts closed solids; tilting parts clear fixed parts by at least 1 mm from -5 to 95 degrees altitude, with a phone in a thick case; keepers clear everything that rotates by 2 mm or more.
- Carries the phone only. A monocular needs a stronger saddle, which should hold any optic by its 1/4 inch thread so a better one can replace the first.
- Not yet checked: real shaft fit (the coupon is for this), wobble, motor torque in practice.

## 11. Capturing more light

Printing cannot make a lens, and a bare tube gathers nothing; it only blocks stray light.

Free gains first:

- Use the main camera, not the 5x, for large faint targets: about 12 times more light per pixel (f/1.78 against f/2.8, and binned 2.44 micron pixels against 1.12; my calculation).
- Darker skies and longer total time.

Real extra aperture comes from pointing the phone through the eyepiece of binoculars, a monocular, a spotting scope or a small telescope (afocal coupling). Effective aperture is the smaller of the front lens and magnification x phone lens opening (3.8 mm main, 5.6 mm 5x). Examples (my calculations, before optical losses):

| Optic | Phone lens | Effective aperture | Effective focal length | Image scale |
|---|---|---|---|---|
| 12x50 monocular | Main | ~46 mm | ~82 mm | ~6 arcsec/px binned |
| 10x50 binocular half | 5x | 50 mm | ~157 mm | ~1.5 arcsec/px |

That is Seestar-class aperture. Costs: cheap optics blur and lose light; the field narrows; stars drift across pixels 10 to 12 times faster, so smooth tracking (Stage B) becomes necessary; the head must carry more weight.

What printing contributes: the adapter that holds the phone lens centred on the eyepiece, a lens hood and dew shield, and a focusing mask for the front lens. Design these once an optic is chosen and its eyepiece diameter measured.

Order: prove the bare phone first, then add an optic. The full plan and price sweep for a 12x50 monocular are in pocket-observatory-monocular-plan.md.

## Sources

- 28BYJ-48 steps and gearing: https://forum.arduino.cc/t/28byj-48-5v-stepper-100-rpm/575338/1
- 28BYJ-48 current draw: https://protosupplies.com/product/stepper-motor-with-uln2003a-driver-board/
- 28BYJ-48 torque: https://botland.com.pl/en/stepper-motors/12807-stepper-motor-28byj-48-5v-01a-003nm-with-uln2003-controller.html and https://ca.robotshop.com/products/28byj-48-64-641-stepper-gearmotor
- OnStepX: https://github.com/mcells/OnStepX
