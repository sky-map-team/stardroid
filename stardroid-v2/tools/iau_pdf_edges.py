#!/usr/bin/env python3
"""Extract constellation line edges from the IAU chart PDFs (dev tool).

Usage: iau_pdf_edges.py OUT.json [ABBR ...]

Needs `pip install pymupdf numpy scipy`; nothing here ships. For each
source-data/iau/<ABBR>/*.pdf it georeferences the page, matches star dots to the
catalogue, and reads the green line strokes. Each stroke is a polyline whose
vertices sit on star centres, so consecutive vertices give edges. Output per chart:
  edges      [[starA, starB, weight]]  weight 2 = 2.0 pt, 1 = 1.38 pt, 0 = 0.75 pt
  unmatched  line ends with no confident star (usually lines leaving the frame)
  stars      stars with a confidently matched dot on the chart (so an absent edge means something)
  fit        georeference diagnostics (inliers of the 40 brightest dots, rms in pt)
"""
import csv
import json
import math
import re
import sys
from pathlib import Path

import numpy as np
import pymupdf
from scipy.optimize import least_squares
from scipy.spatial import cKDTree

ROOT = Path(__file__).resolve().parent.parent / "source-data"
GREEN = (0.6988, 0.8497, 0.6096)
WEIGHTS = {2.0: 2, 1.38: 1, 0.75: 0}
STAR_LIMIT = 6.6


def load_stars():
    out = []
    for r in csv.DictReader(open(ROOT / "stars.csv")):
        if float(r["magnitude"]) <= STAR_LIMIT:
            out.append((r["id"], float(r["ra_deg"]), float(r["dec_deg"]), float(r["magnitude"])))
    return out


def page_dots(page):
    """Star dots: dark-filled circles. Returns array of (x, y, radius)."""
    dots = []
    for d in page.get_drawings():
        f = d["fill"]
        if f and abs(f[0] - 0.1367) < 0.01 and d["type"] == "fs" and len(d["items"]) == 4:
            r = d["rect"]
            dots.append(((r.x0 + r.x1) / 2, (r.y0 + r.y1) / 2, (r.width + r.height) / 4))
    return np.array(dots)


def labels(page):
    ra, dec = [], []
    for w in page.get_text("words"):
        cx, cy = (w[0] + w[2]) / 2, (w[1] + w[3]) / 2
        m = re.fullmatch(r"(\d+)h", w[4])
        if m:
            ra.append((int(m.group(1)) * 15.0, cx, cy))
        m = re.fullmatch(r"([+\-\u2212\u2013])(\d+)\u00b0", w[4])
        if m:
            sign = -1 if m.group(1) in "-\u2212\u2013" else 1
            dec.append((sign * int(m.group(2)), cx, cy))
    return ra, dec


def model(p, ra, dec, north):
    """Conic chart: pole at (ax, ay); x grows toward lower RA."""
    ax, ay, n, s, g, q, ra0 = p
    t = np.radians(-n * ((np.asarray(ra) - ra0 + 180) % 360 - 180))
    pole_dist = (g - np.asarray(dec)) if north else (g + np.asarray(dec))
    rho = s * pole_dist + q * pole_dist ** 2
    x = ax + rho * np.sin(t)
    y = ay + rho * np.cos(t) if north else ay - rho * np.cos(t)
    return np.column_stack([x, y])


def wrap(ra, ra0):
    return (np.asarray(ra) - ra0 + 180) % 360 - 180 + ra0


