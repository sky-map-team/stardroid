# Constellation figure audit

Audit of the 89 stick figures in `source-data/constellations/iau.json` (task W15b, stacked on the
vertex-snap work W15). It feeds the line-curation tasks in
[sky-legibility.md](sky-legibility.md) §4 (core/extended flags, lines following their stars).

## Provenance

- The figures are v1's: `stardroid-v1/tools/data/constellations.ascii`, harvested into
  `iau.json` by `tools/harvest-v1/harvest.py`. v2 has not edited the shapes since, apart from
  the snap work.
- In v1 the file became the canonical source on 2016-03-07 (commit `a04b94bc`), replacing
  `tools/data/constellation_names_and_lines.kml`, which sat in the very first public commit of
  the tools directory (2012-01-19, `e3226379`, a Google engineer's upload of Google's Sky Map).
  Nothing in the repository says where that KML's lines came from: no author, no source, no
  licence line. The maintainer's belief that part of the set follows H. A. Rey's patterns is
  plausible but unverified; there is no record either way.
- One hand fix is on record: PR #82 (2016-03-19, "Change the shape of Cassiopeia, by popular
  demand") redrew Cassiopeia as the W.
- **Licence: unclear.** v1 is Apache-2.0, so the file is Apache-2.0 as far as Google's upload
  goes, but if its lines were copied from a copyrighted atlas the grant would not cover them.
  Stick figures are thin as a creative work (a line between two catalogue stars), but this is a
  question for the maintainer, not a finding. The v2 code is GPLv3, and Apache-2.0 is
  compatible with that. Recorded in `source-data/README.md`.

## Sources used for comparison

Comparison only; nothing from these was copied into the repo.

| Source | Licence | Use |
|---|---|---|
| d3-celestial `data/constellations.lines.json` (Olaf Frohn; github.com/ofrohn/d3-celestial), fetched 2026-12-02 | BSD-3-Clause | Machine-readable reference pattern: 89 line sets, J2000 positions, Serpens in two parts, matching our 89 figures. The one reference every figure was scored against. |
| Sky & Telescope / IAU constellation charts | Copyrighted, not fetched | Consulted from memory for the usual suspects only (Cassiopeia's W, Leo's sickle, the Great Square, Teapot, Northern Cross, Keystone). |

I could not fetch Stellarium's western sky culture (the URL tried returned 404), so there is one
machine reference, not two. Where references themselves differ I say "acceptable variant".

## Method

1. Each vertex was already snapped to a `stars.csv` star (W15). Each figure was reduced to its
   set of edges between distinct stars, named by proper name or Bayer/Flamsteed designation.
2. Each reference vertex was matched to the nearest `stars.csv` star within 0.35 degrees, and
   the same reduction made. The table gives edges **common / ours / reference**.
3. Every figure was drawn with the reference behind it and judged by eye; the edge counts alone
   mislead (a polygon triangulated with a different diagonal scores low).
4. Ownership: each stroke's stars were voted by designation ("37 And", "α Phe") to find which
   constellation they belong to.

Verdicts:

- **standard**: the same pattern as the reference, give or take a spur.
- **acceptable variant**: the recognisable core shape is there; secondary edges differ, or the
  reference draws more or less. Published atlases disagree at this level.
- **non-standard**: the figure is garbled, or its shape matches no published pattern I compared.

## Verdicts

Edges column: common / ours / reference.

| Figure | Verdict | Edges | Reason |
|---|---|---|---|
| Andromeda | acceptable variant | 13/19/16 | chain Alpheratz–Mirach–Almach and the southern arc present; extra northern chain (Eta–Zeta–Epsilon–Delta–Pi–Sigma–Theta–Iota) |
| Antlia | acceptable variant | 2/4/2 | three stars joined as a triangle plus tail; references draw a simple two-edge line |
| Apus | acceptable variant | 3/4/3 | kite with one extra diagonal |
| Aquarius | acceptable variant | 5/23/14 | jar and stream present but cluttered with extra edges; reference is sparser. Was split across three wrongly named figures |
| Aquila | acceptable variant | 5/10/9 | Altair–Tarazed–Alshain cross present; body drawn as an outline with different cross-links |
| Ara | acceptable variant | 4/6/6 | same outline, different internal cross-link |
| Aries | standard | 3/3/3 | matches the reference exactly |
| Auriga | acceptable variant | 8/9/10 | pentagon with the Kids (Epsilon–Zeta Aur); was stored under Taurus |
| Bootes | acceptable variant | 8/14/13 | kite and Arcturus present; Arcturus–Muphrid/Izar edges differ, extra Alkalurops and Lambda spurs |
| Caelum | standard | 3/3/3 | matches the reference exactly |
| Camelopardalis | acceptable variant | 5/5/7 | reference adds a western extension |
| Cancer | acceptable variant | 4/6/4 | Y shape plus an extra quadrilateral around 8 Cnc |
| Canes Venatici | standard | 0/1/1 | Cor Caroli–Chara (Alpha1/Alpha2 CVn double matched to different component by the comparison) |
| Canis Major | acceptable variant | 7/17/11 | Sirius hub and Adhara–Wezen–Aludra present; extra spurs, Mirzam joined via Nu2 |
| Canis Minor | standard | 1/1/1 | matches the reference exactly |
| Capricornus | acceptable variant | 6/14/10 | triangle outline with extra interior edges; was mixed with Piscis Austrinus |
| Carina | acceptable variant | 7/11/18 | shortened keel: the long Canopus–Miaplacidus and eastern False Cross edges are absent |
| Cassiopeia | standard | 4/4/4 | matches the reference exactly |
| Centaurus | acceptable variant | 8/15/15 | body and legs present; head and forelegs drawn differently |
| Cepheus | standard | 4/6/11 | house shape present; reference adds the Mu Cep tail |
| Cetus | acceptable variant | 8/13/13 | head circlet and body present; body closed with a different diagonal |
| Chamaeleon | acceptable variant | 1/5/5 | pentagon; references draw a kite through Epsilon |
| Circinus | standard | 2/2/2 | matches the reference exactly |
| Columba | acceptable variant | 3/5/4 | same stars, Delta–Gamma–Wazn chain instead of Delta–Wazn |
| Coma Berenices | standard | 2/2/2 | matches the reference exactly |
| Corona Australis | acceptable variant | 5/8/7 | arc present with extra spurs at Kappa2/Eta1 |
| Corona Borealis | standard | 6/6/6 | matches the reference exactly |
| Corvus | standard | 5/5/5 | matches the reference exactly |
| Crater | acceptable variant | 7/8/9 | cup present; Lambda Crt omitted |
| Crux | standard | 2/2/2 | cross; one bar was stored under Musca |
| Cygnus | standard | 7/7/8 | Northern Cross; Albireo end was snapped to the faint Beta2 Cyg and now to Albireo |
| Delphinus | standard | 5/5/5 | matches the reference exactly |
| Dorado | acceptable variant | 4/4/7 | chain without the Alpha–Beta and Beta–Delta link |
| Draco | standard | 12/15/15 | head and body match; was stored under Ursa Minor |
| Equuleus | standard | 2/2/2 | matches the reference exactly |
| Eridanus | acceptable variant | 17/27/26 | river course the same; small local differences in the Tau loops |
| Fornax | standard | 2/2/2 | matches the reference exactly |
| Gemini | acceptable variant | 8/16/11 | twin lines and feet present; Castor–Pollux not joined, extra Mebsuta–Nu and Kappa spurs |
| Grus | acceptable variant | 6/8/8 | same figure, Delta1 instead of Delta2 at Tiaki |
| Hercules | acceptable variant | 10/24/17 | Keystone and legs present; extra Omicron–110 Her tail and Iota–Sigma diagonals |
| Horologium | acceptable variant | 3/3/5 | Alpha–Iota–Eta–Zeta chain; reference adds Mu and Beta |
| Hydra | standard | 15/16/18 | head, body and tail match; the Gamma–Beta edge is now direct |
| Hydrus | acceptable variant | 3/4/5 | one edge differs near Eta2 |
| Indus | acceptable variant | 2/3/5 | Y shape; references draw a triangle |
| Lacerta | standard | 8/9/10 | zigzag matches; was stored under Vulpecula |
| Leo | acceptable variant | 5/18/9 | sickle and hindquarters present; Epsilon–Eta and Kappa/Lambda edges replace Algieba–Eta, extra legs |
| Leo Minor | acceptable variant | 2/3/5 | triangle; reference extends to 10 LMi |
| Lepus | standard | 10/12/10 | matches the reference |
| Libra | standard | 6/6/6 | matches the reference exactly |
| Lupus | acceptable variant | 7/11/12 | same outline, edges around Phi1/Chi differ |
| Lynx | acceptable variant | 4/5/6 | same chain without the Alpha–38 Lyn–Alsciaukat bend |
| Lyra | standard | 5/5/7 | parallelogram and Vega triangle; Epsilon Lyr leg absent |
| Mensa | standard | 3/3/3 | matches the reference |
| Microscopium | standard | 5/5/5 | matches the reference |
| Monoceros | acceptable variant | 6/10/8 | same stars; extra edges at 28 Mon |
| Musca | standard | 6/6/6 | was stored under Triangulum Australe |
| Norma | standard | 4/4/4 | matches the reference exactly |
| Octans | standard | 3/3/3 | triangle; was stored under Pavo |
| Ophiuchus | acceptable variant | 12/20/17 | body and legs present, extra Sabik–Xi–Theta chain and leg spurs |
| Orion | acceptable variant | 16/21/24 | belt, shoulders, knees, club and head present; the shield arc and Bellatrix–Betelgeuse edge are absent |
| Pavo | acceptable variant | 5/14/10 | body and tail present but cross-links differ; was stored under Telescopium |
| Pegasus | standard | 12/13/14 | Great Square and legs; was split at the seam and shared with Andromeda |
| Perseus | acceptable variant | 17/24/23 | main chain present; extra Nu–Sigma and Algol–Epsilon edges |
| Phoenix | non-standard | 2/11/7 | extra Iota–Sigma–Epsilon triangle and Kappa spokes, Ankaa–Epsilon missing; low confidence |
| Pictor | acceptable variant | 2/4/2 | kite with one extra diagonal |
| Pisces | acceptable variant | 14/18/23 | V-shaped cord and western circlet present; Revati end omitted |
| Piscis Austrinus | acceptable variant | 6/10/9 | fish outline with Tau PsA hub; was stored under Capricornus |
| Puppis | non-standard | 0/9/11 | no edge in common with the reference and the northern Rho–Xi–Zeta chain is drawn differently; low confidence |
| Pyxis | acceptable variant | 2/2/3 | Beta–Alpha–Gamma line; reference adds Naos link |
| Reticulum | standard | 4/4/4 | diamond; was a two-point polar line (the Ursa Minor handle) |
| Sagitta | standard | 3/3/3 | matches the reference exactly |
| Sagittarius | acceptable variant | 12/12/29 | Teapot plus Rukbat/Arkab only; the reference draws the whole archer |
| Scorpius | acceptable variant | 11/16/13 | body, tail and claws present; extra Beta2–Jabbah and Alniyat–Iklil claw edges, Lesath–Shaula joined |
| Sculptor | acceptable variant | 3/4/3 | quadrilateral; was split across the seam and stored under Piscis Austrinus |
| Scutum | acceptable variant | 2/2/4 | two edges; references add Delta Sct |
| Serpens Caput | non-standard | 5/15/13 | head matches, but the tail is routed through Ophiuchus stars (Epsilon/Upsilon/Nu Oph) with edges no reference draws |
| Serpens Cauda | non-standard | 5/15/13 | no figure of its own; the tail is drawn with Serpens Caput |
| Sextans | acceptable variant | 1/3/3 | triangle; references draw a quadrilateral with Delta Sex |
| Taurus | acceptable variant | 9/10/11 | Hyades V, horns and Alcyone spur present |
| Telescopium | acceptable variant | 1/7/2 | Alpha Tel loop; references draw two edges |
| Triangulum | standard | 3/3/3 | matches the reference exactly |
| Triangulum Australe | acceptable variant | 2/4/3 | triangle with Epsilon vertex; was stored under Musca |
| Tucana | acceptable variant | 4/6/6 | kite with a Gamma Tuc hub |
| Ursa Major | acceptable variant | 12/22/21 | Big Dipper present; bear body and legs differ (extra Psi–Tania edges) |
| Ursa Minor | standard | 7/7/7 | Little Dipper including the Polaris handle; was split at the pole and stored under Draco and Reticulum |
| Vela | acceptable variant | 5/7/7 | sail present; one edge differs near Psi/Mu |
| Virgo | standard | 12/12/12 | matches the reference exactly |
| Volans | acceptable variant | 5/8/6 | diamond plus tail; was stored under Serpens Caput |
| Vulpecula | acceptable variant | 2/2/4 | Alpha Vul line; references add 15 Vul and 23 Vul. Was stored under Bootes |

Totals: 32 standard, 53 acceptable variant, 4 non-standard (Phoenix, Puppis, Serpens Caput and
Serpens Cauda). Sagittarius is the Teapot only, by design. I could not identify an H. A. Rey style figure once the ownership problem below was fixed
(Cassiopeia is the W); the repo has no record to confirm or rule it out.

