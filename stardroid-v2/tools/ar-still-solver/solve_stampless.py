"""Solve camera pane and map pane of a stampless side-by-side share against the catalog.

usage: solve2.py image.png pane_w ra_h dec_deg fov_guess_deg [label]
Panes are 2048 high; camera at x=0, map at x=img_w-pane_w.
Prints one line: relative scale/rotation/shift between camera and map, plus per-pane fits.
"""
import csv
from pathlib import Path
import itertools
import math
import sys

import numpy as np
from PIL import Image
from scipy import ndimage
from scipy.optimize import least_squares

path, pane_w, ra_h, dec0, fov = sys.argv[1], int(sys.argv[2]), float(sys.argv[3]), float(sys.argv[4]), float(sys.argv[5])
label = sys.argv[6] if len(sys.argv) > 6 else path.split("_")[-1]
H = 2048
ra0 = ra_h * 15.0
im = Image.open(path).convert("RGB")
W = im.size[0]

cat = []
with open(str(Path(__file__).resolve().parents[2] / "source-data" / "stars.csv")) as f:
    for r in csv.DictReader(f):
        mag = float(r["magnitude"])
        if mag <= 5.5:
            cat.append((float(r["ra_deg"]), float(r["dec_deg"]), mag, r["names"].split("|")[0]))
f_px = (pane_w / 2) / math.tan(math.radians(fov / 2))
pxdeg = f_px * math.pi / 180
cx0, cy0 = pane_w / 2, H / 2


def project(ra, dec):
    a = math.radians(ra - ra0)
    d = math.radians(dec)
    d0 = math.radians(dec0)
    cosc = math.sin(d0) * math.sin(d) + math.cos(d0) * math.cos(d) * math.cos(a)
    if cosc <= 0.25:
        return None
    xi = math.cos(d) * math.sin(a) / cosc
    eta = (math.cos(d0) * math.sin(d) - math.sin(d0) * math.cos(d) * math.cos(a)) / cosc
    return complex(-xi * f_px, -eta * f_px)


proj = []
for ra, dec, mag, name in cat:
    p = project(ra, dec)
    if p is not None and abs(p) < 2.2 * f_px * 0.6 + 700:
        proj.append((p, mag, name))
proj.sort(key=lambda t: t[1])
P = np.array([p for p, _, _ in proj])


def detect(pane, horizon_frac):
    g = np.asarray(pane.convert("L"), dtype=float)
    bg = ndimage.gaussian_filter(g, 12)
    res = g - bg
    sig = 1.4826 * np.median(np.abs(res - np.median(res)))
    sig = max(sig, 0.5)
    sm = ndimage.gaussian_filter(res, 1.0)
    mx = ndimage.maximum_filter(sm, size=9)
    cand = np.argwhere((sm == mx) & (sm > 4.2 * sig))
    dets = []
    for y, x in cand:
        if y < 8 or x < 8 or y > H - 9 or x > pane_w - 9 or y > horizon_frac * H:
            continue
        win = res[y - 4:y + 5, x - 4:x + 5].clip(0)
        flux = win.sum()
        if flux <= 0:
            continue
        yy, xx = np.mgrid[-4:5, -4:5]
        ring = res[y - 6:y + 7, x - 6:x + 7].copy()
        ring[3:10, 3:10] = -1e9
        if res[y, x] < ring.max() + 1.5 * sig:
            continue
        dets.append((x + (win * xx).sum() / flux, y + (win * yy).sum() / flux, flux))
    dets.sort(key=lambda d: -d[2])
    return dets


def detect_map(pane):
    g = np.asarray(pane.convert("L"), dtype=float)
    mask = g > 45
    lab, n = ndimage.label(mask)
    objs = ndimage.find_objects(lab)
    dets = []
    for i, sl in enumerate(objs, 1):
        h = sl[0].stop - sl[0].start
        w = sl[1].stop - sl[1].start
        if not (2 <= w <= 14 and 2 <= h <= 14):
            continue
        comp = lab[sl] == i
        area = int(comp.sum())
        if area < 4 or area / (w * h) < 0.55 or max(w, h) / min(w, h) > 1.4:
            continue
        y0, y1 = max(sl[0].start - 8, 0), min(sl[0].stop + 8, H)
        x0, x1 = max(sl[1].start - 8, 0), min(sl[1].stop + 8, pane_w)
        win = lab[y0:y1, x0:x1]
        if np.any((win != 0) & (win != i)):
            continue
        yy, xx = np.nonzero(comp)
        wts = g[sl][comp]
        dets.append((sl[1].start + (xx * wts).sum() / wts.sum(),
                     sl[0].start + (yy * wts).sum() / wts.sum(), float(wts.sum())))
    dets.sort(key=lambda d: -d[2])
    return dets


