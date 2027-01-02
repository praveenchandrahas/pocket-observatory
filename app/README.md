# Android app

Runs on the OnePlus 12R. It owns the camera and the motion sensors and serves a web page; you watch and control it from a browser on another device on the same network.

**Status (2026-12-30):** a working skeleton. Manual RAW capture, live preview, sensor logging, recording and replay run on the phone. Sensor pointing with sync and on-screen guidance, the "Tonight" target list and the Bluetooth link to the mount are written; the sky maths is tested against astropy, but pointing has not been tried under the sky and the mount link has no hardware to talk to. Live stacking is written (2027-01-02) and tested on the computer with fake stars and real dark frames, but has never run on real stars, and its speed on the phone is unmeasured. Star solving is not written yet.

## What works, as tested on the 12R

| Feature | Result |
|---|---|
| Opening the main sensor as camera ID 2 | Works from this app |
| Manual exposures of 0.1, 2, 5 and 30 s on ID 2 | The phone reported exactly the exposure asked for each time |
| RAW frames, 4096 x 3072 | Delivered and previewed |
| Continuous capture | About 35 frames a second at 20 ms exposure |
| Recording a session and replaying it | Works |
| Saving a DNG | Works (25 MB each) |
| Web page | Loads and is served from the phone; clicked through only via its API so far, not by hand in a browser |

All tests were indoors in daylight. Nothing has been pointed at the sky yet.

## Build and install

```
cd app
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Needs a JDK (21 used here) and the Android SDK, with `ANDROID_HOME` set. The 12R asks for confirmation on its own screen at every install, and the camera permission has to be granted on the phone too: `adb` is not allowed to grant it on this phone.

Open the app once on the phone, then open **`http://pocket.local:8080`** in a browser on any device on the same Wi-Fi or on the phone's hotspot. The app answers multicast DNS for that name with whatever address it has at the moment, so nothing needs changing when the network does.

If the name does not open (some campus and hotel networks block multicast), use the address the phone shows, for example `http://192.168.0.8:8080`. Tapping the phone's screen lights it and shows a QR code of that address for a minute, for the iPad's camera. The notification and `/api/status` (`addresses`, `lan_name`) give it too. Only Wi-Fi and hotspot addresses are listed; mobile data and the 12R's `vgate0` tunnel are left out.