The usual suspects: Cassiopeia, Libra, Virgo, Corona Borealis, Lyra, Cygnus, Pegasus, Draco,
Ursa Minor and Auriga are standard. Gemini, Leo, Cancer, Scorpius, Sagittarius, Capricornus,
Aquarius, Pisces, Hercules, Bootes, Ursa Major and Orion are acceptable variants. None of the
suspect list is non-standard.

## The main finding: strokes sat under the wrong constellation

The v1 harvest attached line-only sources to the "closest" label (see commit `51f5cf45`), and
30 of 184 strokes ended up owned by a neighbour. Renderers draw every figure together, so v1 and
the current app never showed it, but any per-constellation use (focus, selection, core/extended
curation) would have drawn the wrong lines. Examples: "Draco" held the Little Dipper and "Ursa
Minor" held Draco; "Capricornus" held Fomalhaut's fish; "Octans" held Aquarius' stream; "Pavo"
held Octans' triangle, "Telescopium" held Pavo's body; "Lacerta" held part of Andromeda and
"Vulpecula" held Lacerta's zigzag; "Bootes" held Vulpecula's line; "Musca" held a bar of Crux;
"Triangulum Australe" held Musca; "Taurus" held half of Auriga; "Serpens Caput" held Volans and
"Volans" held Reticulum's diamond; "Reticulum" held a stub of the Ursa Minor handle.

Every stroke now belongs to the constellation whose stars it joins. No edge changed except
where noted below.

## Changes made

1. **Provenance** recorded in `source-data/README.md`.
2. **Seam splits merged.** The 17 strokes ending on RA 0h/360 (Andromeda, Pegasus, Lacerta,
   Aquarius, Pisces, Phoenix, Tucana, Piscis Austrinus, Sculptor, Draco, Reticulum) are joined
   into 8 strokes and the synthetic cut points dropped. The edges now run star to star, so
   Alpheratz–Scheat, Algenib–Markab and the Sculptor and Phoenix loops are single lines.
   Renderers turn each vertex into a unit vector and subdivide great circles, so RA 359 to 1 is
   the short way round; `GreatCircleSubdivisionTest` pins that.
3. **Reticulum's polar line and Draco's polar vertex** were one defect: the Polaris–Delta UMi
   edge of the Little Dipper, cut at the pole. Merged into Ursa Minor, which now matches the
   reference exactly. Reticulum got its real diamond (from "Volans"), Draco its own dragon.
4. **Strokes re-owned** (about 30, including those merged above), by designation vote.
5. **Ophiuchus' doubled edge** (70 Oph–67 Oph) was in two strokes. The copy in the
   Serpens-tail stroke was removed by splitting it; no drawn line is lost. The leftover 67–72
   Oph stub went to Ophiuchus.
6. **The Hydra vertex and the other 7 mid-line vertices with no star** (Bootes, Cetus x2,
   Cygnus, Ophiuchus x2, Ursa Major) were not stars. Six lay exactly on the great circle
   between their neighbours (the v1 data subdivided long edges), Cygnus 0.12 degrees off and
   Cetus (Delta–Zeta) 0.9 degrees off with no star nearer than 1.8. Hydra's vertex is the
   midpoint of the Gamma–Beta edge and its 0.7 degree "neighbour" is coincidence. All 8 were
   removed; the drawn lines are unchanged to within 1 degree.
7. **Snap picks the brightest star within 0.2 degrees**, not the nearest. Nearest put Albireo's
   end on faint Beta2 Cyg (5.1) instead of Albireo (3.05) and Acrab's end on Beta2 Sco
   (4.9) instead of Acrab (2.6), which would have faded those lines too early. Six vertices
   changed. Design §4.2 says "nearest"; updated.
8. **Checks added to `tools/snap_constellation_vertices.py`** (with tests in
   `tools/test_snap_constellation_vertices.py`): no stroke may end on the seam; no edge twice in a
   figure; no zero-length edge; no figure without a shape; no stroke whose stars belong to
   another constellation. Result: 935 vertices snapped, 1 unsnapped (Corona Australis' first
   vertex, whose only star is outside the shipped pack), one hand override (Eta Cygni).

## Comparison with the IAU charts (from the PDFs)

