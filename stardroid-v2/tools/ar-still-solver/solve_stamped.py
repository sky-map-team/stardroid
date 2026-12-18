"""Prototype: match stars in a share still's camera pane to the catalog.

usage: solve.py image.png pane_width ra_h dec_deg fov_deg out.png
The pane is the left pane_width x 2048 of a side-by-side share image.
"""
import csv
from pathlib import Path
import itertools
import math
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

img_path, pane_w, ra_h, dec0, fov, out = sys.argv[1:7]
pane_w = int(pane_w)
ra0 = float(ra_h) * 15.0
dec0 = float(dec0)
fov = float(fov)
H = 2048

im = Image.open(img_path).convert("RGB")
pane = im.crop((0, 0, pane_w, H))
g = np.asarray(pane.convert("L"), dtype=float)

# --- detect stars ---
bg = ndimage.gaussian_filter(g, 12)
res = g - bg
sig = 1.4826 * np.median(np.abs(res - np.median(res)))
sm = ndimage.gaussian_filter(res, 1.0)
thr = 7 * sig * 0.6
mx = ndimage.maximum_filter(sm, size=9)
cand = np.argwhere((sm == mx) & (sm > thr))
dets = []
for y, x in cand:
    if y < 8 or x < 8 or y > H - 9 or x > pane_w - 9:
        continue
    if y > 0.72 * H:
        continue
    win = res[y - 4:y + 5, x - 4:x + 5].clip(0)
    flux = win.sum()
    if flux <= 0:
        continue
    yy, xx = np.mgrid[-4:5, -4:5]
    cy = y + (win * yy).sum() / flux
    cx = x + (win * xx).sum() / flux
    # compact: peak must dominate the ring
    ring = res[y - 6:y + 7, x - 6:x + 7].copy()
    ring[3:10, 3:10] = -1e9
    if res[y, x] < ring.max() + 1.5 * sig:
        continue
    dets.append((cx, cy, flux))
dets.sort(key=lambda d: -d[2])
print("detections:", len(dets), "sigma", round(sig, 2))

# --- catalog ---
cat = []
with open(str(Path(__file__).resolve().parents[2] / "source-data" / "stars.csv")) as f:
    for r in csv.DictReader(f):
        mag = float(r["magnitude"])
        if mag <= 5.2:
            cat.append((float(r["ra_deg"]), float(r["dec_deg"]), mag, r["names"].split("|")[0]))

f_px = (pane_w / 2) / math.tan(math.radians(fov / 2))
cx0, cy0 = pane_w / 2, H / 2


def project(ra, dec):
    a = math.radians(ra - ra0)
    d = math.radians(dec)
    d0 = math.radians(dec0)
    cosc = math.sin(d0) * math.sin(d) + math.cos(d0) * math.cos(d) * math.cos(a)
    if cosc <= 0.2:
        return None
    xi = math.cos(d) * math.sin(a) / cosc
    eta = (math.cos(d0) * math.sin(d) - math.sin(d0) * math.cos(d) * math.cos(a)) / cosc
    return complex(-xi * f_px, -eta * f_px)  # east to the left, north up


proj = []
for ra, dec, mag, name in cat:
    p = project(ra, dec)
    if p is not None and abs(p) < 1.6 * f_px * 0.6 + 600:
        proj.append((p, mag, name))
proj.sort(key=lambda t: t[1])
P = np.array([p for p, _, _ in proj])
print("catalog in field:", len(proj))

D = np.array([complex(x - cx0, y - cy0) for x, y, _ in dets])
ndet = min(len(D), 14)
Dtop = D[:45]
top_cat = P[:30]
best = (0, None)
pxdeg = f_px * math.pi / 180
for i, j in itertools.combinations(range(ndet), 2):
    dd = D[j] - D[i]
    for a, b in itertools.permutations(range(len(top_cat)), 2):
        dp = top_cat[b] - top_cat[a]
        if abs(dp) < 20:
            continue
        z = dd / dp
        s = abs(z)
        if not 0.85 <= s <= 1.35:
            continue
        t = D[i] - z * top_cat[a]
        if abs(t) > 22 * pxdeg:
            continue
        tp = z * P + t
        # count detections within 5 px of a catalog star (brightest 80)
        q = tp[:60]
        dist = np.abs(Dtop[:, None] - q[None, :]).min(axis=1)
        score = int((dist < 4).sum())
        if score > best[0]:
            best = (score, (z, t))
