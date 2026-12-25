#!/usr/bin/env python3
# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy==2.3.5", "pillow==12.0.0"]
# ///
"""Build the Milky Way band texture and its brightness profile from ESO's all-sky panorama.

The source is eso0932a, "The Milky Way panorama", credit ESO/S. Brunier, CC BY 4.0; what this
writes is an adaptation of it. See README.md beside this file and docs/design/sky-legibility.md §6.
"""

from __future__ import annotations

import argparse
import hashlib
import shutil
import urllib.request
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

TOOL_DIR = Path(__file__).resolve().parent
CACHE_DIR = TOOL_DIR / ".cache"

# The 6000x3000 web version. The full-resolution original is not under CC BY.
SOURCE_URL = "https://cdn.eso.org/images/large/eso0932a.jpg"
SOURCE_NAME = "eso0932a.jpg"
SOURCE_SHA256 = "60400c92c54b7c1bd12299c69e83b16e5b6256e7dabacc478c021758ecd28179"

# Eight pixels per degree: enough for 0.25 degree cells, and quick to median filter.
WORKING_SIZE = (2880, 1440)
# About 1.1 degrees: wider than a star and its halo, much narrower than the dust lanes.
MEDIAN_PIXELS = 9
CELL_DEG = 0.25
# Sampled wider than the output, to measure the sky background and to smooth across the edge.
BIN_MAX_B = 45.0
BAND_MAX_B = 35.0
TAPER_FROM_B = 28.0
SMOOTH_SIGMA_DEG = 0.8
# Rows at least this far from the plane are taken to be empty sky.
BACKGROUND_FROM_B = 38.0
BACKGROUND_SIGMA_L_DEG = 15.0
FILL_SIGMA_DEG = 4.0
WIDTH = 2048
HEIGHT = 400
# Fraction of the band's area below each of the three isophotes.
LEVEL_QUANTILES = (0.68, 0.84, 0.94)
# Half-width of a level boundary, as a fraction of its threshold, so contours are not aliased.
LEVEL_SOFTNESS = 0.06
PROFILE_BINS = 72
# The band extent's half-width (§6.2): the profile describes the line a search can point at.
PROFILE_MAX_B = 10.0

# The panorama is about 3.6 degrees off the galactic frame it is drawn in. This rotates a true
# galactic direction into the picture's: a least-squares fit to 28 bright stars and objects
# (0.1 degree RMS).
GALACTIC_TO_PANORAMA = np.array(
    [
        [0.997985, 0.056247, -0.029350],
        [-0.055711, 0.998270, 0.018784],
        [0.030356, -0.017111, 0.999393],
    ]
)

# Bright things that are not the band: (name, l, b, radius), in degrees.
NOT_THE_BAND: tuple[tuple[str, float, float, float], ...] = (
    ("Large Magellanic Cloud", 280.5, -32.9, 8.0),
    ("Small Magellanic Cloud", 302.8, -44.3, 5.0),
    ("Andromeda Galaxy", 121.2, -21.6, 3.0),
    ("Pleiades", 166.6, -23.4, 2.0),
    ("Orion Nebula", 208.9, -19.4, 5.0),
    ("California Nebula", 160.4, -12.4, 2.5),
    ("Jupiter, where it was in 2008-09", 17.1, -17.9, 2.5),
    ("a bright point in Carina's outskirts", 273.6, -15.9, 2.0),
)


def unit_vectors(l_deg: np.ndarray, b_deg: np.ndarray) -> np.ndarray:
    l, b = np.radians(l_deg), np.radians(b_deg)
    return np.stack([np.cos(b) * np.cos(l), np.cos(b) * np.sin(l), np.sin(b)])


def remove_stars(image: Image.Image, size: int = MEDIAN_PIXELS) -> np.ndarray:
    """Median filter that wraps at the picture's left and right edges."""
    pixels = np.asarray(image)
    pad = size // 2
    wrapped = Image.fromarray(np.pad(pixels, ((0, 0), (pad, pad)), mode="wrap"))
    return np.asarray(wrapped.filter(ImageFilter.MedianFilter(size)))[:, pad:-pad]


