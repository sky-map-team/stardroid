import unittest
from datetime import datetime, timezone

import announcements as a


def msg(**kw):
    base = {"id": "x", "start": "2026-01-01T00:00:00Z", "end": "2026-01-02T00:00:00Z",
            "surfaces": ["widget"], "text": {"en": {"title": "t", "body": "b"}}}
    return {**base, **kw}


class AnnouncementsTest(unittest.TestCase):
    def test_validate_accepts_minimal(self):
        self.assertEqual(a.validate(msg()), [])

    def test_validate_rejects_missing_en_and_bad_window(self):
        problems = a.validate(msg(text={"de": {"title": "t"}}, end="2025-01-01T00:00:00Z"))
        self.assertTrue(any("en" in p for p in problems))
        self.assertTrue(any("after start" in p for p in problems))

    def test_desired_drops_expired_and_sorts_newest_first(self):
        now = datetime(2026, 1, 1, 12, tzinfo=timezone.utc)
        old = msg(id="old", end="2026-01-01T06:00:00Z")
        later = msg(id="later", start="2026-01-05T00:00:00Z", end="2026-01-06T00:00:00Z")
        ids = [m["id"] for m in a.desired([old, msg(), later], now)]
        self.assertEqual(ids, ["later", "x"])

    def test_wire_strips_repo_keys(self):
        self.assertNotIn("_file", a.wire(msg(_file="x")))

    def test_repo_is_valid(self):
        errors, _ = a.check_repo(a.load_repo())
        self.assertEqual(errors, [])


if __name__ == "__main__":
    unittest.main()
