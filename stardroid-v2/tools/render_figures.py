#!/usr/bin/env python3
"""Render constellation figures as small SVGs for docs/design/figure-audit.

Usage: render_figures.py BEFORE_IAU_JSON AFTER_IAU_JSON OUT_DIR
Writes OUT_DIR/<abbr>-before.svg and <abbr>-after.svg, one shared frame per
constellation so the two compare by eye. Stdlib only.
"""
import csv
import json
import math
import sys
import unicodedata
from pathlib import Path

SRC = Path(__file__).resolve().parent.parent / "source-data"
W = 400
MAG_LIMIT = 5.6


def fig_id(name):
    n = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode()
    return "constellation/" + n.lower().replace(" ", "_")


def load_figures(path):
    return {c["id"]: c["strokes"] for c in json.load(open(path))["constellations"]}


def project(ra, dec, ra0, dec0):
    """Stereographic about (ra0, dec0); x grows west so RA runs right to left."""
    r, d, r0, d0 = map(math.radians, (ra - ra0, dec, 0, dec0))
    k = 2 / (1 + math.sin(d0) * math.sin(d) + math.cos(d0) * math.cos(d) * math.cos(r))
    return (-k * math.cos(d) * math.sin(r),
            k * (math.cos(d0) * math.sin(d) - math.sin(d0) * math.cos(d) * math.cos(r)))


def centre(points):
    x = sum(math.cos(math.radians(p[0])) for p in points)
    y = sum(math.sin(math.radians(p[0])) for p in points)
    ra0 = math.degrees(math.atan2(y, x)) % 360
    decs = [p[1] for p in points]
    return ra0, (min(decs) + max(decs)) / 2


def render(name, strokes, frame, stars):
    (x0, y0, x1, y1), (ra0, dec0) = frame
    w, h = x1 - x0, y1 - y0
    s = W / w
    height = round(h * s)
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {height}" '
           f'width="{W}" height="{height}"><rect width="100%" height="100%" fill="#0b1020"/>']
    for ra, dec, mag in stars:
        x, y = project(ra, dec, ra0, dec0)
        px, py = (x - x0) * s, (y1 - y) * s
        if 0 <= px <= W and 0 <= py <= height:
            r = max(1.0, min(5.0, 3.8 - 0.55 * mag))
            out.append(f'<circle cx="{px:.0f}" cy="{py:.0f}" r="{r:.1f}" fill="#dfe6f5"/>')
    for st in strokes:
        pts = " ".join("%.0f,%.0f" % ((px - x0) * s, (y1 - py) * s)
                       for px, py in (project(v[0], v[1], ra0, dec0) for v in st))
        out.append(f'<polyline points="{pts}" fill="none" stroke="#4da3ff" stroke-width="1.6"/>')
    out.append(f'<text x="8" y="18" fill="#9fb0d0" font-family="sans-serif" font-size="14">'
               f'{name}</text></svg>')
    return "\n".join(out)


def main(before_path, after_path, out_dir):
    before, after = load_figures(before_path), load_figures(after_path)
    stars = []
    for r in csv.DictReader(open(SRC / "stars.csv")):
        if float(r["magnitude"]) < MAG_LIMIT:
            stars.append((float(r["ra_deg"]), float(r["dec_deg"]), float(r["magnitude"])))
    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    count = 0
    for row in csv.DictReader(open(SRC / "iau/abbreviations.csv")):
        ab, name = row["abbreviation"], row["name"]
        ids = ([fig_id("Serpens Caput"), fig_id("Serpens Cauda")] if ab == "Ser"
               else [fig_id(name)])
        b = [s for i in ids for s in before.get(i, [])]
        a = [s for i in ids for s in after.get(i, [])]
        allv = [v for s in b + a for v in s]
        if not allv:
            continue
        ra0, dec0 = centre(allv)
        xy = [project(v[0], v[1], ra0, dec0) for v in allv]
        xs, ys = [p[0] for p in xy], [p[1] for p in xy]
        padx = max(0.1 * (max(xs) - min(xs)), 0.03)
        pady = max(0.1 * (max(ys) - min(ys)), 0.03)
        x0, x1, y0, y1 = min(xs) - padx, max(xs) + padx, min(ys) - pady, max(ys) + pady
        # grow the short side so the aspect stays between 1:2 and 5:3
        w, h = x1 - x0, y1 - y0
        if h > w * 1.6:
            w2 = h / 1.6
            x0, x1 = (x0 + x1) / 2 - w2 / 2, (x0 + x1) / 2 + w2 / 2
        elif h < w * 0.5:
            h2 = w * 0.5
            y0, y1 = (y0 + y1) / 2 - h2 / 2, (y0 + y1) / 2 + h2 / 2
        frame = ((x0, y0, x1, y1), (ra0, dec0))
        for tag, strokes in (("before", b), ("after", a)):
            svg = render(f"{name} ({tag})", strokes, frame, stars)
            (out / f"{ab.lower()}-{tag}.svg").write_text(svg)
        count += 1
    print(f"wrote {count * 2} files to {out}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
