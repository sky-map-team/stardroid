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

## Comparison with the IAU charts

The IAU/Sky & Telescope charts (mirrored in `source-data/iau/`, CC BY 4.0) are the authority the
rest of this audit lacked. I compared all 88 figures (Serpens is two charts) with
`source-data/constellations/iau.json`, chart by chart, and the verdicts below replace the
reference-only ones above wherever they differ. On the charts the bold lines are the main figure
and the thin lines the extended figure; both count as edges here, since the catalogue draws them
alike until W16 adds the core flag.

Result: **31 match, 51 were fixed, 6 need a decision** (Corona Australis, Carina, Leo Minor,
Puppis, Mensa, Microscopium). The commonest defects were mid-line vertices that snapped to a faint
star (a line detoured through it), v1 chains that joined the wrong stars, and extended figures the
charts draw and ours omitted. Edges only join stars in the shipped pack (V below 5.6).

| Constellation | Verdict | Difference from the chart |
|---|---|---|
| Andromeda | fixed | β–γ edge detoured through υ And (a mid-line vertex that snapped to a star); otherwise matches Bold: γ1 And–β And–δ And–α And. |
| Antlia | fixed | extra α–θ and θ–ε; chart is ι–α–ε only |
| Apus | fixed | extra δ–γ; chart is α–δ–β–γ |
| Aquarius | fixed | jar uses η where the chart has ζ; β–μ and α–θ detoured through ν and ο Aqr |
| Aquila | fixed | different design: chart joins ζ to δ and λ, ι to θ, η to δ; ours joins γ–ζ–ε and θ–β Bold: γ Aql–δ Aql–λ Aql, ζ Aql–δ Aql, ζ Aql–λ Aql, α Aql–β Aql, α Aql–γ Aql, θ Aql–η Aql–δ Aql. |
| Ara | fixed | extra β–ζ; chart adds θ–α, α–ε1 and δ–η |
| Aries | matches | γ–β–α–41 Ari, exactly as the chart |
| Auriga | fixed | chart runs α–η–ι (bold) and joins ζ to η; ours has ζ–ι Bold: δ Aur–β Aur–θ Aur, δ Aur–α Aur, β Aur–α Aur, α Aur–η Aur–ι Aur, ι Aur–β Tau, θ Aur–β Tau. |
| Boötes | fixed | λ–η and η–υ cross the constellation (v1 chain mis-join); ζ–ε, δ–μ1 and ρ–σ–ε are not on the chart; chart adds θ–κ–λ, α–η–τ and ε–α |
| Caelum | matches | γ–β–α–δ as the chart (CAE.gif is a 200 px thumbnail; read from CAE.pdf) |
| Camelopardalis | fixed | chart continues γ Cam to two more stars (j034948+653148, j032848+595624); ours stops at γ |
| Cancer | fixed | extra β–8 Cnc–γ edges; chart is ι–γ–δ with δ–α and δ–β |
| Canes Venatici | matches | α–β, as the chart |
| Canis Major | fixed | chart joins Sirius to β directly (bold) and has no α–ν3–ν2, ν2–ξ1, ε–ζ or ε–κ edges Bold: α CMa–β CMa, α CMa–ο2 CMa–δ CMa, δ CMa–ω CMa–η CMa, δ CMa–ε CMa. |
| Canis Minor | matches | α–β, as the chart |
| Capricornus | fixed | chart: δ–γ–ι–θ–(τ)–α2–β–ρ–ψ–ω–24–ζ–ε–δ loop; ours has θ–β, ι–36–ζ–θ, θ–η–ρ, η–24 instead of θ–α2, ζ–ε–δ, ζ–24–ω |
| Carina | needs a decision | chart draws α–β (Canopus–Miaplacidus, with a gap over Volans), χ–ε, ε–ι and a keel chain ι–…–θ–ω–β; ours joins α to χ and loops through j101648/j103148/υ |
| Cassiopeia | matches | W as the chart; all four edges bold Bold: ε Cas–δ Cas–γ Cas–α Cas–β Cas. |
| Centaurus | fixed | chart joins ζ–μ, υ1–φ, φ–η, ν–ι and draws ε–ξ2–γ, φ–χ–ψ–θ and σ–ρ; ours has υ1–μ, η–μ, μ–ι and π–λ instead Bold: α1 Cen–β Cen–ε Cen–ζ Cen, ζ Cen–μ Cen–ν Cen–θ Cen, ζ Cen–υ1 Cen–φ Cen, ε Cen–ξ2 Cen–γ Cen, ψ Cen–θ Cen. |
| Cepheus | fixed | house shape: chart runs γ–ι–δ–ζ–ε–μ–α with α–η–θ; ours closes ι–ζ–α |
| Cetus | fixed | extra θ–ι (chart θ–η–ι) and β–υ–δ (υ Cet is far to the south); chart adds ζ–τ |
| Chamaeleon | fixed | extra γ–β and δ–θ; chart is the kite γ–ε–β–δ–γ plus γ–α/θ |
| Circinus | matches | two thin lines from α to β and γ |
| Columba | matches | δ–γ–β–α–ε with β–η, as the chart |
| Coma Berenices | matches | β–γ and β–α (Diadem), as the chart |
| Corona Australis | needs a decision | the chart draws only γ–α–β–δ and a faint δ–θ; ours is the whole crown arc (λ, ε, ζ, η1…) |
| Corona Borealis | matches | θ–β–α–γ–δ–ε–ι arc, as the chart |
| Corvus | matches | the quadrilateral with the ε–α spur, as the chart |
| Crater | matches | cup with γ–δ, as the chart |
| Crux | matches | γ–α and β–δ, both bold Bold: γ Cru–α1 Cru, β Cru–δ Cru. |
| Cygnus | fixed | chart adds a thin Deneb–ι2–κ line; ours stops at δ Bold: β1 Cyg–η Cyg–γ Cyg–α Cyg, ζ Cyg–ε Cyg–γ Cyg–δ Cyg. |
| Delphinus | matches | diamond with the β–ε tail, as the chart |
| Dorado | fixed | chart adds α–β and the β–star–δ triangle (star = j055400-630524, mag 4.65) |
| Draco | fixed | chart joins ζ–φ–χ and φ–δ; ours runs ζ–χ–τ–ε, which the chart does not draw |
| Equuleus | matches | α–δ–γ, as the chart |
| Eridanus | matches | one long stream Achernar to Cursa through the τ chain, as the chart (τ ordering not checked star by star) |
| Fornax | matches | α–β–ν, as the chart |
| Gemini | matches | all 14 edges as the chart; the chart draws no Castor–Pollux line, so the open call resolves to absent |
| Grus | fixed | extra β–ι; chart closes the triangle with α–δ1 |
| Hercules | fixed | Keystone, legs and Rasalgethi present; ours has ι–τ, φ–σ–ι, ε–β, ε–μ, ξ–π and the ο–102–109–110–111 tail, none on the chart, and lacks τ–σ–η, ε–δ, ζ–β, β–α, φ–χ and γ–ω–29 Her |
| Horologium | fixed | chart continues ζ–μ–β; ours stops at ζ |
| Hydra | matches | head ring, neck, body and tail as the chart (ε–ρ–η ring drawn via ζ in ours) |
| Hydrus | fixed | chart is the triangle α–γ–β; ours routes γ–ε–δ–α through faint stars |
| Indus | fixed | extra θ–β; chart closes α–θ–δ–β–α |
| Lacerta | fixed | chart bends the tail through j221348+394236 (mag 4.5); ours joins 6–1 directly |
| Leo | fixed | chart has Algieba–Eta (bold), Denebola–Chertan; ours has ο–η, α–31, ρ–θ legs the chart omits Bold: γ1 Leo–η Leo, η Leo–α Leo, γ1 Leo–ζ Leo–μ Leo–ε Leo. |
| Leo Minor | needs a decision | chart draws a pentagon-like outline (46 LMi–β, 46 LMi–star, β–star, star–star, plus a tail); ours is a triangle β–46 LMi–j100712+351424 |
| Lepus | matches | body, ears and Arneb–Mu–Epsilon frame as the chart; bold α–μ, α–β, β–ε, ε–μ Bold: μ Lep–α Lep–β Lep–ε Lep–μ Lep. |
| Libra | matches | σ–α2–β–γ–υ–τ with γ–α2, as the chart |
| Lupus | fixed | chart joins η to χ, φ1 and ζ and γ to δ; ours has η–θ–χ, φ1–δ, β–α and α–ι instead |
| Lynx | fixed | chart has two more stars between 38 Lyn and 31 Lyn (j090636+382700 mag 4.56, j090036+414648 mag 4.11) |
| Lyra | fixed | chart has no line to Vega; it joins ε1–ζ1 instead. The parallelogram ζ–δ–γ–β–ζ matches |
| Mensa | needs a decision | the chart draws no figure for Mensa; ours is α–γ–η–β through 5th-magnitude stars |
| Microscopium | needs a decision | the chart draws no figure for Microscopium; ours is α–γ–ε–θ1–ι–α |
| Monoceros | fixed | chart draws δ–ζ straight and ζ–α; ours bends δ–28–ζ and joins 28–α |
| Musca | matches | λ–ε–α–β–δ–γ–α, as the chart |
| Norma | matches | δ–η–γ2–ε–δ, as the chart |
| Octans | matches | triangle β–δ–ν, as the chart |
| Ophiuchus | fixed | ours runs γ–68–70–67 and 67–72, ψ–ω; chart has γ–ν, ε–υ–ζ and ψ–ρ Bold: α Oph–β Oph, β Oph–η Oph, γ Oph–ν Oph, κ Oph–ζ Oph, ζ Oph–η Oph, κ Oph–λ Oph–δ Oph–ε Oph. |
| Orion | fixed | chart adds Bellatrix–Betelgeuse, Bellatrix–π3, and the full shield arc 11 Ori–ο2–π1–π2; ours joins π6 to Bellatrix, has Rigel–Saiph and μ–ν, none of which the chart draws Bold: α Ori–ζ Ori, ζ Ori–ε Ori–δ Ori, γ Ori–δ Ori, δ Ori–η Ori–τ Ori–β Ori, ζ Ori–κ Ori. |
| Pavo | fixed | chart joins δ to ζ and λ and λ–ξ, π–θ; ours has κ–ζ–ε, κ–λ–ν–ξ and π–ν instead Bold: α Pav–δ Pav. |
| Pegasus | matches | Great Square (bold), Pegasus neck/head and legs as the chart Bold: α And–β Peg–α Peg–γ Peg–α And. |
| Perseus | fixed | chart goes α–ψ–δ–ε and bends the western arm through j041800+501800; ours detours α–σ–ν–ε, joins μ–λ directly and adds ρ–16 |
| Phoenix | fixed | the chart draws α–β (bold), β–γ (bold, via ν), γ–δ–ζ–β and β–ε–α; ours is a different shape (κ spokes, ι–σ–ε triangle, κ–ζ–η) Bold: α Phe–β Phe, β Phe–γ Phe. |
| Pictor | fixed | chart is β–γ–α only; ours closes a kite with β–δ and δ–α |
| Pisces | fixed | extra γ–β; the chart leaves β isolated. Both fish, the cord and the circlet match |
| Piscis Austrinus | fixed | chart joins β–μ and μ–θ; ours detours β–τ and τ–θ |
| Puppis | needs a decision | chart runs ρ–ζ, ξ–faint chain–π–ν–τ and a small ξ–ο loop; ours has ρ–ξ–ζ–π–σ and a σ–ν–τ spur. The chain uses stars near the cutoff, so it needs a call |
| Pyxis | matches | β–α–γ, as the chart |
| Reticulum | matches | α–β–δ–ε–α, as the chart |
| Sagitta | matches | γ–δ–α with δ–β, as the chart |
| Sagittarius | fixed | chart adds φ–δ, ε–η and thin λ–μ; ours has ζ–α–β1 which the chart omits Bold: ζ Sgr–τ Sgr–σ Sgr–φ Sgr–ζ Sgr, φ Sgr–λ Sgr–δ Sgr, δ Sgr–γ2 Sgr–ε Sgr–δ Sgr, ε Sgr–ζ Sgr, φ Sgr–δ Sgr. |
| Scorpius | fixed | chart runs σ–δ, δ–β, ν–β and δ–π–ρ; ours runs σ–ν–β–δ and σ–ρ–π. An unlabelled star west of λ is joined to λ on the chart |
| Sculptor | fixed | chart has α–δ (through ι), δ–γ–β; ours also closes β–α |
| Scutum | fixed | chart is a long triangle β–α–γ with β–δ–γ; ours lacks the β–δ–γ side |
| Serpens | fixed | Caput: chart adds ι–κ and ι–β and joins μ to δ Oph (ours: ε Oph). Cauda: chart is θ–η–ζ Oph and ζ Oph–ξ–ν Oph; ours is a chain through υ Oph, ν, ο and 70 Oph that the chart does not draw |
| Sextans | fixed | chart has α–β, β–δ and α–γ; ours closes a triangle with β–γ |
| Taurus | fixed | chart does not join Alcyone: ε–η is ours alone. Horns, face and Hyades otherwise match |
| Telescopium | fixed | chart draws only α–ζ and ζ–ε; ours is a larger loop through ι, η and λ |
| Triangulum | matches | α–β–γ triangle, as the chart |
| Triangulum Australe | matches | α–β–ε–γ–α, as the chart |
| Tucana | fixed | chart is α–γ–β–ζ–ε–δ–α; ours has γ–ε and γ–δ instead of ε–δ and δ–α |
| Ursa Major | fixed | chart adds β–υ, ο–υ, υ–θ–κ, γ–χ, χ–ν and ψ–ω–μ; ours joins ο–ι, κ–μ, ν–ψ, χ–η and routes υ–φ–θ–λ, which the chart does not draw Bold: η UMa–ζ UMa–ε UMa–δ UMa–γ UMa–β UMa–α UMa–δ UMa. |
| Ursa Minor | matches | α–δ–ε–ζ–η–γ–β–ζ, as the chart |
| Vela | matches | μ–ψ–λ–γ–δ–κ–φ–μ, as the chart; the chart bends μ–ψ through two faint stars, not needed |
| Virgo | fixed | chart adds η–ο–ν, ζ–γ and ζ–ι; ours lacks them and has α–ι and θ–ζ instead |
| Volans | fixed | chart is α–β–ε–α with ε–δ, δ–γ and ε–γ; ours routes ε–ζ–γ and ε–θ, which the chart does not draw |
| Vulpecula | fixed | chart draws only 13–α; ours adds α–1 |

