#!/usr/bin/env python3
"""Snap each constellation figure vertex to its catalogue star (sky-legibility design, 4.2).

Each vertex in `source-data/constellations/iau.json` is `[ra, dec]`, or `[ra, dec, star_id]`
once snapped: the nearest star in `stars.csv` within 0.2 degrees. A vertex with no such star
stays two-element and must have an entry in `iau-snap-overrides.json` saying why, or naming the
star by hand (`star`) when the position is merely imprecise. Positions are never moved.

    python3 tools/snap_constellation_vertices.py          # rewrite iau.json
    python3 tools/snap_constellation_vertices.py --check  # CI: fail if stale or unexplained

Exit status 1 if any vertex is unsnapped and unexplained, an override is stale, or (with
--check) iau.json is not what the tool would write. Run from the stardroid-v2 module root.
"""

from __future__ import annotations

import csv
import json
import math
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DIR = ROOT / "source-data" / "constellations"
IAU = DIR / "iau.json"
OVERRIDES = DIR / "iau-snap-overrides.json"
STARS = ROOT / "source-data" / "stars.csv"
LOADER = (
    ROOT / "data/generator/src/main/kotlin/com/google/android/stardroid/data/generator"
    / "SourceDataLoader.kt"
)
MAX_SEP_DEG = 0.2


def sep_deg(ra1, dec1, ra2, dec2):
    a1, d1, a2, d2 = map(math.radians, (ra1, dec1, ra2, dec2))
    c = math.sin(d1) * math.sin(d2) + math.cos(d1) * math.cos(d2) * math.cos(a1 - a2)
    return math.degrees(math.acos(max(-1.0, min(1.0, c))))


def bundled_max_magnitude():
    """The pack keeps stars brighter than this; read from the loader so the two cannot drift."""
    m = re.search(r"BUNDLED_STAR_MAX_MAGNITUDE\s*=\s*([\d.]+)", LOADER.read_text())
    if not m:
        raise SystemExit(f"BUNDLED_STAR_MAX_MAGNITUDE not found in {LOADER}")
    return float(m.group(1))


def load_stars():
    cutoff = bundled_max_magnitude()
    with STARS.open(newline="") as f:
        return [
            (r["id"], float(r["ra_deg"]), float(r["dec_deg"]))
            for r in csv.DictReader(f)
            if float(r["magnitude"]) < cutoff
        ]


def load_overrides(path):
    """Overrides keyed by (id, stroke, vertex); a duplicate key is an error."""
    overrides = {}
    for o in json.loads(path.read_text())["vertices"]:
        key = (o["id"], o["stroke"], o["vertex"])
        if key in overrides:
            raise ValueError(f"duplicate override for {key}")
        overrides[key] = o
    return overrides


def nearest(stars, ra, dec):
    return min((sep_deg(ra, dec, sra, sdec), sid) for sid, sra, sdec in stars)


def main(argv):
    check = "--check" in argv
    stars = load_stars()
    star_ids = {s[0] for s in stars}
    data = json.loads(IAU.read_text())
    try:
        overrides = load_overrides(OVERRIDES)
    except ValueError as e:
        print(f"ERROR: {OVERRIDES.name}: {e}", file=sys.stderr)
        return 1
    used = set()
    errors = []
    snapped = 0
    unsnapped = 0

    for c in data["constellations"]:
        for si, stroke in enumerate(c["strokes"]):
            for vi, vertex in enumerate(stroke):
                ra, dec = vertex[0], vertex[1]
                key = (c["id"], si, vi)
                where = f"{c['id']} stroke {si} vertex {vi} ({ra}, {dec})"
                override = overrides.get(key)
                sep, sid = nearest(stars, ra, dec)
                if override and "star" in override:
                    used.add(key)
                    sid = override["star"]
                    if sid not in star_ids:
                        errors.append(f"{where}: override names unknown star {sid}")
                    elif sep <= MAX_SEP_DEG:
                        errors.append(f"{where}: stale override, {sid} already snaps")
                elif sep > MAX_SEP_DEG:
                    sid = None
                    if override:
                        used.add(key)
                    else:
                        errors.append(
                            f"{where}: no star within {MAX_SEP_DEG} deg "
                            f"(nearest pack star {sid_or(stars, ra, dec)}); fix it or add an override"
                        )
                elif override:
                    used.add(key)
                    errors.append(f"{where}: stale override, vertex now snaps to {sid}")
                stroke[vi] = [ra, dec, sid] if sid else [ra, dec]
                snapped += bool(sid)
                unsnapped += not sid

    for key in sorted(set(overrides) - used):
        errors.append(f"override for {key} matches no vertex")
    for key, o in overrides.items():
        if not o.get("reason"):
            errors.append(f"override for {key} has no reason")

    print(f"{snapped} vertices snapped, {unsnapped} with no star")
    if unsnapped:
        print("Unsnapped (no gating, design 4.2):")
        for (cid, si, vi), o in sorted(overrides.items()):
            if "star" not in o:
                print(f"  {cid} stroke {si} vertex {vi}: {o['reason']}")

    out = json.dumps(data, indent=1) + "\n"
    if check:
        if out != IAU.read_text():
            errors.append("iau.json is out of date; run tools/snap_constellation_vertices.py")
    elif not errors:
        IAU.write_text(out)

    for e in errors:
        print(f"ERROR: {e}", file=sys.stderr)
    return 1 if errors else 0


def sid_or(stars, ra, dec):
    sep, sid = nearest(stars, ra, dec)
    return f"{sid} at {sep:.2f} deg"


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
