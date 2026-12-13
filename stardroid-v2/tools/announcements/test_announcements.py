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
        for bad in ("2026-01-02", "2026-01-02T00:00:00", "20260102T000000Z", 5,
                    "2026-01-02T00:00:00+23:00", "2026-01-02T00:00:00+00:60",
                    "2026-01-02T00:00:00.1234567890123Z", "2026-01-02T00:00Z",
                    "0001-01-01T00:00:00+05:00", "9999-12-31T23:00:00-05:00"):
            with self.subTest(bad=bad):
                self.assertTrue(a.validate(msg(end=bad)))
        for good in ("2026-01-02T01:00:00+01:00", "2026-01-02T18:00:00+18:00",
                     "2026-01-02T00:00:00.123456789Z"):
            with self.subTest(good=good):
                self.assertEqual(a.validate(msg(end=good)), [])

    def test_rejects_bad_surfaces_actions_and_non_string_title(self):
        self.assertTrue(a.validate(msg(surfaces=["banner"])))
        self.assertTrue(a.validate(msg(surfaces=[["widget"]])))
        self.assertTrue(a.validate(msg(action="open_sky")))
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
        with self.assertRaisesRegex(SystemExit, "text differs"):
            a.plan_sync([msg()], [msg(text={"en": {"title": "t2", "body": "b"}})], NOW)

    def test_live_text_comparison_normalizes_tags(self):
        live = msg(text={"en": {"title": "t", "body": "b"}, "zh_hans": {"title": "z", "body": "z"}})
        repo = msg(text={"en": {"title": "t", "body": "b"}, "zh-Hans": {"title": "z", "body": "z"}})
        self.assertEqual(len(a.plan_sync([live], [repo], NOW)), 1)

    def test_refuses_to_drop_unexpired_live_message_missing_from_repo(self):
        with self.assertRaisesRegex(SystemExit, "would drop it"):
            a.plan_sync([msg(id="console")], [], NOW)
        with self.assertRaisesRegex(SystemExit, "no live message"):
            a.plan_sync([msg(id="console")], [], NOW, ["consloe"])
        self.assertEqual(a.plan_sync([msg(id="console")], [], NOW, ["console"]), [])
        self.assertEqual(a.plan_sync([msg(id="gone", end="2026-01-01T06:00:00Z")], [], NOW), [])

    def test_store_caps_messages(self):
        three = [msg(id=str(i)) for i in range(3)]
        self.assertTrue(a.store({}, three))
        with self.assertRaisesRegex(SystemExit, "devices use only"):
            a.store({}, three + [msg(id="3")])

    def test_remove_dry_run_never_writes(self):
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
                self.assertRaisesRegex(SystemExit, "changed while preparing"):
            a.main(["remove", "live", "--publish"])
        self.assertNotIn("PUT", calls)


def meta(mid, **kw):
    return {k: v for k, v in msg(id=mid, **kw).items() if k != "text"}


class RepoCase(unittest.TestCase):
    def make_repo(self, messages, strings, overlays=None):
        """A temp announcements/ dir patched in as a.ANN. strings=None leaves strings.json out."""
        d = Path(self.enterContext(tempfile.TemporaryDirectory()))
        (d / "messages").mkdir()
        (d / "i18n").mkdir()
        for name, m in messages.items():
            body = m if isinstance(m, str) else json.dumps(m)
            (d / "messages" / f"{name}.json").write_text(body)
        if strings is not None:
            (d / "i18n" / "strings.json").write_text(json.dumps(strings))
        for tag, s in (overlays or {}).items():
            (d / "i18n" / f"strings_{tag}.json").write_text(json.dumps(s))
        self.enterContext(mock.patch.object(a, "ANN", d))

    def repo(self, messages, strings, overlays=None):
        self.make_repo(messages, strings, overlays)
        messages, errors = a.load_repo()
        return errors + a.check_repo(messages)[0]


