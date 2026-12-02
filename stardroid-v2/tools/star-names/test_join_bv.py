#!/usr/bin/env python3
"""Guards the stars.csv `bv` column: it must match what join_bv.py produces from the checked-in
BSC5 extract, keep its coverage, and stay in the physical B-V range."""

import csv
import unittest
from pathlib import Path

import join_bv

SOURCE_DATA = join_bv.HERE.parent.parent / "source-data"
MIN_COVERAGE = 5862  # matched stars at the time of W10; a drop means the HR join regressed


class JoinBvTest(unittest.TestCase):
    def setUp(self):
        with (SOURCE_DATA / "stars.csv").open(encoding="utf-8", newline="") as f:
            self.rows = list(csv.DictReader(f))

    def test_column_and_coverage_report_are_up_to_date(self):
        csv_text, report = join_bv.join_bv(SOURCE_DATA)
        self.assertEqual((SOURCE_DATA / "stars.csv").read_text(encoding="utf-8"), csv_text)
        self.assertEqual(join_bv.COVERAGE_FILE.read_text(encoding="utf-8"), report)

    def test_coverage_does_not_regress(self):
        self.assertEqual(len(self.rows), 5998)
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


if __name__ == "__main__":
    unittest.main()
