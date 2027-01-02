# Stage B head, draft v0.1

A motorised alt-azimuth head for the phone plus an optic: the Cason 12x50 monocular now, and later a small telescope tube up to about 45 cm long and 2 kg. It follows the brief in `docs/HANDOVER.md` section 8.

**Status: draft, checked on screen only, untested.** Nothing has been printed or assembled. Several sizes are placeholders marked (est): the monocular, the 12R in its case (above all where its lens sits), the phone coupler and the tripod top have not been measured yet. **Do not order prints until those are measured** and the placeholders in `pocket_head.scad` are replaced. After that, print the coupon first and treat the first full print as a fit check.

![Preview: tilted 25 degrees, from both sides, and at the zenith](head-preview.png)

## Layout

- **Single arm.** One boxed channel-section arm stands on the turntable. The optic hangs beside it on a saddle, so a long tube swings past the base instead of into it.
- **Pan.** The turntable rides on about 55 loose 6 mm steel balls in a V groove (r = 60 mm). Two 608 bearings on an M8 kingpin centre it and stop it lifting off. The kingpin allows 0.25 mm of float either way, so the balls carry the weight. The kingpin does the keepers' job.
- **Tilt.** An M8 axle runs in two 608 bearings, 27 mm apart, in the top of the arm. The drum and saddle bolt together on the optic side, so no torque passes through the axle.
- **Drive, both axes.** A NEMA 17 with a 16-tooth GT2 pulley drives a smooth printed drum, 161 mm across. The belt is clamped teeth-in round the drum, so no printed teeth are needed. The ratio is 16:1 (calc: 163 mm pitch circle / 10.2 mm), about 1.6 arcsec per 1/256 microstep (calc: 360° / (200 x 256 x 16)); firmware should calibrate the exact figure.
  - **Pan** uses an omega loop: the motor and two idlers ride on the turntable and walk round a drum that is part of the base. Because the belt ends are clamped, pan travel is about ±160° (calc), not continuous.
  - **Tilt** uses a plain loop from the drum down to the pinion and back. The tilt motor slides down in slots to tension it.
- **Electronics ride on the turntable** (tray on the +y side), so no cable crosses the pan axis.
- **Parking.** An M4 x 16 screw through the arm drops into a hole in the drum at 0°, 45° or 90°, so the optic cannot swing when power is off. A belt drive does not hold when unpowered, so balance the optic on the rail before removing the screw.
- **Saddle.** A 200 mm rail with a 1/4 inch slot sits on a 12 mm pedestal, which leaves finger room for a thumb-head 1/4 inch-20 screw behind it. It also has two M4 holes for a dovetail clamp later. The rail jaw is a second contact with strap slots, so a long tube cannot twist on one screw. The phone strut is a slotted bar from the rail to the edge of the phone. The jaw and the strut are placeholders (est) until the coupler is in hand.

## What was checked, and how

`python3 check.py` re-exports every STL and runs the checks. It needs numpy and OpenSCAD only; it takes about 9 minutes.

- Every part is a closed solid, one body, with no sliver edges under 0.05 mm, lowest point on z = 0, in its print orientation.
- Clearances, with stand-ins for both motors, pulleys, idlers, screw heads, nuts, the electronics, the phone in a thick case (170 x 85 x 14 mm, lens 25 mm from the camera end and from one long edge, est), the Cason (65 x 80 x 180 mm) and a 45 cm tube (80 mm across, 0.7 kg) with the phone on its eyepiece:
  - everything that tilts against everything that pans and everything fixed: at altitudes −5, 10, 25, 40, 55, 66, 70, 80, 85, 90 and 95 degrees, and 12 pan angles;
  - everything that pans against the fixed base, at 12 pan angles;
  - the phone in two poses: landscape (long side parallel to the tilt axis, camera end toward the arm) and portrait (long side across it, camera end down when the optic is level).
- Method: points sampled about 0.6 mm apart on one surface, with exact point-to-triangle distances to the other, in both directions. Stage A used trimesh's intersection and distance routines; this is a different method, so a gap can read up to about 0.3 mm high.

Results of the last run (smallest gap, needs 1 mm):