def sample_panorama(picture: np.ndarray, l_deg: np.ndarray, b_deg: np.ndarray,
                    rotation: np.ndarray) -> np.ndarray:
    """Bilinear samples of the panorama (l = 0 in the middle, increasing leftwards)."""
    height, width = picture.shape
    xyz = np.tensordot(rotation, unit_vectors(l_deg, b_deg), axes=1)
    l = np.degrees(np.arctan2(xyz[1], xyz[0]))
    b = np.degrees(np.arcsin(np.clip(xyz[2], -1.0, 1.0)))
    x = (180.0 - l) / 360.0 * width - 0.5
    y = np.clip((90.0 - b) / 180.0 * height - 0.5, 0, height - 1)
    x0, y0 = np.floor(x).astype(np.int64), np.floor(y).astype(np.int64)
    fx, fy = x - x0, y - y0
    x0, x1 = x0 % width, (x0 + 1) % width
    y1 = np.minimum(y0 + 1, height - 1)
    top = picture[y0, x0] * (1 - fx) + picture[y0, x1] * fx
    bottom = picture[y1, x0] * (1 - fx) + picture[y1, x1] * fx
    return top * (1 - fy) + bottom * fy


def reproject(picture: np.ndarray, rotation: np.ndarray = GALACTIC_TO_PANORAMA,
              max_b: float = BIN_MAX_B, cell: float = CELL_DEG) -> np.ndarray:
    """Brightness in (latitude, longitude) cells, north first, column 0 starting at l = 0."""
    cols = round(360 / cell)
    l = cell * (np.arange(cols) + 0.5)
    b = cell_latitudes(max_b, cell)
    samples = [
        sample_panorama(picture, *np.meshgrid(l + dl * cell, b + db * cell), rotation)
        for dl in (-0.25, 0.25)
        for db in (-0.25, 0.25)
    ]
    return sum(samples) / len(samples)


def cell_latitudes(max_b: float = BIN_MAX_B, cell: float = CELL_DEG) -> np.ndarray:
    """Cell-centre latitudes, north first."""
    rows = round(2 * max_b / cell)
    return max_b - cell * (np.arange(rows) + 0.5)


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


def mask_objects(
    grid: np.ndarray,
    objects: tuple[tuple[str, float, float, float], ...],
    max_b: float = BIN_MAX_B,
    cell: float = CELL_DEG,
    fill_sigma: float = FILL_SIGMA_DEG,
) -> np.ndarray:
    """Replace each circle with a blur of the sky around it."""
    latitudes = cell_latitudes(max_b, cell)
    l, b = np.meshgrid(cell * (np.arange(grid.shape[1]) + 0.5), latitudes)
    directions = unit_vectors(l, b)
    hole = np.zeros(grid.shape, dtype=bool)
    for _, centre_l, centre_b, radius in objects:
        dot = np.tensordot(unit_vectors(centre_l, centre_b), directions, axes=1)
        hole |= dot > np.cos(np.radians(radius))
    if not hole.any():
        return grid
    around = smooth(np.where(hole, 0.0, grid), latitudes, fill_sigma, cell)
    weight = smooth((~hole).astype(float), latitudes, fill_sigma, cell)
    return np.where(hole, around / np.maximum(weight, 1e-9), grid)


def subtract_background(
    grid: np.ndarray,
    max_b: float = BIN_MAX_B,
    cell: float = CELL_DEG,
    from_b: float = BACKGROUND_FROM_B,
    sigma_l: float = BACKGROUND_SIGMA_L_DEG,
) -> np.ndarray:
    """Take off the sky's own glow, measured far from the plane and varying slowly with l."""
    empty = grid[np.abs(cell_latitudes(max_b, cell)) >= from_b]
    level = np.median(empty, axis=0)
    frequency = np.fft.rfftfreq(level.size)
    transfer = np.exp(-2.0 * (np.pi * frequency * sigma_l / cell) ** 2)
    level = np.fft.irfft(np.fft.rfft(level) * transfer, n=level.size)
    return np.maximum(grid - level, 0.0)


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
    top = grid[np.ix_(y0, x0)] * (1 - fx) + grid[np.ix_(y0, x1)] * fx
    bottom = grid[np.ix_(y1, x0)] * (1 - fx) + grid[np.ix_(y1, x1)] * fx
    return top * (1 - fy) + bottom * fy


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
            raise ValueError(f"thresholds must be positive: {levels_at}")
        low, high = threshold * (1 - softness), threshold * (1 + softness)
        if high > low:
            t = np.clip((field - low) / (high - low), 0.0, 1.0)
            total += t * t * (3.0 - 2.0 * t)
        else:
            total += field >= threshold
    return np.round(total * 255.0 / len(levels_at)).astype(np.uint8)


