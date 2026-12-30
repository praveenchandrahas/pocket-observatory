# Pocket Observatory

A home-built smart telescope: tap a target, the rig finds it, and the picture builds on a big screen.

A OnePlus 12R sits on a motorised two-axis head and looks through a 12x50 monocular. The phone points the head, tracks the sky and stacks short exposures live. You watch and control it from any browser on the same network.

## Status

Planning finished on 2026-12-29. Nothing is built or tested yet. Start with [docs/HANDOVER.md](docs/HANDOVER.md).

## Layout

| Folder | What |
|---|---|
| `docs/` | Handover, plans, findings |
| `sim/` | Sky simulator used to develop and test without dark skies |
| `core/` | Star detection, star solving, stacking, sky maths |
| `app/` | Android app for the 12R |
| `firmware/` | ESP32 motor controller |
| `mount/stage-b/` | Motorised head (to be designed) |
| `mount/stage-a-v0.2/` | Earlier, smaller head. Reference only |
| `optics/` | Phone-to-eyepiece coupler, dew shield, focusing mask |
| `data/` | Device readouts and test frames |

## Safety

Never point the monocular or the phone camera at or near the Sun without a certified solar filter over the front lens.
