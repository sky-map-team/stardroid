#!/usr/bin/env python3
"""Manage the Sky Map `announcements` Remote Config parameter from announcements/ in the repo.

`validate` runs offline. `sync` publishes what the repo says should be live; dry-run by default,
pass --publish to write. See announcements/README.md and docs/design/remote-announcements.md.
"""
import argparse
import json
import re
import subprocess
import sys
import tomllib
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

PROJECT = "sky-map-1286"
URL = f"https://firebaseremoteconfig.googleapis.com/v1/projects/{PROJECT}/remoteConfig"
KEY = "announcements"
FLAG = "announcements_v2_enabled"
SURFACES = {"notification", "widget", "interstitial"}
MAX_MESSAGES = 3  # matches AnnouncementParser.MAX_MESSAGES
SCHEMA_VERSION = 1
ROOT = Path(__file__).resolve().parents[2]
ANN = ROOT / "announcements"
# Meant never to be looser than kotlinx.datetime's Instant.parse (offsets up to 18:00, at most
# 9 fractional digits); stricter in requiring seconds. fromisoformat alone is looser, so this
# carries the rule.
INSTANT = re.compile(
    r"\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])T([01]\d|2[0-3]):[0-5]\d:[0-5]\d(\.\d{1,9})?"
    r"(Z|[+-](0\d|1[0-7]):[0-5]\d|[+-]18:00)",
    re.ASCII,
)


def token():
    out = subprocess.run(
        ["gcloud", "auth", "print-access-token"], capture_output=True, text=True
    )
    if out.returncode != 0:
        sys.exit(f"gcloud auth failed: {out.stderr.strip()}\nRun: gcloud auth login")
    return out.stdout.strip()


def call(method, body=None, etag=None):
    # User credentials need an explicit quota project, or the API answers 403 ("API not enabled"
    # / "no quota project"). Needs serviceusage.services.use on the project.
    headers = {
        "Authorization": f"Bearer {token()}",
        "Accept-Encoding": "identity",
        "x-goog-user-project": PROJECT,
    }
    data = None
    if body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json; UTF8"
        headers["If-Match"] = etag or "*"
    req = urllib.request.Request(URL, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req) as resp:
            return json.loads(resp.read() or b"{}"), resp.headers.get("ETag")
    except urllib.error.HTTPError as e:
        sys.exit(f"HTTP {e.code} from Remote Config: {e.read().decode()[:500]}")


def parse_instant(s):
    if not isinstance(s, str) or not INSTANT.fullmatch(s):
        raise ValueError("not an ISO-8601 instant with an offset")
    try:
        return datetime.fromisoformat(s.replace("Z", "+00:00")).astimezone(timezone.utc)
    except OverflowError as e:  # an offset pushing year 1 or 9999 out of range
        raise ValueError(str(e)) from e


def nonblank(v):
    return isinstance(v, str) and bool(v.strip())


def validate(msg):
    """At least as strict as AnnouncementParser; returns a list of problems."""
    if not isinstance(msg, dict):
        return ["a message must be a JSON object"]
    problems = []
    if not nonblank(msg.get("id")):
        problems.append("id must be a non-empty string")
    try:
        start, end = parse_instant(msg.get("start")), parse_instant(msg.get("end"))
        if end <= start:
            problems.append("end must be after start")
    except ValueError:
        problems.append("start/end must be ISO-8601 instants, e.g. 2026-10-03T16:00:00Z")
    surfaces = msg.get("surfaces")
    if not isinstance(surfaces, list) or not surfaces:
        problems.append("surfaces must be a non-empty list")
    else:
        unknown = [s for s in surfaces if not isinstance(s, str) or s not in SURFACES]
        if unknown:
            problems.append(f"unknown surfaces {unknown}; allowed: {sorted(SURFACES)}")
    text = msg.get("text")
    if not isinstance(text, dict) or not text:
        problems.append("text must map language tags to {title, body}")
    else:
        for tag, t in text.items():
            if not isinstance(t, dict) or not nonblank(t.get("title")):
                problems.append(f"text[{tag}] needs a non-empty title")
            elif not isinstance(t.get("body", ""), str):
                problems.append(f"text[{tag}] body must be a string")
        if "en" not in {norm_tag(k) for k in text}:
            problems.append("text must include an 'en' fallback")
    action = msg.get("action")
    if action is not None:
        if not isinstance(action, dict) or action.get("type") not in ("open_sky", "search"):
            problems.append("action.type must be open_sky or search")
        elif action["type"] == "search" and not nonblank(action.get("arg")):
            problems.append("a search action needs an arg")
    return problems


def norm_tag(tag):
    # AnnouncementParser normalizes tags the same way.
    return tag.strip().replace("_", "-").lower()


def norm_text(text):
    return {norm_tag(k): v for k, v in text.items()}


def by_start(messages):
    return sorted(messages, key=lambda m: parse_instant(m["start"]), reverse=True)


def payload(messages):
    return json.dumps({"v": SCHEMA_VERSION, "messages": messages}, ensure_ascii=False,
                      separators=(",", ":"))


