#!/usr/bin/env python3
"""Guards the stars.csv `bv` column and BSC5 positions: it must match what join_bv.py produces from the checked-in
BSC5 extract, keep its coverage, and stay in the physical B-V range."""

import csv
import tempfile
import unittest
from pathlib import Path

import join_bv
import update_positions
from augment_names import read_bsc5

SOURCE_DATA = join_bv.HERE.parent.parent / "source-data"
MIN_COVERAGE = 5864  # matched stars after the position update; a drop means the HR join regressed


class JoinBvTest(unittest.TestCase):
    def setUp(self):
        with (SOURCE_DATA / "stars.csv").open(encoding="utf-8", newline="") as f:
            self.rows = list(csv.DictReader(f))

    def test_column_and_coverage_report_are_up_to_date(self):
        csv_text, report = join_bv.join_bv(SOURCE_DATA)
        self.assertEqual((SOURCE_DATA / "stars.csv").read_text(encoding="utf-8"), csv_text)
        self.assertEqual(join_bv.COVERAGE_FILE.read_text(encoding="utf-8"), report)

    def test_positions_are_up_to_date(self):
        csv_text, report, _ = update_positions.update_positions(SOURCE_DATA)
        self.assertEqual((SOURCE_DATA / "stars.csv").read_text(encoding="utf-8"), csv_text)
        self.assertEqual(update_positions.UNMATCHED_FILE.read_text(encoding="utf-8"), report)

    def test_coverage_does_not_regress(self):
        covered = sum(1 for r in self.rows if r["bv"])
        self.assertGreaterEqual(covered, MIN_COVERAGE)

    def test_values_are_plausible(self):
        for r in self.rows:
            if r["bv"]:
                self.assertTrue(-0.5 <= float(r["bv"]) <= 4.0, r)

    def test_known_stars(self):
        bv = {r["id"]: r["bv"] for r in self.rows}
        self.assertEqual(bv["star/sirius"], "0.00")
        self.assertAlmostEqual(float(bv["star/betelgeuse"]), 1.85, places=2)
        self.assertAlmostEqual(float(bv["star/rigel"]), -0.03, places=2)

    def test_blank_bv_parses_as_none(self):
        # cols 1-4 HR, 21-28 RA, 29-35 Dec, 36-40 Vmag, 41-45 B-V
        base = "   1" + " " * 16 + "000000.0+000000" + " 5.00"
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / "bsc.txt"
            path.write_text(base + "     \n" + base + " 0.50\n", encoding="utf-8")
            blank, measured = read_bsc5(path)
        self.assertIsNone(blank.bv)
        self.assertEqual(measured.bv, 0.5)


if __name__ == "__main__":
    unittest.main()