### The open calls, resolved by the chart

1. **Serpens.** The chart draws two figures. Caput is the head triangle (Beta, Gamma, Kappa) and
   Iota, then Beta–Delta–Alpha–Epsilon–Mu, which ends at Delta Oph. Cauda is Theta–Eta Ser–Zeta
   Oph and Zeta Oph–Xi Ser–Nu Oph. Both now own their strokes, and the `no_figure` exemption for
   `serpens_cauda` is gone.
2. **Phoenix.** The chart is Alpha–Beta (bold), Beta–Gamma through Nu (bold), Gamma–Delta–Zeta–
   Beta and Beta–Epsilon–Alpha. Ours was a different shape and is replaced.
3. **Puppis.** Not resolved: the chart runs Rho–Zeta and a Xi–faint-chain–Pi–Nu–Tau path through
   stars near the cutoff. See below.
4. **Gemini.** The chart draws no Castor–Pollux line, so ours is right.
5. **Orion.** The chart draws the shield arc (11 Ori, Omicron2, Pi1 to Pi6 with the Bellatrix
   spur from Pi3) and Bellatrix–Betelgeuse. Added; the Rigel–Saiph and Mu–Nu edges ours had are not
   on the chart and were removed.
6. **Leo.** The chart joins Algieba to Eta, as most atlases do. Added in place of Omicron–Eta.
7. **Sagittarius.** The chart draws the Teapot with Phi–Delta and Epsilon–Eta, plus a thin
   Lambda–Mu line. Added; the Zeta–Alpha–Beta1 arm ours had is not on the chart and was removed.

