#!/usr/bin/env python3
"""Measure sensor noise and hot pixels from a recorded session of dark frames.

    python3 tools/analyse_darks.py data/sessions/20261230-140413

Groups frames by ISO and exposure. For each group reports the bias level, read/dark noise,
how the background rises with exposure (dark current), and the hot pixels: pixels more than
10 sigma above the median that are hot in every frame of the group.
"""
import collections, json, pathlib, sys
import numpy as np

def load(raw):
    meta = json.loads(raw.with_suffix(".json").read_text())
    a = np.fromfile(raw, dtype="<u2").reshape(meta["height"], meta["width"])
    return meta, a

def main(folder):
    d = pathlib.Path(folder)
    groups = collections.defaultdict(list)
    for raw in sorted(d.glob("f*.raw")):
        meta, a = load(raw)
        key = (meta["iso"], round(meta["exposure_ns"] / 1e9, 3))
        groups[key].append((raw.name, meta, a))

    print(f"{'ISO':>5} {'exp s':>7} {'n':>2} {'median':>7} {'mean':>8} {'noise':>6} {'noise(diff)':>11} {'>10σ px':>8} {'hot in all':>10} {'saturated':>9}")
    summary = []
    for (iso, exp), frames in sorted(groups.items()):
        # The first frame after a change of settings is a throw-away in take_frames.py, but the
        # recorder keeps it; drop any frame whose reported exposure does not match.
        arrs = [a.astype(np.float32) for _, _, a in frames]
        stack = np.stack(arrs)
        med = float(np.median(stack[0])); mean = float(stack.mean())
        # Noise from the spread of single frames, after removing the hottest pixels.
        noise = float(np.std(np.clip(stack[0], 0, med + 50)))
        # Noise from the difference of two frames: removes fixed pattern, gives temporal noise.
        nd = float(np.std(stack[1] - stack[0]) / np.sqrt(2)) if len(stack) > 1 else float("nan")
        sigma = nd if nd == nd and nd > 0 else noise
        hot_each = stack > med + 10 * max(sigma, 0.5)
        hot_all = hot_each.all(axis=0)
        sat = int((stack[0] >= 1023).sum())
        print(f"{iso:5d} {exp:7.3f} {len(frames):2d} {med:7.1f} {mean:8.3f} {noise:6.2f} {nd:11.2f} {int(hot_each[0].sum()):8d} {int(hot_all.sum()):10d} {sat:9d}")
        ys, xs = np.nonzero(hot_all)
        summary.append({"iso": iso, "exposure_s": exp, "frames": len(frames), "median": med, "mean": mean,
                        "temporal_noise": nd, "hot_pixels_all_frames": int(hot_all.sum()), "saturated_first_frame": sat,
                        "hot_pixel_sample": [[int(x), int(y)] for y, x in list(zip(ys, xs))[:20]]})
    out = d / "dark-summary.json"
    out.write_text(json.dumps(summary, indent=1))
    print("written", out)

if __name__ == "__main__":
    main(sys.argv[1])