def drawn_meridians(page):
    """Straight grey grid polylines: (start, end) point pairs."""
    out = []
    for d in page.get_drawings():
        c = d["color"]
        if not (c and d["type"] == "s" and abs(c[0] - 0.1367) < 0.01 and d["width"]
                and d["width"] <= 0.26 and len(d["items"]) >= 8):
            continue
        pts = [(i[1].x, i[1].y) for i in d["items"] if i[0] == "l"] + [(d["items"][-1][2].x, d["items"][-1][2].y)]
        a, b = np.array(pts[0]), np.array(pts[-1])
        if np.linalg.norm(b - a) < 100:
            continue
        nrm = np.array([-(b - a)[1], (b - a)[0]]) / np.linalg.norm(b - a)
        if max(abs((np.array(q) - a) @ nrm) for q in pts) < 2.5:
            out.append((a, b))
    return out


def analytic_inits(page, ra_l, dec_l, north, ra0):
    """Pole, cone constant, RA offset and scale from the drawn meridians and labels."""
    lines = drawn_meridians(page)
    if len(lines) < 2:
        return []
    A = np.zeros((2, 2))
    rhs = np.zeros(2)
    for a, b in lines:
        d = (b - a) / np.linalg.norm(b - a)
        nrm = np.array([-d[1], d[0]])
        A += np.outer(nrm, nrm)
        rhs += np.outer(nrm, nrm) @ a
    try:
        apex = np.linalg.solve(A, rhs)
    except np.linalg.LinAlgError:
        return []
    ras, ths = [], []
    for ra, x, y in ra_l:
        best = None
        for a, b in lines:
            for e in (a, b):
                dd = math.hypot(e[0] - x, e[1] - y)
                if best is None or dd < best[0]:
                    best = (dd, e)
        if best is None or best[0] > 40:
            continue
        e = best[1]
        dy = (e[1] - apex[1]) if north else (apex[1] - e[1])
        ras.append(ra)
        ths.append(math.degrees(math.atan2(e[0] - apex[0], dy)))
    if len(set(ras)) < 2:
        return []
    order = np.argsort(ras)
    ras = [ras[i] for i in order]
    ths = list(np.degrees(np.unwrap(np.radians([ths[i] for i in order]))))
    slope, _ = np.polyfit(ras, ths, 1)
    n = -slope
    if not 0.02 < n < 1.05:
        return []
    r0 = float(np.mean([ra + t / n for ra, t in zip(ras, ths)]))
    out = []
    if dec_l:
        rs = [math.hypot(x - apex[0], y - apex[1]) for _, x, y in dec_l]
        ds = [d for d, _, _ in dec_l]
        if len(set(ds)) >= 2:
            sl, ic = np.polyfit(ds, rs, 1)
            sc = -sl if north else sl
            if sc > 0:
                out.append([apex[0], apex[1], n, sc, ic / sc, 0.0, r0])
        else:
            pd = (90 - ds[0]) if north else (90 + ds[0])
            out.append([apex[0], apex[1], n, rs[0] / pd, 90.0, 0.0, r0])
    else:
        out += [[apex[0], apex[1], n, sc, 90.0, 0.0, r0] for sc in np.arange(4, 16, 0.5)]
    return out


