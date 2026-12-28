#!/usr/bin/env python3
# Copyright (c) 2026 Penterakt LLC.
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation, either version 3 of the License, or
# (at your option) any later version.
"""Move string resources from one tm source to another, in every locale, keeping tm's state.

Phase 5 of the iOS port moves screens from :app to :shared:ui one at a time, and each brings its
strings from app/src/main/res to shared/ui/src/commonMain/res (D136). A move has three parts,
and missing any of them makes tm see every moved translation as new or stale:

- the <string>, <string-array> and <plurals> elements, in every values* folder;
- tm's `<!-- tm:omitted name="..." -->` markers for those names (strings identical to English);
- their lines in .tmstate.toml (table `strings."<source>"."<file>"`), keyed by name or, for arrays
  and plurals, `"name[index]"` and `"name#category"`. Without them tm takes every moved
  translation for one a person added.

Run from stardroid-v2/. Check `tm languages` before and after: strings, same, stale and coverage
must not change.

    tools/move_strings.py hud_alt_label hud_az_label hud_cardinal_directions
"""

import argparse
import os
import re
import sys

# Attribute values may hold a raw '>' (a translator's note), so quoted values are skipped whole.
ELEMENT = r'^[ \t]*<(string|string-array|plurals) name="(%s)"(?:[^>"]|"[^"]*")*>.*?</\1>[ \t]*\n'
MARKER = r'^[ \t]*<!-- tm:omitted name="(%s)"[^\n]*-->[ \t]*\n'


def move_elements(args, keys):
    names = "|".join(re.escape(k) for k in keys)
    element = re.compile(ELEMENT % names, re.S | re.M)
    marker = re.compile(MARKER % names, re.M)
    english = os.path.join(args.from_dir, "values", args.from_file)
    found = {m.group(2) for m in element.finditer(open(english, encoding="utf-8").read())}
    missing = set(keys) - found
    if missing:
        sys.exit(f"not in {english}: {', '.join(sorted(missing))}")

    moved = 0
    for folder in sorted(os.listdir(args.from_dir)):
        source = os.path.join(args.from_dir, folder, args.from_file)
        if not folder.startswith("values") or not os.path.exists(source):
            continue
        text = open(source, encoding="utf-8").read()
        taken = [m.group(0) for m in sorted(
            list(element.finditer(text)) + list(marker.finditer(text)), key=lambda m: m.start())]
        if not taken:
            continue
        text = marker.sub("", element.sub("", text))
        open(source, "w", encoding="utf-8").write(text)

        target = os.path.join(args.to_dir, folder, args.to_file)
        os.makedirs(os.path.dirname(target), exist_ok=True)
        if os.path.exists(target):
            existing = open(target, encoding="utf-8").read()
        else:
            declaration = text.split("\n", 1)[0]
            existing = f"{declaration}\n<resources>\n</resources>\n"
        close = existing.rindex("</resources>")
        existing = existing[:close] + "".join(taken) + existing[close:]
        open(target, "w", encoding="utf-8").write(existing)
        moved += 1
    print(f"moved {len(keys)} name(s) in {moved} folder(s)")


def move_state(args, keys):
    path = ".tmstate.toml"
    lines = open(path, encoding="utf-8").read().splitlines()
    if lines[0] != "version = 2":
        sys.exit(f"{path} isn't in the format this script knows (version = 2)")
    source = f'[strings."{args.from_source}"."{args.from_file}"]'
    target = f'[strings."{args.to_source}"."{args.to_file}"]'
    key = re.compile(r'^"(%s)(\[\d+\]|#\w+)?" = ' % "|".join(re.escape(k) for k in keys))

    tables = {}  # header -> its lines
    for line in lines[1:]:
        if line.startswith("["):
            entries = tables.setdefault(line, [])
        elif line:
            entries.append(line)

    moved = [line for line in tables.get(source, []) if key.match(line)]
    tables[source] = [line for line in tables.get(source, []) if not key.match(line)]
    tables[target] = sorted(tables.get(target, []) + moved)

    out = [lines[0]]
    for header, entries in sorted(tables.items()):
        if entries:
            out += ["", header, *entries]
    open(path, "w", encoding="utf-8").write("\n".join(out) + "\n")
    print(f"moved {len(moved)} line(s) in {path}")


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("keys", nargs="+")
    parser.add_argument("--from-source", default="app")
    parser.add_argument("--from-dir", default="app/src/main/res")
    parser.add_argument("--from-file", default="strings.xml")
    parser.add_argument("--to-source", default="shared-ui")
    parser.add_argument("--to-dir", default="shared/ui/src/commonMain/res")
    parser.add_argument("--to-file", default="strings.xml")
    args = parser.parse_args()
    move_elements(args, args.keys)
    move_state(args, args.keys)


if __name__ == "__main__":
    main()
