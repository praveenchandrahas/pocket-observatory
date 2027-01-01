#!/usr/bin/env python3
"""Take a planned series of RAW frames through the app's web API and record them as one session.

Example (dark frames, lens covered):
    tools/take_frames.py --iso 800 3200 --exposure 0.001 2 5 30 --count 3
"""
import argparse, json, sys, time, urllib.request

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="localhost:18080", help="phone address: pocket.local:8080 on the same network, or an adb-forwarded port")
    ap.add_argument("--camera", default="2")
    ap.add_argument("--iso", type=int, nargs="+", default=[800])
    ap.add_argument("--exposure", type=float, nargs="+", default=[2.0], help="seconds")
    ap.add_argument("--count", type=int, default=3, help="frames per setting")
    ap.add_argument("--focus", type=float, default=0.0)
    a = ap.parse_args()

    def get(path):
        return json.load(urllib.request.urlopen(f"http://{a.host}/api/{path}", timeout=30))

    def frames():
        return get("status")["frames_seen"]

    def snap(exposure):
        """One frame. The camera can ignore a request made just after a long exposure, so retry."""
        for attempt in range(4):
            before = frames()
            get("snap")
            deadline = time.time() + exposure * 2 + 20
            while time.time() < deadline:
                s = get("status")
                if s["frames_seen"] > before:
                    return s["last_frame"]
                time.sleep(0.2)
            print("  no frame, retrying", file=sys.stderr)
        raise SystemExit("camera stopped answering")

    get(f"open?camera={a.camera}")
    for _ in range(30):
        if get("status")["camera"]["state"] == "ready":
            break
        time.sleep(0.3)
    else:
        raise SystemExit("camera did not become ready: " + get("status")["camera"]["state"])

    session = get("record?on=1")["session"]
    print("session", session)
    try:
        for iso in a.iso:
            for exposure in sorted(a.exposure):
                get(f"settings?exposure_ms={exposure * 1000}&iso={iso}&focus={a.focus}")
                snap(exposure)  # first frame after a change of settings is thrown away below
                for i in range(a.count):
                    f = snap(exposure)
                    st = f.get("stats", {})
                    print(f"iso {f['iso']:5d}  {f['exposure_ns'] / 1e9:7.3f} s  frame {f['index']:4d}  "
                          f"mean {st.get('mean_raw', 0):7.2f}  max {st.get('max_raw')}")
    finally:
        time.sleep(1.5)
        get("record?on=0")
        s = get("status")["recording"]
        print("written", s["written"], "dropped", s["dropped"])
        get("close")
    print("pull with: adb pull /sdcard/Android/data/io.github.praveenchandrahas.pocketobservatory/files/sessions/" + session)

if __name__ == "__main__":
    main()
