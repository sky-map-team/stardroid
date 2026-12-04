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

## Needs a maintainer decision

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
