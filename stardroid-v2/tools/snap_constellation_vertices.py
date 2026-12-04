#!/usr/bin/env python3
"""Snap constellation figure vertices to catalogue stars, and check the figures are sound.

Each vertex in `source-data/constellations/iau.json` is `[ra, dec]`, or `[ra, dec, star_id]`
once snapped: the brightest pack star in `stars.csv` within 0.2 degrees (sky-legibility design, 4.2;
the brightest, so a double's faint companion never gates a line that ends on the bright star).
A vertex with no such star stays two-element and must have an entry in `iau-snap-overrides.json`
saying why, or naming the star by hand (`star`) when the position is merely imprecise.
Positions are never moved.

Beyond snapping, the tool fails on the defects the figure audit found
(docs/design/constellation-figure-audit.md):
  - a stroke that starts or ends exactly on the RA 0h/360 seam (a split line: merge it, the
    renderer's great-circle subdivision handles RA 359 to 1);
  - an edge between the same two stars drawn twice, or a zero-length edge;
  - a figure with no real shape (no edge between two distinct stars), unless it is listed under
    `no_figure` in the overrides with a reason;
  - a stroke whose stars (by Bayer/Flamsteed designation) mostly belong to another constellation.

    python3 tools/snap_constellation_vertices.py          # rewrite iau.json
    python3 tools/snap_constellation_vertices.py --check  # CI: fail if stale or unexplained

Exit status 1 if any check fails, an override is stale, or (with --check) iau.json is not what
the tool would write. Run from the stardroid-v2 module root.
"""

from __future__ import annotations

import collections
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
DESIGNATIONS = ROOT / "source-data" / "names" / "universal.csv"
MAX_SEP_DEG = 0.2