def load(template):
    param = template.get("parameters", {}).get(KEY)
    raw = (param or {}).get("defaultValue", {}).get("value", "")
    if not raw.strip():
        return []
    doc = json.loads(raw)
    if doc.get("v") != SCHEMA_VERSION:
        sys.exit(f"Live payload has schema v={doc.get('v')}; this tool writes v={SCHEMA_VERSION}")
    return doc.get("messages", [])


def store(template, messages):
    # Newest start first and capped, like the app, so what we publish is what devices keep.
    messages = by_start(messages)
    if len(messages) > MAX_MESSAGES:
        sys.exit(
            f"{len(messages)} messages would be live but devices use only {MAX_MESSAGES}. "
            "End-date or remove one first."
        )
    value = payload(messages)
    params = template.setdefault("parameters", {})
    params[KEY] = {
        **params.get(KEY, {}),
        "defaultValue": {"value": value},
        "valueType": "STRING",
        "description": "Remote announcements (see docs/design/remote-announcements.md)",
    }
    return value


def set_flag(template, on):
    params = template.setdefault("parameters", {})
    params[FLAG] = {
        **params.get(FLAG, {}),
        "defaultValue": {"value": "true" if on else "false"},
        "valueType": "BOOLEAN",
    }


def summarize(messages):
    if not messages:
        print("  (no messages)")
    for m in messages:
        print(f"  {m['id']}  {m['start']} -> {m['end']}  surfaces={m['surfaces']}  "
              f"min_version={m.get('min_version', 0)}  action={m.get('action', 'open_sky')}")
        for tag, t in m["text"].items():
            print(f"      [{tag}] {t['title']} — {t.get('body', '')}")


def where(path):
    return f"{path.parent.name}/{path.name}"


def read_json(path, errors):
    try:
        doc = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as e:
        errors.append(f"{where(path)}: unreadable ({e})")
        return None
    if not isinstance(doc, dict):
        errors.append(f"{where(path)}: must be a JSON object")
        return None
    return doc


def load_repo():
    """Every message in announcements/ with its text attached, plus any load errors."""
    errors = []
    i18n = ANN / "i18n"
    strings = {"en": read_json(i18n / "strings.json", errors) or {}}
    for f in sorted(i18n.glob("strings_*.json")):
        tag = f.stem[len("strings_"):]
        if tag == "en":
            errors.append(f"{where(f)}: English lives in strings.json")
            continue
        strings[tag] = read_json(f, errors) or {}
    messages = []
    broken = set()  # stems of files that failed to load; their keys aren't orphans
    for f in sorted((ANN / "messages").glob("*.json")):
        msg = read_json(f, errors)
        if msg is not None and not nonblank(msg.get("id")):
            errors.append(f"{where(f)}: id must be a non-empty string")
            msg = None
        if msg is None:
            broken.add(f.stem)
            continue
        if "text" in msg:
            errors.append(f"{where(f)}: text belongs in announcements/i18n, not the message file")
        msg["_file"] = f.stem
        msg["text"] = {
            tag: {"title": s[f"{msg['id']}.title"], "body": s.get(f"{msg['id']}.body", "")}
            for tag, s in strings.items()
            if f"{msg['id']}.title" in s
        }
        messages.append(msg)
    ids = {m["id"] for m in messages}
    for tag, s in strings.items():
        for key in s:
            mid, _, field = key.rpartition(".")
            if mid in broken:
                continue
            if mid not in ids or field not in ("title", "body"):
                errors.append(f"[{tag}] key {key!r} matches no message's title or body")
            elif field == "body" and f"{mid}.title" not in s:
                errors.append(f"[{tag}] {mid} has a body but no title")
    return messages, errors


def catalog_ids():
    objects = ROOT / "source-data" / "objects.json"
    return set(json.loads(objects.read_text(encoding="utf-8"))["objects"])


def primary_locales():
    cfg = tomllib.loads((ROOT / ".tmconfig.toml").read_text(encoding="utf-8"))
    return set(cfg["app"]["primary_languages"])


def check_repo(messages):
    """Repo-only rules on top of the app parser's. Returns (errors, warnings)."""
    errors, warnings = [], []
    ids = [m["id"] for m in messages]
    for dup in sorted({i for i in ids if ids.count(i) > 1}):
        errors.append(f"duplicate id {dup}")
    known = catalog_ids()
    primary = primary_locales() - {"en-GB"}  # en-GB falls back to en
    for m in messages:
        name = m["id"]
        for p in validate(m):
            errors.append(f"{name}: {p}")
        if m["_file"] != m["id"]:
            errors.append(f"{name}: file name {m['_file']}.json must match the id")
        action = m.get("action")
        action = action if isinstance(action, dict) else {}  # validate() reports a bad one
        obj = action.get("object")
        if action.get("type") == "search" and action.get("arg") and not obj:
            warnings.append(f"{name}: search action has no catalog id (object)")
        if obj is not None and not isinstance(obj, str):
            errors.append(f"{name}: action.object must be a string")
        elif obj and obj not in known:
            errors.append(f"{name}: object {action['object']!r} is not in source-data/objects.json")
        for tag, t in m["text"].items():
            if not nonblank(t.get("body")):
                errors.append(f"{name}: [{tag}] has a title but no body")
        missing = sorted(primary - set(m["text"]))
        if missing:
            warnings.append(f"{name}: no text for {', '.join(missing)}")
    return errors, warnings