def fit_page(page, dots, stars):
    ra_l, dec_l = labels(page)
    if len(ra_l) < 2:
        return None
    med = float(np.median([r[0] for r in ra_l]))
    ra_l = [((r[0] - med + 180) % 360 - 180 + med, r[1], r[2]) for r in ra_l]
    ra0 = float(np.mean([r[0] for r in ra_l]))
    dec_c = float(np.mean([d[0] for d in dec_l])) if dec_l else (-60.0 if min(r[2] for r in ra_l) < 0 else -90.0)
    north = dec_c >= 0
    sra = np.array([s[1] for s in stars])
    sdec = np.array([s[2] for s in stars])
    sid = [s[0] for s in stars]
    sra = wrap(sra, ra0)
    # restrict to a generous window around the chart
    win = np.abs(sdec - dec_c) < 60
    sra, sdec = sra[win], sdec[win]
    bright = dots[np.argsort(-dots[:, 2])][:40]

    def label_res(p):
        r = []
        for ra, x, y in ra_l:
            ax, ay, n, s, g, q, r0 = p
            ang = n * (r0 - ra)
            dy = (y - ay) if north else (ay - y)
            r.append(30 * (math.atan2(x - ax, dy) - math.radians(ang)))
        for dc, x, y in dec_l:
            ax, ay, n, s, g, q, r0 = p
            pd = (g - dc) if north else (g + dc)
            r.append(0.3 * (math.hypot(x - ax, y - ay) - (s * pd + q * pd * pd)))
        return r

    LO_HI = ([-30000, -30000, 0.02, 1, 40, -1, -1000], [30000, 30000, 1.05, 60, 4000, 1, 1000])
    cands = []
    for init in analytic_inits(page, ra_l, dec_l, north, ra0):
        cands.append((-1.0, np.array(init)))
    rng = np.random.default_rng(1)
    for _ in range(150):
        n0 = rng.uniform(0.05, 1.0)
        s0 = rng.uniform(5, 25)
        guess = [rng.uniform(-100, 700), rng.uniform(-900, 900) if north else rng.uniform(-100, 1700),
                 n0, s0, rng.uniform(60, 200), 0.0, ra0]
        try:
            res = least_squares(label_res, guess, bounds=LO_HI)
        except Exception:
            continue
        cands.append((res.cost, res.x))
    cands.sort(key=lambda c: c[0])

    tree_pts = None

    nonlocal_bright = [bright]

    def dot_res(p, cap=4.0):
        pts = model(p, sra, sdec, north)
        tree = cKDTree(pts)
        d, _ = tree.query(nonlocal_bright[0][:, :2])
        return np.minimum(d, cap)

    def refine(plist):
        best = None
        for p0 in plist:
            try:
                p = np.clip(p0, LO_HI[0], LO_HI[1])
                for cap, fs, nb in ((14, 8.0, 25), (8, 4.0, 40), (4, 2.0, 80), (4, 1.0, 140)):
                    nonlocal_bright[0] = dots[np.argsort(-dots[:, 2])][:nb]
                    p = least_squares(lambda q: dot_res(q, cap), p, loss="soft_l1",
                                      f_scale=fs, bounds=LO_HI).x
            except Exception:
                continue
            d, _ = cKDTree(model(p, sra, sdec, north)).query(
                dots[np.argsort(-dots[:, 2])][:40, :2])
            score = (int((d < 2.0).sum()), -float(np.mean(np.minimum(d, 2.0))))
            if best is None or score > best[0]:
                best = (score, p, d)
            if best is not None and best[0][0] >= 33:
                break
        return best

    top = []
    for _, p0 in cands:
        if all(np.linalg.norm(p0[:3] - q[:3]) > 1e-3 for q in top):
            top.append(p0)
        if len(top) == 40:
            break
    best = refine(top)
    if best is None:
        return None
    p, d = best[1], best[2]
    return {"p": p, "north": north, "ra0": ra0, "inliers": int((d < 2.0).sum()), "rms": float(np.sqrt(np.mean(np.minimum(d, 2.0) ** 2)))}


def match_dots(dots, fit, stars):
    ra0, north, p = fit["ra0"], fit["north"], fit["p"]
    sra = wrap(np.array([s[1] for s in stars]), ra0)
    sdec = np.array([s[2] for s in stars])
    mag = np.array([s[3] for s in stars])
    pts = model(p, sra, sdec, north)
    tree = cKDTree(pts)
    out = []
    # radius-magnitude relation from the 60 brightest unique matches
    order = np.argsort(-dots[:, 2])[:60]
    dd, ii = tree.query(dots[order, :2])
    ok = dd < 2.0
    if ok.sum() >= 5:
        a = np.polyfit(mag[ii[ok]], dots[order][ok, 2], 1)
    else:
        a = None
    for x, y, r in dots:
        near = tree.query_ball_point([x, y], max(2.5, 0.3 * r))
        if not near:
            out.append(None)
            continue
        near.sort(key=lambda i: math.hypot(pts[i][0] - x, pts[i][1] - y))
        i = near[0]
        conf = True
        if len(near) > 1:
            d1 = math.hypot(pts[i][0] - x, pts[i][1] - y)
            d2 = math.hypot(pts[near[1]][0] - x, pts[near[1]][1] - y)
            if d2 < 1.8 * d1 + 0.3:
                # ambiguous: choose by dot size
                if a is not None:
                    pr = np.polyval(a, mag[near])
                    i = near[int(np.argmin(np.abs(pr - r)))]
                else:
                    conf = False
        out.append((stars[i][0], conf))
    return out


