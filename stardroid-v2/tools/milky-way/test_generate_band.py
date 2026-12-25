"""Tests for the pure steps of generate_band.py.

uv run --with pytest --with numpy==2.3.5 --with pillow==12.0.0 pytest tools/milky-way
"""

import io

import numpy as np
import pytest

import generate_band as band


def panorama(height=180, width=360):
    """A picture whose bright pixels can be placed by galactic coordinates."""
    return np.zeros((height, width))


def test_reproject_recentres_and_mirrors_the_picture():
    picture = panorama()
    # l = +90 is a quarter of the way from the left; b = +30 is a third of the way down.
    picture[58:62, 88:92] = 1.0
    grid = band.reproject(picture, np.eye(3), max_b=45, cell=1)
    row, column = np.unravel_index(grid.argmax(), grid.shape)
    assert column in range(87, 93)
    assert band.cell_latitudes(45, 1)[row] == pytest.approx(30, abs=2.5)


def test_reproject_applies_the_rotation():
    picture = panorama()
    picture[88:92, 178:182] = 1.0  # the picture's own centre
    angle = np.radians(10)
    turn = np.array(
        [[np.cos(angle), -np.sin(angle), 0], [np.sin(angle), np.cos(angle), 0], [0, 0, 1]]
    )
    grid = band.reproject(picture, turn, max_b=10, cell=1)
    # True l = 350 lands on the picture's centre once turned by +10 degrees.
    assert grid[9:11, 349:351].mean() == pytest.approx(1.0)
    assert grid[9:11, 0].max() == 0


def test_remove_stars_keeps_wide_features_and_wraps():
    pixels = np.zeros((40, 80), dtype=np.uint8)
    pixels[10, 40] = 255
    pixels[20:30, -5:] = 200
    pixels[20:30, :5] = 200
    out = band.remove_stars(band.Image.fromarray(pixels), size=5)
    assert out.shape == pixels.shape
    assert out[10, 40] == 0
    assert out[25, 0] == 200 and out[25, 79] == 200


def test_mask_objects_replaces_a_blob_with_its_surroundings():
    latitudes = band.cell_latitudes(max_b=10, cell=1)
    grid = np.full((latitudes.size, 360), 0.25)
    grid[9:11, 99:101] = 50.0
    out = band.mask_objects(grid, (("blob", 100, 0, 3),), max_b=10, cell=1, fill_sigma=4)
    assert out == pytest.approx(np.full_like(grid, 0.25))


def test_subtract_background_removes_a_glow_that_varies_with_longitude():
    latitudes = band.cell_latitudes(max_b=45, cell=1)
    glow = 2.0 + np.cos(np.radians(np.arange(360)))
    grid = np.tile(glow, (latitudes.size, 1))
    grid[45, :] += 1.0
    out = band.subtract_background(grid, max_b=45, cell=1, sigma_l=2)
    assert out[0] == pytest.approx(0, abs=0.01)
    assert out[45] == pytest.approx(1, abs=0.01)


def test_smooth_wraps_in_longitude_and_keeps_flux():
    latitudes = band.cell_latitudes(max_b=10, cell=1)
    grid = np.zeros((20, 360))
    grid[10, 0] = 1.0
    out = band.smooth(grid, latitudes, sigma_deg=2, cell=1)
    assert out[10, 359] == pytest.approx(out[10, 1])
    assert out[10, 359] > 0
    assert out.sum() == pytest.approx(1.0, rel=1e-3)


def test_resample_edges_sit_on_the_seam():
    grid = np.tile(np.arange(360.0), (90, 1))
    out = band.resample(grid, width=64, height=16, cell=1)
    assert out.shape == (16, 64)
    assert np.array_equal(out[:, 0], out[:, -1])
    # l = 0 is half way between the cells centred on 359.5 and 0.5.
    assert out[0, 0] == pytest.approx((359 + 0) / 2)


def test_taper_zeroes_the_edge_rows_only():
    out = band.taper(np.ones((71, 4)))
    assert not out[0].any() and not out[-1].any()
    assert (out[35] == 1).all()


def test_quantise_gives_evenly_spaced_levels():
    out = band.quantise(np.array([0.0, 1.5, 2.5, 3.5]), [1.0, 2.0, 3.0], softness=0)
    assert out.tolist() == [0, 85, 170, 255]


def test_quantise_softens_only_the_boundary():
    out = band.quantise(np.array([0.8, 1.0, 1.2]), [1.0], softness=0.1)
    assert out[0] == 0 and out[2] == 255
    assert out[1] in (127, 128)


def test_quantise_rejects_an_empty_sky():
    with pytest.raises(ValueError):
        band.quantise(np.zeros(4), [0.0])


def test_profile_averages_band_levels_near_the_plane_and_normalises():
    levels = np.full((71, 721), 85, dtype=np.uint8)
    levels[:, :10] = 255
    levels[0, :] = 255
    values = band.profile(levels)
    assert len(values) == 72
    assert values[0] == 1.0
    assert values[1] == pytest.approx(1 / 3)


def test_checked_in_profile_follows_the_drawn_levels():
    # With linear luminance Cygnus is about a tenth of the bulge, and a bulge near the horizon
    # would outrank Cygnus overhead as the search target.
    path = band.TOOL_DIR.parent.parent / "source-data" / "milky_way_profile.csv"
    values = np.loadtxt(path.read_text().splitlines()[2:], delimiter=",")
    cygnus = values[(values[:, 0] >= 65) & (values[:, 0] <= 85), 1]
    assert cygnus.min() > values[:, 1].max() / 3


def test_profile_csv_has_one_row_per_bin():
    lines = band.profile_csv(np.linspace(0, 1, 72)).splitlines()
    assert lines[0].startswith("# ")
    assert lines[1] == "l_deg,brightness"
    assert lines[2] == "0,0.0000"
    assert lines[-1] == "355,1.0000"
    assert len(lines) == 74


def test_fetch_rejects_a_file_with_the_wrong_checksum(tmp_path):
    (tmp_path / band.SOURCE_NAME).write_bytes(b"not the panorama")
    with pytest.raises(SystemExit):
        band.fetch(tmp_path)


def test_fetch_does_not_cache_a_bad_download(tmp_path, monkeypatch):
    monkeypatch.setattr(
        band.urllib.request, "urlopen", lambda *args, **kwargs: io.BytesIO(b"truncated")
    )
    with pytest.raises(SystemExit):
        band.fetch(tmp_path)
    assert not list(tmp_path.iterdir())
