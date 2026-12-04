#!/usr/bin/env python3
"""Tests for the figure checks in snap_constellation_vertices.py. Run: python3 -m unittest."""

import json
import tempfile
import unittest
from pathlib import Path

import snap_constellation_vertices as snap
from snap_constellation_vertices import bundled_max_magnitude, load_overrides


def figure(cid, *strokes):
    return {"constellations": [{"id": f"constellation/{cid}", "strokes": list(strokes)}]}


def a(ra, dec, star=None):
    return [ra, dec, star] if star else [ra, dec]


class FigureChecks(unittest.TestCase):
    def errors_of(self, check, data, *args):
        errors = []
        check(data, *args, errors)
        return errors

    def test_stroke_ending_on_the_seam_is_flagged(self):
        split = figure("pegasus", [a(360.0, 29.0), a(346.0, 28.0, "star/x")])
        self.assertEqual(len(self.errors_of(snap.check_seam, split)), 1)
        whole = figure("pegasus", [a(2.0, 29.0, "star/y"), a(346.0, 28.0, "star/x")])
        self.assertEqual(self.errors_of(snap.check_seam, whole), [])

    def test_repeated_edge_is_flagged_in_either_direction(self):
        data = figure(
            "ophiuchus",
            [a(1, 1, "star/p"), a(2, 2, "star/q")],
            [a(2, 2, "star/q"), a(1, 1, "star/p")],
        )
        self.assertEqual(len(self.errors_of(snap.check_edges, data)), 1)

    def test_zero_length_edge_is_flagged(self):
        data = figure("tucana", [a(1, 1, "star/p"), a(1, 1, "star/p")])
        self.assertEqual(len(self.errors_of(snap.check_edges, data)), 1)

    def test_figure_without_a_real_shape_is_flagged_unless_exempt(self):
        stub = figure("reticulum", [a(1, 89.5), a(1, 89.5)])
        self.assertEqual(len(self.errors_of(snap.check_shapes, stub, {})), 1)
        exempt = {"constellation/reticulum": {"reason": "x"}}
        self.assertEqual(self.errors_of(snap.check_shapes, stub, exempt), [])

    def test_stroke_of_another_constellations_stars_is_flagged(self):
        data = figure("draco", [a(1, 1, "star/p"), a(2, 2, "star/q")])
        owners = {"star/p": "UMi", "star/q": "UMi"}
        self.assertEqual(len(self.errors_of(snap.check_owners, data, owners)), 1)
        self.assertEqual(self.errors_of(snap.check_owners, data, {"star/p": "Dra"}), [])

    def test_snap_prefers_the_brighter_star_of_a_pair(self):
        stars = [("star/faint", 10.0, 10.0, 5.1), ("star/bright", 10.01, 10.0, 3.0)]
        self.assertEqual(snap.candidates(stars, 10.0, 10.0)[0][2], "star/bright")


class LoadOverridesTest(unittest.TestCase):
    def write(self, entries):
        f = tempfile.NamedTemporaryFile("w", suffix=".json", delete=False)
        json.dump({"vertices": entries}, f)
        f.close()
        self.addCleanup(Path(f.name).unlink)
        return Path(f.name)

    def test_duplicate_vertex_is_rejected(self):
        entry = {"id": "constellation/a", "stroke": 0, "vertex": 1, "reason": "x"}
        with self.assertRaisesRegex(ValueError, "duplicate override"):
            load_overrides(self.write([entry, dict(entry, reason="y")]))

    def test_distinct_vertices_load(self):
        a = {"id": "constellation/a", "stroke": 0, "vertex": 1, "reason": "x"}
        self.assertEqual(len(load_overrides(self.write([a, dict(a, vertex=2)]))), 2)


class CutoffTest(unittest.TestCase):
    def test_reads_loader_constant(self):
        self.assertEqual(bundled_max_magnitude(), 5.6)


if __name__ == "__main__":
    unittest.main()
