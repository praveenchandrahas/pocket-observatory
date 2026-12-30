> **Older background document.** Kept for its reasoning, price sweeps and source links. Where it disagrees with [HANDOVER.md](HANDOVER.md), the handover wins.

# Smart Telescope for iPhone: Plan (v1)

Device: OnePlus 12R as the camera (decided 2026-12-29, exact model to be confirmed); iPhone or iPad as the remote screen. Reference: ZWO Seestar (S30 Pro, S50 Pro).
Primary purpose (stated 2026-12-29): live viewing with automatic target finding. A good photo is a bonus, not the goal.

What that changes:

- Frames of 2 to 5 s, live-stacked, instead of 30 s. A target should be recognisable within 10 to 30 s and improve over a few minutes (estimate).
- Sessions per target last minutes, so field rotation and photo-grade calibration can be ignored at first.
- Tracking only has to hold a target steady for a few seconds at a time, which relaxes the mount's precision.
- What becomes critical: pointing that lands on target every time (move, take a frame, plate solve, correct, repeat), time from tap to first image, a "tonight" list to tap from, a big remote screen, and setup with no levelling or alignment ritual.

Build order for this purpose:

1. Software chain on a plain tripod with the bare 12R: capture, live stack, remote view in a browser, plate solving, on-screen arrows. Costs nothing but the tripod.
2. Add the monocular with its bundled clip: check the optics and make plate solving work in a 5 degree field.
3. Motorised head (mount plan, Stage B, sized for live viewing): automatic pointing and tracking.
4. Polish: tour mode that visits the night's best targets, snapshots, better processing.

Cost of the whole rig: roughly Rs 11,000 to 19,000 (monocular, head, tripod). The ready-made equivalent, a Seestar S30, was listed in India between about Rs 45,000 and Rs 65,000.

Testing without dark skies (2026-12-29). The phone is confirmed as a OnePlus 12R. Home is Hyderabad, Bortle 9 or worse; dark-site trips are occasional. So development must not depend on the real sky:

1. Sky simulator at the desk. Software draws the star field the camera would see for any direction, time and place from a real star catalogue, with the 12R's lens, noise, city glow, drift and cloud added. The answer is known exactly, so pointing and stacking code is tested automatically, thousands of cases at a time. This is where most development happens.
2. Indoor planetarium. The simulator's sky is shown on a flat screen (the projector screen or a TV) in a dark room and the phone, on its mount, photographs it. A flat screen seen square-on reproduces sky angles exactly, so the real camera, real motors and real app are tested together, including pointing and tracking with the simulated sky made to drift. The projector's grey blacks simply act as city sky glow; exposures should stay at 1/15 s or longer because of its colour wheel.
3. Record once, replay forever. The app saves every raw frame and sensor reading from each real session. Each dark-site trip becomes a permanent test set that can be replayed at the desk.
4. The city sky is more useful than it looks. Light pollution hides faint nebulae and galaxies much more than stars. Rough estimate: a 5 s frame from the bare 12R in Hyderabad should still record stars to about magnitude 6, on the order of 100 to 300 across its field, which is plenty for working out where it points. The Moon, planets and bright stars are also there for pointing tests. First check: one 5 to 10 s Pro mode RAW frame of the sky from the roof.

Pointing is layered, so star solving refines rather than gates (2026-12-29):

1. Phone sensors give an instant rough direction: tilt from the accelerometer is typically good to a fraction of a degree; compass heading is typically off by 5 to 15 degrees and worse near motors; the gyroscope tracks short movements but drifts. GPS gives place and time only.
2. One sync fixes the compass error: centre the Moon, a planet or a bright star the user knows, or let a star solve do it.
3. After the sync, motor step counts plus the accelerometer carry the pointing from target to target.
4. A star solve, when stars are available, corrects automatically and to the pixel. The sensor guess narrows its search to a small patch of sky, which makes it faster and more reliable under city skies.

Sensors alone are enough to put a target inside the bare 12R's wide field. They are not enough for the monocular's 5 degree field, or for aligning frames to a pixel when stacking; only the stars in the frames can do that.

Timeline (agreed 2026-12-29): build through January and February 2027.

