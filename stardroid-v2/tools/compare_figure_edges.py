#!/usr/bin/env python3
"""Three-way edge comparison: ours (master), IAU (PDF edges), Stellarium western (dev tool).

Usage: compare_figure_edges.py OURS_IAU_JSON IAU_EDGES_JSON STELLARIUM_INDEX_JSON HYG_CSV OUT.json

Stellarium's lines and the HYG catalogue are read from the paths given and are
never copied into the repo; OUT holds only derived per-constellation results.
Edges are star-id pairs; only stars brighter than the pack cutoff (V < 5.6) count.
"""
import collections
import csv
import json
import math
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "source-data"
CUTOFF = 5.6
MATCH_DEG = 0.1


def sep(a, b):
    dra = (a[0] - b[0] + 180) % 360 - 180
    return math.hypot(dra * math.cos(math.radians((a[1] + b[1]) / 2)), a[1] - b[1])


def load_stars():
    return {r["id"]: (float(r["ra_deg"]), float(r["dec_deg"]), float(r["magnitude"]))
            for r in csv.DictReader(open(ROOT / "stars.csv"))}


def canon_map(stars):
    """Merge visual doubles (under 0.08 deg) so a pick of either component compares equal."""
    ids = [s for s, v in stars.items() if v[2] < CUTOFF + 1]
    parent = {s: s for s in ids}

    def find(x):
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    cells = collections.defaultdict(list)
    for s in ids:
        cells[(int(stars[s][0] * 4), int(stars[s][1] * 4))].append(s)
    for s in ids:
        cx, cy = int(stars[s][0] * 4), int(stars[s][1] * 4)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for t in cells.get((cx + dx, cy + dy), ()):
                    if t != s and sep(stars[s][:2], stars[t][:2]) < 0.08:
                        parent[find(s)] = find(t)
    groups = collections.defaultdict(list)
    for s in ids:
        groups[find(s)].append(s)
    out = {}
    for g in groups.values():
        rep = min(g, key=lambda s: stars[s][2])
        for s in g:
            out[s] = rep
    return out


def designations():
    des = collections.defaultdict(list)
    for r in csv.DictReader(open(ROOT / "names" / "universal.csv")):
        m = re.fullmatch(r"(?:\d+|[Ͱ-Ͽ]\d?) ([A-Z][A-Za-z]{2})", r["name"])
        if m and r["object_id"].startswith("star/"):
            des[r["object_id"]].append(m.group(1).lower())
    return des


def edges_of_figures(path, canon):
    out = {}
    for c in json.load(open(path))["constellations"]:
        for st in c["strokes"]:
            for p, q in zip(st, st[1:]):
                if len(p) > 2 and len(q) > 2 and p[2] != q[2]:
                    a, b = canon.get(p[2], p[2]), canon.get(q[2], q[2])
                    if a != b:
                        out[frozenset((a, b))] = c["id"].split("/")[1]
    return out


