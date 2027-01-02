#!/usr/bin/env python3
"""Mass and centre of mass of the pan-rotating group (est), and the belt lengths (calc).

Printed parts: solid volume from the CAD x PETG density 1.27 g/cm3 x FILL, where FILL
estimates 4 walls + 40 % infill for parts this chunky (est). Bought parts: listed masses (est).
The optic is balanced on the tilt axis, so the tilting group's mass acts on the tilt axis
line, at the optic's x position, at every altitude.
"""
import os, sys
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from check import openscad, read_stl, WORK

FILL = 0.65          # (est)
RHO = 1.27e-3        # g/mm3
TUBE_X = 76          # optic axis x, from the CAD (tube_x)
PM = (-25.6, -95.6, 26)    # pan motor centre (255 deg, r 99)
TM = (-54, 0, 99.5)  # tilt motor centre (x: web -x face - 20)
Z_A = 207.5


def props(tris):
    a, b, c = tris[:, 0], tris[:, 1], tris[:, 2]
    v = np.einsum("ij,ij->i", a, np.cross(b, c)) / 6
    cen = (a + b + c) / 4
    V = v.sum()
    return V, (cen * v[:, None]).sum(0) / V


def main():
    os.makedirs(WORK, exist_ok=True)
    items = []
    for p in ["turntable", "pan_motor_mount", "arm", "elec_tray", "drum", "saddle", "rail_jaw", "phone_strut"]:
        out = os.path.join(WORK, f"raw_{p}.stl")
        openscad(out, part=f"raw_{p}", alt=0)
        V, c = props(read_stl(out))
        items.append((p, V * RHO * FILL, c))
    printed = sum(m for _, m, _ in items)
    bought = [
        ("pan motor", 280, PM), ("tilt motor", 280, TM),
        ("electronics (ESP32, 2 drivers, buck)", 60, (-38, 52, 25)),
        ("608 bearings x4, M8 bolts, screws", 90, (-20, 0, 100)),
        ("optic + phone + coupler, design load", 2000, (TUBE_X, 0, Z_A)),
    ]
    allm = items + bought
    M = sum(m for _, m, _ in allm)
    C = sum(np.array(c) * m for _, m, c in allm) / M
    for n, m, c in allm:
        print(f"  {n:38s} {m:7.0f} g   at ({c[0]:6.1f}, {c[1]:6.1f}, {c[2]:6.1f})")
    print(f"printed parts on the head (est): {printed:.0f} g")
    print(f"rotating group with a 2 kg load: {M/1000:.2f} kg, centre of mass at r = {np.hypot(C[0], C[1]):.0f} mm "
          f"from the pan axis (ball circle r = 60), height {C[2]:.0f} mm")
    # with the Cason (about 0.75 kg with phone and clip)
    m2 = M - 2000 + 750
    C2 = (C * M - np.array([TUBE_X, 0, Z_A]) * 2000 + np.array([56.5, 0, Z_A]) * 750) / m2
    print(f"with the Cason (0.75 kg): centre of mass at r = {np.hypot(C2[0], C2[1]):.0f} mm")

    # belt lengths (calc): pitch radius of the belt on a 80.5 mm drum ~ 81.5 mm
    Rp, rp = 81.5, 16 * 2 / (2 * np.pi)
    c = 108.0
    straight = np.sqrt(c ** 2 - (Rp - rp) ** 2)
    wrap_pin = 180 - 2 * np.degrees(np.arcsin((Rp - rp) / c))   # pinion inside the loop, external tangents
    wrap_drum = 180                                               # 90 deg each side at mid travel
    tilt = np.radians(wrap_drum) * Rp + 2 * straight + np.radians(wrap_pin) * rp + 2 * 25
    pan = 2 * np.pi * Rp + 60 + 2 * 25
    print(f"belt (calc, with 25 mm tails at each clamp): tilt about {tilt:.0f} mm, pan about {pan:.0f} mm, "
          f"total about {(tilt + pan)/1000:.2f} m")


if __name__ == "__main__":
    main()