| When | What |
|---|---|
| Early January | 12R camera readout over ADB; create the repo; sky simulator and the pointing and stacking core, tested at the desk; order the tripod and the Cason |
| Late January | Android app on the tripod: capture, live stack, remote view, sensor pointing with a one-tap sync; indoor planetarium tests; roof tests on the Moon and bright stars |
| Early February | Monocular tests; design the motorised head; order prints and electronics; motor bench tests |
| Late February | Assemble the head; automatic pointing and tracking; tour mode |

Dark-site windows (new moon): 7 January, 6 February and 8 March 2027. The 6 February window suits a first field test of the software on a plain tripod; 8 March suits the complete motorised rig.

Note: sections 1 to 6 below were written for the iPhone 16 Pro Max (Swift, AVFoundation, the 1 s exposure cap, sideloading). They need revising for Android (Kotlin, Camera2, 30 s exposures, direct install from Linux). The feature map, phases and risks carry over.
Status: plan only, nothing built yet. Written 2026-12-29.
Project name: Pocket Observatory. Repo: github.com/praveenchandrahas/pocket-observatory, not yet created.
Companion docs: pocket-observatory-mount-plan.md (motorised tripod head), pocket-observatory-monocular-plan.md (50 mm monocular in front of the camera).

## 1. What "closest to a Seestar" can mean

A Seestar is three things: a telescope tube, a motorised GoTo mount, and software (plate solving, live stacking, auto-processing, a target planner). An app can reproduce nearly all of the software, replace the mount with guided manual pointing, and cannot replace the tube.

| | iPhone 5x tele | iPhone main | Seestar S30 Pro (tele / wide) | Seestar S50 Pro |
|---|---|---|---|---|
| Aperture | ~5.6 mm | ~3.8 mm | 30 mm / 3.4 mm | 50 mm |
| Focal length | ~15.7 mm (120 mm equiv.) | ~6.8 mm (24 mm equiv.) | 160 mm / 6 mm | 260 mm |
| Focal ratio | f/2.8 | f/1.78 | f/5.3 / f/1.75 | f/5.2 |
| Image scale | ~15 arcsec/px | ~37 arcsec/px (48 MP) | ~3.7 arcsec/px | ~2.3 arcsec/px |
| Field of view | ~16 x 12 deg | ~74 x 53 deg | ~4 x 2.3 deg | ~2.5 x 1.4 deg |

iPhone apertures, image scales and fields of view are my calculations from published focal lengths, f-numbers and pixel sizes; treat them as approximate.

What this means:

- The iPhone main camera is close to a match for the Seestar's own wide camera (3.8 mm f/1.78 vs 3.4 mm f/1.75). Wide-field parity is realistic.
- The 5x tele collects roughly 1/29 of the light of the S30 Pro tube and 1/80 of the S50 Pro, and resolves about 4 to 6 times more coarsely. No software closes this.
- So the product is a smart wide-field astrograph: excellent on large targets, weak on small ones.

Realistic targets: Milky Way, constellations, Orion Nebula, Andromeda, Pleiades, Carina, Lagoon, Magellanic Clouds, Omega Centauri, bright comets, the Moon, Jupiter's moons as points.
Not realistic: small galaxies (M51 would be about 45 px across), planetary detail, planetary nebulae.

## 2. The constraint that shapes everything

Third-party apps are limited by the camera format's maximum exposure, about 1 second on recent iPhones. Apple's 30 s Night mode is not available to other apps.

This is less bad than it sounds. On a fixed tripod the sky drifts up to 15 arcsec per second, and the tele pixel is ~15 arcsec, so 1 s is already the longest exposure that keeps stars round at 5x. The design is therefore many short frames, aligned and stacked live (1,800 frames for 30 minutes), rather than long exposures.

Consequences: read noise matters more than on a Seestar, so integration times need to be longer, and the sensor data must be as raw as possible.

## 3. Feature map: Seestar vs this app

