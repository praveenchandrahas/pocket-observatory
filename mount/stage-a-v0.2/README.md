# Mount v0.2 print pack (OnePlus 12R)

> **Reference only. Do not print.** This smaller head (phone only, 28BYJ-48 motors) was dropped as a build target on 2026-12-29 in favour of the Stage B head, which carries the phone plus a monocular. It is kept for its ideas: the cradle, the ball race, the keepers, the tripod plate and the fit-test coupon. See `docs/HANDOVER.md`.

A two-axis pan-tilt head for a OnePlus 12R, driven by two 28BYJ-48 stepper motors and an ESP32.

**Status: untested.** The parts were checked on screen only: every part is a closed solid, the tilting parts clear the fixed parts by at least 1 mm from 5 degrees below the horizon to 5 degrees past the zenith, and the keepers clear everything that rotates by 2 mm or more. Nothing has been printed or assembled yet. Treat the first print as a fit check.

![Preview](mount-preview.png)

## Changes from v0.1

- Cradle sized for the OnePlus 12R (163.3 x 75.3 x 8.8 mm, 207 g) instead of the iPhone.
- Three keepers hook over the turntable rim, so the head cannot lift off the base in the field.
- Turntable widened to 144 mm to give the keepers a rim to hold.

## What to tell the print service

| Setting | Value |
|---|---|
| Process | FDM (ordinary filament printing) |
| Material | PETG, black |
| Layer height | 0.2 mm |
| Walls (perimeters) | 4 |
| Infill | 40 % |
| Supports | None needed |
| Quantity | 1 of each file, except `keeper.stl`: 3 |
| Orientation | As supplied; each file already lies the way it should print |

PETG rather than PLA: it is tougher, copes with damp night air, and does not soften in a hot car or in the sun. PLA is fine for a first fit check.

## Parts

| File | What it is | Size (mm) | Weight if solid |
|---|---|---|---|
| `base.stl` | Fixed base with the ball race and three feet | 168 x 156 x 18 | 175 g |
| `turntable.stl` | Rotating plate; pan motor and arms bolt to it | 144 x 144 x 6 | 122 g |
| `arm_motor.stl` | Arm that carries the tilt motor | 30 x 136 x 50 | 56 g |
| `arm_pivot.stl` | Arm with the plain pivot | 30 x 122 x 50 | 58 g |
| `cradle.stl` | Holds the phone, screen against the plate | 106 x 126 x 15 | 43 g |
| `keeper.stl` (print 3) | Hooks over the turntable rim | 22 x 18 x 20 | 4 g each |
| `tripod_plate.stl` | Traps a 1/4 inch nut so the base fits a tripod | 60 x 60 x 8 | 27 g |
| `coupon.stl` | Test block: three shaft sockets, 0.1 / 0.2 / 0.3 mm clearance | 42 x 16 x 9 | 7 g |

About 500 g if solid; at 40 % infill the real weight is roughly two thirds of that.

## Hardware to buy

| Item | Quantity | Used for |
|---|---|---|
| 28BYJ-48 stepper, 5 V, with ULN2003 driver board | 2 | Pan and tilt |
| ESP32 development board | 1 | Control, Bluetooth LE |
| M4 x 8 mm machine screw | 4 | Both motors |
| M4 x 12 mm machine screw | 7 | Arm feet (4), tripod plate (3) |
| M4 x 16 mm machine screw | 4 | Tilt pivot (1), keepers (3) |
| M4 nut | 5 | Tilt motor (2), keepers (3) |
| 6 mm steel balls (1/4 inch bicycle balls also fit) | about 55 | Pan bearing |
| 1/4 inch, 20 threads per inch hex nut | 1 | Tripod plate |
| Rubber bands or a hook-and-loop strap | 2 | Holding the phone in the cradle |
| Thin foam tape | a little | Padding the cradle to your phone or case |
| USB power bank and cables | 1 | Power |

Most M4 screws cut their own thread into 3.5 mm printed holes. Drive them in gently and only once or twice.

## Assembly

1. Push a motor shaft into each socket of the coupon. Note which clearance fits snugly. If it is not 0.2 mm, change `fit` in `pocket_mount.scad` and re-export the base and cradle.
2. Fill the V groove in the base with balls.
3. Screw the pan motor to the top of the turntable with two M4 x 8, shaft pointing down through the centre hole.
4. Lower the turntable onto the base so the shaft enters the socket in the centre boss.
5. Fit the three keepers: each sits on a base foot with its hook over the turntable rim, held by an M4 x 16 from above and a nut under the foot. The turntable must still turn freely.
6. Screw both arms to the turntable with M4 x 12, feet pointing inward.
7. Fix the tilt motor to the outer face of the motor arm with two M4 x 8 and nuts, shaft pointing inward, motor body above the shaft.
8. Slide the cradle's socket onto the tilt motor shaft, then drive an M4 x 16 through the other arm into the cradle's pivot hole. Leave it just loose enough to turn.
9. Tape the ESP32 and the two driver boards to the turntable, in front of and behind the arms. With the electronics and a small power bank riding on the turntable, no cable crosses the pan axis.
10. For a tripod: drop the 1/4 inch nut into the tripod plate and screw the plate under the base with three M4 x 12.

## Using it

- The phone sits screen-down against the cradle plate, bottom edge against the end ledge, camera end overhanging the open end. The cradle is 84 mm wide inside, so a 12R fits bare or in a case; pad the sides with foam tape.
- Balance: with the motor unplugged the cradle should stay wherever you leave it. If it swings, add an M4 screw and nuts to the trim holes at the top end. Leaving it very slightly bottom-heavy is good: it keeps the gears pressed one way and hides their slack.

## Known limits of v0.2

- Arms are plain 6 mm plates; expect some wobble that needs a second or two to settle after each move.
- The motors move in steps of about 0.09 degrees, so this head re-centres between exposures; it does not track smoothly during one. With the bare 12R that limits exposures to about 5 seconds.
- No mounts for the circuit boards yet; tape or zip ties.
- It carries the phone only. A monocular needs a different, stronger saddle.

## Changing the design

Open `pocket_mount.scad` in OpenSCAD, set `part` at the top to the piece you want, press F6 to render, then export as STL. All dimensions are named variables at the top of the file.