# IAU three-letter abbreviation -> constellation ids (Serpens is two objects here).
_ABBREVIATIONS = (
    "And andromeda|Ant antlia|Aps apus|Aqr aquarius|Aql aquila|Ara ara|Ari aries|Aur auriga|"
    "Boo bootes|Cae caelum|Cam camelopardalis|Cnc cancer|CVn canes_venatici|CMa canis_major|"
    "CMi canis_minor|Cap capricornus|Car carina|Cas cassiopeia|Cen centaurus|Cep cepheus|"
    "Cet cetus|Cha chamaeleon|Cir circinus|Col columba|Com coma_berenices|"
    "CrA corona_australis|CrB corona_borealis|Crv corvus|Crt crater|Cru crux|Cyg cygnus|"
    "Del delphinus|Dor dorado|Dra draco|Equ equuleus|Eri eridanus|For fornax|Gem gemini|"
    "Gru grus|Her hercules|Hor horologium|Hya hydra|Hyi hydrus|Ind indus|Lac lacerta|Leo leo|"
    "LMi leo_minor|Lep lepus|Lib libra|Lup lupus|Lyn lynx|Lyr lyra|Men mensa|"
    "Mic microscopium|Mon monoceros|Mus musca|Nor norma|Oct octans|Oph ophiuchus|Ori orion|"
    "Pav pavo|Peg pegasus|Per perseus|Phe phoenix|Pic pictor|Psc pisces|"
    "PsA piscis_austrinus|Pup puppis|Pyx pyxis|Ret reticulum|Sge sagitta|Sgr sagittarius|"
    "Sco scorpius|Scl sculptor|Sct scutum|Sex sextans|Tau taurus|Tel telescopium|"
    "Tri triangulum|TrA triangulum_australe|Tuc tucana|UMa ursa_major|UMi ursa_minor|"
    "Vel vela|Vir virgo|Vol volans|Vul vulpecula"
)
OWNERS = {pair.split()[0]: [pair.split()[1]] for pair in _ABBREVIATIONS.split("|")}
OWNERS["Ser"] = ["serpens_caput", "serpens_cauda"]
# "37 And" (Flamsteed) or "α And" / "ε2 Phe" (Bayer, abbreviated).
_DESIGNATION = re.compile(r"^(\d+|[Ͱ-Ͽ]\d?) ([A-Z][A-Za-z]{2})$")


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
    """Stars in the shipped pack: a vertex can only snap to a star the app has."""
    cutoff = bundled_max_magnitude()
    with STARS.open(newline="") as f:
        return [
            (r["id"], float(r["ra_deg"]), float(r["dec_deg"]), float(r["magnitude"]))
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


def load_star_constellations():
    """Star id -> IAU abbreviation, from Bayer/Flamsteed designations; stars without one abstain."""
    out = {}
    with DESIGNATIONS.open(newline="") as f:
        for r in csv.DictReader(f):
            m = _DESIGNATION.match(r["name"])
            if m and m.group(2) in OWNERS:
                out[r["object_id"]] = m.group(2)
    return out


def candidates(stars, ra, dec):
    """Stars within MAX_SEP_DEG of the point, brightest first."""
    found = [
        (mag, sep, sid)
        for sid, sra, sdec, mag in stars
        if (sep := sep_deg(ra, dec, sra, sdec)) <= MAX_SEP_DEG
    ]
    return sorted(found)


def nearest_desc(stars, ra, dec):
    sep, sid = min((sep_deg(ra, dec, sra, sdec), sid) for sid, sra, sdec, _ in stars)
    return f"{sid} at {sep:.2f} deg"


def snap(data, stars, overrides, errors):
    """Rewrites every vertex in place; returns (used override keys, snapped count)."""
    star_ids = {s[0] for s in stars}
    used = set()
    snapped = 0
    for c in data["constellations"]:
        for si, stroke in enumerate(c["strokes"]):
            for vi, vertex in enumerate(stroke):
                ra, dec = vertex[0], vertex[1]
                key = (c["id"], si, vi)
                where = f"{c['id']} stroke {si} vertex {vi} ({ra}, {dec})"
                override = overrides.get(key)
                found = candidates(stars, ra, dec)
                sid = found[0][2] if found else None
                if override:
                    used.add(key)
                if override and "star" in override:
                    if override["star"] not in star_ids:
                        errors.append(f"{where}: override names unknown star {override['star']}")
                    elif found:
                        errors.append(f"{where}: stale override, {sid} already snaps")
                    sid = override["star"]
                elif sid is None and not override:
                    errors.append(
                        f"{where}: no star within {MAX_SEP_DEG} deg "
                        f"(nearest pack star {nearest_desc(stars, ra, dec)}); fix it or add an override"
                    )
                elif sid is not None and override:
                    errors.append(f"{where}: stale override, vertex now snaps to {sid}")
                stroke[vi] = [ra, dec, sid] if sid else [ra, dec]
                snapped += sid is not None
    return used, snapped


def check_seam(data, errors):
    for c in data["constellations"]:
        for si, stroke in enumerate(c["strokes"]):
            for vi in sorted({0, len(stroke) - 1}):
                if stroke[vi][0] in (0.0, 360.0):
                    errors.append(
                        f"{c['id']} stroke {si} vertex {vi}: stroke ends on the RA 0h seam; "
                        "it looks split there, so merge it with the stroke on the other side"
                    )


def _vertex_key(v):
    return v[2] if len(v) > 2 else (v[0], v[1])


def check_edges(data, errors):
    for c in data["constellations"]:
        seen = {}
        for si, stroke in enumerate(c["strokes"]):
            for vi, (a, b) in enumerate(zip(stroke, stroke[1:])):
                where = f"{c['id']} stroke {si} vertex {vi}"
                ka, kb = _vertex_key(a), _vertex_key(b)
                if ka == kb:
                    errors.append(f"{where}: zero-length edge")
                    continue
                edge = frozenset((ka, kb))
                if edge in seen:
                    errors.append(f"{where}: edge {ka} - {kb} is also drawn at {seen[edge]}")
                seen.setdefault(edge, f"stroke {si} vertex {vi}")


def check_shapes(data, no_figure, errors):
    figures = {c["id"] for c in data["constellations"]}
    for cid in no_figure:
        if cid not in figures:
            errors.append(f"no_figure names unknown constellation {cid}")
    for c in data["constellations"]:
        has_shape = any(
            _vertex_key(a) != _vertex_key(b)
            for stroke in c["strokes"]
            for a, b in zip(stroke, stroke[1:])
        )
        if not has_shape and c["id"] not in no_figure:
            errors.append(f"{c['id']}: figure has no real shape (no edge between two stars)")
        elif has_shape and c["id"] in no_figure:
            errors.append(f"{c['id']}: stale no_figure entry, the figure now has a shape")


def check_owners(data, star_constellation, errors):
    for c in data["constellations"]:
        owner = c["id"].removeprefix("constellation/")
        for si, stroke in enumerate(c["strokes"]):
            votes = collections.Counter(
                star_constellation[v[2]] for v in stroke if len(v) > 2 and v[2] in star_constellation
            )
            if not votes:
                continue
            top = max(votes.values())
            leaders = [abbr for abbr, n in votes.items() if n == top]
            if not any(owner in OWNERS[abbr] for abbr in leaders):
                errors.append(
                    f"{c['id']} stroke {si}: its stars mostly belong to "
                    f"{', '.join(OWNERS[a][0] for a in leaders)}, not {owner}; "
                    "move the stroke to that constellation"
                )


def main(argv):
    check = "--check" in argv
    stars = load_stars()
    data = json.loads(IAU.read_text())
    raw = json.loads(OVERRIDES.read_text())
    try:
        overrides = load_overrides(OVERRIDES)
    except ValueError as e:
        print(f"ERROR: {OVERRIDES.name}: {e}", file=sys.stderr)
        return 1
    no_figure = {o["id"]: o for o in raw.get("no_figure", [])}
    errors = []

    used, snapped = snap(data, stars, overrides, errors)
    for key in sorted(set(overrides) - used):
        errors.append(f"override for {key} matches no vertex")
    for key, o in overrides.items():
        if not o.get("reason"):
            errors.append(f"override for {key} has no reason")
    for cid, o in no_figure.items():
        if not o.get("reason"):
            errors.append(f"no_figure entry for {cid} has no reason")

    check_seam(data, errors)
    check_edges(data, errors)
    check_shapes(data, no_figure, errors)
    check_owners(data, load_star_constellations(), errors)

    unsnapped = [k for k, o in sorted(overrides.items()) if "star" not in o]
    print(f"{snapped} vertices snapped, {len(unsnapped)} with no star")
    if unsnapped:
        print("Unsnapped (no gating, design 4.2):")
        for cid, si, vi in unsnapped:
            print(f"  {cid} stroke {si} vertex {vi}: {overrides[(cid, si, vi)]['reason']}")

    out = json.dumps(data, indent=1) + "\n"
    if check:
        if out != IAU.read_text():
            errors.append("iau.json is out of date; run tools/snap_constellation_vertices.py")
    elif not errors:
        IAU.write_text(out)

    for e in errors:
        print(f"ERROR: {e}", file=sys.stderr)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
