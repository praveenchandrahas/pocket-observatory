#!/usr/bin/env python3
"""Solid and clearance checks for the Stage B head. Needs only numpy and OpenSCAD.

    python3 check.py            export the STLs, check every part, run the sweep
    python3 check.py --sweep    sweep only (reuses the exported check groups)

Part checks: closed (every edge shared by exactly two faces, in opposite directions),
one body, no sliver edges under 0.05 mm (print services' mesh checkers call these gaps),
lowest point on z = 0, volume.
Clearance: the tilting group (drum, saddle, jaw, strut, optic and phone stand-ins) against
the pan-rotating group (turntable, arm, motors, screw heads, electronics) and against the
fixed group (base, tripod plate), for altitudes -5..95 and several pan angles; and the
rotating group against the fixed group. Distances are point-to-triangle from points sampled
on one surface (about 0.6 mm apart) to the other surface, in both directions, so a reported
gap can be high by up to about 0.3 mm. Stage A used trimesh; this is a different method.
"""
import os, re, subprocess, sys, struct
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
SCAD = os.path.join(HERE, "pocket_head.scad")
STL = os.path.join(HERE, "stl")
WORK = os.environ.get("CHECK_WORK", os.path.join(HERE, ".check"))
OPENSCAD = os.environ.get("OPENSCAD", "openscad")

PARTS = {   # part: quantity
    "base": 1, "tripod_plate": 1, "turntable": 1, "pan_motor_mount": 1, "arm": 1,
    "drum": 1, "saddle": 1, "rail_jaw": 1, "phone_strut": 1, "elec_tray": 1,
    "tilt_spacer": 1, "pan_spacer": 1, "coupon": 1,
}
ALTS = [-5, 10, 25, 40, 55, 66, 70, 80, 85, 90, 95]
PANS = list(range(0, 360, 30))
CASES = [("tube", "landscape"), ("tube", "portrait"), ("cason", "landscape"), ("cason", "portrait")]
NEED_GAP = 1.0


def openscad(out, **defs):
    args = [OPENSCAD, "-o", out]
    for k, v in defs.items():
        args += ["-D", f'{k}="{v}"' if isinstance(v, str) else f"{k}={v}"]
    r = subprocess.run(args + [SCAD], capture_output=True, text=True)
    if r.returncode != 0 or not os.path.exists(out):
        sys.exit(f"openscad failed for {defs}:\n{r.stderr}")
    bad = [l for l in r.stderr.splitlines() if "WARNING" in l or "ERROR" in l]
    if bad:
        print("  openscad:", *bad, sep="\n    ")


def read_stl(path):
    with open(path, "rb") as f:
        data = f.read()
    if data[:5] == b"solid" and b"facet" in data[:300]:
        v = np.array(re.findall(rb"vertex\s+(\S+)\s+(\S+)\s+(\S+)", data), dtype=float)
        return v.reshape(-1, 3, 3)
    n = struct.unpack("<I", data[80:84])[0]
    rec = np.frombuffer(data[84:84 + 50 * n], dtype=np.dtype([("n", "<3f4"), ("v", "<9f4"), ("a", "<u2")]))
    return rec["v"].reshape(-1, 3, 3).astype(float)


def write_binary_stl(path, tris):
    tris = tris.astype(np.float32)
    nrm = np.cross(tris[:, 1] - tris[:, 0], tris[:, 2] - tris[:, 0])
    nrm /= np.maximum(np.linalg.norm(nrm, axis=1, keepdims=True), 1e-12)
    rec = np.zeros(len(tris), dtype=np.dtype([("n", "<3f4"), ("v", "<9f4"), ("a", "<u2")]))
    rec["n"] = nrm
    rec["v"] = tris.reshape(-1, 9)
    with open(path, "wb") as f:
        f.write(b"Pocket Observatory Stage B".ljust(80, b" "))
        f.write(struct.pack("<I", len(tris)))
        f.write(rec.tobytes())


def solid_report(tris):
    flat = np.round(tris.reshape(-1, 3), 4)
    uniq, idx = np.unique(flat, axis=0, return_inverse=True)
    f = idx.reshape(-1, 3)
    # closed and consistently oriented: each directed edge once, and its reverse once
    e = np.concatenate([f[:, [0, 1]], f[:, [1, 2]], f[:, [2, 0]]])
    key = e[:, 0].astype(np.int64) * len(uniq) + e[:, 1]
    rkey = e[:, 1].astype(np.int64) * len(uniq) + e[:, 0]
    ks, counts = np.unique(key, return_counts=True)
    closed = bool(np.all(counts == 1) and np.all(np.isin(rkey, ks)))
    # bodies: union-find over vertices joined by faces
    parent = np.arange(len(uniq))
    def find(a):
        while parent[a] != a:
            parent[a] = parent[parent[a]]
            a = parent[a]
        return a
    for a, b in np.concatenate([f[:, [0, 1]], f[:, [1, 2]]]):
        ra, rb = find(a), find(b)
        if ra != rb:
            parent[ra] = rb
    bodies = len({find(a) for a in np.unique(f)})
    vol = float(np.einsum("ij,ij->i", tris[:, 0], np.cross(tris[:, 1], tris[:, 2])).sum() / 6)
    lo, hi = tris.reshape(-1, 3).min(0), tris.reshape(-1, 3).max(0)
    # sliver edges: a print service that welds vertices within a tolerance reports these as gaps
    L = np.linalg.norm(np.stack([tris[:, 1] - tris[:, 0], tris[:, 2] - tris[:, 1], tris[:, 0] - tris[:, 2]], 1), axis=2)
    slivers = int((L < 0.05).sum())
    return closed, bodies, vol, lo, hi, slivers