This section replaces the first by-eye comparison, which read the chart GIFs and was unreliable
(it missed, for example, that the Lyra chart draws two lines to Vega, hidden under the star's
dot). The comparison now reads the exact line segments out of the vector chart PDFs and sets three
edge lists side by side: ours (master's `iau.json`), the IAU/Sky & Telescope charts, and
Stellarium's western sky culture.

### Sources

| Source | Terms | Use |
|---|---|---|
| Ours: `iau.json` on master | GPLv3 | The figures being audited. |
| IAU/Sky & Telescope chart PDFs, mirrored in `source-data/iau/` (the PDFs are gitignored; also in the mirror archive) | CC BY 4.0 | Vector line segments read by `tools/iau_pdf_edges.py`: green strokes, mapped to the nearest catalogue star at each end, with the line weight (2.0, 1.38 or 0.75 pt). |
| Stellarium western sky culture, `western/index.json` in [Stellarium/stellarium-skycultures](https://github.com/Stellarium/stellarium-skycultures/blob/master/western/index.json), read 2026-12-04 | Its `description.md` says "Text and data: CC BY-SA" | **Comparison only.** Its HIP-number lines were mapped to our stars by position and compared; none of its data is in this repo. Only our derived edge-by-edge result is committed (`figure-audit/edge-comparison.json`). |
| HYG database v4.1 (astronexus/HYG-Database) | CC BY-SA 4.0 | Used once to turn Stellarium's HIP numbers into positions. Not stored. |
| in-the-sky.org charts (Dominic Ford) | See "Tiebreaker" below | Manual tiebreaker by eye. Not downloaded, not scraped, not committed. |

Method, briefly. Each PDF page is georeferenced by fitting a conic (or azimuthal, near the pole)
projection to its grid labels and then to the star dots, checked against the catalogue (33 or more of
the 40 brightest dots land within 2 pt on 82 of 89 charts). Each green polyline vertex sits on a
star centre, so consecutive vertices are edges. Only stars brighter than V 5.6 (the shipped pack)
count; visual doubles (under 0.08 degrees) are merged so either component compares equal; an edge
is attributed to a constellation by the designations of its two stars, as the snap tool does. An
edge missing from the IAU list only counts as missing when some chart shows both of its stars.

Limits. Auriga and Caelum are raster images inside the PDF (no segments to read). Chamaeleon and
Octans could not be georeferenced, and Cepheus, Monoceros and Virgo fitted only weakly (23 to 24
of 40). **No change was applied to those seven**, and the two raster charts count as "no IAU data".
Corona Australis stays ours by decision. Mensa and Microscopium, where the IAU and Stellarium draw
no figure, were not emptied.

### Results

Per constellation (88): **10 agree-all, 8 IAU suspect, 3 ours suspect, 9 Stellarium differs, 58 all differ.**
The categories are by edge. "IAU suspect" means every difference is an edge ours and Stellarium
share and the IAU lacks (or the reverse). "Ours suspect" means ours differs from the two others
that agree. "All differ" means the differences point different ways, which is most figures:
the sources use different conventions for the extended figure.

Edge by edge: 355 edges are in all three; 68 are in the IAU and Stellarium but not ours; 165 are
in ours only; 171 are IAU-only; 74 are in ours and Stellarium but not the IAU; 168 are
Stellarium-only; 164 are in ours and the IAU but not Stellarium.

**Data policy applied.** An IAU edge change goes into `iau.json` only where the IAU and
Stellarium agree and ours differs: 66 edges added and 149 removed across 45 figures, the rest left
at master. Where the IAU differs from both ours and Stellarium, master's version stays and the
figure is listed under "Needs a decision" below. Of the 55 figures the earlier by-eye pass had
changed, 14 are back to master's version, 34 changed only in part (the edges the sources agree
on) and 7 are as the by-eye pass left them; the by-eye pass's Serpens split into two figures is also
reverted, so the catalogue is 88 figures again.

Lyra (the case that exposed the misreading): the chart draws Vega–Zeta (all three sources have
it), Vega–Epsilon and Epsilon–Zeta, plus Zeta–Beta, Zeta–Delta, Delta–Gamma and Beta–Gamma. Ours
and Stellarium both lack Vega–Epsilon and Epsilon–Zeta, so Lyra is "IAU suspect" and master's
version stays.

`source-data/constellations/iau-core-edges.json` records every edge the charts draw, with its line
weight (2 heavy, 1 medium, 0 thin), for the future `core` flag. It is a separate file; nothing in
Kotlin reads it. Which weight counts as "core" is open: Lyra's own figure is all medium, Cygnus's
long beam is heavy.

### Table

Picture columns: the IAU chart, our figure on master (before), ours in this change (after).
Regenerate pictures with `tools/render_figures.py`, the edges with `tools/iau_pdf_edges.py` and
`tools/compare_figure_edges.py`. "Tiebreaker" appears for the constellations with a dispute.

| Constellation | IAU chart | Sky Map before | Sky Map after | Category | Edges | Tiebreaker (view by hand) |
|---|---|---|---|---|---|---|
| Andromeda | <a href="../../source-data/iau/AND/AND.gif"><img src="../../source-data/iau/AND/AND.gif" width="200"></a> | <img src="figure-audit/and-before.svg" width="200"> | <img src="figure-audit/and-after.svg" width="200"> | all differ | 4 agree · applied +1/−5 |  |
| Antlia | <a href="../../source-data/iau/ANT/ANT.gif"><img src="../../source-data/iau/ANT/ANT.gif" width="200"></a> | <img src="figure-audit/ant-before.svg" width="200"> | <img src="figure-audit/ant-after.svg" width="200"> | all differ | 0 agree · applied +0/−2 |  |
| Apus | <a href="../../source-data/iau/APS/APS.gif"><img src="../../source-data/iau/APS/APS.gif" width="200"></a> | <img src="figure-audit/aps-before.svg" width="200"> | <img src="figure-audit/aps-after.svg" width="200"> | all differ | 1 agree · applied +1/−2 |  |
| Aquarius | <a href="../../source-data/iau/AQR/AQR.gif"><img src="../../source-data/iau/AQR/AQR.gif" width="200"></a> | <img src="figure-audit/aqr-before.svg" width="200"> | <img src="figure-audit/aqr-after.svg" width="200"> | all differ | 3 agree · applied +4/−14 · **disputed 5** | <a href="https://in-the-sky.org/data/charts/AQR_3_names.svg">AQR</a> |
| Aquila | <a href="../../source-data/iau/AQL/AQL.gif"><img src="../../source-data/iau/AQL/AQL.gif" width="200"></a> | <img src="figure-audit/aql-before.svg" width="200"> | <img src="figure-audit/aql-after.svg" width="200"> | all differ | 5 agree · applied +2/−3 · **disputed 4** | <a href="https://in-the-sky.org/data/charts/AQL_3_names.svg">AQL</a> |
| Ara | <a href="../../source-data/iau/ARA/ARA.gif"><img src="../../source-data/iau/ARA/ARA.gif" width="200"></a> | <img src="figure-audit/ara-before.svg" width="200"> | <img src="figure-audit/ara-after.svg" width="200"> | all differ | 2 agree · applied +2/−1 · **disputed 3** | <a href="https://in-the-sky.org/data/charts/ARA_3_names.svg">ARA</a> |
| Aries | <a href="../../source-data/iau/ARI/ARI.gif"><img src="../../source-data/iau/ARI/ARI.gif" width="200"></a> | <img src="figure-audit/ari-before.svg" width="200"> | <img src="figure-audit/ari-after.svg" width="200"> | agree-all | 3 agree |  |
| Auriga | <a href="../../source-data/iau/AUR/AUR.gif"><img src="../../source-data/iau/AUR/AUR.gif" width="200"></a> | <img src="figure-audit/aur-before.svg" width="200"> | <img src="figure-audit/aur-after.svg" width="200"> | all differ | 2 agree · not applied: IAU PDF is a raster image · **disputed 6** | <a href="https://in-the-sky.org/data/charts/AUR_3_names.svg">AUR</a> |
| Boötes | <a href="../../source-data/iau/BOO/BOO.gif"><img src="../../source-data/iau/BOO/BOO.gif" width="200"></a> | <img src="figure-audit/boo-before.svg" width="200"> | <img src="figure-audit/boo-after.svg" width="200"> | all differ | 6 agree · applied +2/−5 · **disputed 4** | <a href="https://in-the-sky.org/data/charts/BOO_3_names.svg">BOO</a> |
| Caelum | <a href="../../source-data/iau/CAE/CAE.gif"><img src="../../source-data/iau/CAE/CAE.gif" width="200"></a> | <img src="figure-audit/cae-before.svg" width="200"> | <img src="figure-audit/cae-after.svg" width="200"> | Stellarium differs | 2 agree · not applied: IAU PDF is a raster image | <a href="https://in-the-sky.org/data/charts/CAE_3_names.svg">CAE</a> |
| Camelopardalis | <a href="../../source-data/iau/CAM/CAM.gif"><img src="../../source-data/iau/CAM/CAM.gif" width="200"></a> | <img src="figure-audit/cam-before.svg" width="200"> | <img src="figure-audit/cam-after.svg" width="200"> | all differ | 1 agree · **disputed 1** | <a href="https://in-the-sky.org/data/charts/CAM_3_names.svg">CAM</a> |
| Cancer | <a href="../../source-data/iau/CNC/CNC.gif"><img src="../../source-data/iau/CNC/CNC.gif" width="200"></a> | <img src="figure-audit/cnc-before.svg" width="200"> | <img src="figure-audit/cnc-after.svg" width="200"> | all differ | 4 agree · applied +0/−2 · **disputed 1** | <a href="https://in-the-sky.org/data/charts/CNC_3_names.svg">CNC</a> |
| Canes Venatici | <a href="../../source-data/iau/CVN/CVN.gif"><img src="../../source-data/iau/CVN/CVN.gif" width="200"></a> | <img src="figure-audit/cvn-before.svg" width="200"> | <img src="figure-audit/cvn-after.svg" width="200"> | agree-all | 1 agree |  |
| Canis Major | <a href="../../source-data/iau/CMA/CMA.gif"><img src="../../source-data/iau/CMA/CMA.gif" width="200"></a> | <img src="figure-audit/cma-before.svg" width="200"> | <img src="figure-audit/cma-after.svg" width="200"> | all differ | 6 agree · applied +1/−4 · **disputed 6** | <a href="https://in-the-sky.org/data/charts/CMA_3_names.svg">CMA</a> |
| Canis Minor | <a href="../../source-data/iau/CMI/CMI.gif"><img src="../../source-data/iau/CMI/CMI.gif" width="200"></a> | <img src="figure-audit/cmi-before.svg" width="200"> | <img src="figure-audit/cmi-after.svg" width="200"> | agree-all | 1 agree |  |
| Capricornus | <a href="../../source-data/iau/CAP/CAP.gif"><img src="../../source-data/iau/CAP/CAP.gif" width="200"></a> | <img src="figure-audit/cap-before.svg" width="200"> | <img src="figure-audit/cap-after.svg" width="200"> | all differ | 2 agree · applied +1/−6 · **disputed 10** | <a href="https://in-the-sky.org/data/charts/CAP_3_names.svg">CAP</a> |
| Carina | <a href="../../source-data/iau/CAR/CAR.gif"><img src="../../source-data/iau/CAR/CAR.gif" width="200"></a> | <img src="figure-audit/car-before.svg" width="200"> | <img src="figure-audit/car-after.svg" width="200"> | all differ | 3 agree · applied +1/−4 · **disputed 2** | <a href="https://in-the-sky.org/data/charts/CAR_3_names.svg">CAR</a> |
| Cassiopeia | <a href="../../source-data/iau/CAS/CAS.gif"><img src="../../source-data/iau/CAS/CAS.gif" width="200"></a> | <img src="figure-audit/cas-before.svg" width="200"> | <img src="figure-audit/cas-after.svg" width="200"> | IAU suspect | 4 agree · **disputed 1** | <a href="https://in-the-sky.org/data/charts/CAS_3_names.svg">CAS</a> |
| Centaurus | <a href="../../source-data/iau/CEN/CEN.gif"><img src="../../source-data/iau/CEN/CEN.gif" width="200"></a> | <img src="figure-audit/cen-before.svg" width="200"> | <img src="figure-audit/cen-after.svg" width="200"> | all differ | 8 agree · applied +1/−2 · **disputed 19** | <a href="https://in-the-sky.org/data/charts/CEN_3_names.svg">CEN</a> |
| Cepheus | <a href="../../source-data/iau/CEP/CEP.gif"><img src="../../source-data/iau/CEP/CEP.gif" width="200"></a> | <img src="figure-audit/cep-before.svg" width="200"> | <img src="figure-audit/cep-after.svg" width="200"> | IAU suspect | 4 agree · not applied: IAU chart georeference weak · **disputed 11** | <a href="https://in-the-sky.org/data/charts/CEP_3_names.svg">CEP</a> |
| Cetus | <a href="../../source-data/iau/CET/CET.gif"><img src="../../source-data/iau/CET/CET.gif" width="200"></a> | <img src="figure-audit/cet-before.svg" width="200"> | <img src="figure-audit/cet-after.svg" width="200"> | all differ | 8 agree · applied +1/−4 · **disputed 3** | <a href="https://in-the-sky.org/data/charts/CET_3_names.svg">CET</a> |
| Chamaeleon | <a href="../../source-data/iau/CHA/CHA.gif"><img src="../../source-data/iau/CHA/CHA.gif" width="200"></a> | <img src="figure-audit/cha-before.svg" width="200"> | <img src="figure-audit/cha-after.svg" width="200"> | all differ | 1 agree · not applied: IAU chart could not be georeferenced · **disputed 4** | <a href="https://in-the-sky.org/data/charts/CHA_3_names.svg">CHA</a> |
| Circinus | <a href="../../source-data/iau/CIR/CIR.gif"><img src="../../source-data/iau/CIR/CIR.gif" width="200"></a> | <img src="figure-audit/cir-before.svg" width="200"> | <img src="figure-audit/cir-after.svg" width="200"> | IAU suspect | 2 agree · **disputed 2** | <a href="https://in-the-sky.org/data/charts/CIR_3_names.svg">CIR</a> |
| Columba | <a href="../../source-data/iau/COL/COL.gif"><img src="../../source-data/iau/COL/COL.gif" width="200"></a> | <img src="figure-audit/col-before.svg" width="200"> | <img src="figure-audit/col-after.svg" width="200"> | Stellarium differs | 4 agree |  |
| Coma Berenices | <a href="../../source-data/iau/COM/COM.gif"><img src="../../source-data/iau/COM/COM.gif" width="200"></a> | <img src="figure-audit/com-before.svg" width="200"> | <img src="figure-audit/com-after.svg" width="200"> | agree-all | 2 agree |  |
| Corona Australis | <a href="../../source-data/iau/CRA/CRA.gif"><img src="../../source-data/iau/CRA/CRA.gif" width="200"></a> | <img src="figure-audit/cra-before.svg" width="200"> | <img src="figure-audit/cra-after.svg" width="200"> | all differ | 3 agree · not applied: kept ours (decided) · **disputed 3** | <a href="https://in-the-sky.org/data/charts/CRA_3_names.svg">CRA</a> |
| Corona Borealis | <a href="../../source-data/iau/CRB/CRB.gif"><img src="../../source-data/iau/CRB/CRB.gif" width="200"></a> | <img src="figure-audit/crb-before.svg" width="200"> | <img src="figure-audit/crb-after.svg" width="200"> | agree-all | 6 agree |  |
| Corvus | <a href="../../source-data/iau/CRV/CRV.gif"><img src="../../source-data/iau/CRV/CRV.gif" width="200"></a> | <img src="figure-audit/crv-before.svg" width="200"> | <img src="figure-audit/crv-after.svg" width="200"> | Stellarium differs | 5 agree |  |
| Crater | <a href="../../source-data/iau/CRT/CRT.gif"><img src="../../source-data/iau/CRT/CRT.gif" width="200"></a> | <img src="figure-audit/crt-before.svg" width="200"> | <img src="figure-audit/crt-after.svg" width="200"> | Stellarium differs | 8 agree |  |
| Crux | <a href="../../source-data/iau/CRU/CRU.gif"><img src="../../source-data/iau/CRU/CRU.gif" width="200"></a> | <img src="figure-audit/cru-before.svg" width="200"> | <img src="figure-audit/cru-after.svg" width="200"> | agree-all | 2 agree |  |
| Cygnus | <a href="../../source-data/iau/CYG/CYG.gif"><img src="../../source-data/iau/CYG/CYG.gif" width="200"></a> | <img src="figure-audit/cyg-before.svg" width="200"> | <img src="figure-audit/cyg-after.svg" width="200"> | all differ | 5 agree · applied +1/−0 · **disputed 9** | <a href="https://in-the-sky.org/data/charts/CYG_3_names.svg">CYG</a> |
| Delphinus | <a href="../../source-data/iau/DEL/DEL.gif"><img src="../../source-data/iau/DEL/DEL.gif" width="200"></a> | <img src="figure-audit/del-before.svg" width="200"> | <img src="figure-audit/del-after.svg" width="200"> | agree-all | 5 agree |  |
| Dorado | <a href="../../source-data/iau/DOR/DOR.gif"><img src="../../source-data/iau/DOR/DOR.gif" width="200"></a> | <img src="figure-audit/dor-before.svg" width="200"> | <img src="figure-audit/dor-after.svg" width="200"> | all differ | 2 agree · applied +3/−0 |  |
| Draco | <a href="../../source-data/iau/DRA/DRA.gif"><img src="../../source-data/iau/DRA/DRA.gif" width="200"></a> | <img src="figure-audit/dra-before.svg" width="200"> | <img src="figure-audit/dra-after.svg" width="200"> | IAU suspect | 12 agree · **disputed 6** | <a href="https://in-the-sky.org/data/charts/DRA_3_names.svg">DRA</a> |
| Equuleus | <a href="../../source-data/iau/EQU/EQU.gif"><img src="../../source-data/iau/EQU/EQU.gif" width="200"></a> | <img src="figure-audit/equ-before.svg" width="200"> | <img src="figure-audit/equ-after.svg" width="200"> | Stellarium differs | 1 agree |  |
| Eridanus | <a href="../../source-data/iau/ERI/ERI.gif"><img src="../../source-data/iau/ERI/ERI.gif" width="200"></a> | <img src="figure-audit/eri-before.svg" width="200"> | <img src="figure-audit/eri-after.svg" width="200"> | all differ | 9 agree · applied +6/−6 · **disputed 10** | <a href="https://in-the-sky.org/data/charts/ERI_3_names.svg">ERI</a> |
| Fornax | <a href="../../source-data/iau/FOR/FOR.gif"><img src="../../source-data/iau/FOR/FOR.gif" width="200"></a> | <img src="figure-audit/for-before.svg" width="200"> | <img src="figure-audit/for-after.svg" width="200"> | Stellarium differs | 1 agree |  |
| Gemini | <a href="../../source-data/iau/GEM/GEM.gif"><img src="../../source-data/iau/GEM/GEM.gif" width="200"></a> | <img src="figure-audit/gem-before.svg" width="200"> | <img src="figure-audit/gem-after.svg" width="200"> | ours suspect | 14 agree · applied +2/−2 |  |
| Grus | <a href="../../source-data/iau/GRU/GRU.gif"><img src="../../source-data/iau/GRU/GRU.gif" width="200"></a> | <img src="figure-audit/gru-before.svg" width="200"> | <img src="figure-audit/gru-after.svg" width="200"> | all differ | 3 agree · applied +0/−3 · **disputed 4** | <a href="https://in-the-sky.org/data/charts/GRU_3_names.svg">GRU</a> |
| Hercules | <a href="../../source-data/iau/HER/HER.gif"><img src="../../source-data/iau/HER/HER.gif" width="200"></a> | <img src="figure-audit/her-before.svg" width="200"> | <img src="figure-audit/her-after.svg" width="200"> | all differ | 11 agree · applied +5/−10 · **disputed 3** | <a href="https://in-the-sky.org/data/charts/HER_3_names.svg">HER</a> |
| Horologium | <a href="../../source-data/iau/HOR/HOR.gif"><img src="../../source-data/iau/HOR/HOR.gif" width="200"></a> | <img src="figure-audit/hor-before.svg" width="200"> | <img src="figure-audit/hor-after.svg" width="200"> | all differ | 0 agree · applied +1/−0 · **disputed 1** | <a href="https://in-the-sky.org/data/charts/HOR_3_names.svg">HOR</a> |
| Hydra | <a href="../../source-data/iau/HYA/HYA.gif"><img src="../../source-data/iau/HYA/HYA.gif" width="200"></a> | <img src="figure-audit/hya-before.svg" width="200"> | <img src="figure-audit/hya-after.svg" width="200"> | all differ | 8 agree · applied +1/−1 · **disputed 5** | <a href="https://in-the-sky.org/data/charts/HYA_3_names.svg">HYA</a> |
| Hydrus | <a href="../../source-data/iau/HYI/HYI.gif"><img src="../../source-data/iau/HYI/HYI.gif" width="200"></a> | <img src="figure-audit/hyi-before.svg" width="200"> | <img src="figure-audit/hyi-after.svg" width="200"> | IAU suspect | 1 agree · **disputed 4** | <a href="https://in-the-sky.org/data/charts/HYI_3_names.svg">HYI</a> |
| Indus | <a href="../../source-data/iau/IND/IND.gif"><img src="../../source-data/iau/IND/IND.gif" width="200"></a> | <img src="figure-audit/ind-before.svg" width="200"> | <img src="figure-audit/ind-after.svg" width="200"> | all differ | 1 agree · **disputed 4** | <a href="https://in-the-sky.org/data/charts/IND_3_names.svg">IND</a> |
| Lacerta | <a href="../../source-data/iau/LAC/LAC.gif"><img src="../../source-data/iau/LAC/LAC.gif" width="200"></a> | <img src="figure-audit/lac-before.svg" width="200"> | <img src="figure-audit/lac-after.svg" width="200"> | all differ | 4 agree · **disputed 3** | <a href="https://in-the-sky.org/data/charts/LAC_3_names.svg">LAC</a> |
| Leo | <a href="../../source-data/iau/LEO/LEO.gif"><img src="../../source-data/iau/LEO/LEO.gif" width="200"></a> | <img src="figure-audit/leo-before.svg" width="200"> | <img src="figure-audit/leo-after.svg" width="200"> | all differ | 6 agree · applied +3/−5 |  |
| Leo Minor | <a href="../../source-data/iau/LMI/LMI.gif"><img src="../../source-data/iau/LMI/LMI.gif" width="200"></a> | <img src="figure-audit/lmi-before.svg" width="200"> | <img src="figure-audit/lmi-after.svg" width="200"> | all differ | 2 agree · applied +1/−0 · **disputed 3** | <a href="https://in-the-sky.org/data/charts/LMI_3_names.svg">LMI</a> |
| Lepus | <a href="../../source-data/iau/LEP/LEP.gif"><img src="../../source-data/iau/LEP/LEP.gif" width="200"></a> | <img src="figure-audit/lep-before.svg" width="200"> | <img src="figure-audit/lep-after.svg" width="200"> | Stellarium differs | 11 agree |  |
| Libra | <a href="../../source-data/iau/LIB/LIB.gif"><img src="../../source-data/iau/LIB/LIB.gif" width="200"></a> | <img src="figure-audit/lib-before.svg" width="200"> | <img src="figure-audit/lib-after.svg" width="200"> | all differ | 3 agree · **disputed 1** | <a href="https://in-the-sky.org/data/charts/LIB_3_names.svg">LIB</a> |
| Lupus | <a href="../../source-data/iau/LUP/LUP.gif"><img src="../../source-data/iau/LUP/LUP.gif" width="200"></a> | <img src="figure-audit/lup-before.svg" width="200"> | <img src="figure-audit/lup-after.svg" width="200"> | all differ | 3 agree · applied +2/−3 · **disputed 6** | <a href="https://in-the-sky.org/data/charts/LUP_3_names.svg">LUP</a> |
| Lynx | <a href="../../source-data/iau/LYN/LYN.gif"><img src="../../source-data/iau/LYN/LYN.gif" width="200"></a> | <img src="figure-audit/lyn-before.svg" width="200"> | <img src="figure-audit/lyn-after.svg" width="200"> | ours suspect | 4 agree · applied +3/−1 |  |
| Lyra | <a href="../../source-data/iau/LYR/LYR.gif"><img src="../../source-data/iau/LYR/LYR.gif" width="200"></a> | <img src="figure-audit/lyr-before.svg" width="200"> | <img src="figure-audit/lyr-after.svg" width="200"> | IAU suspect | 5 agree · **disputed 2** | <a href="https://in-the-sky.org/data/charts/LYR_3_names.svg">LYR</a> |
| Mensa | <a href="../../source-data/iau/MEN/MEN.gif"><img src="../../source-data/iau/MEN/MEN.gif" width="200"></a> | <img src="figure-audit/men-before.svg" width="200"> | <img src="figure-audit/men-after.svg" width="200"> | all differ | 0 agree · not applied: IAU and Stellarium draw no figure; not removed | <a href="https://in-the-sky.org/data/charts/MEN_3_names.svg">MEN</a> |
| Microscopium | <a href="../../source-data/iau/MIC/MIC.gif"><img src="../../source-data/iau/MIC/MIC.gif" width="200"></a> | <img src="figure-audit/mic-before.svg" width="200"> | <img src="figure-audit/mic-after.svg" width="200"> | all differ | 0 agree · not applied: IAU and Stellarium draw no figure; not removed · **disputed 2** | <a href="https://in-the-sky.org/data/charts/MIC_3_names.svg">MIC</a> |
| Monoceros | <a href="../../source-data/iau/MON/MON.gif"><img src="../../source-data/iau/MON/MON.gif" width="200"></a> | <img src="figure-audit/mon-before.svg" width="200"> | <img src="figure-audit/mon-after.svg" width="200"> | all differ | 2 agree · not applied: IAU chart georeference weak | <a href="https://in-the-sky.org/data/charts/MON_3_names.svg">MON</a> |
| Musca | <a href="../../source-data/iau/MUS/MUS.gif"><img src="../../source-data/iau/MUS/MUS.gif" width="200"></a> | <img src="figure-audit/mus-before.svg" width="200"> | <img src="figure-audit/mus-after.svg" width="200"> | all differ | 2 agree · **disputed 2** | <a href="https://in-the-sky.org/data/charts/MUS_3_names.svg">MUS</a> |
| Norma | <a href="../../source-data/iau/NOR/NOR.gif"><img src="../../source-data/iau/NOR/NOR.gif" width="200"></a> | <img src="figure-audit/nor-before.svg" width="200"> | <img src="figure-audit/nor-after.svg" width="200"> | Stellarium differs | 2 agree |  |
| Octans | <a href="../../source-data/iau/OCT/OCT.gif"><img src="../../source-data/iau/OCT/OCT.gif" width="200"></a> | <img src="figure-audit/oct-before.svg" width="200"> | <img src="figure-audit/oct-after.svg" width="200"> | IAU suspect | 3 agree · not applied: IAU chart could not be georeferenced · **disputed 1** | <a href="https://in-the-sky.org/data/charts/OCT_3_names.svg">OCT</a> |
| Ophiuchus | <a href="../../source-data/iau/OPH/OPH.gif"><img src="../../source-data/iau/OPH/OPH.gif" width="200"></a> | <img src="figure-audit/oph-before.svg" width="200"> | <img src="figure-audit/oph-after.svg" width="200"> | all differ | 4 agree · applied +0/−13 · **disputed 5** | <a href="https://in-the-sky.org/data/charts/OPH_3_names.svg">OPH</a> |
| Orion | <a href="../../source-data/iau/ORI/ORI.gif"><img src="../../source-data/iau/ORI/ORI.gif" width="200"></a> | <img src="figure-audit/ori-before.svg" width="200"> | <img src="figure-audit/ori-after.svg" width="200"> | all differ | 11 agree · applied +3/−3 · **disputed 9** | <a href="https://in-the-sky.org/data/charts/ORI_3_names.svg">ORI</a> |
| Pavo | <a href="../../source-data/iau/PAV/PAV.gif"><img src="../../source-data/iau/PAV/PAV.gif" width="200"></a> | <img src="figure-audit/pav-before.svg" width="200"> | <img src="figure-audit/pav-after.svg" width="200"> | all differ | 8 agree · applied +1/−3 · **disputed 6** | <a href="https://in-the-sky.org/data/charts/PAV_3_names.svg">PAV</a> |
| Pegasus | <a href="../../source-data/iau/PEG/PEG.gif"><img src="../../source-data/iau/PEG/PEG.gif" width="200"></a> | <img src="figure-audit/peg-before.svg" width="200"> | <img src="figure-audit/peg-after.svg" width="200"> | all differ | 9 agree · **disputed 3** | <a href="https://in-the-sky.org/data/charts/PEG_3_names.svg">PEG</a> |
| Perseus | <a href="../../source-data/iau/PER/PER.gif"><img src="../../source-data/iau/PER/PER.gif" width="200"></a> | <img src="figure-audit/per-before.svg" width="200"> | <img src="figure-audit/per-after.svg" width="200"> | all differ | 6 agree · applied +2/−6 · **disputed 4** | <a href="https://in-the-sky.org/data/charts/PER_3_names.svg">PER</a> |
| Phoenix | <a href="../../source-data/iau/PHE/PHE.gif"><img src="../../source-data/iau/PHE/PHE.gif" width="200"></a> | <img src="figure-audit/phe-before.svg" width="200"> | <img src="figure-audit/phe-after.svg" width="200"> | all differ | 1 agree · applied +2/−4 · **disputed 8** | <a href="https://in-the-sky.org/data/charts/PHE_3_names.svg">PHE</a> |
| Pictor | <a href="../../source-data/iau/PIC/PIC.gif"><img src="../../source-data/iau/PIC/PIC.gif" width="200"></a> | <img src="figure-audit/pic-before.svg" width="200"> | <img src="figure-audit/pic-after.svg" width="200"> | ours suspect | 2 agree · applied +0/−2 |  |
| Pisces | <a href="../../source-data/iau/PSC/PSC.gif"><img src="../../source-data/iau/PSC/PSC.gif" width="200"></a> | <img src="figure-audit/psc-before.svg" width="200"> | <img src="figure-audit/psc-after.svg" width="200"> | all differ | 11 agree · applied +0/−1 · **disputed 4** | <a href="https://in-the-sky.org/data/charts/PSC_3_names.svg">PSC</a> |
| Piscis Austrinus | <a href="../../source-data/iau/PSA/PSA.gif"><img src="../../source-data/iau/PSA/PSA.gif" width="200"></a> | <img src="figure-audit/psa-before.svg" width="200"> | <img src="figure-audit/psa-after.svg" width="200"> | all differ | 1 agree · applied +0/−2 · **disputed 5** | <a href="https://in-the-sky.org/data/charts/PSA_3_names.svg">PSA</a> |
| Puppis | <a href="../../source-data/iau/PUP/PUP.gif"><img src="../../source-data/iau/PUP/PUP.gif" width="200"></a> | <img src="figure-audit/pup-before.svg" width="200"> | <img src="figure-audit/pup-after.svg" width="200"> | all differ | 0 agree · applied +2/−6 · **disputed 7** | <a href="https://in-the-sky.org/data/charts/PUP_3_names.svg">PUP</a> |
| Pyxis | <a href="../../source-data/iau/PYX/PYX.gif"><img src="../../source-data/iau/PYX/PYX.gif" width="200"></a> | <img src="figure-audit/pyx-before.svg" width="200"> | <img src="figure-audit/pyx-after.svg" width="200"> | IAU suspect | 2 agree · **disputed 1** | <a href="https://in-the-sky.org/data/charts/PYX_3_names.svg">PYX</a> |
| Reticulum | <a href="../../source-data/iau/RET/RET.gif"><img src="../../source-data/iau/RET/RET.gif" width="200"></a> | <img src="figure-audit/ret-before.svg" width="200"> | <img src="figure-audit/ret-after.svg" width="200"> | agree-all | 4 agree |  |
| Sagitta | <a href="../../source-data/iau/SGE/SGE.gif"><img src="../../source-data/iau/SGE/SGE.gif" width="200"></a> | <img src="figure-audit/sge-before.svg" width="200"> | <img src="figure-audit/sge-after.svg" width="200"> | Stellarium differs | 3 agree |  |
| Sagittarius | <a href="../../source-data/iau/SGR/SGR.gif"><img src="../../source-data/iau/SGR/SGR.gif" width="200"></a> | <img src="figure-audit/sgr-before.svg" width="200"> | <img src="figure-audit/sgr-after.svg" width="200"> | all differ | 10 agree · applied +4/−2 · **disputed 3** | <a href="https://in-the-sky.org/data/charts/SGR_3_names.svg">SGR</a> |
| Scorpius | <a href="../../source-data/iau/SCO/SCO.gif"><img src="../../source-data/iau/SCO/SCO.gif" width="200"></a> | <img src="figure-audit/sco-before.svg" width="200"> | <img src="figure-audit/sco-after.svg" width="200"> | all differ | 6 agree · applied +0/−2 · **disputed 7** | <a href="https://in-the-sky.org/data/charts/SCO_3_names.svg">SCO</a> |
| Sculptor | <a href="../../source-data/iau/SCL/SCL.gif"><img src="../../source-data/iau/SCL/SCL.gif" width="200"></a> | <img src="figure-audit/scl-before.svg" width="200"> | <img src="figure-audit/scl-after.svg" width="200"> | all differ | 1 agree · **disputed 1** | <a href="https://in-the-sky.org/data/charts/SCL_3_names.svg">SCL</a> |
| Scutum | <a href="../../source-data/iau/SCT/SCT.gif"><img src="../../source-data/iau/SCT/SCT.gif" width="200"></a> | <img src="figure-audit/sct-before.svg" width="200"> | <img src="figure-audit/sct-after.svg" width="200"> | all differ | 2 agree · **disputed 2** | <a href="https://in-the-sky.org/data/charts/SCT_3_names.svg">SCT</a> |
| Serpens | <a href="../../source-data/iau/SER/SERCP.gif"><img src="../../source-data/iau/SER/SERCP.gif" width="200"></a><br><a href="../../source-data/iau/SER/SERCD.gif">Cauda chart</a> | <img src="figure-audit/ser-before.svg" width="200"> | <img src="figure-audit/ser-after.svg" width="200"> | all differ | 6 agree · applied +1/−0 · **disputed 6** | <a href="https://in-the-sky.org/data/charts/SER1_3_names.svg">SER1</a>, <a href="https://in-the-sky.org/data/charts/SER2_3_names.svg">SER2</a> |
| Sextans | <a href="../../source-data/iau/SEX/SEX.gif"><img src="../../source-data/iau/SEX/SEX.gif" width="200"></a> | <img src="figure-audit/sex-before.svg" width="200"> | <img src="figure-audit/sex-after.svg" width="200"> | all differ | 1 agree · applied +0/−1 · **disputed 1** | <a href="https://in-the-sky.org/data/charts/SEX_3_names.svg">SEX</a> |
| Taurus | <a href="../../source-data/iau/TAU/TAU.gif"><img src="../../source-data/iau/TAU/TAU.gif" width="200"></a> | <img src="figure-audit/tau-before.svg" width="200"> | <img src="figure-audit/tau-after.svg" width="200"> | all differ | 5 agree · applied +0/−2 · **disputed 3** | <a href="https://in-the-sky.org/data/charts/TAU_3_names.svg">TAU</a> |
| Telescopium | <a href="../../source-data/iau/TEL/TEL.gif"><img src="../../source-data/iau/TEL/TEL.gif" width="200"></a> | <img src="figure-audit/tel-before.svg" width="200"> | <img src="figure-audit/tel-after.svg" width="200"> | all differ | 0 agree · applied +1/−6 |  |
| Triangulum | <a href="../../source-data/iau/TRI/TRI.gif"><img src="../../source-data/iau/TRI/TRI.gif" width="200"></a> | <img src="figure-audit/tri-before.svg" width="200"> | <img src="figure-audit/tri-after.svg" width="200"> | agree-all | 3 agree |  |
| Triangulum Australe | <a href="../../source-data/iau/TRA/TRA.gif"><img src="../../source-data/iau/TRA/TRA.gif" width="200"></a> | <img src="figure-audit/tra-before.svg" width="200"> | <img src="figure-audit/tra-after.svg" width="200"> | all differ | 2 agree · **disputed 1** | <a href="https://in-the-sky.org/data/charts/TRA_3_names.svg">TRA</a> |
| Tucana | <a href="../../source-data/iau/TUC/TUC.gif"><img src="../../source-data/iau/TUC/TUC.gif" width="200"></a> | <img src="figure-audit/tuc-before.svg" width="200"> | <img src="figure-audit/tuc-after.svg" width="200"> | all differ | 2 agree · applied +0/−2 · **disputed 2** | <a href="https://in-the-sky.org/data/charts/TUC_3_names.svg">TUC</a> |
| Ursa Major | <a href="../../source-data/iau/UMA/UMA.gif"><img src="../../source-data/iau/UMA/UMA.gif" width="200"></a> | <img src="figure-audit/uma-before.svg" width="200"> | <img src="figure-audit/uma-after.svg" width="200"> | all differ | 10 agree · applied +4/−6 · **disputed 7** | <a href="https://in-the-sky.org/data/charts/UMA_3_names.svg">UMA</a> |
| Ursa Minor | <a href="../../source-data/iau/UMI/UMI.gif"><img src="../../source-data/iau/UMI/UMI.gif" width="200"></a> | <img src="figure-audit/umi-before.svg" width="200"> | <img src="figure-audit/umi-after.svg" width="200"> | agree-all | 7 agree |  |
| Vela | <a href="../../source-data/iau/VEL/VEL.gif"><img src="../../source-data/iau/VEL/VEL.gif" width="200"></a> | <img src="figure-audit/vel-before.svg" width="200"> | <img src="figure-audit/vel-after.svg" width="200"> | all differ | 5 agree · applied +1/−1 · **disputed 1** | <a href="https://in-the-sky.org/data/charts/VEL_3_names.svg">VEL</a> |
| Virgo | <a href="../../source-data/iau/VIR/VIR.gif"><img src="../../source-data/iau/VIR/VIR.gif" width="200"></a> | <img src="figure-audit/vir-before.svg" width="200"> | <img src="figure-audit/vir-after.svg" width="200"> | all differ | 5 agree · not applied: IAU chart georeference weak · **disputed 4** | <a href="https://in-the-sky.org/data/charts/VIR_3_names.svg">VIR</a> |
| Volans | <a href="../../source-data/iau/VOL/VOL.gif"><img src="../../source-data/iau/VOL/VOL.gif" width="200"></a> | <img src="figure-audit/vol-before.svg" width="200"> | <img src="figure-audit/vol-after.svg" width="200"> | all differ | 5 agree · applied +0/−1 · **disputed 4** | <a href="https://in-the-sky.org/data/charts/VOL_3_names.svg">VOL</a> |
| Vulpecula | <a href="../../source-data/iau/VUL/VUL.gif"><img src="../../source-data/iau/VUL/VUL.gif" width="200"></a> | <img src="figure-audit/vul-before.svg" width="200"> | <img src="figure-audit/vul-after.svg" width="200"> | all differ | 0 agree · applied +0/−1 |  |

### Edge differences by constellation

Edges are given as the stars they join (Bayer or Flamsteed designations, or catalogue ids).

<details><summary>Andromeda</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): γ1 And – β And
- **IAU and Stellarium lack, ours draws: removed** (5): θ And – σ And; θ And – ι And; σ And – π And; υ And – γ1 And; υ And – β And
- **Stellarium lacks, ours and IAU draw (info)** (10): π And – δ And; π And – β And; ε And – δ And; ε And – ζ And; ζ And – η And; ν And – φ And; φ And – 51 And; ο And – ι And; λ And – κ And; ι And – κ And

