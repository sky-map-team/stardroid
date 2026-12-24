#!/usr/bin/env python3
# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy==2.3.5", "pillow==12.0.0"]
# ///
"""Build the Milky Way band texture and its brightness profile from Tycho-2.

See README.md beside this file, including the licence of the source data, and
docs/design/sky-legibility.md §6.
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import shutil
import urllib.request
from pathlib import Path

import numpy as np
from PIL import Image

TOOL_DIR = Path(__file__).resolve().parent
CACHE_DIR = TOOL_DIR / ".cache"

# The CfA mirror of VizieR I/259.
SOURCE_URL = "https://vizier.cfa.harvard.edu/ftp/cats/I/259/"
SOURCE_FILES = [f"tyc2.dat.{i:02d}.gz" for i in range(20)]
CHECKSUMS = TOOL_DIR / "tyc2.sha256"

BRIGHT_LIMIT_V = 6.0
CELL_DEG = 0.25
# Binned wider than the output so smoothing at the output's edge sees real stars.
BIN_MAX_B = 45.0
BAND_MAX_B = 35.0
TAPER_FROM_B = 28.0
SMOOTH_SIGMA_DEG = 1.2
WIDTH = 2048
HEIGHT = 400
# Fraction of the band's area below each of the three isophotes.
LEVEL_QUANTILES = (0.68, 0.84, 0.94)
# Half-width of a level boundary, as a fraction of its threshold, so contours are not aliased.
LEVEL_SOFTNESS = 0.06
PROFILE_BINS = 72
# The band extent's half-width (§6.2): the profile describes the line a search can point at.
PROFILE_MAX_B = 10.0

# ICRS to galactic (Hipparcos catalogue, vol. 1, eq. 1.5.11).
EQUATORIAL_TO_GALACTIC = np.array(
    [
        [-0.0548755604, -0.8734370902, -0.4838350155],
        [0.4941094279, -0.4448296300, 0.7469822445],
        [-0.8676661490, -0.1980763734, 0.4559837762],
    ]
)


def v_magnitude(bt: float | None, vt: float | None) -> float | None:
    """Johnson V from Tycho magnitudes, or whichever one is given."""
    if bt is not None and vt is not None:
        return vt - 0.090 * (bt - vt)
    return vt if vt is not None else bt


def parse_star(line: str) -> tuple[float, float, float] | None:
    """(ra_deg, dec_deg, V) from a tyc2.dat record, or None if it has no magnitude."""
    fields = line.split("|")

    def number(index: int) -> float | None:
        text = fields[index].strip()
        return float(text) if text else None

    ra, dec = number(2), number(3)
    if ra is None or dec is None:
        # pflag X: no mean position, only the observed one.
        ra, dec = number(24), number(25)
    v = v_magnitude(number(17), number(19))
    if ra is None or dec is None or v is None:
        return None
    return ra, dec, v


def to_galactic(ra_deg: np.ndarray, dec_deg: np.ndarray) -> tuple[np.ndarray, np.ndarray]:
    ra, dec = np.radians(ra_deg), np.radians(dec_deg)
    xyz = np.stack([np.cos(dec) * np.cos(ra), np.cos(dec) * np.sin(ra), np.sin(dec)])
    x, y, z = EQUATORIAL_TO_GALACTIC @ xyz
    return np.degrees(np.arctan2(y, x)) % 360.0, np.degrees(np.arcsin(np.clip(z, -1.0, 1.0)))


def cell_latitudes(max_b: float = BIN_MAX_B, cell: float = CELL_DEG) -> np.ndarray:
    """Cell-centre latitudes, north first."""
    rows = round(2 * max_b / cell)
    return max_b - cell * (np.arange(rows) + 0.5)


def bin_flux(
    l_deg: np.ndarray,
    b_deg: np.ndarray,
    v: np.ndarray,
    max_b: float = BIN_MAX_B,
    cell: float = CELL_DEG,
    bright_limit: float = BRIGHT_LIMIT_V,
) -> np.ndarray:
    """Flux per square degree in (latitude, longitude) cells, north first, l = 0 at column 0.

    Stars brighter than `bright_limit` are left out: each would be a blob of its own, and the
    app draws them anyway.
    """
    rows, cols = round(2 * max_b / cell), round(360 / cell)
    keep = (v >= bright_limit) & (np.abs(b_deg) < max_b)
    row = np.minimum(((max_b - b_deg[keep]) / cell).astype(np.int64), rows - 1)
    col = (l_deg[keep] / cell).astype(np.int64) % cols
    flux = 10.0 ** (-0.4 * v[keep])
    total = np.bincount(row * cols + col, weights=flux, minlength=rows * cols)
    area = cell * cell * np.cos(np.radians(cell_latitudes(max_b, cell)))
    return total.reshape(rows, cols) / area[:, None]


def smooth(
    grid: np.ndarray,
    latitudes: np.ndarray,
    sigma_deg: float = SMOOTH_SIGMA_DEG,
    cell: float = CELL_DEG,
) -> np.ndarray:
    """Gaussian blur of an angular size: wraps in longitude, widened in l towards the poles."""
    rows, cols = grid.shape
    sigma_l = sigma_deg / cell / np.cos(np.radians(latitudes))
    frequency = np.fft.rfftfreq(cols)
    transfer = np.exp(-2.0 * (np.pi * frequency[None, :] * sigma_l[:, None]) ** 2)
    along_l = np.fft.irfft(np.fft.rfft(grid, axis=1) * transfer, n=cols, axis=1)

    radius = int(np.ceil(4 * sigma_deg / cell))
    kernel = np.exp(-0.5 * (np.arange(-radius, radius + 1) * cell / sigma_deg) ** 2)
    kernel /= kernel.sum()
    padded = np.pad(along_l, ((radius, radius), (0, 0)), mode="edge")
    blurred = sum(k * padded[i : i + rows] for i, k in enumerate(kernel))
    return np.maximum(blurred, 0.0)


def resample(
    grid: np.ndarray,
    width: int = WIDTH,
    height: int = HEIGHT,
    max_b: float = BIN_MAX_B,
    band_max_b: float = BAND_MAX_B,
    cell: float = CELL_DEG,
) -> np.ndarray:
    """Bilinear onto the texture grid, whose edge pixels sit exactly on l = 0/360 and b = ±35."""
    rows, cols = grid.shape
    l = np.linspace(0.0, 360.0, width)
    b = np.linspace(band_max_b, -band_max_b, height)
    x = (l / cell - 0.5) % cols
    y = np.clip((max_b - b) / cell - 0.5, 0, rows - 1)
    x0, y0 = np.floor(x).astype(np.int64), np.floor(y).astype(np.int64)
    fx, fy = x - x0, (y - y0)[:, None]
    x1, y1 = (x0 + 1) % cols, np.minimum(y0 + 1, rows - 1)
    x0 %= cols
    top = grid[y0][:, x0] * (1 - fx) + grid[y0][:, x1] * fx
    bottom = grid[y1][:, x0] * (1 - fx) + grid[y1][:, x1] * fx
    out = top * (1 - fy) + bottom * fy
    out[:, -1] = out[:, 0]
    return out


def taper(
    field: np.ndarray, band_max_b: float = BAND_MAX_B, taper_from_b: float = TAPER_FROM_B
) -> np.ndarray:
    """Fade to exactly zero at the band's edges."""
    b = np.abs(np.linspace(band_max_b, -band_max_b, field.shape[0]))
    t = np.clip((b - taper_from_b) / (band_max_b - taper_from_b), 0.0, 1.0)
    return field * (1.0 - t * t * (3.0 - 2.0 * t))[:, None]


