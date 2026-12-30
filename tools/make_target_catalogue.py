#!/usr/bin/env python3
"""Build the app's deep-sky target list from OpenNGC.

    python3 tools/make_target_catalogue.py NGC.csv addendum.csv > app/core/src/main/resources/targets.csv

Source: OpenNGC by Mattia Verga, https://github.com/mattiaverga/OpenNGC, CC-BY-SA-4.0.
The output is a derivative and carries the same licence (see app/core/src/main/resources/targets-LICENSE.md).

Kept: all 110 Messier objects (M102 taken as NGC 5866), plus named objects of magnitude 8 or
brighter that are not in Messier's list.
"""
import csv, sys

TYPES = {"OCl": "open cluster", "GCl": "globular cluster", "PN": "planetary nebula", "HII": "nebula", "Neb": "nebula",
         "EmN": "nebula", "RfN": "reflection nebula", "Cl+N": "cluster and nebula", "G": "galaxy", "GPair": "galaxy pair",
         "*Ass": "star cloud", "SNR": "supernova remnant", "**": "double star", "DrkN": "dark nebula", "*": "star", "GGroup": "galaxy group"}

def hms(s):
    h, m, x = (float(v) for v in s.split(":")); return 15 * (h + m / 60 + x / 3600)

def dms(s):
    sign = -1 if s.startswith("-") else 1
    d, m, x = (float(v) for v in s.lstrip("+-").split(":")); return sign * (d + m / 60 + x / 3600)

rows = []
for path in sys.argv[1:]:
    rows += list(csv.DictReader(open(path, encoding="utf-8"), delimiter=";"))

out = []
for r in rows:
    m = r["M"].strip()
    if r["Name"] == "NGC5866":
        m = "102"
    mag = r["V-Mag"] or r["B-Mag"]
    named_bright = (not m) and r["Common names"] and mag and float(mag) <= 8.0 and r["Type"] in TYPES
    if not (m or named_bright) or not r["RA"]:
        continue
    ident = f"M{int(m)}" if m else r["Name"].replace("NGC0", "NGC").replace("NGC0", "NGC").replace("IC0", "IC")
    common = r["Common names"].split(",")[0].strip()
    out.append((int(m) if m else 999, ident, common, TYPES.get(r["Type"], r["Type"]), hms(r["RA"]), dms(r["Dec"]),
                float(mag) if mag else 99.0, float(r["MajAx"]) if r["MajAx"] else 0.0, float(r["MinAx"]) if r["MinAx"] else 0.0,
                r["Name"]))

# One row per Messier number (OpenNGC lists a few twice, e.g. M40, M45 and M102 under other names).
seen = set(); uniq = []
for o in sorted(out):
    if o[1] in seen: continue
    seen.add(o[1]); uniq.append(o)

w = csv.writer(sys.stdout, lineterminator="\n")
w.writerow(["id", "name", "type", "ra_deg", "dec_deg", "mag", "major_arcmin", "minor_arcmin", "catalogue_name"])
for o in uniq:
    w.writerow([o[1], o[2], o[3], f"{o[4]:.5f}", f"{o[5]:.5f}", f"{o[6]:.2f}", f"{o[7]:.2f}", f"{o[8]:.2f}", o[9]])
print(f"{len(uniq)} targets", file=sys.stderr)
