# Constellation art: Bode scan spike (S1)

**Status: spike result, research only.** Answers task S1 in
[`sky-legibility.md`](sky-legibility.md) §10.2 (design §7.1). No code, no images in the repo. All
checks were made on 2 Dec 2026; scans were downloaded to a scratch directory only.

**Question:** do clean, high-resolution scans of Bode's *Uranographia* (1801) exist for Orion,
Ursa Major, Ursa Minor and Cassiopeia that we can legally use and turn into single-channel line
art?

## Short answer

**Conditional go, on one source: the SLUB Dresden copy.** Legal, uncoloured scans exist. Whether
they are sharp enough depends on the 7306 px originals, which SLUB does not advertise: confirm
them first (Recommendation, step 1). The *scans* are clean; the *plates* are not, and that
changes the cost of the art phase (see "What the plates look like"). Treat Orion as a pilot
that gates the other figures.

## Two facts that change the design

1. **Plates are whole sheets, not figures.** The atlas is 20 sheets, each carrying several
   constellations with overlapping neighbours (Orion shares sheet XII with Taurus, Gemini, Canis
   Minor, Eridanus and Lepus). No source offers per-constellation images. Every figure has to be
   cut out and its overlaps redrawn.
2. **The obvious free source is not usable.** David Rumsey's images carry CC BY-NC-SA 3.0. The
   non-commercial term is incompatible with a GPLv3 app and with the licences `[third-party]`
   assets may use (see `ASSET-LICENSES.txt`).

## Sources