def strokes(page):
    out = []
    for d in page.get_drawings():
        c = d["color"]
        if not c or d["type"] != "s" or max(abs(c[k] - GREEN[k]) for k in range(3)) > 0.01:
            continue
        w = min(WEIGHTS, key=lambda k: abs(k - (d["width"] or 0)))
        if abs(w - (d["width"] or 0)) > 0.05:
            continue
        pts = []

        def add(q):
            if not pts or math.hypot(q[0] - pts[-1][0], q[1] - pts[-1][1]) > 0.01:
                pts.append((q[0], q[1]))

        for it in d["items"]:
            if it[0] == "l":
                add(it[1])
                add(it[2])
            elif it[0] == "c":
                add(it[1])
                add(it[4])
            elif it[0] == "qu":
                # a four-point path pymupdf folded into a quad: closed 4-gon, corners ul, ur, lr, ll
                q = it[1]
                for c in (q.ul, q.ur, q.lr, q.ll, q.ul):
                    add((c.x, c.y))
        if len(pts) >= 2:
            out.append((WEIGHTS[w], pts))
    return out


def extract(pdf, stars):
    page = pymupdf.open(pdf)[0]
    dots = page_dots(page)
    fit = fit_page(page, dots, stars)
    if fit is None:
        return {"error": "no grid labels"}
    ids = match_dots(dots, fit, stars)
    xy = dots[:, :2]
    tree = cKDTree(xy)
    edges, unmatched = {}, []
    for w, pts in strokes(page):
        verts = []
        for x, y in pts:
            cand = tree.query_ball_point([x, y], 30)
            best = None
            for i in cand:
                d = math.hypot(xy[i][0] - x, xy[i][1] - y)
                if d <= dots[i][2] + 2.5 and (best is None or d < best[0]):
                    best = (d, i)
            if best is None or ids[best[1]] is None:
                verts.append(None)
                unmatched.append([round(x, 1), round(y, 1), "off-chart or no catalogue star"])
            elif not ids[best[1]][1]:
                verts.append(None)
                unmatched.append([round(x, 1), round(y, 1), "ambiguous star"])
            else:
                verts.append(ids[best[1]][0])
        for a, b in zip(verts, verts[1:]):
            if a and b and a != b:
                k = tuple(sorted((a, b)))
                edges[k] = max(edges.get(k, 0), w)
    return {"fit": {"inliers": fit["inliers"], "rms": round(fit["rms"], 2)},
            "stars": sorted({m[0] for m in ids if m and m[1]}),
            "edges": [[a, b, w] for (a, b), w in sorted(edges.items())],
            "unmatched": unmatched}


def main(argv):
    out_path, only = argv[0], {a.upper() for a in argv[1:]}
    stars = load_stars()
    result = {}
    for pdf in sorted((ROOT / "iau").glob("*/*.pdf")):
        if only and pdf.parent.name not in only:
            continue
        result[pdf.stem] = extract(str(pdf), stars)
        r = result[pdf.stem]
        print(pdf.stem, r.get("fit"), len(r.get("edges", [])), "unmatched", len(r.get("unmatched", [])))
    json.dump(result, open(out_path, "w"), indent=1)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    main(sys.argv[1:])