def wire(m):
    return {k: v for k, v in m.items() if not k.startswith("_")}


def desired(messages, now):
    return by_start(wire(m) for m in messages if parse_instant(m["end"]) > now)


def plan_sync(live, repo, now, allow_drop=()):
    """The messages sync would publish, or SystemExit naming why it refuses."""
    messages = desired(repo, now)
    live = [m for m in live if not validate(m)]  # devices drop the rest anyway
    shipped = {m["id"]: m for m in live}
    for m in messages:
        old = shipped.get(m["id"])
        if old and norm_text(old["text"]) != norm_text(m["text"]):
            sys.exit(f"{m['id']}: text differs from what is live. Ids are never reused; "
                     "a correction needs a new id.")
    in_repo = {m["id"] for m in repo}
    for unknown in sorted(set(allow_drop) - {m["id"] for m in live}):
        sys.exit(f"--allow-drop {unknown}: no live message has that id")
    for m in live:
        if m["id"] not in in_repo and m["id"] not in allow_drop and parse_instant(m["end"]) > now:
            sys.exit(f"{m['id']} is live and not in the repo, so sync would drop it. Add it to "
                     f"the repo, or pass --allow-drop {m['id']} if that is intended.")
    return messages


def report(errors, warnings):
    for w in warnings:
        print(f"warning: {w}")
    for e in errors:
        print(f"error: {e}")


def cmd_validate():
    messages, errors = load_repo()
    check_errors, warnings = check_repo(messages)
    errors += check_errors
    live = desired((m for m in messages if not validate(m)), datetime.now(timezone.utc))
    if len(live) > MAX_MESSAGES:
        # A warning, not an error: it depends on today's date, and sync refuses it anyway.
        warnings.append(f"{len(live)} messages are current or upcoming; devices use "
                        f"{MAX_MESSAGES}, so sync will refuse until one ends")
    report(errors, warnings)
    print(f"{len(messages)} messages, {len(live)} current or upcoming, "
          f"{len(payload(live).encode())} bytes if built now")
    sys.exit(1 if errors else 0)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("command", choices=["validate", "sync", "list", "remove", "enable", "disable"])
    ap.add_argument("arg", nargs="?", help="message id for remove")
    ap.add_argument("--publish", action="store_true", help="actually write (default: dry run)")
    ap.add_argument("--allow-drop", action="append", default=[], metavar="ID",
                    help="let sync drop this live message that is not in the repo")
    args = ap.parse_args(argv)
    cmd = args.command
    if args.arg is not None and cmd != "remove":
        ap.error(f"{cmd} takes no message id")
    if args.allow_drop and cmd != "sync":
        ap.error("--allow-drop only applies to sync")

    if cmd == "validate":
        cmd_validate()

    repo = None
    if cmd == "sync":
        repo, errors = load_repo()
        check_errors, warnings = check_repo(repo)
        errors += check_errors
        report([], warnings)
        if errors:
            sys.exit("Repo is invalid:\n  - " + "\n  - ".join(errors))

    template, etag = call("GET")
    messages = load(template)

    if cmd == "list":
        flag = template.get("parameters", {}).get(FLAG, {}).get("defaultValue", {})
        print(f"Flag {FLAG} = {flag.get('value', '(unset)')}")
        summarize(messages)
        return

    before = list(messages)
    if cmd == "sync":
        messages = plan_sync(before, repo, datetime.now(timezone.utc), args.allow_drop)
    elif cmd == "remove":
        if not args.arg or not any(m["id"] == args.arg for m in messages):
            sys.exit(f"No live message with id {args.arg!r}")
        messages = [m for m in messages if m["id"] != args.arg]

    if cmd in ("enable", "disable"):
        set_flag(template, cmd == "enable")
        print(f"{FLAG} -> {'true' if cmd == 'enable' else 'false'}")
    else:
        value = store(template, messages)
        print(f"Payload size: {len(value.encode())} bytes")
        print("Before:")
        summarize(before)
        print("After:")
        summarize(by_start(messages))

    if not args.publish:
        print("\nDRY RUN — nothing was published. Re-run with --publish to apply.")
        return
    # Remote Config's GET does not return an ETag here, so If-Match can't guard the write.
    # Re-read and compare the template version instead: if someone (e.g. the console) published
    # since we read it, abort rather than overwrite their change. Small race window remains.
    current, _ = call("GET")
    if current.get("version", {}).get("versionNumber") != template.get("version", {}).get(
        "versionNumber"
    ):
        sys.exit("Remote Config changed while preparing this publish. Re-run to start from the "
                 "latest version.")
    call("PUT", template, etag)
    print("\nPublished. Devices pick it up on their next Remote Config fetch (up to ~12 h).")


if __name__ == "__main__":
    main()