| Source | What it has | Resolution, format | Rights as stated | Verdict |
|---|---|---|---|---|
| **SLUB Dresden**, via [DDB](https://www.deutsche-digitale-bibliothek.de/item/KZAN4C52TLAFSPLV6UVBWK3Q7V3DGZ3P) and [IIIF manifest](https://iiif.slub-dresden.de/iiif/2/340116692/manifest.json) (PURL `http://digital.slub-dresden.de/id340116692`) | Whole book, plates I to XX as separate pages, **uncoloured** | IIIF serves 1000 px and 2000 px JPEG. The original is 7306 × 4944 px (checked for plates III, IV, VI, XII) | **Public Domain Mark 1.0** ([rights statement](https://creativecommons.org/publicdomain/mark/1.0/)); no attribution required | **Use this** |
| [Wikimedia Commons](https://commons.wikimedia.org/wiki/Category:Celestial_maps_by_Johann_Elert_Bode) | Whole sheets from the 1801 atlas (III, IV, VI, XII and others) plus smaller 1805 *Vorstellung der Gestirne* plates | 1801 sheets about 20,000 × 15,000 px JPEG, 65 to 78 MB. 1805 plates about 5,800 px wide | Tagged "Public domain". Source is the dealer Raremaps, whose own terms were not checked | Reference only: **hand-coloured**, see below |
| David Rumsey, via [Internet Archive](https://archive.org/details/dr_title-page-joannis-elerti-bode-uranographia-sive-astrorum-descriptio-vig-12130002) | Only the title page and covers were found on IA. Rumsey's site blocked automated access | JPEG 2000 and JPEG | **CC BY-NC-SA 3.0**, credit "David Rumsey Map Collection, Stanford Libraries" | **No** (NC) |
| [Linda Hall Library](https://www.lindahall.org/experience/digital-exhibitions/out-of-this-world/36-bode-s-uranographia-and-its-aftermath-1801-1851) | Exhibit shows 2 plates (Virgo, Globus Aerostaticus), no full scan | Not stated | [Policy](https://www.lindahall.org/research/using-the-library/document-delivery-and-image-reproduction/): public-domain images are CC BY 4.0, credit "Courtesy of The Linda Hall: Science Library & Arboretum" | No: wrong plates |
| NYPL Digital Collections | Search results show individual 1801 plates (including Taurus, Gemini, Orion) | Not verified | Not verified | Not checked (see below) |
| e-rara (ETH-Bibliothek), Library of Congress, Biodiversity Heritage Library | Not checked | | | See "Not checked" |

### SLUB details

- The manifest lists only the 1000 px "medium" derivative. The larger sizes come from the same
  IIIF server by changing the derivative suffix in the image URL (`.large.jpg` is 2000 px,
  `.original.jpg` is 7306 px). That is not advertised, so before relying on it for production,
  ask SLUB for the originals or confirm the download terms. The Public Domain Mark covers the
  content either way.
- The images are photographs of the plates in the bound volume: gutter shadow, book edge and
  cream paper are in frame, and the plate fills most of the frame. Paper staining is mild.
  Cropping and levelling are needed.
- Plate numbers: III Ursa Minor/Draco/Cepheus, IV Cassiopeia/Perseus/Andromeda, VI Ursa Major/
  Leo Minor/Leo, XII Orion with Taurus and Gemini.

### Commons details

The Commons sheets have far more pixels, but they come from a **hand-coloured** impression.
The watercolour wash lies under the engraved lines and varies in tone, so a single threshold
cannot separate ink from colour. Use them only for a second look at fine detail. If SLUB's
originals cannot be had, the outcome is no-go, or redrawing from the 2000 px derivative (see
the Orion size in "What the plates look like").

## What the plates look like (checked on SLUB)

| Figure | Plate | Condition |
|---|---|---|
| Orion | XII | Best case. The figure is clear and well inked. Club, lion skin and Taurus overlap it. Grid, border, engraved stars, Milky Way outline and lettering run through it. The figure spans roughly 2000 px of the 7306 px original (an estimate from the plate), so 1024² is a downscale. At the 2000 px derivative it would be only about 550 px, about half of 1024², which is why confirming the originals is the gate. |
| Ursa Major | VI | Fine hatching, pale and tonal. Stars and the grid are as dark as the fur, and Leo Minor's head overlaps a paw. |
| Ursa Minor | III | Hardest. A polar sheet where the figure is small and pale and tangled with Draco's coils and Cepheus. The plate also has a legend box. |
| Cassiopeia | IV | The seated figure is at the top edge, partly under the border and overlapping Cepheus and Perseus. Faint. |

So the cleanup is a **trace and redraw job**, not a filter. Removing the engraved stars, grid
and lettering can be done by hand or by a mask-and-inpaint pass, but the figures themselves are
shaded engravings, not outlines. Expect a hand-drawn line version per figure, which fits the
"budget it as an art project" warning in §7.1. Nothing here suggests an automated pipeline would
work for 88 figures.

## Hevelius fallback

Hevelius (*Firmamentum Sobiescianum*, 1690) is mirror-reversed and has no southern figures. The
only public-domain scan found (Orion on Commons) is 575 × 479 px; the fuller Internet Archive
copy (`PALAT.8.9.7.21_Images`) is CC BY-NC-ND 4.0. Not a better option.

## Size: still an open question

The APK budget for art is not decided (§7.2 item 6). Cost per figure at 1024² single channel:

| Form | Per figure | Four figures |
|---|---|---|
| Raw R8 in memory | 1.0 MiB (1.33 MiB with mips) | 4 to 5.3 MiB |
| EAC R11 (GPU-native, 4 bits per pixel) | 512 KiB (683 KiB with mips) | about 2 to 2.7 MiB |
| WebP, decoded to R8 on load | about 100 to 175 KiB, see below | about 0.4 to 0.7 MiB |

The WebP figure is a proxy: an untraced, noisy grey crop of Orion from SLUB, scaled to 1024²,
encoded with `cwebp` at q40/60/80, came to 98, 126 and 173 KB. That is at or below the 115 to
170 KB each implied by the design's 10 to 15 MB for 88 figures, so it supports the design.
WebP is smallest to ship but costs 1 MiB of RAM per resident figure. EAC is bigger to ship but
stays small on the GPU. That trade belongs to the maintainer.

## Not checked

- **NYPL, e-rara, Library of Congress:** the NYPL host could not be reached from the fetch
  tool, e-rara timed out twice, and LoC was not searched. Their rights statements are unknown.
  They would only matter if SLUB's originals could not be obtained.
- **Biodiversity Heritage Library:** blocked automated access; it is unlikely to hold a star
  atlas.
- **Heidelberg's Landessternwarte** holds an uncoloured copy, but no downloadable scans were
  found.
- **Raremaps' own terms** for the scans behind Commons.
- **Plates other than III, IV, VI and XII.** Southern constellations (Lacaille) were not
  inspected.

## Recommendation: conditional go

Use the **SLUB Dresden copy** (`http://digital.slub-dresden.de/id340116692`, Public Domain Mark
1.0). It is the only source found that is uncoloured, complete, and free of
non-commercial terms.

1. **Confirm the originals with SLUB** before anything else. Without the 7306 px
   originals the answer is no-go (or redraw from the 2000 px derivative).
2. **Pilot Orion.** The maintainer judges a hand-traced Orion on a device, as a 25%-opacity
   ivory overlay in both normal and night mode. If it looks right, continue to the Bears and
   Cassiopeia; if not, the art phase stops there. The pilot's cost counts toward the budget
   decision.
3. **Classify the derivatives** in `ASSET-LICENSES.txt`. Section §7.1 says `[third-party]`
   (public domain source), and the credits would name SLUB Dresden as a courtesy. Hand-redrawn
   figures could instead be claimed as our own `[gpl]` work; the maintainer decides, since it
   changes what the credits must say.
4. **Maintainer decisions this raises:** who draws the figures and how much to spend on it; and
   the APK budget (table above).
