import json
import tempfile
import unittest
from pathlib import Path

from snap_constellation_vertices import bundled_max_magnitude, load_overrides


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