</details>

<details><summary>Antlia</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): ε Ant – θ Ant; θ Ant – α Ant
- **Stellarium draws, ours and IAU lack (info)** (1): η Ant – α Ant
- **Stellarium lacks, ours and IAU draw (info)** (2): ε Ant – α Ant; α Ant – ι Ant

</details>

<details><summary>Apus</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): α Aps – γ Aps
- **IAU and Stellarium lack, ours draws: removed** (2): α Aps – δ1 Aps; δ1 Aps – γ Aps
- **Stellarium lacks, ours and IAU draw (info)** (1): δ1 Aps – β Aps

</details>

<details><summary>Aquarius</summary>

- **IAU and Stellarium draw, ours lacks: added** (4): ε Aqr – β Aqr; α Aqr – θ Aqr; γ Aqr – j222848-000112; j222848-000112 – η Aqr
- **IAU and Stellarium lack, ours draws: removed** (14): ε Aqr – μ Aqr; μ Aqr – ν Aqr; ν Aqr – β Aqr; ο Aqr – α Aqr; ο Aqr – θ Aqr; γ Aqr – η Aqr; π Aqr – η Aqr; δ Aqr – ψ1 Aqr; 86 Aqr – 89 Aqr; 88 Aqr – 89 Aqr; 88 Aqr – ψ1 Aqr; φ Aqr – ψ1 Aqr; 98 Aqr – 99 Aqr; 99 Aqr – 101 Aqr
- **Disputed: IAU draws, ours and Stellarium lack** (5): ρ Aqr – λ Aqr; π Aqr – j222848-000112; δ Aqr – ψ2 Aqr; 88 Aqr – ψ2 Aqr; φ Aqr – ψ2 Aqr
- **Stellarium draws, ours and IAU lack (info)** (7): ι Aqr – θ Aqr; θ Aqr – σ Aqr; σ Aqr – τ2 Aqr; η Aqr – λ Aqr; λ Aqr – ψ1 Aqr; δ Aqr – 88 Aqr; ψ1 Aqr – 98 Aqr
- **Stellarium lacks, ours and IAU draw (info)** (6): β Aqr – ι Aqr; α Aqr – π Aqr; θ Aqr – λ Aqr; τ2 Aqr – λ Aqr; λ Aqr – φ Aqr; ψ2 Aqr – 98 Aqr