def solve(dets, smin, smax, shift_deg, magrange=None):
    D = np.array([complex(x - cx0, y - cy0) for x, y, _ in dets])
    if len(D) < 6:
        return None
    Dtop = D[:25]
    ndet = min(len(D), 12)
    if magrange:
        sel = [k for k, (_, mg, _) in enumerate(proj) if magrange[0] <= mg <= magrange[1]][:110]
        Pc = P[sel]
    else:
        Pc = P[:70]
    dpm = Pc[None, :] - Pc[:, None]
    ia, ib = np.nonzero(np.abs(dpm) > 20)
    dpv = dpm[ia, ib]
    best = (0, None)
    for i, j in itertools.combinations(range(ndet), 2):
        z = (D[j] - D[i]) / dpv
        t = D[i] - z * Pc[ia]
        ok = (np.abs(z) >= smin) & (np.abs(z) <= smax) & (np.abs(t) <= shift_deg * pxdeg)
        z, t = z[ok], t[ok]
        for c in range(0, len(z), 1500):
            zc, tc = z[c:c + 1500], t[c:c + 1500]
            q = zc[:, None] * Pc[None, :] + tc[:, None]
            dist = np.abs(q[:, None, :] - Dtop[None, :, None]).min(axis=2)
            sc = (dist < 4).sum(axis=1)
            k = int(sc.argmax())
            if sc[k] > best[0]:
                best = (int(sc[k]), (zc[k], tc[k]))
    if best[1] is None or best[0] < 5:
        return None
    z, t = best[1]
    cur = None
    for tol in (6, 6, 10, 10):
        tp = z * P + t
        pairs = []
        for k, d in enumerate(D[:70]):
            dist = np.abs(tp[:140] - d)
            m = dist.argmin()
            if dist[m] < tol:
                pairs.append((k, m))
        if len(pairs) < 5:
            break
        A = np.vstack([np.array([P[m] for _, m in pairs]), np.ones(len(pairs))]).T
        sol, *_ = np.linalg.lstsq(A, np.array([D[k] for k, _ in pairs]), rcond=None)
        z, t = sol

    def model(par, p):
        w = complex(par[0], par[1]) * p + complex(par[2], par[3])
        return w * (1 + par[4] * (abs(w) / f_px) ** 2)

    cur = np.array([z.real, z.imag, t.real, t.imag, 0.0])
    for tol in (8, 12, 12):
        mp = model(cur, P)
        prs = []
        for k, d in enumerate(D[:70]):
            dist = np.abs(mp[:140] - d)
            m = dist.argmin()
            if dist[m] < tol:
                prs.append((k, m))
        if len(prs) < 8:
            break
        src = np.array([P[m] for _, m in prs])
        dst = np.array([D[k] for k, _ in prs])
        fun = lambda par: np.concatenate(
            [(model(par, src) - dst).real, (model(par, src) - dst).imag])
        cur = least_squares(fun, cur, loss="soft_l1", f_scale=3.0).x
    mp = model(cur, P)
    prs = []
    for k, d in enumerate(D[:70]):
        dist = np.abs(mp[:140] - d)
        m = dist.argmin()
        if dist[m] < 8:
            prs.append(dist[m])
    return dict(n=len(prs), ndet=len(D), rms=math.sqrt(np.mean(np.square(prs))) if prs else 99,
                z=complex(cur[0], cur[1]), t=complex(cur[2], cur[3]), k1=cur[4], score=best[0])


cam = im.crop((0, 0, pane_w, H))
mp_ = im.crop((W - pane_w, 0, W, H))
rc = solve(detect(cam, 0.72), 0.5, 2.0, 25)
rm = solve(detect_map(mp_), 0.5, 2.0, 25, magrange=(3.0, 5.3))


def fmt(r):
    if r is None:
        return "no solve"
    return (f"n={r['n']} rms={r['rms']:.1f} scale={abs(r['z']):.3f} "
            f"rot={math.degrees(np.angle(r['z'])):+.1f} k1={r['k1']:+.3f}")


print(f"[{label}] CAM {fmt(rc)} | MAP {fmt(rm)}")
if rc and rm:
    zr = rc["z"] / rm["z"]
    # camera content displacement relative to map content, in map degrees, at pane centre
    dt = (rc["t"] - rm["t"]) / (abs(rm["z"]) * pxdeg)
    print(f"   REL scale(cam/map)={abs(zr):.3f} rot={math.degrees(np.angle(zr)):+.1f}deg "
          f"shift x={dt.real:+.1f} y={dt.imag:+.1f}deg (x right,y down)")