| Seestar feature | iPhone approach | Parity |
|---|---|---|
| Live stacking | On-device align + stack in Metal, live stretched preview | Full |
| Plate solving | On-device star-pattern match against a bundled catalogue, seeded by GPS + compass + gyro | Full (easier, the field is wide) |
| GoTo | "Push-to": on-screen arrows guide you to the target, plate solve confirms | Partial (manual) |
| Tracking | None on a tripod; software re-registers every frame, app prompts a re-centre as the target drifts | Partial |
| Autofocus | Star-size (HFR) metric drives manual lens position to best focus | Full |
| Auto processing | Darks, gradient removal, colour calibration from catalogue stars, denoise, stretch | Full |
| Target planner / sky atlas | "Tonight" list ranked by what this lens can actually show | Full |
| Annotation | Labels from plate-solve result | Full |
| Lunar / planetary mode | Lucky imaging: burst video, keep sharpest frames, stack | Moon good, planets poor |
| Solar mode | Only with a certified solar film over the lens; app refuses otherwise | Partial |
| Mosaic | Not needed, field is already wide | n/a |
| Remote viewing and control | Phone serves a web page; any browser on the same network (iPad, Linux laptop) shows the live stack and controls the session | Full (Phase 2) |
| Light-pollution filter, dew heater | Hardware; clip-on filter is possible | Out of scope |

## 4. Architecture

- Swift + SwiftUI, AVFoundation (manual exposure, ISO, focus, Bayer RAW), Metal + Accelerate (stacking), CoreMotion + CoreLocation (pointing).
- Capture: one physical lens at a time (never the virtual multi-camera), locked exposure / ISO / white balance / focus, 12 MP binned frames by default to keep throughput and storage sane.
- Stack engine: star detection, triangle matching, affine warp (handles drift and field rotation), sigma-clip rejection (satellites, aircraft, shake), float32 running stack.
- Calibration: dark library keyed by exposure, ISO and temperature band (lens covered); optional flats.
- Sky engine: bundled star catalogue (bright subset of Tycho-2/Gaia) plus Messier/NGC/IC objects, ephemerides for Moon and planets.
- Output: HEIF for sharing, 16-bit TIFF and FITS for further work, optional saving of every raw frame for desktop stacking.
- Session care: red night UI, dimmed screen, thermal and battery monitoring, pause on overheating.

## 5. Phases

**Phase 0: Prove the limits (about 1 week).** A throwaway probe app that reports, per lens: maximum exposure, ISO range, Bayer RAW availability, sustained RAW frame rate, infinity focus behaviour, heat over 30 minutes. In parallel, shoot a few hundred 1 s frames with an existing app and run them through a Python prototype of the stacker to see the real image quality ceiling. Go / no-go on tele deep-sky is decided here.

**Phase 1: Capture core.** Manual camera, focus assist, intervalometer, dark library, raw frame storage.

**Phase 2: Live stacking and remote view.** The stack engine, live preview, frame rejection, drift handling. First end-to-end deep-sky image. Includes the remote view: the app runs a small web server (Network.framework), pushes each updated stack as an image over a WebSocket, and accepts controls (start, stop, stretch, target, download full resolution). No app is installed on the viewing device. At home both devices use the same Wi-Fi; in the field the iPad or laptop joins the iPhone's Personal Hotspot (to be tested in Phase 0). The iPhone app must stay open in the foreground, since the camera stops in the background; its own screen is dimmed.

**Phase 3: Sky awareness.** Plate solver, catalogue, push-to guidance, tonight planner, annotation.

**Phase 4: Processing and export.** Gradient removal, colour calibration, denoise, export formats.

**Phase 5: Extra modes.** Moon lucky imaging, Milky Way wide mode, star trails, time-lapse, solar (filter-gated).

**Phase 6: Hardware extensions.** Motorised mount control (see the mount plan; its bench work can run in parallel with Phases 0 to 2), afocal use on a telescope or binoculars.

Phases 0 to 2 are the minimum useful app. Phase 3 is what makes it feel like a smart telescope.

## 6. Main risks

1. Exposure cap and RAW frame rate on the tele lens may be worse than assumed. Phase 0 settles it.
2. Non-RAW frames carry Apple's noise reduction, which damages faint stars. Bayer RAW throughput is the fallback question.
3. Heat: a long session with the camera and GPU busy will throttle. Needs duty cycling.
4. Optical stabilisation cannot be fully disabled and may jitter on a tripod. Stacking absorbs most of it.
5. Similar apps exist (AstroShader does live align-and-stack on iPhone). The differentiator is the sky awareness layer: plate solving, push-to, planner.

## 7. Decisions (2026-12-29)