# ---------- distances ----------
def sample(tris, spacing=0.6, seed=1):
    rng = np.random.default_rng(seed)
    a, b, c = tris[:, 0], tris[:, 1], tris[:, 2]
    area = 0.5 * np.linalg.norm(np.cross(b - a, c - a), axis=1)
    n = np.maximum(1, np.ceil(area / spacing ** 2)).astype(int)
    rep = np.repeat(np.arange(len(tris)), n)
    u, v = rng.random(len(rep)), rng.random(len(rep))
    flip = u + v > 1
    u[flip], v[flip] = 1 - u[flip], 1 - v[flip]
    pts = a[rep] + u[:, None] * (b - a)[rep] + v[:, None] * (c - a)[rep]
    mids = np.concatenate([(a + b) / 2, (b + c) / 2, (c + a) / 2])
    return np.concatenate([pts, tris.reshape(-1, 3), mids])


def point_tri_dist(p, a, b, c):
    """Distance from points p[i] to triangles (a[i], b[i], c[i]); Ericson's closest point."""
    ab, ac, ap = b - a, c - a, p - a
    d1, d2 = (ab * ap).sum(1), (ac * ap).sum(1)
    bp = p - b
    d3, d4 = (ab * bp).sum(1), (ac * bp).sum(1)
    cp = p - c
    d5, d6 = (ab * cp).sum(1), (ac * cp).sum(1)
    va = d3 * d6 - d5 * d4
    vb = d5 * d2 - d1 * d6
    vc = d1 * d4 - d3 * d2
    denom = va + vb + vc
    denom = np.where(np.abs(denom) < 1e-18, 1e-18, denom)
    v = vb / denom
    w = vc / denom
    q = a + ab * v[:, None] + ac * w[:, None]                       # inside the face
    def pick(mask, val):
        q[mask] = val[mask]
    with np.errstate(divide="ignore", invalid="ignore"):
        m = (va <= 0) & (d4 - d3 >= 0) & (d5 - d6 >= 0)              # edge bc
        t = (d4 - d3) / ((d4 - d3) + (d5 - d6)); pick(m, b + (c - b) * t[:, None])
        m = (vb <= 0) & (d2 >= 0) & (d6 <= 0)                         # edge ac
        t = d2 / (d2 - d6); pick(m, a + ac * t[:, None])
        m = (vc <= 0) & (d1 >= 0) & (d3 <= 0)                         # edge ab
        t = d1 / (d1 - d3); pick(m, a + ab * t[:, None])
    pick((d6 >= 0) & (d5 <= d6), c)
    pick((d3 >= 0) & (d4 <= d3), b)
    pick((d1 <= 0) & (d2 <= 0), a)
    return np.linalg.norm(p - q, axis=1)


def min_dist(pts, tris, cut=3.0):
    """Smallest distance from any point to any triangle, if below `cut`; else cut."""
    tlo, thi = tris.min(1) - cut, tris.max(1) + cut
    keep = np.all((pts >= tlo.min(0)) & (pts <= thi.max(0)), axis=1)
    pts = pts[keep]
    # coarse voxel map of the surface (dilated by one cell), so far-away points drop out
    vs = 6.0
    key = lambda c: ((c[:, 0] + 100000) * 200000 + (c[:, 1] + 100000)) * 200000 + c[:, 2] + 100000
    base = np.unique(np.floor(sample(tris, spacing=2.0) / vs).astype(np.int64), axis=0)
    off = np.array([[i, j, k] for i in (-1, 0, 1) for j in (-1, 0, 1) for k in (-1, 0, 1)])
    keys = np.unique(key((base[:, None, :] + off[None]).reshape(-1, 3)))
    pc = np.floor(pts / vs).astype(np.int64)
    pk = key(pc)
    pts = pts[np.isin(pk, keys)]
    cell = np.floor(pts / 8).astype(np.int64)
    pts = pts[np.lexsort((cell[:, 2], cell[:, 1], cell[:, 0]))]      # neighbours end up in the same chunk
    best, where = cut, None
    for i in range(0, len(pts), 400):
        p = pts[i:i + 400]
        near = np.all((thi >= p.min(0)) & (tlo <= p.max(0)), axis=1)
        if not near.any():
            continue
        lo_, hi_ = tlo[near], thi[near]
        m = np.all((p[:, None, :] >= lo_[None]) & (p[:, None, :] <= hi_[None]), axis=2)
        pi, ti = np.nonzero(m)
        ti = np.nonzero(near)[0][ti]
        if len(pi) == 0:
            continue
        d = point_tri_dist(p[pi], tris[ti, 0], tris[ti, 1], tris[ti, 2])
        k = int(np.argmin(d))
        if d[k] < best:
            best, where = float(d[k]), p[pi[k]]
    return best, where