class RepoTest(RepoCase):

    def test_clean_repo(self):
        errors = self.repo({"m": meta("m")}, {"m.title": "t", "m.body": "b"})
        self.assertEqual(errors, [])

    def test_reports_bad_files_instead_of_raising(self):
        d = {"noid": {"start": "x"}, "m": {**meta("m"), "text": {}}}
        errors = self.repo(d, {"m.title": "t", "m.body": "b"})
        self.assertTrue(any("noid.json" in e for e in errors))
        self.assertTrue(any("text belongs" in e for e in errors))

    def test_reports_file_name_object_and_missing_body(self):
        bad = meta("m", action={"type": "search", "arg": "a", "object": "nope/nope"})
        errors = self.repo({"other": bad}, {"m.title": "t"})
        self.assertTrue(any("file name" in e for e in errors))
        self.assertTrue(any("nope/nope" in e for e in errors))
        self.assertTrue(any("no body" in e for e in errors))

    def test_reports_orphan_and_title_less_keys(self):
        errors = self.repo({"m": meta("m")}, {"m.title": "t", "m.body": "b"},
                           {"de": {"typo.title": "t", "m.body": "b"}})
        self.assertTrue(any("typo.title" in e for e in errors))
        self.assertTrue(any("body but no title" in e for e in errors))

    def test_duplicate_ids(self):
        errors = self.repo({"m": meta("m"), "n": meta("m")},
                           {"m.title": "t", "m.body": "b"})
        self.assertIn("duplicate id m", errors)

    def test_wrongly_typed_fields_are_reported_not_raised(self):
        errors = self.repo({"m": meta("m", action="open_sky"),
                            "n": meta("n", surfaces=[["widget"]]),
                            "o": meta("o", action={"type": "search", "arg": "a",
                                                        "object": ["q"]})},
                           {f"{i}.{f}": "x" for i in "mno" for f in ("title", "body")})
        self.assertTrue(any(e.startswith("m:") for e in errors))
        self.assertTrue(any(e.startswith("n:") for e in errors))
        self.assertTrue(any("object must be a string" in e for e in errors))

    def test_missing_strings_file_is_reported(self):
        self.assertTrue(any("strings.json" in e for e in self.repo({}, None)))

    def test_bad_overlays_are_reported(self):
        self.make_repo({}, {})
        i18n = a.ANN / "i18n"
        (i18n / "strings_en.json").write_text("{}")
        (i18n / "strings_de.json").write_text("[]")
        errors = a.load_repo()[1]
        self.assertTrue(any("strings_en.json" in e for e in errors))
        self.assertTrue(any("strings_de.json: must be a JSON object" in e for e in errors))

    def test_broken_file_does_not_cascade_into_orphan_keys(self):
        errors = self.repo({"m": "{not json"}, {"m.title": "t", "m.body": "b"},
                           {"de": {"m.title": "t", "m.body": "b"}})
        self.assertEqual(len(errors), 1)
        self.assertIn("messages/m.json", errors[0])

    def test_warns_on_missing_locale_and_object(self):
        self.make_repo({"m": meta("m", action={"type": "search", "arg": "a"})},
                       {"m.title": "t", "m.body": "b"})
        errors, warnings = a.check_repo(a.load_repo()[0])
        self.assertEqual(errors, [])
        self.assertTrue(any("no catalog id" in w for w in warnings))
        self.assertTrue(any("no text for" in w for w in warnings))

    def test_validate_command_reports_bad_window_instead_of_raising(self):
        self.make_repo({"m": meta("m", end="garbage")}, {"m.title": "t", "m.body": "b"})
        out = StringIO()
        with redirect_stdout(out), self.assertRaises(SystemExit) as cm:
            a.main(["validate"])
        self.assertEqual(cm.exception.code, 1)
        self.assertIn("error: m: start/end", out.getvalue())


class SyncCommandTest(RepoCase):
    def run_sync(self, *flags, end="2099-01-02T00:00:00Z", live=()):
        self.make_repo({"m": meta("m", start="2099-01-01T00:00:00Z", end=end)},
                       {"m.title": "t", "m.body": "b"})
        self.calls, self.bodies = [], []

        def fake_call(method, body=None, etag=None):
            self.calls.append(method)
            if body is not None:
                self.bodies.append(body)
            return template(*live), None

        with mock.patch.object(a, "call", fake_call), redirect_stdout(StringIO()):
            a.main(["sync", *flags])
        return self.calls

    def test_dry_run_only_reads(self):
        self.assertEqual(self.run_sync(), ["GET"])

    def test_publish_writes_the_repo_message_once(self):
        self.assertEqual(self.run_sync("--publish"), ["GET", "GET", "PUT"])
        self.assertEqual(len(self.bodies), 1)
        live = a.load(self.bodies[0])
        self.assertEqual([m["id"] for m in live], ["m"])
        self.assertEqual(live[0]["text"], {"en": {"title": "t", "body": "b"}})

    def test_allow_drop_lets_sync_drop_a_console_message(self):
        console = msg(id="console", end="2099-01-02T00:00:00Z")
        with self.assertRaisesRegex(SystemExit, "would drop it"):
            self.run_sync(live=[console])
        self.run_sync("--publish", "--allow-drop", "console", live=[console])
        self.assertEqual([m["id"] for m in a.load(self.bodies[0])], ["m"])

    def test_invalid_repo_fails_before_fetching(self):
        with self.assertRaisesRegex(SystemExit, "Repo is invalid"):
            self.run_sync(end="garbage")
        self.assertEqual(self.calls, [])


class ArgsTest(unittest.TestCase):
    def test_rejects_misplaced_arguments(self):
        for argv in (["sync", "x"], ["list", "--allow-drop", "x"]):
            with self.subTest(argv=argv), mock.patch("sys.stderr", StringIO()), \
                    self.assertRaises(SystemExit) as cm:
                a.main(argv)
            self.assertEqual(cm.exception.code, 2)


class RealRepoTest(unittest.TestCase):
    def test_repo_is_valid(self):
        messages, errors = a.load_repo()
        self.assertTrue(messages)
        self.assertEqual(errors + a.check_repo(messages)[0], [])


if __name__ == "__main__":
    unittest.main()