def thresholds(field: np.ndarray, quantiles: tuple[float, ...] = LEVEL_QUANTILES) -> list[float]:
    """Isophote brightnesses covering fixed shares of the band."""
    return [float(q) for q in np.quantile(field, quantiles)]


def quantise(
    field: np.ndarray, levels_at: list[float], softness: float = LEVEL_SOFTNESS
) -> np.ndarray:
    """Evenly spaced grey levels, 0 below the first threshold and 255 above the last."""
    total = np.zeros_like(field)
    for threshold in levels_at:
        if threshold <= 0:
            raise ValueError("thresholds must be positive")
        low, high = threshold * (1 - softness), threshold * (1 + softness)
        if high > low:
            t = np.clip((field - low) / (high - low), 0.0, 1.0)
            total += t * t * (3.0 - 2.0 * t)
        else:
            total += field >= threshold
    return np.round(total * 255.0 / len(levels_at)).astype(np.uint8)


def profile(
    field: np.ndarray,
    band_max_b: float = BAND_MAX_B,
    max_b: float = PROFILE_MAX_B,
    bins: int = PROFILE_BINS,
) -> np.ndarray:
    """Mean brightness near the plane in each bin of longitude, scaled so the brightest is 1."""
    b = np.linspace(band_max_b, -band_max_b, field.shape[0])
    l = np.linspace(0.0, 360.0, field.shape[1])
    # The last column repeats l = 0, so it is not counted twice.
    near = field[np.abs(b) <= max_b][:, :-1]
    index = (l[:-1] * bins / 360.0).astype(np.int64)
    sums = np.bincount(index, weights=near.sum(axis=0), minlength=bins)
    means = sums / (np.bincount(index, minlength=bins) * near.shape[0])
    return means / means.max()