def gap(A, B, sa, sb):
    d1, w1 = min_dist(sa, B)
    d2, w2 = min_dist(sb, A)
    return (d1, w1) if d1 <= d2 else (d2, w2)


def rot_z(tris_or_pts, deg):
    t = np.radians(deg)
    R = np.array([[np.cos(t), -np.sin(t), 0], [np.sin(t), np.cos(t), 0], [0, 0, 1]])
    return tris_or_pts @ R.T


def z_axis():
    """Tilt axis height, read from the .scad (z_T + H)."""
    src = open(SCAD).read()
    g = lambda n: float(re.search(rf"^{n}\s*=\s*([-\d.]+);", src, re.M).group(1))
    return g("ball_gap") + g("tt_t") + g("H")


def rot_x(a, deg):
    """Tilt by `deg` about the tilt axis (the x axis at height z_A)."""
    t = np.radians(deg)
    R = np.array([[1, 0, 0], [0, np.cos(t), -np.sin(t)], [0, np.sin(t), np.cos(t)]])
    off = np.array([0, 0, z_axis()])
    return (a - off) @ R.T + off


def parts_check():
    os.makedirs(STL, exist_ok=True)
    ok = True
    rows = []
    for p, q in PARTS.items():
        tmp = os.path.join(WORK, p + ".ascii.stl")
        openscad(tmp, part=p)
        tris = read_stl(tmp)
        write_binary_stl(os.path.join(STL, p + ".stl"), tris)
        closed, bodies, vol, lo, hi, slivers = solid_report(tris)
        good = closed and bodies == 1 and abs(lo[2]) < 1e-3 and vol > 0 and slivers == 0
        ok &= good
        size = hi - lo
        rows.append((p, q, closed, bodies, lo[2], vol / 1000, size, os.path.getsize(os.path.join(STL, p + ".stl"))))
        print(f"  {p:16s} x{q}  closed={closed} bodies={bodies} slivers={slivers} zmin={lo[2]:+.3f} "
              f"vol={vol/1000:7.1f} cm3  size={size[0]:.0f}x{size[1]:.0f}x{size[2]:.0f} mm  "
              f"{os.path.getsize(os.path.join(STL, p + '.stl'))//1024} KiB  {'ok' if good else 'FAIL'}")
    return ok, rows


def sweep():
    print("Clearance sweep (need >= %.1f mm)" % NEED_GAP)
    fx = os.path.join(WORK, "fixed.stl"); openscad(fx, part="check_fixed")
    rt = os.path.join(WORK, "rot.stl"); openscad(rt, part="check_rot")
    F, R = read_stl(fx), read_stl(rt)
    sF, sR = sample(F), sample(R)
    worst = []
    # rotating group against the fixed group, at several pan angles
    g = min((gap(F, rot_z(R, a), sF, rot_z(sR, a))[0], a) for a in PANS)
    print(f"  rotating vs fixed: smallest gap {g[0]:.2f} mm (pan {g[1]} deg)")
    worst.append(("rotating vs fixed", g[0]))
    for optic, pose in CASES:
        lines = []
        case_min = (99, None)
        tp = os.path.join(WORK, f"tilt_{optic}_{pose}.stl")
        openscad(tp, part="check_tilt", alt=0, optic=optic, phone_pose=pose)
        T0 = read_stl(tp); sT0 = sample(T0)
        for alt in ALTS:
            T, sT = rot_x(T0, alt), rot_x(sT0, alt)
            d_r, w_r = gap(R, T, sR, sT)
            d_f = min(gap(F, rot_z(T, a), sF, rot_z(sT, a))[0] for a in PANS)
            d = min(d_r, d_f)
            if d < case_min[0]:
                case_min = (d, alt)
            flag = "" if d >= NEED_GAP else "  <-- too close"
            where = f" near ({w_r[0]:.0f}, {w_r[1]:.0f}, {w_r[2]:.0f})" if (w_r is not None and d_r < NEED_GAP) else ""
            lines.append(f"    alt {alt:+3d}: vs rotating {d_r:5.2f}  vs fixed {d_f:5.2f}{flag}{where}")
        print(f"  {optic} + phone {pose}: smallest gap {case_min[0]:.2f} mm at alt {case_min[1]}")
        print("\n".join(lines))
        worst.append((f"{optic}/{pose}", case_min[0]))
    return worst


if __name__ == "__main__":
    os.makedirs(WORK, exist_ok=True)
    ok = True
    if "--sweep" not in sys.argv:
        print("Parts")
        ok, _ = parts_check()
    worst = sweep()
    fails = [w for w in worst if w[1] < NEED_GAP]
    print("\nRESULT:", "parts ok" if ok else "PART CHECK FAILED", "/",
          "all clearances >= %.1f mm" % NEED_GAP if not fails else "too close: " + ", ".join(f"{n} {d:.2f}" for n, d in fails))
    sys.exit(0 if ok and not fails else 1)
