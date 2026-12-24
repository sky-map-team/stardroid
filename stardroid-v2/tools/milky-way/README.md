# Milky Way band texture

`generate_band.py` builds the isophote band of
[`docs/design/sky-legibility.md`](../../docs/design/sky-legibility.md) §6 from the Tycho-2
catalogue.

```
uv run --script tools/milky-way/generate_band.py --out /tmp/band
```

**Do not check in its output yet.** Tycho-2 is distributed under
[CC BY-NC 3.0 IGO](https://www.cosmos.esa.int/web/hipparcos/catalogues) (credit "ESA"), which is
non-commercial. Whether Sky Map may ship data derived from it, or takes the band from another
source, is an open decision (issue 1669).

The first run downloads the 20 `tyc2.dat.*.gz` files (about 160 MB) into `.cache/`
(git-ignored) from the CfA VizieR mirror, and every run checks them against `tyc2.sha256`. numpy
and Pillow are pinned in the script, so the same cached inputs give the same bytes. A run takes
about three minutes.

Supplement 1 (the Hipparcos and Tycho-1 stars that Tycho-2 lacks) is not read: it is mostly
stars bright enough to be left out anyway.

## Outputs

| File | Contents |
|---|---|
| `milky_way_band.webp` | 2048×400 lossless grey (WebP stores it as equal R, G and B), with four values: 0, 85, 170 and 255, softened at the boundaries |
| `milky_way_profile.csv` | `l_deg,brightness`: mean within 10° of the plane for each 5° of longitude from `l_deg`, brightest = 1 |
| `milky_way_preview.png` | For judging the levels, not shipped. Drawn as the sky looks: l = 0 in the middle, increasing to the left |

## Orientation

Column u = l / 360: galactic longitude increases with u, with l = 0 at the left edge. Row v = 0 is
b = +35°, and v = 1 is b = −35°. The first and last columns are l = 0 and l = 360 and are
identical; the top and bottom rows are zero. A mesh building UVs from this convention is within
half a texel (0.09°) of the pixel centres.

## Tests

```
uv run --with pytest --with numpy==2.3.5 --with pillow==12.0.0 pytest tools/milky-way
```