</details>

<details><summary>Aquila</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): ζ Aql – δ Aql; δ Aql – η Aql
- **IAU and Stellarium lack, ours draws: removed** (3): ζ Aql – γ Aql; ι Aql – η Aql; β Aql – θ Aql
- **Disputed: IAU draws, ours and Stellarium lack** (4): 12 Aql – λ Aql; ζ Aql – λ Aql; ι Aql – θ Aql; 64 Aql – θ Aql
- **Stellarium draws, ours and IAU lack (info)** (1): α Aql – δ Aql
- **Stellarium lacks, ours and IAU draw (info)** (2): λ Aql – ι Aql; δ Aql – γ Aql

</details>

<details><summary>Ara</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): η Ara – δ Ara; α Ara – θ Ara
- **IAU and Stellarium lack, ours draws: removed** (1): ζ Ara – β Ara
- **Disputed: IAU draws, ours and Stellarium lack** (2): j165400-575436 – ζ Ara; ε1 Ara – α Ara
- **Disputed: IAU lacks, ours and Stellarium draw** (1): β Ara – γ Ara
- **Stellarium draws, ours and IAU lack (info)** (2): ζ Ara – α Ara; β Ara – θ Ara
- **Stellarium lacks, ours and IAU draw (info)** (2): ζ Ara – ε1 Ara; β Ara – α Ara

</details>

<details><summary>Auriga</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (3): α Aur – η Aur; ι Aur – η Aur; ζ Aur – η Aur
- **Disputed: IAU lacks, ours and Stellarium draw** (3): β Tau – ι Aur; β Tau – θ Aur; ι Aur – ζ Aur
- **Stellarium draws, ours and IAU lack (info)** (1): α Aur – ζ Aur
- **Stellarium lacks, ours and IAU draw (info)** (4): α Aur – ε Aur; α Aur – δ Aur; ε Aur – ζ Aur; β Aur – δ Aur

</details>

<details><summary>Boötes</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): α Boo – ε Boo; α Boo – η Boo
- **IAU and Stellarium lack, ours draws: removed** (5): ε Boo – σ Boo; ε Boo – ζ Boo; η Boo – λ Boo; ρ Boo – σ Boo; δ Boo – μ1 Boo
- **Disputed: IAU draws, ours and Stellarium lack** (3): τ Boo – η Boo; κ2 Boo – λ Boo; κ2 Boo – θ Boo
- **Disputed: IAU lacks, ours and Stellarium draw** (1): υ Boo – η Boo
- **Stellarium lacks, ours and IAU draw (info)** (2): λ Boo – θ Boo; λ Boo – γ Boo

</details>

<details><summary>Caelum</summary>

- **Stellarium lacks, ours and IAU draw (info)** (1): β Cae – γ1 Cae

</details>

<details><summary>Camelopardalis</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (1): j034948+653148 – γ Cam
- **Stellarium draws, ours and IAU lack (info)** (4): j032848+595624 – γ Cam; j032848+595624 – j035736+630412; γ Cam – j052248+791348; j035736+630412 – α Cam
- **Stellarium lacks, ours and IAU draw (info)** (3): α Cam – β Cam; α Cam – j061836+691912; 7 Cam – β Cam

</details>

<details><summary>Cancer</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): 8 Cnc – β Cnc; 8 Cnc – γ Cnc
- **Disputed: IAU draws, ours and Stellarium lack** (1): β Cnc – 27 Cnc
- **Stellarium draws, ours and IAU lack (info)** (1): χ Cnc – γ Cnc

</details>

<details><summary>Canis Major</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): β CMa – α CMa
- **IAU and Stellarium lack, ours draws: removed** (4): ε CMa – κ CMa; ξ1 CMa – ν2 CMa; ν2 CMa – ν3 CMa; ν3 CMa – α CMa
- **Disputed: IAU draws, ours and Stellarium lack** (2): δ CMa – η CMa; δ CMa – α CMa
- **Disputed: IAU lacks, ours and Stellarium draw** (4): ε CMa – ζ CMa; ο2 CMa – δ CMa; δ CMa – ω CMa; ω CMa – η CMa
- **Stellarium draws, ours and IAU lack (info)** (5): ε CMa – σ CMa; ξ2 CMa – ν2 CMa; ν2 CMa – α CMa; ο1 CMa – σ CMa; σ CMa – δ CMa
- **Stellarium lacks, ours and IAU draw (info)** (3): ε CMa – ο1 CMa; ε CMa – δ CMa; β CMa – ν2 CMa

</details>

<details><summary>Capricornus</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): β Cap – ψ Cap
- **IAU and Stellarium lack, ours draws: removed** (6): β Cap – ρ Cap; ρ Cap – ψ Cap; ρ Cap – η Cap; η Cap – θ Cap; η Cap – 24 Cap; ι Cap – 36 Cap
- **Disputed: IAU draws, ours and Stellarium lack** (6): α2 Cap – θ Cap; j204912-254648 – ω Cap; ω Cap – ζ Cap; θ Cap – γ Cap; ζ Cap – ε Cap; ε Cap – δ Cap
- **Disputed: IAU lacks, ours and Stellarium draw** (4): β Cap – θ Cap; θ Cap – ι Cap; θ Cap – ζ Cap; ι Cap – γ Cap
- **Stellarium draws, ours and IAU lack (info)** (2): ω Cap – θ Cap; ι Cap – ζ Cap
- **Stellarium lacks, ours and IAU draw (info)** (2): ψ Cap – ω Cap; ζ Cap – 36 Cap

