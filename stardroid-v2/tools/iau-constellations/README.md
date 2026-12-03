# IAU constellation mirror

`fetch.py` mirrors the IAU's constellation charts and boundary files into `source-data/iau/`, so
Sky Map's constellation figures (`source-data/constellations/iau.json`) can be audited against
them offline. It is a one-off tool, not part of the build.

    python3 tools/iau-constellations/fetch.py [--dest DIR] [--delay SECONDS]

It reads a Wayback Machine copy of the IAU page (snapshot `20260826114145`), finds the 88
constellation rows, and downloads each row's GIF chart, PDF chart and boundary TXT into
`source-data/iau/<ABBR>/`. Serpens has two charts and two boundary files (Caput and Cauda) under
`SER/`. It sleeps between requests, retries, skips files already on disk that pass their type
check, and exits non-zero if any file is missing or the wrong type (GIF/PDF magic bytes, every
boundary line matching `HH MM SS.SSSS| DD.DDDDDDD|ABBR`). It writes:

- `constellations-page.html`: the saved IAU page.
- `abbreviations.csv`: abbreviation, Latin name, English name.
- `manifest.json`: url, local path, sha256, size and content type for every file.

The TIF and JPG links on the page are not files (they are `#` or an IAU image-detail page) and are
not fetched.

## What is committed

The GIFs, boundary files, `abbreviations.csv`, the saved page and `manifest.json`. The PDFs
(A4 print versions of the same charts, 75 MB) are gitignored; `fetch.py` re-downloads them and the
manifest records their hashes.

## Full mirror backup

The full mirror, including the PDFs, is kept as `iau-mirror.tar.gz` (78 MB) in a private Google
Drive file, access restricted to the maintainer:
<https://drive.google.com/file/d/1fCQH0miZrJWdjRgFjQHm_KjsJyfrBux2/view?usp=sharing>
(SHA-256 `36bb361ba0540bc44610eae87bb249ef67c467faff75ceb5da7f10b502788c75`). Use it if the
Wayback copy goes away. Extract it into `source-data/`. The PDFs stay gitignored and are not
committed.

## Licence

The IAU page states, under "Charts":

> The charts below were produced in collaboration with Sky & Telescope magazine (Roger Sinnott and
> Rick Fienberg). Alan MacRobert's constellation patterns, drawn in green on the charts, were
> influenced by those of H. A. Rey but, in many cases, were adjusted to preserve earlier
> traditions. Each chart was produced using the J2000 epoch. The images are released under the
> Creative Commons Attribution 4.0 International license.

(The licence link points to https://creativecommons.org/licenses/by/4.0/.) The page footer reads
"© 2025 International Astronomical Union (IAU)".

The page states the CC BY 4.0 licence for the images only. It says nothing about the boundary text
files; the boundaries are the IAU's 1930 Delporte boundaries, which are factual data, but their
terms are not stated separately. Attribution for the charts is recorded in `NOTICE.md` and
`source-data/README.md`.

These files are reference material for audits. Nothing in the app is built from or ships them.
