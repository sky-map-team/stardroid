#!/usr/bin/env python3
"""Manage the Sky Map `announcements` Remote Config parameter from announcements/ in the repo.

`validate` runs offline. `sync` publishes what the repo says should be live; dry-run by default,
pass --publish to write. See announcements/README.md and docs/design/remote-announcements.md.
"""
import argparse
import json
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
    if not isinstance(s, str):
        raise ValueError("not a string")
    return datetime.fromisoformat(s.replace("Z", "+00:00")).astimezone(timezone.utc)


def validate(msg):
    """Same acceptance rules as AnnouncementParser; returns a list of problems."""
    problems = []
    if not isinstance(msg.get("id"), str) or not msg["id"].strip():
        problems.append("id must be a non-empty string")
    try:
        start, end = parse_instant(msg.get("start")), parse_instant(msg.get("end"))
        if end <= start:
            problems.append("end must be after start")
    except (ValueError, TypeError):
        problems.append("start/end must be ISO-8601 instants, e.g. 2026-10-03T16:00:00Z")
    surfaces = msg.get("surfaces")
    if not isinstance(surfaces, list) or not surfaces:
        problems.append("surfaces must be a non-empty list")
    else:
        unknown = [s for s in surfaces if s not in SURFACES]
        if unknown:
            problems.append(f"unknown surfaces {unknown}; allowed: {sorted(SURFACES)}")
    text = msg.get("text")
    if not isinstance(text, dict) or not text:
        problems.append("text must map language tags to {title, body}")
    else:
        for tag, t in text.items():
            if not isinstance(t, dict) or not str(t.get("title", "")).strip():
                problems.append(f"text[{tag}] needs a non-empty title")
        if "en" not in {k.lower() for k in text}:
            problems.append("text must include an 'en' fallback")
    action = msg.get("action")
    if action is not None:
        if not isinstance(action, dict) or action.get("type") not in ("open_sky", "search"):
            problems.append("action.type must be open_sky or search")
        elif action["type"] == "search" and not str(action.get("arg", "")).strip():
            problems.append("a search action needs an arg")
    return problems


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
    messages = sorted(messages, key=lambda m: m["start"], reverse=True)
    if len(messages) > MAX_MESSAGES:
        sys.exit(
            f"{len(messages)} messages would be live but devices use only {MAX_MESSAGES}. "
            "Remove or prune one first."
        )
    value = json.dumps({"v": SCHEMA_VERSION, "messages": messages}, ensure_ascii=False,
                       separators=(",", ":"))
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
        print(f"  {m['id']}  {m['start']} -> {m['end']}  surfaces={m['surfaces']}")
        for tag, t in m["text"].items():
            print(f"      [{tag}] {t['title']} — {t.get('body', '')}")


def read_strings(path):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}


def locale_overlays():
    """{tag: {key: text}} from announcements/i18n/strings_<tag>.json."""
    out = {}
    for f in sorted((ANN / "i18n").glob("strings_*.json")):
        out[f.stem[len("strings_"):]] = read_strings(f)
    return out


def load_repo():
    """Assemble every message in announcements/messages/ with its text map attached."""
    en = read_strings(ANN / "i18n" / "strings.json")
    overlays = locale_overlays()
    messages = []
    for f in sorted((ANN / "messages").glob("*.json")):
        msg = json.loads(f.read_text(encoding="utf-8"))
        msg["_file"] = f.stem
        text = {}
        for tag, strings in [("en", en), *overlays.items()]:
            title = strings.get(f"{msg['id']}.title")
            if title is not None:
                text[tag] = {"title": title, "body": strings.get(f"{msg['id']}.body", "")}
        msg["text"] = text
        messages.append(msg)
    return messages


def catalog_ids():
    return set(json.loads((ROOT / "source-data" / "objects.json").read_text(encoding="utf-8"))["objects"])


def primary_locales():
    cfg = tomllib.loads((ROOT / ".tmconfig.toml").read_text(encoding="utf-8"))
    return set(cfg["app"]["primary_languages"])


