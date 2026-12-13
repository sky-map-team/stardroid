#!/usr/bin/env python3
"""adb helpers for taking Sky Map screenshots. Finds controls by text, not coordinates, so it
works across phones.

  phone.py [--serial S] devices | info | shot OUT.png | ui | tap "Label" | type "text"
                       | swipe X1 Y1 X2 Y2 | locale es|reset | restart | crop IN OUT X Y W H

Coordinates for `swipe` are fractions of the screen (0-1). With several phones attached,
pass --serial (or set ANDROID_SERIAL). `crop` needs Pillow.
"""
import argparse
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

PKG = "com.google.android.stardroid"


def adb(args, serial, binary=False):
    cmd = ["adb"] + (["-s", serial] if serial else []) + args
    r = subprocess.run(cmd, capture_output=True)
    if r.returncode:
        sys.exit(f"adb failed: {' '.join(cmd)}\n{r.stderr.decode().strip()}")
    return r.stdout if binary else r.stdout.decode().strip()


def pick_serial(given):
    given = given or os.environ.get("ANDROID_SERIAL")
    out = subprocess.run(["adb", "devices", "-l"], capture_output=True, text=True).stdout
    devs = [ln.split()[0] for ln in out.splitlines()[1:]
            if len(ln.split()) > 1 and ln.split()[1] == "device"]
    if given:
        return given
    if len(devs) != 1:
        sys.exit(f"{len(devs)} devices attached; pass --serial.\n{out}")
    return devs[0]


def screen_size(serial):
    w, h = re.search(r"(\d+)x(\d+)", adb(["shell", "wm", "size"], serial)).groups()
    return int(w), int(h)


def nodes(serial):
    adb(["shell", "uiautomator", "dump", "/sdcard/ui.xml"], serial)
    root = ET.fromstring(adb(["exec-out", "cat", "/sdcard/ui.xml"], serial))
    for n in root.iter("node"):
        text, desc = n.get("text", ""), n.get("content-desc", "")
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
        if (text or desc) and m:
            x1, y1, x2, y2 = map(int, m.groups())
            yield text or desc, (x1 + x2) // 2, (y1 + y2) // 2, n.get("clickable") == "true"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawTextHelpFormatter)
    ap.add_argument("--serial")
    ap.add_argument("cmd")
    ap.add_argument("args", nargs="*")
    a = ap.parse_args()
    if a.cmd == "devices":
        print(subprocess.run(["adb", "devices", "-l"], capture_output=True, text=True).stdout)
        return
    if a.cmd == "crop":
        from PIL import Image
        src, dst, x, y, w, h = a.args[0], a.args[1], *map(int, a.args[2:6])
        Image.open(src).crop((x, y, x + w, y + h)).save(dst)
        return
    s = pick_serial(a.serial)
    if a.cmd == "info":
        w, h = screen_size(s)
        print(f"serial {s}  screen {w}x{h}")
        print("timezone", adb(["shell", "getprop", "persist.sys.timezone"], s))
        print("locale", adb(["shell", "getprop", "persist.sys.locale"], s))
        print("app locale", adb(["shell", "cmd", "locale", "get-app-locales", PKG], s))
        pkg = adb(["shell", "dumpsys", "package", PKG], s)
        print("app", " ".join(re.findall(r"versionName=\S+", pkg)[:1]))
    elif a.cmd == "shot":
        open(a.args[0], "wb").write(adb(["exec-out", "screencap", "-p"], s, binary=True))
    elif a.cmd == "ui":
        for label, cx, cy, clickable in nodes(s):
            print(f"{'*' if clickable else ' '} {label[:60]!r:64} ({cx},{cy})")
    elif a.cmd == "tap":
        want = a.args[0].lower()
        hits = [n for n in nodes(s) if want in n[0].lower()]
        if not hits:
            sys.exit(f"no on-screen text or label contains {a.args[0]!r}; try `ui`")
        hits.sort(key=lambda n: (n[0].lower() != want, not n[3], len(n[0])))
        _, cx, cy, _ = hits[0]
        adb(["shell", "input", "tap", str(cx), str(cy)], s)
        print(f"tapped {hits[0][0]!r} at ({cx},{cy})")
    elif a.cmd == "type":
        adb(["shell", "input", "text", a.args[0].replace(" ", "%s")], s)
    elif a.cmd == "swipe":
        w, h = screen_size(s)
        x1, y1, x2, y2 = (float(v) for v in a.args)
        adb(["shell", "input", "swipe", str(int(x1 * w)), str(int(y1 * h)),
             str(int(x2 * w)), str(int(y2 * h)), "500"], s)
    elif a.cmd == "locale":
        loc = "" if a.args[0] == "reset" else a.args[0]
        adb(["shell", "cmd", "locale", "set-app-locales", PKG, "--locales", loc], s)
    elif a.cmd == "restart":
        adb(["shell", "am", "force-stop", PKG], s)
        adb(["shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1"], s)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