| Case | Smallest gap |
|---|---|
| Pan group against the fixed base | 1.2 mm (an M3 motor screw head under the pan motor mount, over the base's top edge) |
| 45 cm tube, phone landscape | 3 mm or more |
| 45 cm tube, phone portrait | 2.6 mm at 95°; 3 mm or more up to 90° |
| Cason, phone landscape | 3 mm or more |
| Cason, phone portrait | 3 mm or more |

Gaps above 3 mm are reported as 3. Earlier runs found the phone's far corner reaching the turntable edge at 95° in portrait, and the placeholder strut tip passing over the pan motor near 66°. The tilt axis was raised, the turntable's top edge chamfered, and the pan motor moved to 255° to fix them. The tilt axis height (197 mm above the turntable) is set by the phone's swing. The phone in a different pose, or a longer coupler, changes it, so re-run the check once the phone and coupler are measured.

Balance (est, `python3 mass.py`): with a 2 kg load on the saddle, the centre of mass of everything that pans is about 35 mm from the pan axis, inside the 60 mm ball circle. With the Cason it is about 12 mm. If you add a power bank, put it on the −x side (behind the arm).

## What to tell the print service

| Setting | Value |
|---|---|
| Process | FDM |
| Material | PETG, black |
| Layer height | 0.2 mm |
| Walls (perimeters) | 4 |
| Infill | 40 % |
| Supports | None needed |
| Quantity | 1 of each file |
| Orientation | As supplied; each file already lies the way it should print |

The arm is 217 mm long. On a 200 x 200 mm bed it fits on the diagonal (calc: (217 + 58) / √2 = 194 mm); on a larger bed it lies straight.

## Price seen (Zbotic instant quote, 2027-01-02)

Each file was uploaded to zbotic.in's instant quote with the settings above (PETG, black, 0.20 mm, 4 walls, 40 % infill). Prices include 18 % GST; delivery was shown as about 7 to 8 days, and shipping was not shown before checkout. Nothing was ordered. The prices are for this draft, with placeholder sizes.

| File | Price | Weight | Print time |
|---|---|---|---|
| base | ₹713 | 244 g | 7.2 h |
| arm | ₹599 | 211 g | 5.9 h |
| turntable | ₹321 | 130 g | 2.8 h |
| drum | ₹296 | 102 g | 2.9 h |
| saddle | ₹258 | 93 g | 2.4 h |
| pan_motor_mount | ₹119 | 26 g | 1.3 h |
| tripod_plate | ₹106 | 30 g | 1.0 h |
| coupon | ₹98 | 28 g | 1.0 h |
| rail_jaw | ₹83 | 23 g | 0.8 h |
| phone_strut | ₹62 | 15 g | 0.6 h |
| elec_tray | ₹56 | 12 g | 0.5 h |
| tilt_spacer | ₹32 | 1 g | 0.3 h |
| pan_spacer | ₹18 | 0.2 g | 0.1 h |
| **Total** | **₹2,761** | **916 g** | **27 h** |

Zbotic's upload check labels most of these files "Printable" with "Minor mesh gaps" and offers "Repair automatically". The rail jaw and the spacers get no such label. `check.py` finds every file closed and consistently oriented, with no sliver edges and no pinch points, even matching vertices exactly in float32. The label's cause is not known; ask Zbotic before a real order.

## Parts

| File | What it is | Size as printed (mm) | Solid volume |
|---|---|---|---|
| `base.stl` | Fixed base: ball race, pan drum with belt clamp, kingpin pocket, three feet | 164 x 164 x 46 | 291 cm³ |
| `tripod_plate.stl` | Traps a 1/4 inch-20 nut, slid in from the side | 60 x 60 x 16 | 41 cm³ |
| `turntable.stl` | Pans on the balls; two 608 seats in its boss | 176 x 175 x 26 | 185 cm³ |
| `pan_motor_mount.stl` | Pan motor and two idlers; slotted to tension the belt | 68 x 60 x 18 | 21 cm³ |
| `arm.stl` | Channel-section arm: tilt bearings, tilt motor, parking screw | 217 x 58 x 58 | 261 cm³ |
| `drum.stl` | Tilt drum, belt clamps, parking holes, axle nut pocket | 164 x 164 x 18 | 115 cm³ |
| `saddle.stl` | 200 mm rail with a 1/4 inch slot, on a pedestal | 60 x 200 x 22 | 129 cm³ |
| `rail_jaw.stl` | Second contact for a tube, strap slots (est) | 56 x 36 x 20 | 30 cm³ |
| `phone_strut.stl` | Slotted strut from the rail to the phone (est) | 24 x 108 x 14 | 16 cm³ |
| `elec_tray.stl` | Open tray for the ESP32, drivers and buck converter | 48 x 38 x 24 | 10 cm³ |
| `tilt_spacer.stl` | 20 mm spacer between the tilt bearings' inner rings | 12 x 12 x 20 | 1 cm³ |
| `pan_spacer.stl` | 2 mm spacer between the pan bearings' inner rings | 12 x 12 x 2 | 0.1 cm³ |
| `coupon.stl` | 608 seats 22.05 / 22.15 / 22.25, M8 head and 1/4 inch nut pockets, motor boss, M4 hole | 150 x 32 x 9 | 31 cm³ |

About 1,130 cm³ solid, 1.4 kg if solid. Sliced at 4 walls and 40 % infill: 916 g of PETG (Zbotic's slicer, above).

## Hardware

Items marked **new** were not on the shopping list in the handover.

| Item | Qty | Used for |
|---|---|---|
| NEMA 17 stepper, 42HS40 class, 5 mm shaft | 2 | Pan and tilt |
| TMC2209 driver (UART for fine microstepping) | 2 | |
| ESP32 development board | 1 | |
| GT2 16-tooth pulley, 5 mm bore, 6 mm belt | 2 | One per motor |
| GT2 belt, 6 mm | **2 m** | Calc 1.09 m with tails (pan about 0.62, tilt about 0.47); 1 m is not enough |
| GT2 smooth idler, 3 mm bore, 6 mm belt (about 12 mm over the bearing, 18 mm flanges) | 2 **new** | Pan omega loop |
| 608 ball bearing (8 x 22 x 7 mm) | 4 **new** | Pan kingpin (2), tilt axle (2) |
| M8 x 35 hex bolt | 1 **new** | Pan kingpin, head in the base |
| M8 x 60 hex bolt | 1 **new** | Tilt axle |
| M8 nyloc nut | 2 **new** | |
| M8 washer | 3 **new** | On the kingpin and both ends of the axle |
| 6 mm steel balls | about 55 | Pan race |
| M3 x 8 | 4 **new** | Pan motor |
| M3 x 12 | 4 **new** | Tilt motor |
| M3 x 16 | 2 **new** | Idlers, self-tapping into the mount |
| M4 x 10 | 6 | Pan motor mount (2), tray (4), self-tapping |
| M4 x 16 | 14 | Arm foot (4), tripod plate (3), saddle (4), parking (1), rail jaw (1), strut (1) |
| M4 nut | 6 | Arm foot (4), rail jaw (1), strut (1) |
| 1/4 inch-20 hex nut | 1 | Tripod plate |
| 1/4 inch-20 x 16 mm camera screw with a thumb head | 1 **new** | Optic to saddle |
| Cable ties, hook-and-loop strap | a few | Belt ends, tube strap |
| MP1584 buck converter, 12 V USB-C PD trigger | 1 each | Power |

Only M4 lengths 10 and 16 are used (no M4 x 12).

## Assembly (untested order)

1. Print the coupon first. Press a 608 into each seat and note which one grips without forcing. If it is not 22.15, change `b608_od` and re-export the turntable and arm. Check that the M8 head and 1/4 inch nut drop into their pockets.
2. Base: push the M8 x 35 up through the floor from below, so the head sits in its hex pocket. Slide the 1/4 inch nut into the tripod plate and screw the plate under the base with three M4 x 16.
3. Fill the V groove with balls, leaving a gap of about one ball.
4. Press the two 608s into the turntable boss, one from each side. Lower the turntable over the kingpin with the 2 mm spacer between the inner rings. Add a washer and the nyloc on top. Tighten until the inner rings are clamped: the turntable must still turn freely and lift by no more than a fraction of a millimetre.
5. Bolt the arm foot to the turntable (four M4 x 16, heads recessed underneath, nuts inside the channel) before fitting the tilt motor, while the nuts can still be reached.
6. Tilt bearings: one 608 into the web from the drum side, one into the boss end, the 20 mm spacer between them. Put the nyloc in the drum's hex pocket. Push the M8 x 60 with a washer through from the boss end, with a washer between the near bearing and the drum, and tighten from the bolt head.
7. Tilt motor: fit it inside the channel (four M3 x 12 from the drum side) with the pulley hub toward the arm. Loop the belt from one drum clamp down round the pinion and up to the other clamp. Fold each end into its slot and hold it with a cable tie through the two small holes. Slide the motor down to tension the belt and tighten.
8. Pan drive: fit the motor to the mount (M3 x 8) and the idlers (M3 x 16 from below). Wrap the belt round the base drum, teeth in, with both ends in the clamp slot. Thread it under one idler, round the pinion and under the other idler. Screw the mount to the turntable (M4 x 10) and slide it outward in its slots to tension the belt.
9. Saddle onto the drum (four M4 x 16). Optic onto the rail with the 1/4 inch screw, the rail jaw under a long tube, and the strut to the phone.
10. Balance: with the parking screw out and the motors unpowered, slide the optic along the rail until it stays where it is left at any angle. Then tape the electronics into the tray.

## Known limits of draft v0.1

- Every optic and phone dimension is a placeholder (est). The phone's pose on the eyepiece matters. With the 45 cm tube, landscape (long side parallel to the tilt axis) has the most room.
- The rail jaw height and the phone strut are guesses. Expect to reprint both once the coupler is in hand.
- Pan stops about ±160° from the belt clamp. Firmware limits must keep it there; a limit switch is optional.
- The parking screw is manual. There is no automatic brake: if power fails with the screw out, a badly balanced optic can swing down.
- Stiffness and settling time (target: settled within about 2 s) are untested. The arm is a boxed channel, not a plate, but it is still a 217 mm printed cantilever.
- The M4 screws that cut their own thread into PETG (tripod plate, saddle, pan motor mount, tray) should be driven in only once or twice.

## Changing the design

Open `pocket_head.scad` in OpenSCAD, set `part` at the top, press F6, export as STL; or run `python3 check.py` to re-export everything and re-check. Change `alt`, `optic` and `phone_pose` at the top to view other cases.