**Screen off:** on the 12R the rig stops answering a few minutes after the screen goes off, even with its foreground service, wake lock and battery-optimisation exemption. OnePlus freezes the whole app. Fix: App info → Battery → *Allow background activity* (the phone's screen has a link to it). Until that is confirmed, keep the app open on the phone's screen.

**There is no login.** Anyone on the same network can see the pictures and change the settings. Use it only on a network you trust.

## Modules

| Module | What |
|---|---|
| `app/` | The Android app |
| `core/` | Sky maths, pointing, the target list, the mount message format and the live stack, in plain Kotlin with no Android in it. Runs and is tested on the computer: `./gradlew :core:test` |

## Layout

| File | What it does |
|---|---|
| `MainActivity.kt` | The phone's own screen: the address and a few status lines, in dim red |
| `RigService.kt` | Foreground service that holds everything together and keeps running with the screen dimmed |
| `camera/CameraController.kt` | Camera2 with fully manual settings; copies out each RAW frame |
| `camera/Preview.kt` | Turns a RAW frame into a small stretched JPEG |
| `sensors/SensorLogger.kt` | Accelerometer, gyroscope, magnetometer, gravity and rotation vectors |
| `session/SessionRecorder.kt` | Writes sessions to disk and reads them back |
| `stack/Stacker.kt` | Runs the live stack on its own thread and sends the stack to the browser |
| `web/WebServer.kt` | The web page, the API and the picture feed |
| `assets/index.html` | The remote screen |
| `SkyState.kt` | Site, pointing, sync, chosen target, Tonight list |
| `mount/MountLink.kt` | Bluetooth LE link to the mount (untested: no hardware yet) |
| `core/.../Sky.kt` | Catalogue position to altitude and azimuth and back: precession, nutation, aberration, refraction |
| `core/.../Bodies.kt` | Sun, Moon and planets |
| `core/.../Pointing.kt` | Phone orientation to camera direction; sync; arrows and target position on the picture |
| `core/.../Tonight.kt` | Targets, optics, ranking, darkness, Sun keep-out |
| `core/.../MountProtocol.kt` | Mount messages, matching the firmware byte for byte |
| `core/.../stack/Mosaic.kt` | Hot-pixel fixing on the raw mosaic; RAW to half-size RGB planes |
| `core/.../stack/Stars.kt` | Background subtraction and star detection with centroids |
| `core/.../stack/Align.kt` | Matching stars between frames; shift, rotation and scale fit |
| `core/.../stack/LiveStack.kt` | Warping onto the first frame, running mean with outlier rejection, rendering |
| `core/src/main/resources/targets.csv` | 151 deep-sky targets from OpenNGC (CC-BY-SA-4.0, see `targets-LICENSE.md`) |

## API

All under `http://<phone>:8080`. Everything is a plain GET and answers JSON unless noted.

| Path | What it does |
|---|---|
| `/api/status` | Camera state, settings, latest frame, sensors, recent log |
| `/api/cameras` | Cameras this app can open, with their exposure limits |
| `/api/open?camera=2`, `/api/close` | Open or close a camera |
| `/api/settings?exposure_ms=&iso=&focus=` | Change any of the three; focus is in dioptres, 0 is infinity |
| `/api/start`, `/api/stop` | Continuous capture |
| `/api/snap`, `/api/snap?dng=1` | One frame, optionally saved as a DNG |
| `/api/record?on=1`, `/api/record?on=0` | Start or stop recording a session |
| `/api/sessions` | Recorded sessions |
| `/api/replay?session=NAME&interval_ms=1000`, `/api/replay?stop=1` | Replay a session through the same path live frames take |
| `/api/frame.jpg` | Latest preview picture |
| `/api/stack?on=1`, `/api/stack?on=0` | Start or pause live stacking; returns the stack status |
| `/api/stack/reset`, `/api/stack/status` | Empty the stack; the stack status alone |
| `/api/stack.jpg`, `/api/stack.jpg?full=1` | Latest stack picture, or the stack rendered now at 2048 x 1536 |
| `/files/NAME/FILE` | Download a recorded file |
| `/ws` | WebSocket: a JSON message and then a JPEG for each new frame (`frame`) and each stacked frame (`stack`); `stack_status` alone when a frame is turned away |
| `/api/pointing` | Where the camera points (alt/az, RA/Dec), sync state, Sun warning, and guidance to the chosen target |
| `/api/tonight?optic=bare\|monocular\|telescope&min_alt=20&dark=1` | Ranked targets for the rest of the night |
| `/api/target?id=M42`, `/api/target?clear=1` | Choose what to guide to |
| `/api/sync?id=Moon`, `/api/sync?clear=1` | "I have centred this": corrects the compass |
| `/api/optic?id=monocular` | Which optic is fitted |
| `/api/site?lat=&lon=&height=` | Where you are; default is central Hyderabad |
| `/api/mount/connect`, `/disconnect`, `/status` | Bluetooth link to the mount |
| `/api/mount/move?axis=pan&deg=10&speed_dps=5` | Go to an axis angle (degrees from the power-on position) |
| `/api/mount/rate?pan_dps=&tilt_dps=`, `/stop`, `/halt`, `/enable?on=1`, `/zero?axis=pan&deg=0`, `/limits?axis=tilt&min=-5&max=90` | Other mount commands |

## Recorded sessions

Stored on the phone under `Android/data/io.github.praveenchandrahas.pocketobservatory/files/sessions/`.

| File | Contents |
|---|---|
| `session.json` | Device, camera, start time |
| `f000001.raw` | One frame: 4096 x 3072 unsigned 16-bit samples, little-endian, Bayer BGGR, no header |
| `f000001.json` | That frame's exposure, ISO, focus, timestamps, black and white levels |
| `sensors.csv` | Every sensor reading: `timestamp_ns,sensor,v0..v4` |

Camera and sensor timestamps are on the same clock. In Python a frame loads with `numpy.fromfile(path, dtype="<u2").reshape(3072, 4096)`.

Each frame is 25 MB, so recording at full speed fills about 850 MB a second. Recording stops by itself when less than 4 GB is free.

## Sky maths accuracy

Checked against astropy 8.0.3 (`tools/make_sky_reference.py` makes the reference; `SkyTest` compares) at 6 times between 2026 and 2030 and 3 sites:

| What | Worst error |
|---|---|
| Stars, altitude and azimuth | 0.44 arcsec |
| Refraction above 15 degrees | 7.8 arcsec |
| Sun, Mercury, Mars | under 4 arcsec |
| Venus | 7 arcsec |
| Moon | 0.4 arcsec against astropy, which uses a similar series; true error is likely around 10 arcsec |
| Uranus, Neptune | 18 and 35 arcsec |
| Jupiter, Saturn | 2.6 and 4.2 arcminutes (simple orbital elements; fine for pointing, the star solver will correct) |

## Pointing: how to use it

1. Pick a target in the Tonight list on the web page.
2. The picture shows an arrow towards it, or a circle where it is when it is in view, and the Pointing panel says how far to turn and tilt.
3. The phone's compass is typically 5 to 15 degrees off. Centre a bright object you can identify (the Moon, a planet), choose it in the list, and press **Sync on target**. After that the arrows should be within a degree or two.

The phone refuses nothing: the Sun warning appears when the camera is within 20 degrees of the Sun. **Never point the camera or any optic near the Sun.**

## Things learned on the 12R

- After a long exposure the camera stays on that slow rhythm for a while: the first request after a 30 s frame took about 9 s to answer, and requests sent sooner were dropped. Allow for this when switching from long frames to short ones.
- With white balance switched off, the phone reports colour gains of 1. The preview uses rough daylight gains instead, so its colours are approximate.
- The lens reports focus 0 (infinity) when asked, but its calibration is only approximate. Real infinity focus has to be found on a star.
- With the screen off and the phone in deep Doze, OnePlus freezes the app's whole cgroup (`/sys/fs/cgroup/apps/uid_<uid>/cgroup.freeze` = 1). Android itself says the process is not frozen, the wake lock is "held" (OnePlus keeps releasing it), and being on the battery whitelist (`dumpsys deviceidle whitelist +<package>`) does not help. Found 2027-01-01 with `dumpsys deviceidle force-idle`.