### Needs a decision

1. **Corona Australis.** The chart draws only Gamma–Alpha–Beta–Delta and a faint Delta–Theta,
   dropping the crown arc. Following it loses the traditional crown shape, so I left the figure.
   It also leaves the one unsnapped vertex (its only star is V 5.67).
2. **Carina.** About 8 edges differ: the chart joins Canopus to Miaplacidus (with a gap over
   Volans) and draws a keel chain and Chi–Epsilon–Iota that ours routes differently. Too intricate
   to patch edge by edge; redraw from the chart or keep.
3. **Leo Minor.** The chart draws an outline through five stars I could not identify reliably at
   this scale. Redraw or keep the triangle.
4. **Puppis.** See above; needs stars at the cutoff.
5. **Mensa and Microscopium.** The charts draw no figure at all; ours are 4 and 5 star shapes
   through 5th-magnitude stars. Keep them (the catalogue wants a shape) or drop them?
6. **Left unfixed inside fixed figures:** Aquarius' south-west 98/99/101 and 88/89/86 chains
   (the chart shows two spokes from Psi that I cannot match); Centaurus' Rho–Omicron1–Iota spur;
   Cygnus' thin Deneb–Nu–Zeta line and Delta–Theta–Iota2 (ours joins Delta–Iota2 directly);
   Scorpius' unlabelled star west of Shaula that the chart joins to Lambda; Serpens Cauda's
   Zeta Oph and Delta Oph joins, which now sit in Cauda and Caput but belong to Ophiuchus.
7. **Beyond the cutoff.** Theta Pav (V 5.71), which the chart joins to Pi Pav, is not in the
   catalogue, so that edge is not drawn.
8. **Bold edges.** I recorded which edges the charts draw bold for 17 of 88 figures (noted in the
   table). That is not enough for a core-edge file, so there is no `iau-core-edges.json` and
   W16's `core` flag still needs its own pass.

## Earlier decisions (before the IAU charts)

Items 1, 2, 4 and 7 below are settled by the chart comparison above (Puppis aside); 3, 5 and 6
stand.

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