print("best raw score", best[0], "of", len(Dtop))
z, t = best[1]

# refine: grow the match radius, refit similarity each time
def match(z, t, tol, maxdet=70, maxcat=140):
    tp = z * P + t
    out = []
    for k, d in enumerate(D[:maxdet]):
        dist = np.abs(tp[:maxcat] - d)
        m = dist.argmin()
        if dist[m] < tol:
            out.append((k, m, dist[m]))
    return out

for tol in (6, 6, 10, 10, 16, 16, 24):
    pairs = match(z, t, tol)
    if len(pairs) < 5:
        break
    src = np.array([P[m] for _, m, _ in pairs])
    dst = np.array([D[k] for k, _, _ in pairs])
    A = np.vstack([src, np.ones(len(src))]).T
    sol, *_ = np.linalg.lstsq(A, dst, rcond=None)
    z, t = sol
tp = z * P + t
pairs = match(z, t, 8)
for p,mg,nm in proj[:25]:
    if nm in ('Betelgeuse','Rigel','Bellatrix','Sirius','Aldebaran','Saiph','Alnitak','Mintaka','Alnilam'):
        q=z*p+t
        print('  pred',nm,round(q.real+cx0),round(q.imag+cy0))
# --- add a radial distortion term k1 and refit (soft-L1 loss) ---
from scipy.optimize import least_squares

def model(par, p):
    zz = complex(par[0], par[1]); tt = complex(par[2], par[3]); k1 = par[4]
    w = zz * p + tt
    r2 = (abs(w) / f_px) ** 2
    return w * (1 + k1 * r2)

for tol in (8, 12, 12, 16):
    prs = []
    cur = np.array([z.real, z.imag, t.real, t.imag, 0.0]) if tol == 8 else cur
    mp = model(cur, P)
    for k, d in enumerate(D[:70]):
        dist = np.abs(mp[:140] - d)
        m = dist.argmin()
        if dist[m] < tol:
            prs.append((k, m))
    if len(prs) < 8:
        break
    src = np.array([P[m] for _, m in prs]); dst = np.array([D[k] for k, _ in prs])
    fun = lambda par: np.concatenate([(model(par, src) - dst).real, (model(par, src) - dst).imag])
    cur = least_squares(fun, cur, loss="soft_l1", f_scale=3.0).x
mp = model(cur, P)
prs = []
for k, d in enumerate(D[:70]):
    dist = np.abs(mp[:140] - d)
    m = dist.argmin()
    if dist[m] < 8:
        prs.append((k, m, dist[m]))
rms2 = math.sqrt(np.mean([p[2] ** 2 for p in prs])) if prs else float("nan")
print(f"WITH k1: matches {len(prs)}  rms {rms2:.2f}px  k1 {cur[4]:+.3f}  scale {abs(complex(cur[0],cur[1])):.3f}")
for p_,mg,nm in proj[:25]:
    if nm in ('Betelgeuse','Rigel','Sirius','Aldebaran'):
        q = model(cur, p_)
        print('  pred+k1', nm, round(q.real+cx0), round(q.imag+cy0))
rms = math.sqrt(np.mean([p[2] ** 2 for p in pairs])) if pairs else float("nan")
print(
    f"matches {len(pairs)}/{len(D)}  rms {rms:.2f}px  scale {abs(z):.3f}"
    f"  rot {math.degrees(np.angle(z)):+.1f}deg"
    f"  shift {t.real / pxdeg:+.1f},{t.imag / pxdeg:+.1f} deg (x right,y down)"
)
for k, m, dist in pairs[:25]:
    print("  ", proj[m][2], proj[m][1], f"{dist:.1f}px")

ov = pane.copy()
dr = ImageDraw.Draw(ov)
for k, m, dist in pairs:
    x, y = D[k].real + cx0, D[k].imag + cy0
    dr.ellipse((x - 14, y - 14, x + 14, y + 14), outline=(255, 200, 60), width=2)
    dr.text((x + 16, y - 6), proj[m][2], fill=(255, 220, 120))
ov.save(out)
