"""Tests for the pure steps of generate_band.py.

uv run --with pytest --with numpy==2.3.5 --with pillow==12.0.0 pytest tools/milky-way
"""

import numpy as np
import pytest

import generate_band as band


def record(ra="10.0", dec="20.0", bt="9.000", vt="8.000", observed=("11.0", "21.0")):
    fields = [""] * 32
    fields[2], fields[3] = ra, dec
    fields[17], fields[19] = bt, vt
    fields[24], fields[25] = observed
    return "|".join(fields)


def stars(*rows):
    l, b, v = np.array(rows, dtype=float).T
    return l, b, v


def test_v_magnitude_uses_colour_when_both_are_given():
    assert band.v_magnitude(9.0, 8.0) == pytest.approx(7.91)
    assert band.v_magnitude(None, 8.0) == 8.0
    assert band.v_magnitude(9.0, None) == 9.0
    assert band.v_magnitude(None, None) is None


def test_parse_star_reads_mean_position():
    assert band.parse_star(record()) == (10.0, 20.0, pytest.approx(7.91))


def test_parse_star_falls_back_to_observed_position():
    ra, dec, _ = band.parse_star(record(ra="   ", dec="   "))
    assert (ra, dec) == (11.0, 21.0)


def test_parse_star_without_magnitude_is_skipped():
    assert band.parse_star(record(bt="", vt="")) is None


def test_to_galactic_places_known_directions():
    # The galactic centre and the north galactic pole, J2000.
    l, b = band.to_galactic(np.array([266.405, 192.859]), np.array([-28.936, 27.128]))
    assert min(l[0], 360 - l[0]) == pytest.approx(0, abs=0.01)
    assert b[0] == pytest.approx(0, abs=0.01)
    assert b[1] == pytest.approx(90, abs=0.01)


def test_bin_flux_sums_per_square_degree_and_drops_bright_stars():
    grid = band.bin_flux(*stars((0.5, 0.5, 10), (0.6, 0.6, 10), (90.5, 0.5, 2)), max_b=2, cell=1)
    area = np.cos(np.radians(0.5))
    assert grid.shape == (4, 360)
    assert grid[1, 0] == pytest.approx(2e-4 / area)
    assert grid.sum() == pytest.approx(2e-4 / area)


def test_bin_flux_puts_north_first_and_ignores_stars_outside():
    grid = band.bin_flux(*stars((10, 1.5, 10), (10, -1.5, 10), (10, 30, 10)), max_b=2, cell=1)
    assert grid[0, 10] > 0 and grid[3, 10] > 0
    assert np.count_nonzero(grid) == 2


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


def test_profile_averages_near_the_plane_and_normalises():
    field = np.zeros((71, 721))
    field[35, :] = 1.0
    field[35, :10] = 2.0
    field[0, :] = 100.0
    values = band.profile(field)
    assert len(values) == 72
    assert values[0] == 1.0
    assert values[1] == pytest.approx(0.5)


def test_profile_csv_has_one_row_per_bin():
    lines = band.profile_csv(np.linspace(0, 1, 72)).splitlines()
    assert lines[0] == "l_deg,brightness"
    assert lines[1] == "0,0.0000"
    assert lines[-1] == "355,1.0000"
    assert len(lines) == 73


def test_checksums_cover_every_source_file():
    assert set(band.expected_checksums()) == set(band.SOURCE_FILES)
