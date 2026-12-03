#!/usr/bin/env python3
"""Mirror the IAU constellation charts and boundary files from a Wayback copy of the IAU page.

Writes source-data/iau/<ABBR>/ (GIF, PDF, boundary TXT), abbreviations.csv, the saved page and
manifest.json. If the Wayback copy goes away, the full mirror (with PDFs) is in a private Drive
file named in README.md. Resumable: a file already on disk that passes its type check is kept.
"""
import argparse
import csv
import gzip
import hashlib
import html
import json
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

SNAPSHOT = "20260826114145"
PAGE_URL = (
    f"https://web.archive.org/web/{SNAPSHOT}/https://www.iau.org/IAU/IAU/Astronomy-FAQs/"
    "Constellations.aspx?hkey=bb9dc841-0618-41b5-ac70-149741062141"
)
ARCHIVE_PREFIX = "https://iauarchive.eso.org/static/public/constellations/"
USER_AGENT = "stardroid-iau-mirror/1.0 (open-source planetarium; one-off mirror)"
BOUNDARY_LINE = re.compile(r"^\s*\d+ \d+ [\d.]+\|\s*-?[\d.]+\|[A-Z0-9]{3,4}\s*$")
ROOT = Path(__file__).resolve().parents[2]


def get(url, retries=4, pause=2.0):
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(req, timeout=60) as resp:
                body = resp.read()
                if body[:2] == b"\x1f\x8b":
                    # Wayback serves some originals gzip-compressed without saying so.
                    body = gzip.decompress(body)
                return body, resp.headers.get("Content-Type", "")
        except (urllib.error.URLError, TimeoutError) as e:
            if attempt == retries - 1:
                raise
            print(f"  retry {attempt + 1} after {e}", file=sys.stderr)
            time.sleep(pause * (attempt + 1))


def valid(name, data):
    if not data:
        return False
    if name.endswith(".gif"):
        return data[:4] == b"GIF8"
    if name.endswith(".pdf"):
        return data[:5] == b"%PDF-"
    lines = [ln for ln in data.decode("ascii", "replace").splitlines() if ln.strip()]
    return bool(lines) and all(BOUNDARY_LINE.match(ln) for ln in lines)


def parse_rows(page):
    """Yield (name, abbreviation, english_name, [file urls]) for each constellation row."""
    for row in re.findall(r"<tr>(.*?)</tr>", page, flags=re.S):
        name = re.search(r"<strong>([^<]+)</strong>", row)
        abbr = re.search(r'class="abbr-badge">([^<]+)<', row)
        if not (name and abbr):
            continue
        cells = re.findall(r"<td[^>]*>(.*?)</td>", row, flags=re.S)
        english = html.unescape(re.sub(r"<[^>]+>", "", cells[3]).strip()) if len(cells) > 3 else ""
        urls = []
        for href in re.findall(r'href="([^"]+)"', row):
            m = re.search(r"/web/\d+/(" + re.escape(ARCHIVE_PREFIX) + r"(?:gif|pdf|txt)/[^/]+)$", href)
            if m and m.group(1) not in urls:
                urls.append(m.group(1))
        yield html.unescape(name.group(1)).strip(), abbr.group(1).strip().upper(), english, urls


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--dest", type=Path, default=ROOT / "source-data" / "iau")
    ap.add_argument("--delay", type=float, default=1.0, help="seconds between requests")
    args = ap.parse_args()
    dest = args.dest
    dest.mkdir(parents=True, exist_ok=True)

    page_path = dest / "constellations-page.html"
    if page_path.exists() and page_path.stat().st_size:
        page_bytes = page_path.read_bytes()
    else:
        page_bytes, _ = get(PAGE_URL)
        page_path.write_bytes(page_bytes)
    page = page_bytes.decode("utf-8", "replace")

    rows = list(parse_rows(page))
    if len(rows) != 88:
        sys.exit(f"expected 88 constellation rows, found {len(rows)}")

    manifest = [
        {
            "url": PAGE_URL,
            "path": page_path.name,
            "sha256": hashlib.sha256(page_bytes).hexdigest(),
            "size": len(page_bytes),
            "content_type": "text/html",
        }
    ]
    failures = []
    for name, abbr, english, urls in rows:
        for url in urls:
            fname = url.rsplit("/", 1)[1]
            fname = fname.lower() if fname.endswith(".txt") else fname.upper().replace(".GIF", ".gif").replace(".PDF", ".pdf")
            path = dest / abbr / fname
            data = path.read_bytes() if path.exists() else b""
            ctype = ""
            if not valid(fname, data):
                time.sleep(args.delay)
                try:
                    # id_ asks Wayback for the original bytes, without its injected banner.
                    data, ctype = get(f"https://web.archive.org/web/{SNAPSHOT}id_/{url}")
                except Exception as e:
                    failures.append(f"{url}: {e}")
                    continue
                if not valid(fname, data):
                    failures.append(f"{url}: not a valid {fname.rsplit('.', 1)[1]} ({len(data)} bytes)")
                    continue
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(data)
                print(f"{abbr}/{fname} {len(data)}")
            manifest.append(
                {
                    "url": url,
                    "path": f"{abbr}/{fname}",
                    "sha256": hashlib.sha256(data).hexdigest(),
                    "size": len(data),
                    "content_type": ctype or {"gif": "image/gif", "pdf": "application/pdf", "txt": "text/plain"}[fname.rsplit(".", 1)[1]],
                }
            )

    with open(dest / "abbreviations.csv", "w", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(["abbreviation", "name", "english_name"])
        for name, abbr, english, _ in rows:
            w.writerow([abbr.title(), name, english])
    (dest / "manifest.json").write_text(json.dumps({"snapshot": SNAPSHOT, "files": manifest}, indent=1) + "\n")
    if failures:
        sys.exit("FAILED:\n" + "\n".join(failures))
    print(f"ok: {len(rows)} constellations, {len(manifest)} files")


if __name__ == "__main__":
    main()