</details>

<details><summary>Carina</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): j105324-585100 – j110824-585848
- **IAU and Stellarium lack, ours draws: removed** (4): α Car – χ Car; β Car – υ Car; ι Car – j094500-623036; j094500-623036 – υ Car
- **Disputed: IAU draws, ours and Stellarium lack** (2): j080036-540900 – ε Car; θ Car – j110636-622512
- **Stellarium draws, ours and IAU lack (info)** (10): α Car – ν Pup; α Car – ε Car; ζ Pup – ε Car; ε Car – j084048-594536; j084048-594536 – j091048-585812; j091048-585812 – ι Car; j101648-611948 – j102736-584424; j102736-584424 – j105324-585100; θ Car – j104348-603412; j104348-603412 – j110824-585848
- **Stellarium lacks, ours and IAU draw (info)** (3): χ Car – ε Car; ε Car – ι Car; j103148-614124 – θ Car

</details>

<details><summary>Cassiopeia</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (1): η Cas – γ Cas

</details>

<details><summary>Centaurus</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): ι Cen – j133112-392436
- **IAU and Stellarium lack, ours draws: removed** (2): π Cen – λ Cen; ι Cen – μ Cen
- **Disputed: IAU draws, ours and Stellarium lack** (15): ο1 Cen – ρ Cen; ρ Cen – σ Cen; j123936-395924 – ι Cen; γ Cen – ε Cen; j131200-374800 – ι Cen; j133112-392436 – μ Cen; μ Cen – ζ Cen; μ Cen – θ Cen; ζ Cen – υ2 Cen; φ Cen – υ1 Cen; φ Cen – υ2 Cen; φ Cen – χ Cen; φ Cen – η Cen; χ Cen – ψ Cen; θ Cen – ψ Cen
- **Disputed: IAU lacks, ours and Stellarium draw** (4): ν Cen – μ Cen; ν Cen – θ Cen; μ Cen – υ1 Cen; μ Cen – η Cen
- **Stellarium draws, ours and IAU lack (info)** (3): j113448-541536 – λ Cen; j113448-541536 – δ Cen; j133112-392436 – ν Cen
- **Stellarium lacks, ours and IAU draw (info)** (1): π Cen – δ Cen

</details>

<details><summary>Cepheus</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (9): α Cep – η Cep; α Cep – μ Cep; θ Cep – η Cep; μ Cep – ε Cep; 16 Cep – γ Cep; ζ Cep – ε Cep; ζ Cep – δ Cep; j221200+565024 – ε Cep; δ Cep – ι Cep
- **Disputed: IAU lacks, ours and Stellarium draw** (2): α Cep – ζ Cep; ζ Cep – ι Cep

</details>

<details><summary>Cetus</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): η Cet – θ Cet
- **IAU and Stellarium lack, ours draws: removed** (4): β Cet – υ Cet; ι Cet – θ Cet; ζ Cet – δ Cet; υ Cet – δ Cet
- **Disputed: IAU draws, ours and Stellarium lack** (3): ι Cet – η Cet; τ Cet – ζ Cet; ζ Cet – j020036-083112
- **Stellarium draws, ours and IAU lack (info)** (9): β Cet – η Cet; τ Cet – σ Cet; ζ Cet – ρ Cet; ξ1 Cet – ξ2 Cet; ρ Cet – ε Cet; ξ2 Cet – ν Cet; σ Cet – π Cet; ν Cet – γ Cet; ε Cet – π Cet
- **Stellarium lacks, ours and IAU draw (info)** (1): ξ2 Cet – γ Cet

</details>

<details><summary>Chamaeleon</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): α Cha – θ Cha; θ Cha – δ2 Cha *(not applied: IAU chart could not be georeferenced)*
- **Disputed: IAU draws, ours and Stellarium lack** (3): γ Cha – δ2 Cha; γ Cha – ε Cha; ε Cha – β Cha
- **Disputed: IAU lacks, ours and Stellarium draw** (1): γ Cha – β Cha
- **Stellarium lacks, ours and IAU draw (info)** (1): δ2 Cha – β Cha

</details>

<details><summary>Circinus</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (2): j145248-634836 – β Cir; j145248-634836 – γ Cir

</details>

<details><summary>Columba</summary>

- **Stellarium draws, ours and IAU lack (info)** (2): γ Col – κ Col; κ Col – δ Col
- **Stellarium lacks, ours and IAU draw (info)** (1): γ Col – δ Col

</details>

<details><summary>Corona Australis</summary>

- **IAU and Stellarium lack, ours draws: removed** (3): θ CrA – η1 CrA; λ CrA – ε CrA; η1 CrA – ζ CrA *(not applied: kept ours (decided))*
- **Disputed: IAU draws, ours and Stellarium lack** (1): θ CrA – δ CrA
- **Disputed: IAU lacks, ours and Stellarium draw** (2): ε CrA – j190636-370336; ζ CrA – δ CrA
- **Stellarium draws, ours and IAU lack (info)** (4): j183224-394200 – λ CrA; λ CrA – j185624-372024; j185624-372024 – ε CrA; j185624-424236 – ζ CrA

</details>

<details><summary>Corvus</summary>

- **Stellarium draws, ours and IAU lack (info)** (1): δ Crv – η Crv

</details>

<details><summary>Crater</summary>

- **Stellarium draws, ours and IAU lack (info)** (1): θ Crt – η Crt

</details>

<details><summary>Cygnus</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): κ Cyg – ι2 Cyg
- **Disputed: IAU draws, ours and Stellarium lack** (7): α Cyg – 32 Cyg; α Cyg – ν Cyg; ι2 Cyg – j194200+503148; ι2 Cyg – 32 Cyg; β1 Cyg – γ Cyg; j193112+501836 – δ Cyg; ν Cyg – ζ Cyg
- **Disputed: IAU lacks, ours and Stellarium draw** (2): β1 Cyg – η Cyg; η Cyg – γ Cyg
- **Stellarium draws, ours and IAU lack (info)** (1): ζ Cyg – μ1 Cyg

</details>

<details><summary>Dorado</summary>

- **IAU and Stellarium draw, ours lacks: added** (3): α Dor – β Dor; β Dor – j055400-630524; δ Dor – j055400-630524
- **Stellarium lacks, ours and IAU draw (info)** (2): α Dor – ζ Dor; ζ Dor – β Dor

</details>

<details><summary>Draco</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (3): ζ Dra – φ Dra; φ Dra – χ Dra; φ Dra – δ Dra
- **Disputed: IAU lacks, ours and Stellarium draw** (3): ζ Dra – χ Dra; χ Dra – τ Dra; τ Dra – ε Dra

</details>

<details><summary>Equuleus</summary>

- **Stellarium draws, ours and IAU lack (info)** (3): γ Equ – α Equ; δ Equ – β Equ; α Equ – β Equ
- **Stellarium lacks, ours and IAU draw (info)** (1): δ Equ – α Equ

</details>

<details><summary>Eridanus</summary>

- **IAU and Stellarium draw, ours lacks: added** (6): κ Eri – j023936-425324; j023936-425324 – ι Eri; τ1 Eri – τ3 Eri; θ1 Eri – j031948-430412; j034836-373712 – j034912-361200; j034912-361200 – υ4 Eri
- **IAU and Stellarium lack, ours draws: removed** (6): κ Eri – ι Eri; τ1 Eri – τ2 Eri; τ2 Eri – τ3 Eri; θ1 Eri – υ4 Eri; γ Eri – ο1 Eri; ο1 Eri – ν Eri
- **Disputed: IAU draws, ours and Stellarium lack** (5): χ Eri – κ Eri; η Eri – ε Eri; γ Eri – j041048-084912; γ Eri – ο2 Eri; ο2 Eri – ν Eri
- **Disputed: IAU lacks, ours and Stellarium draw** (5): χ Eri – φ Eri; φ Eri – κ Eri; τ1 Eri – η Eri; η Eri – ζ Eri; ζ Eri – ε Eri
- **Stellarium draws, ours and IAU lack (info)** (7): j031948-430412 – j034836-373712; δ Eri – ν Eri; τ6 Eri – υ2 Eri; 53 Eri – λ Eri; μ Eri – ω Eri; ω Eri – β Eri; β Eri – λ Eri
- **Stellarium lacks, ours and IAU draw (info)** (7): δ Eri – π Eri; π Eri – γ Eri; τ6 Eri – τ8 Eri; τ8 Eri – τ9 Eri; τ9 Eri – υ1 Eri; υ1 Eri – υ2 Eri; μ Eri – β Eri

</details>

<details><summary>Fornax</summary>

- **Stellarium lacks, ours and IAU draw (info)** (1): ν For – β For

</details>

<details><summary>Gemini</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): α Gem – τ Gem; 1 Gem – η Gem
- **IAU and Stellarium lack, ours draws: removed** (2): α Gem – ρ Gem; τ Gem – ρ Gem

</details>

<details><summary>Grus</summary>

- **IAU and Stellarium lack, ours draws: removed** (3): λ Gru – μ1 Gru; μ1 Gru – δ1 Gru; δ1 Gru – β Gru
- **Disputed: IAU draws, ours and Stellarium lack** (3): α Gru – δ2 Gru; λ Gru – δ2 Gru; δ2 Gru – β Gru
- **Disputed: IAU lacks, ours and Stellarium draw** (1): β Gru – ι Gru
- **Stellarium draws, ours and IAU lack (info)** (5): α Gru – λ Gru; α Gru – δ1 Gru; δ1 Gru – θ Gru; β Gru – ζ Gru; θ Gru – ι Gru
- **Stellarium lacks, ours and IAU draw (info)** (1): ε Gru – ζ Gru

</details>

<details><summary>Hercules</summary>

- **IAU and Stellarium draw, ours lacks: added** (5): τ Her – σ Her; β Her – ζ Her; β Her – Rasalgethi; σ Her – η Her; ε Her – δ Her
- **IAU and Stellarium lack, ours draws: removed** (10): φ Her – σ Her; τ Her – ι Her; β Her – ε Her; σ Her – ι Her; ε Her – μ Her; π Her – ξ Her; ο Her – 102 Her; 102 Her – 109 Her; 109 Her – 110 Her; 110 Her – 111 Her
- **Disputed: IAU draws, ours and Stellarium lack** (3): χ Her – φ Her; γ Her – ω Her; ω Her – 29 Her
- **Stellarium draws, ours and IAU lack (info)** (3): χ Her – τ Her; π Her – 69 Her; 69 Her – ρ Her
- **Stellarium lacks, ours and IAU draw (info)** (3): φ Her – τ Her; Rasalgethi – δ Her; π Her – ρ Her

</details>

<details><summary>Horologium</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): ζ Hor – μ Hor
- **Disputed: IAU draws, ours and Stellarium lack** (1): β Hor – μ Hor
- **Stellarium draws, ours and IAU lack (info)** (1): ζ Hor – α Hor
- **Stellarium lacks, ours and IAU draw (info)** (3): η Hor – ζ Hor; η Hor – ι Hor; ι Hor – α Hor

</details>

<details><summary>Hydra</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): η Hya – ρ Hya
- **IAU and Stellarium lack, ours draws: removed** (1): η Hya – ζ Hya
- **Disputed: IAU draws, ours and Stellarium lack** (3): υ1 Hya – υ2 Hya; υ2 Hya – λ Hya; π Hya – 58 Hya
- **Disputed: IAU lacks, ours and Stellarium draw** (2): υ1 Hya – λ Hya; ν Hya – ξ Hya
- **Stellarium draws, ours and IAU lack (info)** (7): α Hya – τ1 Hya; ε Hya – ρ Hya; ρ Hya – ζ Hya; θ Hya – τ2 Hya; τ1 Hya – τ2 Hya; β Hya – ψ Hya; ψ Hya – γ Hya
- **Stellarium lacks, ours and IAU draw (info)** (5): α Hya – ι Hya; ε Hya – ζ Hya; θ Hya – ι Hya; β Hya – γ Hya; γ Hya – π Hya

</details>

<details><summary>Hydrus</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (1): β Hyi – α Hyi
- **Disputed: IAU lacks, ours and Stellarium draw** (3): α Hyi – δ Hyi; δ Hyi – ε Hyi; ε Hyi – γ Hyi

</details>

<details><summary>Indus</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (3): α Ind – η Ind; η Ind – β Ind; β Ind – δ Ind
- **Disputed: IAU lacks, ours and Stellarium draw** (1): β Ind – θ Ind
- **Stellarium draws, ours and IAU lack (info)** (1): α Ind – β Ind
- **Stellarium lacks, ours and IAU draw (info)** (1): θ Ind – δ Ind

</details>

<details><summary>Lacerta</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (2): j221348+394236 – 1 Lac; j221348+394236 – 6 Lac
- **Disputed: IAU lacks, ours and Stellarium draw** (1): 1 Lac – 6 Lac
- **Stellarium draws, ours and IAU lack (info)** (1): 5 Lac – 6 Lac
- **Stellarium lacks, ours and IAU draw (info)** (4): 2 Lac – 5 Lac; 2 Lac – 6 Lac; 5 Lac – 11 Lac; 6 Lac – 11 Lac

