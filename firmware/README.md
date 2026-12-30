# Mount firmware

For an ESP32 driving two TMC2209 stepper drivers. It does as little as possible: step the motors, count the steps, keep inside the travel limits, and stop if the phone goes quiet. Every pointing and tracking decision is made by the phone.

**Status (2026-12-30): never run on hardware.** No ESP32, motor or driver has been bought yet. The motion logic and the message format are tested on the computer (13 tests pass). The pins, driver settings and Bluetooth code are untested.

## Build and test

```
cd firmware
pio test -e native      # motion logic and message format, on the computer
pio run -e esp32dev     # compile for the ESP32
pio run -e esp32dev -t upload
```

## Layout

| File | What it does |
|---|---|
| `include/config.h` | Pins, currents, gear ratio, speed limits, timeouts |
| `include/axis.h`, `src/axis.cpp` | One axis: position, limits, speed ramp. No Arduino code, so it is testable |
| `include/protocol.h` | The Bluetooth messages |
| `src/main.cpp` | Step timer, driver setup, Bluetooth, safety checks |
| `test/test_motion/` | Tests |

## Bluetooth messages

One service, `7a1c0001-5f0b-4c5e-9d6a-706f636b6574`, advertised as "Pocket Observatory". Numbers are little-endian. Positions are microsteps from where the axis was at power-on (or the last "set position"); speeds are microsteps per second. One turn of an axis is 819,200 microsteps, so one microstep is 1.58 arcseconds.

**Command** (`...0002`, write). First byte is the code.

| Code | Name | Then | Meaning |
|---|---|---|---|
| 0x01 | Move | axis u8, target i32, speed f32 | Go to a position, ramping up and down |
| 0x02 | Rate | pan f32, tilt f32 | Run both axes at steady speeds; used for tracking |
| 0x03 | Stop | | Ramp both axes to a halt |
| 0x04 | Set limits | axis u8, min i32, max i32 | Travel limits |
| 0x05 | Set position | axis u8, position i32 | "You are here" |
| 0x06 | Enable | on u8 | Motor current on or off |
| 0x07 | Ping | | "Still here" |
| 0x08 | Halt | | Stop at once, no ramp |

Axis 0 is pan, 1 is tilt.

**Status** (`...0003`, read and notify), 16 bytes, about ten times a second and after every command.

| Bytes | Field |
|---|---|
| 0 to 3 | Pan position, i32 |
| 4 to 7 | Tilt position, i32 |
| 8 | Flags: 1 pan moving, 2 tilt moving, 4 motors on, 8 pan at limit, 16 tilt at limit |
| 9 | Fault: 0 none, 1 supply low, 2 driver not answering, 3 phone went quiet, 4 bad command |
| 10 to 11 | Motor supply, millivolts, u16 |
| 12 to 15 | Time since power-on, milliseconds, u32 |

## Safety behaviour

- No step is ever sent past a travel limit. This check is in the step interrupt itself, so it holds even if the rest of the program stalls.
- A steady-speed command brakes in time to stop at a limit.
- If nothing is heard from the phone for 3 s while an axis is moving, both axes ramp to a stop. The phone must send a command or a ping at least that often.
- Losing the Bluetooth connection stops both axes.
- A motor supply under 9 V for half a second stops motion and refuses new moves.
- If a driver does not answer at power-on, the motors are left off.
- Motors are energised from power-on at reduced holding current, so a balanced optic stays put. A belt drive does not hold with the power off: the tilt axis still needs the brake or parking position described in the handover.

## Defaults worth checking before first power-up

| Setting | Value | Why it might change |
|---|---|---|
| Run current | 800 mA | Depends on the motor bought |
| Microsteps | 256 | Needs the drivers' serial line wired; with pins alone the finest is 64 |
| Gear ratio | 16:1 | Set by the printed pulley |
| Top speed | 20,000 microsteps/s (8.8 degrees/s) | Limited by the 40 kHz step timer |
| Tilt travel | -5 to +90 degrees from the power-on position | The phone should set real limits once it knows where the axis is |