def profile_csv(values: np.ndarray) -> str:
    step = 360.0 / len(values)
    rows = [f"{i * step:g},{value:.4f}" for i, value in enumerate(values)]
    return "\n".join(["l_deg,brightness", *rows]) + "\n"


def preview(band: np.ndarray) -> Image.Image:
    """The band as the sky shows it: l = 0 in the middle, increasing to the left."""
    columns = band[:, :-1]
    centred = np.roll(columns[:, ::-1], columns.shape[1] // 2, axis=1).astype(np.float64)
    sky = np.array([6.0, 9.0, 20.0])
    tint = np.array([150.0, 170.0, 200.0])
    # Full level at 45% alpha, well above what the app draws, so the levels can be judged.
    alpha = (centred / 255.0 * 0.45)[:, :, None]
    return Image.fromarray(np.round(sky + (tint - sky) * alpha).astype(np.uint8))


def sha256(path: Path) -> str:
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def expected_checksums() -> dict[str, str]:
    return {
        name: digest
        for digest, name in (line.split() for line in CHECKSUMS.read_text().splitlines())
    }


def fetch(cache: Path) -> list[Path]:
    """Download whatever is missing, and check every file against the pinned checksum."""
    cache.mkdir(parents=True, exist_ok=True)
    expected = expected_checksums()
    paths = []
    for name in SOURCE_FILES:
        path = cache / name
        if not path.exists():
            print(f"fetching {name}")
            partial = path.with_suffix(".part")
            with urllib.request.urlopen(SOURCE_URL + name, timeout=300) as response:
                with partial.open("wb") as out:
                    shutil.copyfileobj(response, out)
            partial.replace(path)
        if sha256(path) != expected[name]:
            raise SystemExit(f"{path}: checksum mismatch; delete it and re-run")
        paths.append(path)
    return paths


def read_stars(paths: list[Path]) -> np.ndarray:
    stars = []
    for path in paths:
        with gzip.open(path, "rt", encoding="ascii") as stream:
            stars.extend(star for line in stream if (star := parse_star(line)) is not None)
    return np.array(stars)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--cache", type=Path, default=CACHE_DIR)
    parser.add_argument("--out", type=Path, required=True, help="directory for all three outputs")
    args = parser.parse_args()

    stars = read_stars(fetch(args.cache))
    print(f"{len(stars)} stars")
    l, b = to_galactic(stars[:, 0], stars[:, 1])
    field = taper(resample(smooth(bin_flux(l, b, stars[:, 2]), cell_latitudes())))
    band = quantise(field, thresholds(field))

    args.out.mkdir(parents=True, exist_ok=True)
    Image.fromarray(band).save(
        args.out / "milky_way_band.webp", lossless=True, quality=100, method=6
    )
    (args.out / "milky_way_profile.csv").write_text(profile_csv(profile(field)))
    preview(band).save(args.out / "milky_way_preview.png")
    for path in sorted(args.out.glob("milky_way_*")):
        print(f"{path.name}: {path.stat().st_size} bytes, sha256 {sha256(path)[:16]}")


if __name__ == "__main__":
    main()