</details>

<details><summary>Leo</summary>

- **IAU and Stellarium draw, ours lacks: added** (3): γ1 Leo – η Leo; γ1 Leo – δ Leo; β Leo – θ Leo
- **IAU and Stellarium lack, ours draws: removed** (5): γ1 Leo – 60 Leo; ο Leo – η Leo; 31 Leo – α Leo; ρ Leo – θ Leo; 60 Leo – δ Leo
- **Stellarium draws, ours and IAU lack (info)** (1): θ Leo – α Leo
- **Stellarium lacks, ours and IAU draw (info)** (7): κ Leo – λ Leo; κ Leo – μ Leo; λ Leo – ε Leo; ε Leo – η Leo; η Leo – θ Leo; θ Leo – ι Leo; σ Leo – ι Leo

</details>

<details><summary>Leo Minor</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): j093412+362400 – j100712+351424
- **Disputed: IAU draws, ours and Stellarium lack** (2): j100712+351424 – j102548+334800; j102548+334800 – Praecipua
- **Disputed: IAU lacks, ours and Stellarium draw** (1): j100712+351424 – Praecipua

</details>

<details><summary>Lepus</summary>

- **Stellarium draws, ours and IAU lack (info)** (3): α Lep – δ Lep; ι Lep – κ Lep; ν Lep – λ Lep
- **Stellarium lacks, ours and IAU draw (info)** (1): δ Lep – θ Lep

</details>

<details><summary>Libra</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (1): α2 Lib – ν Lib
- **Stellarium draws, ours and IAU lack (info)** (2): σ Lib – γ Lib; γ Lib – θ Lib
- **Stellarium lacks, ours and IAU draw (info)** (3): α2 Lib – γ Lib; γ Lib – υ Lib; υ Lib – τ Lib

</details>

<details><summary>Lupus</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): δ Lup – γ Lup; χ Lup – η Lup
- **IAU and Stellarium lack, ours draws: removed** (3): ι Lup – α Lup; χ Lup – θ Lup; η Lup – θ Lup
- **Disputed: IAU draws, ours and Stellarium lack** (4): ζ Lup – η Lup; φ1 Lup – j152736-364612; φ1 Lup – η Lup; ψ1 Lup – χ Lup
- **Disputed: IAU lacks, ours and Stellarium draw** (2): α Lup – β Lup; φ1 Lup – δ Lup
- **Stellarium draws, ours and IAU lack (info)** (4): τ2 Lup – α Lup; ρ Lup – ζ Lup; ζ Lup – ω Lup; γ Lup – ω Lup
- **Stellarium lacks, ours and IAU draw (info)** (3): ζ Lup – ε Lup; φ1 Lup – χ Lup; ε Lup – γ Lup

</details>

<details><summary>Lynx</summary>

- **IAU and Stellarium draw, ours lacks: added** (3): 31 Lyn – j090036+414648; j090036+414648 – j090636+382700; j090636+382700 – 38 Lyn
- **IAU and Stellarium lack, ours draws: removed** (1): 31 Lyn – 38 Lyn

</details>

<details><summary>Lyra</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (2): ε2 Lyr – ζ1 Lyr; ε2 Lyr – α Lyr

</details>

<details><summary>Mensa</summary>

- **IAU and Stellarium lack, ours draws: removed** (3): η Men – β Men; η Men – γ Men; γ Men – α Men *(not applied: IAU and Stellarium draw no figure; not removed)*
- **Stellarium draws, ours and IAU lack (info)** (1): μ Men – γ Men

</details>

<details><summary>Microscopium</summary>

- **IAU and Stellarium lack, ours draws: removed** (3): ι Mic – α Mic; ι Mic – θ1 Mic; ε Mic – θ1 Mic *(not applied: IAU and Stellarium draw no figure; not removed)*
- **Disputed: IAU lacks, ours and Stellarium draw** (2): α Mic – γ Mic; γ Mic – ε Mic

</details>

<details><summary>Monoceros</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): δ Mon – ζ Mon; α Mon – ζ Mon *(not applied: IAU chart georeference weak)*
- **IAU and Stellarium lack, ours draws: removed** (3): δ Mon – 28 Mon; α Mon – 28 Mon; 28 Mon – ζ Mon *(not applied: IAU chart georeference weak)*
- **Stellarium draws, ours and IAU lack (info)** (1): ε Mon – δ Mon
- **Stellarium lacks, ours and IAU draw (info)** (5): ε Mon – 13 Mon; ε Mon – 18 Mon; 13 Mon – 15 Mon; 13 Mon – 18 Mon; 18 Mon – δ Mon

</details>

<details><summary>Musca</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (2): λ Mus – μ Mus; ζ1 Mus – α Mus
- **Stellarium draws, ours and IAU lack (info)** (2): λ Mus – γ Mus; λ Mus – β Mus
- **Stellarium lacks, ours and IAU draw (info)** (4): λ Mus – ε Mus; ε Mus – α Mus; γ Mus – δ Mus; β Mus – δ Mus

</details>

<details><summary>Norma</summary>

- **Stellarium draws, ours and IAU lack (info)** (3): η Nor – κ Nor; η Nor – ε Nor; κ Nor – γ2 Nor
- **Stellarium lacks, ours and IAU draw (info)** (2): η Nor – δ Nor; δ Nor – ε Nor

</details>

<details><summary>Octans</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (1): j203824-811724 – ν Oct

</details>

<details><summary>Ophiuchus</summary>

- **IAU and Stellarium lack, ours draws: removed** (13): μ Ser – ε Oph; ψ Oph – ω Oph; υ Oph – ν Ser; η Oph – ξ Oph; ξ Oph – θ Oph; θ Oph – 44 Oph; ο Ser – ν Oph; γ Oph – 68 Oph; ν Oph – η Ser; 67 Oph – 70 Oph; 67 Oph – 72 Oph; 68 Oph – 70 Oph; 70 Oph – η Ser
- **Disputed: IAU draws, ours and Stellarium lack** (5): ψ Oph – ρ Oph; υ Oph – ζ Oph; η Oph – θ Oph; θ Oph – 45 Oph; γ Oph – ν Oph
- **Stellarium draws, ours and IAU lack (info)** (3): ε Oph – ζ Oph; ε Oph – κ Oph; η Oph – 51 Oph
- **Stellarium lacks, ours and IAU draw (info)** (9): δ Oph – ε Oph; δ Oph – λ Oph; ε Oph – υ Oph; ψ Oph – χ Oph; χ Oph – φ Oph; λ Oph – κ Oph; φ Oph – ζ Oph; ζ Oph – κ Oph; β Oph – γ Oph

</details>

<details><summary>Orion</summary>

- **IAU and Stellarium draw, ours lacks: added** (3): π3 Ori – γ Ori; π2 Ori – π1 Ori; 64 Ori – ξ Ori
- **IAU and Stellarium lack, ours draws: removed** (3): π6 Ori – γ Ori; τ Ori – η Ori; τ Ori – β Ori
- **Disputed: IAU draws, ours and Stellarium lack** (6): α Ori – γ Ori; π1 Ori – ο2 Ori; ο2 Ori – 11 Ori; η Ori – β Ori; 31 Ori – δ Ori; χ1 Ori – χ2 Ori
- **Disputed: IAU lacks, ours and Stellarium draw** (3): μ Ori – ν Ori; μ Ori – ξ Ori; β Ori – κ Ori
- **Stellarium draws, ours and IAU lack (info)** (4): π4 Ori – 5 Ori; 5 Ori – π6 Ori; δ Ori – β Ori; ν Ori – ξ Ori
- **Stellarium lacks, ours and IAU draw (info)** (4): π4 Ori – π5 Ori; π5 Ori – π6 Ori; η Ori – δ Ori; χ2 Ori – ξ Ori

</details>

<details><summary>Pavo</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): ξ Pav – λ Pav
- **IAU and Stellarium lack, ours draws: removed** (3): π Pav – ν Pav; ξ Pav – ν Pav; ν Pav – λ Pav
- **Disputed: IAU draws, ours and Stellarium lack** (3): π Pav – κ Pav; ζ Pav – δ Pav; λ Pav – δ Pav
- **Disputed: IAU lacks, ours and Stellarium draw** (3): ζ Pav – κ Pav; ζ Pav – ε Pav; λ Pav – κ Pav
- **Stellarium draws, ours and IAU lack (info)** (1): π Pav – λ Pav

</details>

<details><summary>Pegasus</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (1): ι Peg – j221200+245700
- **Disputed: IAU lacks, ours and Stellarium draw** (2): γ Peg – α And; α And – β Peg
- **Stellarium draws, ours and IAU lack (info)** (3): π1 Peg – η Peg; ζ Peg – ξ Peg; ξ Peg – α Peg
- **Stellarium lacks, ours and IAU draw (info)** (2): π2 Peg – η Peg; ζ Peg – α Peg

</details>

<details><summary>Perseus</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): δ Per – ε Per; δ Per – α Per
- **IAU and Stellarium lack, ours draws: removed** (6): σ Per – ν Per; σ Per – α Per; ψ Per – δ Per; ψ Per – α Per; ν Per – ε Per; λ Per – μ Per
- **Disputed: IAU draws, ours and Stellarium lack** (3): γ Per – j031612+505624; λ Per – j041800+501800; μ Per – j041800+501800
- **Disputed: IAU lacks, ours and Stellarium draw** (1): 16 Per – ρ Per
- **Stellarium draws, ours and IAU lack (info)** (1): β Per – α Per
- **Stellarium lacks, ours and IAU draw (info)** (11): β Per – κ Per; β Per – ε Per; φ Per – θ Per; θ Per – ι Per; η Per – τ Per; τ Per – γ Per; τ Per – ι Per; ι Per – κ Per; ι Per – α Per; δ Per – 48 Per; 48 Per – μ Per

</details>

<details><summary>Phoenix</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): α Phe – ε Phe; β Phe – ζ Phe
- **IAU and Stellarium lack, ours draws: removed** (4): ε Phe – ι Phe; ε Phe – σ Phe; η Phe – ζ Phe; ι Phe – σ Phe
- **Disputed: IAU draws, ours and Stellarium lack** (3): α Phe – β Phe; ε Phe – β Phe; ζ Phe – δ Phe
- **Disputed: IAU lacks, ours and Stellarium draw** (5): α Phe – κ Phe; ε Phe – κ Phe; κ Phe – β Phe; κ Phe – ζ Phe; β Phe – δ Phe
- **Stellarium draws, ours and IAU lack (info)** (3): κ Phe – γ Phe; β Phe – ψ Phe; δ Phe – ψ Phe
- **Stellarium lacks, ours and IAU draw (info)** (1): γ Phe – δ Phe

</details>

<details><summary>Pictor</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): β Pic – δ Pic; δ Pic – α Pic

</details>

<details><summary>Pisces</summary>

- **IAU and Stellarium lack, ours draws: removed** (1): β Psc – γ Psc
- **Disputed: IAU draws, ours and Stellarium lack** (2): 51 Psc – ω Psc; ν Psc – α Psc
- **Disputed: IAU lacks, ours and Stellarium draw** (2): ν Psc – ξ Psc; ξ Psc – α Psc
- **Stellarium draws, ours and IAU lack (info)** (6): 41 Psc – δ Psc; 41 Psc – ω Psc; ε Psc – μ Psc; σ Psc – φ Psc; σ Psc – υ Psc; μ Psc – ν Psc
- **Stellarium lacks, ours and IAU draw (info)** (4): δ Psc – ω Psc; ε Psc – ν Psc; τ Psc – φ Psc; τ Psc – υ Psc

</details>

<details><summary>Piscis Austrinus</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): μ PsA – τ PsA; τ PsA – ε PsA
- **Disputed: IAU draws, ours and Stellarium lack** (3): θ PsA – μ PsA; μ PsA – β PsA; μ PsA – ε PsA
- **Disputed: IAU lacks, ours and Stellarium draw** (2): θ PsA – τ PsA; τ PsA – β PsA
- **Stellarium draws, ours and IAU lack (info)** (3): θ PsA – η PsA; η PsA – ε PsA; β PsA – δ PsA
- **Stellarium lacks, ours and IAU draw (info)** (5): α PsA – δ PsA; ι PsA – θ PsA; ι PsA – μ PsA; β PsA – γ PsA; γ PsA – δ PsA

</details>

<details><summary>Puppis</summary>

- **IAU and Stellarium draw, ours lacks: added** (2): ν Pup – π Pup; ζ Pup – ρ Pup
- **IAU and Stellarium lack, ours draws: removed** (6): ν Pup – j071348-443824; τ Pup – j071348-443824; j071348-443824 – σ Pup; π Pup – σ Pup; π Pup – ζ Pup; ξ Pup – ζ Pup
- **Disputed: IAU draws, ours and Stellarium lack** (5): π Pup – j073524-282212; j073524-282212 – 3 Pup; j073900-264800 – ξ Pup; 3 Pup – ο Pup; ο Pup – ξ Pup
- **Disputed: IAU lacks, ours and Stellarium draw** (2): ν Pup – τ Pup; σ Pup – ζ Pup
- **Stellarium draws, ours and IAU lack (info)** (3): τ Pup – σ Pup; π Pup – j074912-245436; j074912-245436 – ρ Pup
- **Stellarium lacks, ours and IAU draw (info)** (1): ξ Pup – ρ Pup

