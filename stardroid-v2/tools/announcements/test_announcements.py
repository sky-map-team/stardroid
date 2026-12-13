import json
import tempfile
import unittest
from contextlib import redirect_stdout
from datetime import datetime, timezone
from io import StringIO
from pathlib import Path
from unittest import mock

import announcements as a

NOW = datetime(2026, 1, 1, 12, tzinfo=timezone.utc)


def msg(**kw):
    base = {"id": "x", "start": "2026-01-01T00:00:00Z", "end": "2026-01-02T00:00:00Z",
            "surfaces": ["widget"], "text": {"en": {"title": "t", "body": "b"}}}
    return {**base, **kw}


def template(*messages):
    return {"version": {"versionNumber": "7"},
            "parameters": {a.KEY: {"defaultValue": {"value": a.payload(list(messages))}}}}


class ValidateTest(unittest.TestCase):
    def test_accepts_minimal(self):
        self.assertEqual(a.validate(msg()), [])

    def test_rejects_missing_en_and_bad_window(self):
        problems = a.validate(msg(text={"de": {"title": "t"}}, end="2025-01-01T00:00:00Z"))
        self.assertTrue(any("en" in p for p in problems))
        self.assertTrue(any("after start" in p for p in problems))

    def test_rejects_instants_the_app_would_drop(self):
        for bad in ("2026-01-02", "2026-01-02T00:00:00", "20260102T000000Z", 5):
            with self.subTest(bad=bad):
                self.assertTrue(a.validate(msg(end=bad)))
        self.assertEqual(a.validate(msg(end="2026-01-02T01:00:00+01:00")), [])

    def test_rejects_bad_surfaces_actions_and_non_string_title(self):
        self.assertTrue(a.validate(msg(surfaces=["banner"])))
        self.assertTrue(a.validate(msg(action={"type": "search"})))
        self.assertTrue(a.validate(msg(text={"en": {"title": 5, "body": "b"}})))

    def test_en_fallback_tag_is_normalized(self):
        self.assertEqual(a.validate(msg(text={"EN": {"title": "t", "body": "b"}})), [])


class SyncTest(unittest.TestCase):
    def test_desired_drops_expired_and_sorts_by_instant(self):
        old = msg(id="old", end="2026-01-01T06:00:00Z")
        # 02:00+01:00 is 01:00Z: later than x's start, though it sorts first as a string.
        offset = msg(id="offset", start="2026-01-01T02:00:00+01:00")
        ids = [m["id"] for m in a.desired([old, msg(), offset], NOW)]
        self.assertEqual(ids, ["offset", "x"])

    def test_wire_strips_repo_keys(self):
        self.assertNotIn("_file", a.wire(msg(_file="x")))

    def test_refuses_to_change_live_text(self):
        with self.assertRaises(SystemExit):
            a.plan_sync([msg()], [msg(text={"en": {"title": "t2", "body": "b"}})], NOW)

    def test_live_text_comparison_normalizes_tags(self):
        live = msg(text={"en": {"title": "t", "body": "b"}, "zh_hans": {"title": "z", "body": "z"}})
        repo = msg(text={"en": {"title": "t", "body": "b"}, "zh-Hans": {"title": "z", "body": "z"}})
        self.assertEqual(len(a.plan_sync([live], [repo], NOW)), 1)

    def test_refuses_to_drop_unexpired_live_message_missing_from_repo(self):
        with self.assertRaises(SystemExit):
            a.plan_sync([msg(id="console")], [], NOW)
        self.assertEqual(a.plan_sync([msg(id="console")], [], NOW, ["console"]), [])
        self.assertEqual(a.plan_sync([msg(id="gone", end="2026-01-01T06:00:00Z")], [], NOW), [])

    def test_store_caps_messages(self):
        three = [msg(id=str(i)) for i in range(3)]
        self.assertTrue(a.store({}, three))
        with self.assertRaises(SystemExit):
            a.store({}, three + [msg(id="3")])

    def test_dry_run_never_writes(self):
        calls = []

        def fake_call(method, body=None, etag=None):
            calls.append(method)
            return template(msg(id="live")), None

        with mock.patch.object(a, "call", fake_call), redirect_stdout(StringIO()):
            a.main(["remove", "live"])
        self.assertEqual(calls, ["GET"])

    def test_publish_aborts_if_template_changed(self):
        versions = iter(["7", "8"])
        calls = []

        def fake_call(method, body=None, etag=None):
            calls.append(method)
            t = template(msg(id="live"))
            t["version"]["versionNumber"] = next(versions)
            return t, None

        with mock.patch.object(a, "call", fake_call), redirect_stdout(StringIO()), \
                self.assertRaises(SystemExit):
            a.main(["remove", "live", "--publish"])
        self.assertNotIn("PUT", calls)


class RepoTest(unittest.TestCase):
    def repo(self, messages, strings, overlays=None):
        d = Path(self.enterContext(tempfile.TemporaryDirectory()))
        (d / "messages").mkdir()
        (d / "i18n").mkdir()
        for name, m in messages.items():
            (d / "messages" / f"{name}.json").write_text(json.dumps(m))
        (d / "i18n" / "strings.json").write_text(json.dumps(strings))
        for tag, s in (overlays or {}).items():
            (d / "i18n" / f"strings_{tag}.json").write_text(json.dumps(s))
        self.enterContext(mock.patch.object(a, "ANN", d))
        messages, errors = a.load_repo()
        return errors + a.check_repo(messages)[0]

    def meta(self, mid, **kw):
        return {k: v for k, v in msg(id=mid, **kw).items() if k != "text"}

    def test_clean_repo(self):
        errors = self.repo({"m": self.meta("m")}, {"m.title": "t", "m.body": "b"})
        self.assertEqual(errors, [])

    def test_reports_bad_files_instead_of_raising(self):
        d = {"noid": {"start": "x"}, "m": {**self.meta("m"), "text": {}}}
        errors = self.repo(d, {"m.title": "t", "m.body": "b"})
        self.assertTrue(any("noid.json" in e for e in errors))
        self.assertTrue(any("text belongs" in e for e in errors))

    def test_reports_file_name_object_and_missing_body(self):
        meta = self.meta("m", action={"type": "search", "arg": "a", "object": "nope/nope"})
        errors = self.repo({"other": meta}, {"m.title": "t"})
        self.assertTrue(any("file name" in e for e in errors))
        self.assertTrue(any("nope/nope" in e for e in errors))
        self.assertTrue(any("no body" in e for e in errors))

    def test_reports_orphan_and_title_less_keys(self):
        errors = self.repo({"m": self.meta("m")}, {"m.title": "t", "m.body": "b"},
                           {"de": {"typo.title": "t", "m.body": "b"}})
        self.assertTrue(any("typo.title" in e for e in errors))
        self.assertTrue(any("body but no title" in e for e in errors))

    def test_duplicate_ids(self):
        errors = self.repo({"m": self.meta("m"), "n": self.meta("m")},
                           {"m.title": "t", "m.body": "b"})
        self.assertIn("duplicate id m", errors)


class RealRepoTest(unittest.TestCase):
    def test_repo_is_valid(self):
        messages, errors = a.load_repo()
        self.assertEqual(errors + a.check_repo(messages)[0], [])


if __name__ == "__main__":
    unittest.main()
