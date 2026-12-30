#!/usr/bin/env python3
"""Make reference positions with astropy, for checking the app's own sky maths (core/ tests).

Run with the project's virtual environment:
    .venv/bin/python tools/make_sky_reference.py > app/core/src/test/resources/sky_reference.json

UT1 is set equal to UTC and polar motion to zero, as the app assumes, so the comparison
tests the maths and not the Earth-orientation data.
"""
import json, warnings
import numpy as np
import astropy.units as u
from astropy.coordinates import AltAz, EarthLocation, SkyCoord, get_body, solar_system_ephemeris
from astropy.time import Time
from astropy.utils import iers

warnings.simplefilter("ignore")
iers.conf.auto_download = False
iers.conf.iers_degraded_accuracy = "ignore"

SITES = {
    "hyderabad": (17.385, 78.4867, 540.0),
    "amrabad": (16.37, 78.83, 600.0),
    "southern": (-33.9, 18.4, 10.0),   # far from home, to catch sign errors
}
TIMES = ["2026-12-30T15:00:00", "2027-01-07T18:30:00", "2027-02-06T21:00:00", "2027-03-08T23:30:00", "2030-06-15T12:00:00", "2026-12-30T08:00:00"]
STARS = {  # ICRS, degrees (Hipparcos positions, proper motion ignored)
    "Sirius": (101.287155, -16.716116), "Betelgeuse": (88.792939, 7.407064), "Polaris": (37.954561, 89.264109),
    "Vega": (279.234735, 38.783689), "Canopus": (95.987958, -52.695661), "Rigel": (78.634467, -8.201638),
}
BODIES = ["sun", "moon", "mercury", "venus", "mars", "jupiter", "saturn", "uranus", "neptune"]

out = {"note": "astropy " + __import__("astropy").__version__ + ", builtin ephemeris, UT1=UTC, no polar motion", "cases": []}
with solar_system_ephemeris.set("builtin"):
    for ts in TIMES:
        t = Time(ts, scale="utc")
        t.delta_ut1_utc = 0.0
        unix_ms = int(round((t.unix) * 1000))
        geo = {}
        for b in BODIES:
            c = get_body(b, t).gcrs
            # Geocentric astrometric direction in the fixed frame, and distance.
            g = get_body(b, t, location=None)
            geo[b] = {"ra": float(c.ra.deg), "dec": float(c.dec.deg), "dist_km": float(c.distance.to(u.km).value)}
        for name, (lat, lon, h) in SITES.items():
            loc = EarthLocation(lat=lat * u.deg, lon=lon * u.deg, height=h * u.m)
            frame0 = AltAz(obstime=t, location=loc, pressure=0 * u.hPa)
            frameR = AltAz(obstime=t, location=loc, pressure=1010 * u.hPa, temperature=10 * u.deg_C, relative_humidity=0.0, obswl=0.55 * u.micron)
            case = {"time": ts, "unix_ms": unix_ms, "site": name, "lat": lat, "lon": lon, "height": h, "stars": {}, "bodies": {}}
            for s, (ra, dec) in STARS.items():
                sc = SkyCoord(ra=ra * u.deg, dec=dec * u.deg, frame="icrs")
                a0 = sc.transform_to(frame0); aR = sc.transform_to(frameR)
                case["stars"][s] = {"ra": ra, "dec": dec, "alt": float(a0.alt.deg), "az": float(a0.az.deg), "alt_refr": float(aR.alt.deg)}
            for b in BODIES:
                c = get_body(b, t, location=loc)
                a0 = c.transform_to(frame0)
                case["bodies"][b] = {"alt": float(a0.alt.deg), "az": float(a0.az.deg)}
            out["cases"].append(case)
        out.setdefault("geocentric", {})[ts] = {"unix_ms": unix_ms, **geo}
print(json.dumps(out, indent=1))