1. Build route: cloud build (GitHub Actions, unsigned .ipa) plus sideloading. With a free Apple ID, sideloaded apps expire every 7 days and need refreshing (SideStore can refresh on the phone; AltStore needs a Mac or Windows PC).
   The only computer is a Linux machine. One-time setup: install SideStore on the iPhone from Linux over USB using an open-source sideloader (Impactor or iloader, both support Linux; usbmuxd required). After that, SideStore on the phone installs each new .ipa from GitHub and does the weekly refresh without the computer.
2. Scope: personal tool. No App Store constraints.
3. Hardware: tripod first. Later, a self-built tracker and motorised mount on Arduino or similar cheap microcontrollers. The app therefore needs a mount-control layer (Bluetooth LE) designed in from the start, even if it is empty at first.

4. Decided 2026-12-29: the OnePlus 12R is the camera. Reasons: builds and installs directly from Linux, 30 s exposures for the tracking mount, can stay on the mount while the iPhone is the remote screen. First check: confirm the exact model, then read the camera's own reported limits (for example over ADB with `adb shell dumpsys media.camera`) and take 30 s RAW test frames. The comparison that led here:
   - Re-checked for live viewing (2026-12-29): the choice stands, but for build reasons rather than optical ones. With 2 to 5 s frames the 12R's 30 s ability matters little, and through the monocular the iPhone would collect about 1.5 times more light (46 mm against 38 mm effective aperture, my calculation). The 12R still wins on building and debugging from Linux, on being a spare phone that can live on a home-made mount, and on longer frames for the occasional photo. The pointing and stacking core should be written so it is not tied to Android, keeping an iPhone version possible later.
   - iPhone 16 Pro Max: larger main sensor (1/1.28 inch), about 3.8 mm lens opening, a 5x lens, but exposures capped near 1 s. The cap is set by iOS; no app, sideloaded or not, can raise it, and Apple's Night mode is closed to other apps. Needs cloud builds and weekly re-signing.
   - OnePlus 12R: main camera only (Sony IMX890, 1/1.56 inch, f/1.8, about 3.2 mm opening by my calculation), no telephoto, but third-party apps get manual exposures up to 30 s with RAW (Camera2 API LEVEL_3). Builds on Linux and installs over USB with no expiry.
   - Rough estimate of what the 1 s cap costs on the iPhone main camera: almost nothing under city skies, about twice the total time under dark skies, and much more on the 5x lens under dark skies. Long exposures only pay off on a tracking mount or for wide-field shots of 5 s or so.


## 8. Build on AstroShader, or from scratch?

From scratch, reusing open algorithms.

- AstroShader: no public source code or open licence found; it is a closed App Store app. It cannot be extended. Use it as the Phase 0 capture tool and as the quality benchmark to beat.
- Stakka (github.com/stvlynn/Stakka): MIT, Swift, small (23 commits). Has offline stacking; no live stacking or RAW yet. Useful as reference code, too early to fork.
- Nocturne (github.com/miehlaviscool-glitch/Nocturne): Swift astro camera built on GitHub Actions for sideloading, the same route as ours. Licence not yet verified.
- What is reused instead: published algorithms (triangle star matching, sigma-clip stacking, tetra3-style plate solving) and open catalogues.

Reason: the parts that make this a smart telescope (plate solving, push-to, mount control) must live inside the capture and stacking loop, so we need to own that loop.

## Sources

- iPhone 16 Pro Max camera specs: https://m.gsmarena.com/apple_iphone_16_pro_max-review-2750.php
- Seestar S30 Pro review and specs: https://www.skyatnightmagazine.com/reviews/zwo-seestar-s30-pro
- Seestar S50 Pro: https://astrobackyard.com/seestar-s50-pro-review/
- iPhone exposure cap (developer notes): https://github.com/miehlaviscool-glitch/Nocturne and https://developer.apple.com/forums/thread/51387
- AstroShader: https://apps.apple.com/au/app/astroshader/id6444631986
- Stakka: https://github.com/stvlynn/Stakka
- Sideloading limits: https://www.pentestpartners.com/security-blog/how-to-load-unsigned-or-fake-signed-apps-on-ios/
- Linux sideloaders: https://github.com/khcrysalis/impactor and https://github.com/nab138/iloader