def profile(
    band: np.ndarray,
    band_max_b: float = BAND_MAX_B,
    max_b: float = PROFILE_MAX_B,
    bins: int = PROFILE_BINS,
) -> np.ndarray:
    """Mean drawn level near the plane in each bin of longitude, scaled so the brightest is 1.

    Taken from the quantised band, not the luminance behind it: the search anchor weighs this
    against altitude, and linear luminance would let a low bulge beat Cygnus overhead.
    """
    b = np.linspace(band_max_b, -band_max_b, band.shape[0])
    l = np.linspace(0.0, 360.0, band.shape[1])
    # The last column repeats l = 0, so it is not counted twice.
    near = band[np.abs(b) <= max_b][:, :-1] / 255.0
    index = (l[:-1] * bins / 360.0).astype(np.int64)
    sums = np.bincount(index, weights=near.sum(axis=0), minlength=bins)
    means = sums / (np.bincount(index, minlength=bins) * near.shape[0])
    return means / means.max()


def profile_csv(values: np.ndarray) -> str:
    step = 360.0 / len(values)
    rows = [f"{i * step:g},{value:.4f}" for i, value in enumerate(values)]
    comment = (
        f"# Mean drawn band level within {PROFILE_MAX_B:g} degrees of the plane, max 1; "
        f"each row covers galactic longitude l_deg to l_deg + {step:g}."
    )
    return "\n".join([comment, "l_deg,brightness", *rows]) + "\n"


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


def fetch(cache: Path) -> Path:
    """Download the panorama if it is missing, and check it against the pinned checksum."""
    cache.mkdir(parents=True, exist_ok=True)
    path = cache / SOURCE_NAME
    if not path.exists():
        print(f"fetching {SOURCE_URL}")
        partial = path.with_suffix(".part")
        with urllib.request.urlopen(SOURCE_URL, timeout=300) as response:
            with partial.open("wb") as out:
                shutil.copyfileobj(response, out)
        if sha256(partial) != SOURCE_SHA256:
            partial.unlink()
            raise SystemExit(f"{SOURCE_URL}: checksum mismatch")
        partial.replace(path)
    elif sha256(path) != SOURCE_SHA256:
        raise SystemExit(f"{path}: checksum mismatch; delete it and re-run")
    return path


def load_brightness(path: Path) -> np.ndarray:
    """Star-free linear luminance of the panorama."""
    with Image.open(path) as image:
        working = image.convert("L").resize(WORKING_SIZE, Image.Resampling.BOX)
    return (remove_stars(working) / 255.0) ** 2.2


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--cache", type=Path, default=CACHE_DIR)
    parser.add_argument("--out", type=Path, required=True, help="directory for all three outputs")
    args = parser.parse_args()

    sky = reproject(load_brightness(fetch(args.cache)))
    sky = subtract_background(mask_objects(sky, NOT_THE_BAND))
    field = taper(resample(smooth(sky, cell_latitudes())))
    band = quantise(field, thresholds(field))

    args.out.mkdir(parents=True, exist_ok=True)
    Image.fromarray(band).save(
        args.out / "milky_way_band.webp", lossless=True, quality=100, method=6
    )
    (args.out / "milky_way_profile.csv").write_text(profile_csv(profile(band)))
    preview(band).save(args.out / "milky_way_preview.png")
    for path in sorted(args.out.glob("milky_way_*")):
        print(f"{path.name}: {path.stat().st_size} bytes, sha256 {sha256(path)[:16]}")


if __name__ == "__main__":
    main()
