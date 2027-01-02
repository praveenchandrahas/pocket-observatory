# Pocket Observatory

A home-built smart telescope, being built now. The aim: tap a target in a browser, the rig finds it, and the picture builds up on a big screen.

When finished, a OnePlus 12R will sit on a motorised two-axis head and look through a 12x50 monocular. The phone will point the head, track the sky and stack short exposures live, and you will watch and control it from any browser on the same network. Today the phone app exists and has been tried indoors; live stacking is written but hasn't seen real stars, and the head and star solving don't exist yet (see [Status](#status)).

**Documentation:** https://praveenchandrahas.github.io/pocket-observatory/, with a [user guide](https://praveenchandrahas.github.io/pocket-observatory/#guide) and a [developer guide](https://praveenchandrahas.github.io/pocket-observatory/#developer). Both cover what is built and what is planned.

## Status

Early build, as of 2027-01-02. Nothing has been pointed at the sky yet.

| Part | State |
|---|---|
| RAW capture, 0.1 to 30 s exposures on camera ID 2 | Works on the phone, indoors |
| Live picture in any browser at `http://pocket.local:8080`, QR fallback | Works: used from a laptop browser at `pocket.local`; not yet tried from an iPad |
| Recording sessions (frames and motion sensors) and replaying them | Works on the phone |
| Sky maths: stars, Sun, Moon, planets | Tested against astropy |
| Sensor pointing with one-tap sync, arrows to a target, the Tonight list | Tested in code, never under the sky |
| Mount firmware (ESP32, two TMC2209 drivers, Bluetooth LE) | Compiles, motion logic passes 13 tests on a computer, no hardware yet |
| Running with the phone's screen off | OnePlus freezes the app; fix not yet confirmed |
| Live stacking: hot-pixel fixing, star matching, alignment, outlier rejection, the stack in the browser | Written; tested on a computer with fake stars and real 12R dark frames, never on real stars, speed on the phone unmeasured |
| Motorised head, Stage B (`mount/stage-b/`) | Draft CAD: 13 parts, solids and clearances checked on screen with placeholder optic and phone sizes; nothing printed or bought |
| Star solving, tracking | Not written |

Background and decisions: [docs/HANDOVER.md](docs/HANDOVER.md).

## How it fits together

All the intelligence is in the phone. The browser is only a screen and remote control; the ESP32 only steps motors, counts steps and enforces limits. Solid boxes run today; dashed ones are written but untried, or planned.

```mermaid
flowchart TB
  B["Browser: iPad, laptop or phone<br/>no install"]
  subgraph P["App on the 12R"]
    W["WebServer :8080 + pocket.local"]
    R["RigService<br/>foreground service"]
    C["CameraController<br/>camera ID 2, manual RAW"]
    S["SensorLogger"]
    REC["SessionRecorder"]
    SKY["SkyState"]
    CORE["core, plain Kotlin<br/>Sky, Bodies, Pointing, Tonight,<br/>MountProtocol, stack"]
    ST["Stacker: live stacking, untried on stars<br/>star solving, planned"]
    ML["MountLink, Bluetooth LE"]
  end
  subgraph M["Two-axis head"]
    E["ESP32 firmware<br/>limits, ramps, 3 s silence stop"]
    D["2x TMC2209, 2x NEMA 17<br/>belts about 16:1"]
  end
  B -- "GET /api/*" --> W
  W -- "/ws: JSON + JPEG per frame" --> B
  W --- R
  C -- "RawFrame" --> R
  S -- "readings" --> R
  R --> REC
  R --> SKY
  SKY --> CORE
  R -.-> ST
  R --> ML
  ML -. "COMMAND write, ping every 1 s" .-> E
  E -. "STATUS notify, about 10 Hz" .-> ML
  E -. "STEP/DIR, UART" .-> D

  classDef planned stroke-dasharray: 5 5
  class ML,ST,E,D planned
```

### What happens to each frame

```mermaid
flowchart LR
  A["Camera2 capture<br/>4096 x 3072 RAW, 10-bit, BGGR"] --> B["RawFrame<br/>samples + capture metadata"]
  B --> C{"Recording?"}
  C -- yes --> D["Session folder<br/>f000001.raw + .json,<br/>sensors.csv"]
  B --> E["Preview<br/>bin to 1024 x 768,<br/>stretch 5th to 99.9th percentile"]
  E --> F["WebSocket /ws<br/>frame JSON, then JPEG"]
  F --> G["Browser shows it"]
  B --> K{"Stacking on?"}
  K -- yes --> L["Stacker<br/>fix hot pixels, find stars,<br/>align to the first frame, average"]
  L --> M["WebSocket /ws<br/>stack JSON, then JPEG"]
  M --> G
  D -. "/api/replay" .-> B

  classDef planned stroke-dasharray: 5 5
  class K,L,M planned
```

Preview rendering and stacking each drop frames that arrive while they are still busy with the previous one; recording keeps every frame. Stacking runs on its own thread and has not yet been tried on real stars.

### Planned: pointing at a target

Pointing is built in layers. The phone's sensors give a rough direction at once; one sync on the Moon or a planet removes the compass error (both built). Motor step counts and star solving come next.

```mermaid
flowchart TD
  T["Tap a target in the Tonight list"] --> S{"Within 20° of the Sun?"}
  S -- yes --> X["Warn (the plan: refuse)"]
  S -- no --> G["Sensors + sync give a rough direction"]
  G --> MV["Head moves there"]
  MV --> SE["Wait until the gyroscope says it has settled"]
  SE --> FR["Take a frame"]
  FR --> SO["Star solving: where is it really pointing?"]
  SO --> OK{"Centred?"}
  OK -- no --> MV
  OK -- yes --> TR["Track the sky, correct from the stars every frame"]
  TR --> ST["Stack 2 to 5 s frames, stream the stack to the browser"]

  classDef planned stroke-dasharray: 5 5
  class MV,SE,SO,OK,TR,ST planned
```

### Plan

Built around the new-moon dark-site windows: 7 January, 6 February and 8 March 2027.

```mermaid
gantt
  dateFormat YYYY-MM-DD
  axisFormat %d %b
  section Phone on a tripod
  Live stacking and star solving     :a1, 2027-01-02, 30d
  First roof frames, focus, pointing :a2, 2027-01-05, 20d
  Field test, plain tripod           :milestone, m1, 2027-02-06, 0d
  section Monocular
  Arrival tests and monocular mode   :b1, 2027-02-01, 20d
  section Motorised head
  CAD, parts, bench test, loops      :c1, 2027-02-01, 35d
  Field test, target held 10 minutes :milestone, m2, 2027-03-08, 0d
```

## Layout

| Folder | What |
|---|---|
| `app/app/` | Android app for the 12R (Kotlin, Camera2, embedded web server) |
| `app/core/` | Sky maths, pointing, Tonight list, mount protocol: plain Kotlin, tested on a computer |
| `firmware/` | ESP32 motor controller (PlatformIO) |
| `tools/` | Python helpers: camera readout, frame series, dark-frame analysis, astropy reference, target catalogue |
| `docs/` | Handover, device notes, plans, and the documentation site (`docs/index.html`) |
| `data/` | Device readouts; frames and sessions stay out of git |
| `mount/stage-b/` | Motorised head: draft OpenSCAD source, STLs, checks. Untested; don't order prints until the optic and phone are measured |
| `mount/stage-a-v0.2/` | Earlier, smaller head. Reference only; don't print it |
| `optics/` | Phone-to-eyepiece coupler, dew shield, focusing mask, to be designed |
| `core/`, `sim/` | Empty placeholders. The portable core lives in `app/core/`; the sky simulator is set aside |

## Build

```
cd app
./gradlew :core:test assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

cd ../firmware
pio test -e native
pio run -e esp32dev
```

Details in [app/README.md](app/README.md), [firmware/README.md](firmware/README.md) and the [developer guide](https://praveenchandrahas.github.io/pocket-observatory/#developer).

## Safety

Never point the monocular or the phone camera at or near the Sun without a certified solar filter over the front lens. The app warns within 20° of the Sun, but it doesn't stop you.