def check_repo(messages):
    """Repo-only rules on top of the app parser's. Returns (errors, warnings)."""
    errors, warnings = [], []
    ids = [m["id"] for m in messages]
    for dup in {i for i in ids if ids.count(i) > 1}:
        errors.append(f"duplicate id {dup}")
    known = catalog_ids()
    primary = primary_locales() - {"en-GB"}  # en-GB falls back to en
    for m in messages:
        name = m["id"]
        for p in validate(m):
            errors.append(f"{name}: {p}")
        if m["_file"] != m["id"]:
            errors.append(f"{name}: file name {m['_file']}.json must match the id")
        action = m.get("action") or {}
        if action.get("type") == "search" and action.get("arg") and not action.get("object"):
            warnings.append(f"{name}: search action has no catalog id (object)")
        if action.get("object") and action["object"] not in known:
            errors.append(f"{name}: object {action['object']!r} is not in source-data/objects.json")
        for tag, t in m["text"].items():
            if not str(t.get("body", "")).strip():
                errors.append(f"{name}: [{tag}] has a title but no body")
        missing = sorted(primary - set(m["text"]))
        if missing:
            warnings.append(f"{name}: no text for {', '.join(missing)}")
    return errors, warnings


def wire(m):
    """The message as the app reads it: no repo-only keys."""
    return {k: v for k, v in m.items() if not k.startswith("_")}


def desired(messages, now):
    return sorted(
        (wire(m) for m in messages if parse_instant(m["end"]) > now),
        key=lambda m: m["start"], reverse=True,
    )


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("command", choices=["validate", "sync", "list", "remove", "enable", "disable"])
    ap.add_argument("arg", nargs="?", help="message id for remove")
    ap.add_argument("--publish", action="store_true", help="actually write (default: dry run)")
    args = ap.parse_args()
    cmd = args.command

    if cmd == "validate":
        messages = load_repo()
        errors, warnings = check_repo(messages)
        for w in warnings:
            print(f"warning: {w}")
        for e in errors:
            print(f"error: {e}")
        live = desired(messages, datetime.now(timezone.utc))
        if len(live) > MAX_MESSAGES:
            errors.append(f"{len(live)} messages are current or upcoming; devices use {MAX_MESSAGES}")
            print(f"error: {errors[-1]}")
        size = len(json.dumps({"v": SCHEMA_VERSION, "messages": live}, ensure_ascii=False))
        print(f"{len(messages)} messages, {len(live)} current or upcoming, {size} chars if built now")
        sys.exit(1 if errors else 0)

    template, etag = call("GET")
    messages = load(template)

    if cmd == "list":
        print(f"Flag {FLAG} = {template.get('parameters', {}).get(FLAG, {}).get('defaultValue', {}).get('value', '(unset)')}")
        summarize(messages)
        return

    before = list(messages)
    if cmd == "sync":
        repo = load_repo()
        errors, warnings = check_repo(repo)
        for w in warnings:
            print(f"warning: {w}")
        if errors:
            sys.exit("Repo is invalid:\n  - " + "\n  - ".join(errors))
        messages = desired(repo, datetime.now(timezone.utc))
        shipped = {m["id"]: m for m in before}
        for m in messages:
            old = shipped.get(m["id"])
            if old and old["text"] != m["text"]:
                sys.exit(f"{m['id']}: text differs from what is live. Ids are never reused; "
                         "a correction needs a new id.")
    elif cmd == "remove":
        if not args.arg or not any(m["id"] == args.arg for m in messages):
            sys.exit(f"No live message with id {args.arg!r}")
        messages = [m for m in messages if m["id"] != args.arg]
    elif cmd in ("enable", "disable"):
        set_flag(template, cmd == "enable")

    if cmd not in ("enable", "disable"):
        value = store(template, messages)
        print(f"Payload size: {len(value)} chars")
        print("Before:")
        summarize(before)
        print("After:")
        summarize(messages)
    else:
        print(f"{FLAG} -> {'true' if cmd == 'enable' else 'false'}")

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
