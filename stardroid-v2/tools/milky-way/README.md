# Milky Way band texture

`generate_band.py` builds the isophote band of
[`docs/design/sky-legibility.md`](../../docs/design/sky-legibility.md) §6 and its brightness
profile. From `stardroid-v2/`:

```
uv run --script tools/milky-way/generate_band.py --out /tmp/band
cp /tmp/band/milky_way_band.webp app/src/main/assets/sky/
cp /tmp/band/milky_way_profile.csv source-data/
cp /tmp/band/milky_way_preview.png tools/milky-way/preview.png
```

## Source and licence

[The Milky Way panorama](https://www.eso.org/public/images/eso0932a/) (eso0932a), credit
**ESO/S. Brunier**, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Both checked-in
outputs are **adaptations** of it (stars removed, re-projected, smoothed and reduced to levels),
and the app credits it on its credits screen.

The tool uses the public 6000×3000 web version; the full-resolution original is not under CC BY.
It is downloaded once into `.cache/` (git-ignored) and checked against a pinned SHA-256. numpy
and Pillow are pinned too, so re-runs on one machine give the same bytes.

Tycho-2 star flux was tried first and dropped: the catalogue is CC BY-NC 3.0 IGO, and its
picture was weaker.

## Steps

1. Median filter (about 1.1°) to remove stars, and convert to linear luminance.
2. Re-project into true galactic coordinates. The picture is about 3.6° off the frame it is drawn
   in; `GALACTIC_TO_PANORAMA` corrects that.
3. Fill in the things that are not the band (`NOT_THE_BAND`): the Magellanic Clouds, M31, bright
   clusters and nebulae, and Jupiter.
4. Subtract the sky background, smooth, fade out towards b = ±35°, and quantise.

## Outputs

| File | Contents |
|---|---|
| `milky_way_band.webp` | 2048×400 lossless grey (WebP stores it as equal R, G and B), with four values: 0, 85, 170 and 255, softened at the boundaries |
| `milky_way_profile.csv` | A `#` comment line, then `l_deg,brightness`: the mean of the band's levels (0, 1/3, 2/3, 1, what the map draws) within 10° of the plane for each 5° of longitude from `l_deg`, brightest = 1. Levels rather than luminance, so the bulge does not outweigh every other stretch in the search anchor. Readers must skip the comment |
| `milky_way_preview.png` | For judging the levels, not shipped. Drawn as the sky looks: l = 0 in the middle, increasing to the left. [`preview.png`](preview.png) is a copy of the current one |

## Orientation

Column u = l / 360: galactic longitude increases with u, with l = 0 at the left edge. Row v = 0 is
b = +35°, and v = 1 is b = −35°. The first and last columns are l = 0 and l = 360 and are
identical; the top and bottom rows are zero. A mesh building UVs from this convention is within
half a texel (0.09°) of the pixel centres.

## Tests

```
uv run --with pytest --with numpy==2.3.5 --with pillow==12.0.0 pytest tools/milky-way
```
