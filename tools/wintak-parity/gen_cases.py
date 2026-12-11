#!/usr/bin/env python3
"""Writes cases.tsv: the nights both cores are run on.

Columns: id lat lon date zone standard mission window start end tolerance sky nightsky sample terrain
  zone      point | zulu | nautical | fixed:<minutes>
  standard  usaf | usn | army | lux:<lux>:<pct>:<alt> | moon:<lux>:<pct>:<alt>
  terrain   flat | ground:<name> (see Grounds in the dumpers) | skyline:<deg>
"""
import sys

SITES = [
    ("DC", 38.8895, -77.0353),
    ("Iran", 28.0, 55.5),
    ("Sydney", -33.8688, 151.2093),
    ("Longyearbyen", 78.2232, 15.6267),
    ("Ushuaia", -54.8019, -68.3030),
    ("Pacific", 10.0, -150.0),
    ("Kabul", 34.5553, 69.2075),
    ("Delhi", 28.6139, 77.2090),
    ("Kathmandu", 27.7172, 85.3240),
    ("StJohns", 47.5615, -52.7126),
    ("Phoenix", 33.4484, -112.0740),
    ("Quito", -0.1807, -78.4678),
    ("London", 51.5074, -0.1278),
]
S = {n: (la, lo) for n, la, lo in SITES}
# US fall back, ordinary, polar night, US spring forward, midnight sun
DATES = ["2026-10-31", "2026-11-16", "2026-12-21", "2027-03-13", "2027-06-21"]

DEFAULT = dict(zone="point", standard="usaf", mission="NVG", window="NAUTICAL_DARK",
               start=1320, end=240, tolerance="0.1", sky="CLEAR", nightsky=0, sample=5,
               terrain="flat")

VARIANTS = [
    ("defaults", {}),
    ("usn", dict(standard="usn")),
    ("army", dict(standard="army")),
    ("custom-lux", dict(standard="lux:0.005:20:30")),
    ("custom-moon", dict(standard="moon:0.0022:40:20")),
    ("conceal", dict(mission="CONCEAL")),
    ("sunset-sunrise", dict(window="SUNSET_SUNRISE")),
    ("custom-2200-0400", dict(window="CUSTOM", start=1320, end=240)),
    ("custom-0100-0300", dict(window="CUSTOM", start=60, end=180)),
    ("tolerance-0", dict(tolerance="0")),
    ("tolerance-0.3", dict(tolerance="0.3")),
    ("thin-clouds", dict(sky="THIN_CLOUDS")),
    ("dark-stratus", dict(sky="DARK_STRATUS")),
    ("night-sky", dict(nightsky=1)),
    ("sample-1min", dict(sample=1)),
]
VARIANT_NIGHTS = [("DC", "2026-11-16"), ("Sydney", "2027-03-13"), ("Kabul", "2026-12-21"),
                  ("London", "2027-06-21"), ("Quito", "2026-10-31"), ("Iran", "2027-03-13")]

ZONES = [("zulu", "zulu"), ("nautical", "nautical"), ("fixed+0545", "fixed:345"),
         ("fixed-0330", "fixed:-210")]
ZONE_NIGHTS = [("DC", "2026-11-16", dict(window="CUSTOM", start=1320, end=240)),
               ("Kathmandu", "2026-11-16", {}),
               ("StJohns", "2027-03-13", dict(window="CUSTOM", start=0, end=360))]

TERRAIN_POINT = (38.89, -77.04)
GROUNDS = ["flat100", "ridge-east-900", "ridge-west-600", "valley", "partial-east", "nodata"]
TERRAIN_NIGHTS = ["2026-11-19", "2026-11-24", "2026-11-28"]

DST_NIGHTS = [("DC", "2026-10-31"), ("DC", "2027-03-13"), ("London", "2027-03-27"),
              ("Sydney", "2027-04-03"), ("Sydney", "2026-10-03")]
DST_WINDOWS = [("2200-0400", 1320, 240), ("0000-0600", 0, 360), ("0130-0230", 90, 150),
               ("0230-0330", 150, 210)]

COLS = ["id", "lat", "lon", "date", "zone", "standard", "mission", "window", "start", "end",
        "tolerance", "sky", "nightsky", "sample", "terrain"]


def row(cid, lat, lon, date, **over):
    c = dict(DEFAULT)
    c.update(over)
    return [cid, repr(lat), repr(lon), date] + [str(c[k]) for k in COLS[4:]]


rows = []
for name, la, lo in SITES:
    for d in DATES:
        rows.append(row("base/%s/%s" % (name, d), la, lo, d))
for vname, over in VARIANTS:
    for site, d in VARIANT_NIGHTS:
        la, lo = S[site]
        rows.append(row("settings/%s/%s/%s" % (vname, site, d), la, lo, d, **over))
for zname, z in ZONES:
    for site, d, over in ZONE_NIGHTS:
        la, lo = S[site]
        rows.append(row("zone/%s/%s/%s" % (zname, site, d), la, lo, d, zone=z, **over))
for g in GROUNDS:
    for d in TERRAIN_NIGHTS:
        rows.append(row("terrain/%s/%s" % (g, d), TERRAIN_POINT[0], TERRAIN_POINT[1], d,
                        terrain="ground:" + g))
for d in TERRAIN_NIGHTS:
    rows.append(row("terrain/skyline-8deg/%s" % d, TERRAIN_POINT[0], TERRAIN_POINT[1], d,
                    terrain="skyline:8"))
    rows.append(row("terrain/ridge-east-900-army/%s" % d, TERRAIN_POINT[0], TERRAIN_POINT[1],
                    d, terrain="ground:ridge-east-900", standard="army"))
for site, d in DST_NIGHTS:
    la, lo = S[site]
    rows.append(row("dst/default/%s/%s" % (site, d), la, lo, d))
    for wname, a, b in DST_WINDOWS:
        rows.append(row("dst/custom-%s/%s/%s" % (wname, site, d), la, lo, d,
                        window="CUSTOM", start=a, end=b))

out = open(sys.argv[1], "w") if len(sys.argv) > 1 else sys.stdout
out.write("\t".join(COLS) + "\n")
for r in rows:
    out.write("\t".join(r) + "\n")
sys.stderr.write("%d cases\n" % len(rows))