def main(ours_p, iau_p, stel_p, hyg_p, out_p):
    stars = load_stars()
    canon = canon_map(stars)
    des = designations()
    abbr = {r["abbreviation"].lower(): r["name"] for r in csv.DictReader(open(ROOT / "iau/abbreviations.csv"))}
    cid = lambda ab: re.sub(r"[^a-z]+", "_", __import__("unicodedata").normalize("NFKD", abbr[ab]).encode("ascii", "ignore").decode().lower())
    pack = {s: v for s, v in stars.items() if v[2] < CUTOFF}

    def ok(e):
        return all(stars[s][2] < CUTOFF for s in e)

    ours = {e: c for e, c in edges_of_figures(ours_p, canon).items() if ok(e)}
    # IAU
    iau_raw = json.load(open(iau_p))
    iau, iau_w, vector_charts, chart_stars = {}, {}, set(), {}
    for chart, r in iau_raw.items():
        if r.get("fit") and r["fit"]["inliers"] >= 20:
            vector_charts.add(chart)
            chart_stars[chart] = {canon.get(x, x) for x in r.get("stars", [])}
            for a, b, w in r["edges"]:
                a, b = canon.get(a, a), canon.get(b, b)
                if a != b:
                    iau[frozenset((a, b))] = chart
                    iau_w[frozenset((a, b))] = max(iau_w.get(frozenset((a, b)), 0), w)
    # Stellarium
    hip = {}
    for r in csv.DictReader(open(hyg_p)):
        if r["hip"]:
            hip[int(r["hip"])] = (float(r["ra"]) * 15, float(r["dec"]), float(r["mag"]))
    cells = collections.defaultdict(list)
    for s, v in pack.items():
        cells[(int(v[0] * 4), int(v[1] * 4))].append(s)

    def hip_star(h):
        if h not in hip:
            return None
        v = hip[h]
        best = None
        cx, cy = int(v[0] * 4), int(v[1] * 4)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for s in cells.get((cx + dx, cy + dy), ()):
                    d = sep(v[:2], pack[s][:2])
                    if d < MATCH_DEG and abs(v[2] - pack[s][2]) < 1.0 and (best is None or d < best[0]):
                        best = (d, s)
        return canon.get(best[1], best[1]) if best else None

    stel, stel_skipped = {}, collections.defaultdict(list)
    for c in json.load(open(stel_p))["constellations"]:
        con = c["id"].split()[-1].lower()
        for line in c["lines"]:
            for a, b in zip(line, line[1:]):
                sa, sb = hip_star(a), hip_star(b)
                if sa and sb and sa != sb:
                    stel[frozenset((sa, sb))] = con
                elif a != b:
                    stel_skipped[con].append([a, b])
    # visibility: edges whose stars never appear in a vector chart say nothing about IAU
    owner_votes = lambda e: collections.Counter(d for s in e for d in des.get(s, [])[:1])
    sources = {"ours": ours, "iau": iau, "stel": stel}
    universe = set(ours) | set(iau) | set(stel)

    def owner(e):
        v = owner_votes(e)
        if v:
            top = max(v.values())
            lead = sorted(a for a, n in v.items() if n == top)
            for src in ("ours", "stel"):
                if e in sources[src] and sources[src][e] in lead:
                    return sources[src][e]
            return lead[0]
        for src in ("ours", "stel"):
            if e in sources[src]:
                return sources[src][e]
        return "?"

    per = collections.defaultdict(list)
    for e in universe:
        per[owner(e)].append(e)
    star_label = lambda s: s

    result = {}
    for con in sorted(per):
        rows = []
        for e in sorted(per[con], key=lambda e: sorted(e)):
            o, i, s = e in ours, e in iau, e in stel
            if not (o or i or s):
                continue
            # IAU absence only counts when some vector chart shows both stars
            a, b = tuple(e)
            i_known = i or any(a in st and b in st for st in chart_stars.values())
            rows.append({"edge": sorted(e), "ours": o, "iau": i if i_known else None, "stellarium": s,
                         "weight": iau_w.get(e)})
        diff = [r for r in rows if not (r["ours"] == r["stellarium"] == (r["iau"] if r["iau"] is not None else r["ours"]))]
        kinds = set()
        for r in diff:
            o, i, s = r["ours"], r["iau"], r["stellarium"]
            if i is None:
                kinds.add("ours-vs-stellarium" if o != s else "")
            elif o == s != i:
                kinds.add("iau")
            elif i == s != o:
                kinds.add("ours")
            elif o == i != s:
                kinds.add("stellarium")
        kinds.discard("")
        if not diff:
            cat = "agree-all"
        elif kinds == {"ours"}:
            cat = "ours-suspect"
        elif kinds == {"iau"}:
            cat = "iau-suspect"
        elif kinds == {"stellarium"}:
            cat = "stellarium-suspect"
        elif kinds == {"ours-vs-stellarium"}:
            cat = "no-iau-vector"
        else:
            cat = "all-differ"
        result[con] = {"category": cat, "edges": rows}
    json.dump({"stellarium_unmapped": {k: v for k, v in stel_skipped.items()}, "constellations": result},
              open(out_p, "w"), indent=1)
    print(collections.Counter(v["category"] for v in result.values()))


if __name__ == "__main__":
    if len(sys.argv) != 6:
        sys.exit(__doc__)
    main(*sys.argv[1:])