</details>

<details><summary>Pyxis</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (1): j081124-393712 – β Pyx

</details>

<details><summary>Sagitta</summary>

- **Stellarium draws, ours and IAU lack (info)** (1): γ Sge – η Sge

</details>

<details><summary>Sagittarius</summary>

- **IAU and Stellarium draw, ours lacks: added** (4): μ Sgr – λ Sgr; η Sgr – ε Sgr; δ Sgr – φ Sgr; ξ2 Sgr – ο Sgr
- **IAU and Stellarium lack, ours draws: removed** (2): ζ Sgr – α Sgr; β1 Sgr – α Sgr
- **Disputed: IAU draws, ours and Stellarium lack** (3): ξ2 Sgr – π Sgr; ο Sgr – π Sgr; π Sgr – ρ1 Sgr
- **Stellarium draws, ours and IAU lack (info)** (8): 3 Sgr – γ2 Sgr; ξ2 Sgr – σ Sgr; ο Sgr – 43 Sgr; 43 Sgr – ρ1 Sgr; β2 Sgr – ι Sgr; α Sgr – ι Sgr; ι Sgr – θ1 Sgr; θ1 Sgr – 62 Sgr

</details>

<details><summary>Scorpius</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): ρ Sco – σ Sco; ν Sco – σ Sco
- **Disputed: IAU draws, ours and Stellarium lack** (6): π Sco – δ Sco; δ Sco – σ Sco; μ2 Sco – ζ2 Sco; ζ2 Sco – j165512-410900; υ Sco – κ Sco; Fuyue – λ Sco
- **Disputed: IAU lacks, ours and Stellarium draw** (1): κ Sco – λ Sco
- **Stellarium draws, ours and IAU lack (info)** (5): α Sco – π Sco; α Sco – δ Sco; α Sco – β1 Sco; Xamidimura – ζ1 Sco; ζ1 Sco – η Sco
- **Stellarium lacks, ours and IAU draw (info)** (7): α Sco – σ Sco; ρ Sco – π Sco; δ Sco – β1 Sco; β1 Sco – ν Sco; Xamidimura – ζ2 Sco; ζ2 Sco – η Sco; υ Sco – λ Sco

</details>

<details><summary>Sculptor</summary>

- **Disputed: IAU lacks, ours and Stellarium draw** (1): α Scl – β Scl
- **Stellarium draws, ours and IAU lack (info)** (1): α Scl – γ Scl
- **Stellarium lacks, ours and IAU draw (info)** (2): α Scl – δ Scl; γ Scl – δ Scl

</details>

<details><summary>Scutum</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (2): γ Sct – δ Sct; δ Sct – β Sct
- **Stellarium draws, ours and IAU lack (info)** (3): γ Sct – j185436-153600; β Sct – j184724-054236; j184724-054236 – j185436-153600

</details>

<details><summary>Serpens</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): η Ser – Alya
- **Disputed: IAU draws, ours and Stellarium lack** (3): ι Ser – β Ser; ι Ser – κ Ser; μ Ser – j160936-032812
- **Disputed: IAU lacks, ours and Stellarium draw** (3): β Ser – κ Ser; ν Ser – ξ Ser; ξ Ser – ο Ser
- **Stellarium draws, ours and IAU lack (info)** (1): ο Ser – η Ser

</details>

<details><summary>Sextans</summary>

- **IAU and Stellarium lack, ours draws: removed** (1): γ Sex – β Sex
- **Disputed: IAU draws, ours and Stellarium lack** (1): δ Sex – β Sex
- **Stellarium lacks, ours and IAU draw (info)** (1): γ Sex – α Sex

</details>

<details><summary>Taurus</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): η Tau – ε Tau; ο Tau – ξ Tau
- **Disputed: IAU draws, ours and Stellarium lack** (3): ο Tau – 10 Tau; ξ Tau – ν Tau; 31 Tau – ν Tau
- **Stellarium draws, ours and IAU lack (info)** (7): α Tau – ε Tau; β Tau – τ Tau; ο Tau – λ Tau; 27 Tau – δ1 Tau; δ1 Tau – δ3 Tau; δ3 Tau – ε Tau; ε Tau – τ Tau
- **Stellarium lacks, ours and IAU draw (info)** (3): β Tau – ε Tau; ξ Tau – λ Tau; δ1 Tau – ε Tau

</details>

<details><summary>Telescopium</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): α Tel – ζ Tel
- **IAU and Stellarium lack, ours draws: removed** (6): ε Tel – ζ Tel; α Tel – δ1 Tel; ζ Tel – λ Tel; δ1 Tel – ι Tel; λ Tel – η Tel; η Tel – ι Tel
- **Stellarium lacks, ours and IAU draw (info)** (1): ε Tel – α Tel

</details>

<details><summary>Triangulum Australe</summary>

- **Disputed: IAU draws, ours and Stellarium lack** (1): j152624-681836 – ε TrA
- **Stellarium draws, ours and IAU lack (info)** (1): γ TrA – β TrA
- **Stellarium lacks, ours and IAU draw (info)** (2): γ TrA – ε TrA; ε TrA – β TrA

</details>

<details><summary>Tucana</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): δ Tuc – γ Tuc; γ Tuc – ε Tuc
- **Disputed: IAU draws, ours and Stellarium lack** (2): α Tuc – δ Tuc; δ Tuc – ε Tuc
- **Stellarium draws, ours and IAU lack (info)** (1): ζ Tuc – γ Tuc
- **Stellarium lacks, ours and IAU draw (info)** (2): ζ Tuc – j003148-625736; ζ Tuc – ε Tuc

</details>

<details><summary>Ursa Major</summary>

- **IAU and Stellarium draw, ours lacks: added** (4): ο UMa – υ UMa; κ UMa – θ UMa; μ UMa – ψ UMa; χ UMa – γ UMa
- **IAU and Stellarium lack, ours draws: removed** (6): η UMa – χ UMa; ο UMa – ι UMa; κ UMa – μ UMa; θ UMa – λ UMa; μ UMa – Alula Australis; ψ UMa – ν UMa
- **Disputed: IAU draws, ours and Stellarium lack** (5): θ UMa – υ UMa; υ UMa – β UMa; ν UMa – j112848+392024; ν UMa – j113824+433748; ν UMa – χ UMa
- **Disputed: IAU lacks, ours and Stellarium draw** (2): θ UMa – φ UMa; υ UMa – φ UMa
- **Stellarium draws, ours and IAU lack (info)** (3): ι UMa – θ UMa; φ UMa – β UMa; λ UMa – ψ UMa
- **Stellarium lacks, ours and IAU draw (info)** (4): ι UMa – κ UMa; j093148+630336 – υ UMa; λ UMa – μ UMa; Alula Australis – ν UMa

</details>

<details><summary>Vela</summary>

- **IAU and Stellarium draw, ours lacks: added** (1): ψ Vel – j101500-420712
- **IAU and Stellarium lack, ours draws: removed** (1): ψ Vel – μ Vel
- **Disputed: IAU draws, ours and Stellarium lack** (1): j101500-420712 – μ Vel
- **Stellarium draws, ours and IAU lack (info)** (4): γ2 Vel – j084012-525512; j084012-525512 – δ Vel; j101500-420712 – j103712-481348; j103712-481348 – μ Vel
- **Stellarium lacks, ours and IAU draw (info)** (1): γ2 Vel – δ Vel

</details>

<details><summary>Virgo</summary>

- **IAU and Stellarium lack, ours draws: removed** (2): θ Vir – ζ Vir; ι Vir – α Vir *(not applied: IAU chart georeference weak)*
- **Disputed: IAU draws, ours and Stellarium lack** (4): ν Vir – ο Vir; ο Vir – η Vir; Porrima – ζ Vir; ζ Vir – ι Vir
- **Stellarium draws, ours and IAU lack (info)** (5): Porrima – α Vir; δ Vir – ζ Vir; ζ Vir – α Vir; κ Vir – ι Vir; κ Vir – α Vir
- **Stellarium lacks, ours and IAU draw (info)** (5): ν Vir – β Vir; β Vir – η Vir; η Vir – Porrima; Porrima – θ Vir; θ Vir – α Vir

</details>

<details><summary>Volans</summary>

- **IAU and Stellarium lack, ours draws: removed** (1): ε Vol – θ Vol
- **Disputed: IAU draws, ours and Stellarium lack** (2): γ2 Vol – δ Vol; ε Vol – j085024-664724
- **Disputed: IAU lacks, ours and Stellarium draw** (2): γ2 Vol – ζ Vol; ζ Vol – ε Vol

</details>

<details><summary>Vulpecula</summary>

- **IAU and Stellarium lack, ours draws: removed** (1): 1 Vul – α Vul
- **Stellarium draws, ours and IAU lack (info)** (1): α Vul – 15 Vul
- **Stellarium lacks, ours and IAU draw (info)** (1): α Vul – 13 Vul

</details>

### Exceptions to the IAU charts

| Constellation | What the chart shows | What we use | Source | Reason |
|---|---|---|---|---|
| Corona Australis | γ–α–β–δ and a faint δ–θ; no crown arc | the whole crown arc | ours (master) | Decided: better than the chart. One vertex is unsnapped (its only star is V 5.67). |

### Needs a decision

All of these are left at master's version.

1. **Disputed figures (60).** Everywhere the "Edges" column shows **disputed**, the IAU draws an
   edge ours and Stellarium lack, or lacks one both have. The lists are in the section above and the
   pictures are in the table. Tiebreaker links go to the in-the-sky.org chart for each.
2. **Carina, Mensa, Microscopium, Leo Minor, Puppis.** Earlier calls (use a second reference for
   Carina, Mensa and Microscopium; follow the chart for Leo Minor and Puppis) are not applied.
   The edge lists above show where the three sources agree.
3. **Mensa and Microscopium**: IAU and Stellarium draw no figure; ours is a 4 and a 5 star shape.
   Keep or drop?
4. **Charts that could not be read**: Auriga, Caelum, Chamaeleon, Octans (no IAU edges), Cepheus,
   Monoceros, Virgo (weak fit, nothing applied).
5. **Serpens.** The IAU draws two figures; ours is one figure (`serpens_caput`) with Cauda
   exempted. Unchanged.
6. **Which weight is "core"** in `iau-core-edges.json` (heavy only, or heavy and medium).
7. **Theta Pavonis** (V 5.71) is past the cutoff, so any edge to it is not drawn.

### Tiebreaker (view by hand): in-the-sky.org

The links point at `https://in-the-sky.org/data/charts/<ABBR>_3_names.svg` (upper-case IAU
abbreviation; Serpens is SER1 and SER2). They are for comparing by eye only. The files are marked
"© Dominic Ford 2011–2027" with no licence in the file. Nothing from the site is downloaded,
copied or committed here, and it is not an automated source. Its `robots.txt` is empty (checked
2026-12-04). Its about page says: "All of the information and diagrams on this website are ©
Dominic Ford. However, they are provided for the benefit of amateur astronomers worldwide, and you
are welcome to modify and/or redistribute any of the material on this website, under the following
conditions: Any item that has an associated copyright text must include that unmodified text in your
redistributed version, You must credit me, Dominic Ford, as the original author and copyright
holder, You may not derive any profit from your reproduction of material on this website, unless
you are a registered charity ... or you have the written permission of the author." The
non-commercial condition means its charts are not a data source for the app; we link and look only.

## Earlier decisions (before the IAU charts)

Kept for history. The comparison above supersedes them where it speaks to the same figures.

1. **Serpens.** The IAU figure is one constellation, the catalogue has Caput and Cauda. All of
   it is now under `serpens_caput` and `serpens_cauda` is exempted from the "has a shape" check
   (`no_figure` in the overrides). Options: (a) keep; (b) split by star so each part owns its
   edges; (c) redraw the tail as references do (Theta–Eta–Zeta Ser, Nu Oph, Xi Ser, Eta Oph). I
   recommend (c) then (b); the current tail routing is the garbled bit.
2. **Phoenix and Puppis** are flagged non-standard at low confidence: they differ from the one
   reference I had, and atlases vary. Options: leave, or redraw from a second source.
3. **Sagittarius** is the Teapot only. Fine for core shapes; the extended archer (bow, arm,
   head) would need adding for W16.
4. **Gemini** has no Castor–Pollux edge; the reference has one. **Orion** lacks the shield arc.
   **Leo** has Epsilon–Eta where most atlases join Algieba–Eta. Judgement calls; I left them.
5. **The Great Square strokes** (Alpheratz–Scheat, Algenib–Markab) are in Pegasus, since the
   square is Pegasus' and Alpheratz is its corner. Andromeda no longer owns them.
6. **Licence of the origin** (see Provenance).
7. A second reference (Stellarium western, or IAU/S&T charts) would firm up the 53 variants.
