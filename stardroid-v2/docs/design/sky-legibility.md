# Design: Sky legibility — a map that matches your sky

**Status: PROPOSED — UX design only, no code.** Scheduled after the AR-mode launch. Companion
mockups: [`mockups/sky-legibility.html`](mockups/sky-legibility.html). Decisions are numbered
L1–L14 and stay L-numbers, because they are specific to this design. The maintainer's review
decisions and the PR-sized work plan are in §10.

**Ground rules for everything below:**

1. **It is a map, not a photograph.** Every visual choice borrows from printed star atlases
   (graded discs, dashed boundaries, isophote Milky Way, line-art figures), never from
   astrophotography (glare, bloom, diffraction spikes, photographic textures).
2. **Casual users get one control and good defaults.** Anything else sits one level down,
   under "Customize", for power users.
3. **Every distinction must survive night mode.** Night mode collapses colour to red luminance
   (`applyNightMode` in `common.glsl`), so hierarchy is carried by *size, luminance and dash
   pattern*, never by hue alone.
4. **GLES1 gets nothing new.** It is deprecated. New appearance work targets `:render:gles3` and
   `:render:metal`. Kotlin in `:render:api` stays the golden reference for both.

---

## 0. What the code tells us today

These facts shape the recommendations, so they come first.

| Fact | Where | Consequence |
|---|---|---|
| The star catalogue has **5,998 stars down to mag 6.16**: 1 brighter than mag 0, 15 at mag 0, 33 at mag 1, 123 at mag 2, 344 at mag 3, 1,087 at mag 4, **3,404 at mag 5** and 991 at mag 6. | `source-data/stars.csv` | **73% of the stars on screen are mag 5 or fainter**, so most city users can't see them. It also means a "binoculars" preset has nothing to add until the catalogue gets deeper (§1.6). |
| Stars come in two sizes, 3 dp and 5 dp, split at mag 1.0. Brightness falls only from 1.0 to 0.35. | `StellarRamps.sizeDp`, `magnitudeShade` | A mag-6 star is drawn 60% the size and 35% the brightness of Sirius, which is about 1,000× brighter. **Much of the clutter is a drawing problem, not a visibility problem** (§2). |
| `RenderState.magnitudeLimit` exists, and both new backends fade stars past it (`magnitudeAlpha`, a 0.5-mag soft edge). **No producer ever sets it.** | `RenderState.kt`, `point.vert` | Most of the plumbing for a sky-brightness threshold is already built and tested. |
| `StellarRamps.colorForIndex` (B−V → tint) exists, but the catalogue has **no B−V column**. | `StellarRamps.kt`, `stars.csv` | Star colour is a data join, not a rendering project (§3). |
| Constellation figures are polylines of RA/Dec points with no star identities. One colour: `#B27CC9` at 50% alpha. | `constellations/iau.json`, `SkyColors` | To weight lines or tie them to star visibility, each vertex first needs matching to a catalogue star, done once at build time (§4). |
| Labels already fade in and out over time, and are filtered by an FOV-dependent magnitude threshold (mag 4 at 45°, 3 at 90°, 6 at 25°). Stars keep the FOV threshold; DSO and planet labels skip it and follow the sky limit (§1.9). | `LabelFader`, `LabelDeclutterer` | Label decluttering is a good base. The new limit plugs into the existing pre-filter (§8). |
| `dso.csv` carries `size_arcmin`, marked as not yet loaded. There is no Milky Way object. | `source-data/README.md` | Showing extended objects at their true size is a data-wiring job (§6). |
| `ImagePrimitive` is a flat quad. render-gles3 §7.3 already says constellation art needs a **spherical patch** primitive. | `render-gles3.md` | Large images reuse that plan (§7). |

---

## 1. Sky conditions — one threshold, many inputs

### 1.1 The model (L1)

Internally there is **one number: the limiting magnitude** — the faintest star you can see.
Every layer derives its visibility from it. Casual users never see the number.

```
limit(direction) = site            (how dark your location is)
                 − twilight(sun altitude)
                 − moonlight(moon phase, angle to the Moon)
                 − horizon(altitude of this direction)     ← extinction + skyglow
                 + aid                                     (eyes / binoculars)
```

- **Site** is the main input: roughly 3.5 in a city, 4.5 in suburbs, 5.5 in the countryside and
  6.5 at a dark site.
- **Twilight** comes from the Sun's altitude. There is no penalty below −18°. It ramps through
  nautical twilight. In daylight it drops to a floor (§1.4).
- **Moonlight** is a global penalty of up to about −1.5 mag at full Moon, plus up to about −1 mag
  more within ~20° of the Moon.
- **Horizon** lowers the limit by about 1–1.5 mag in the last 15° above the horizon. This is
  true everywhere and worst in cities, and it is what makes low stars thin out naturally.
- Everything except *site* is computed, not chosen.

The direction-dependent terms are cheap on the GPU. Magnitude is already a vertex attribute.
Add Sun, Moon and zenith directions as uniforms (`SkyGradient` already carries Sun and zenith)
and evaluate the limit per vertex. Labels and line segments evaluate the same Kotlin function
on the CPU.

### 1.2 The control (L2)

**One "Sky" row at the top of the Layers sheet** (now the first row under Objects, §1.7), because it is the most important filter the
app has. It opens a half-height sheet. The map stays visible above it and updates live as you
choose.

```
 How dark is your sky?
 ┌────────┐┌────────┐┌────────┐┌────────┐┌────────┐
 │  Auto  ││  City  ││ Suburb ││Country ││  Dark  │   ← each a tiny Orion thumbnail
 └────────┘└────────┘└────────┘└────────┘└────────┘
 About 240 stars above the horizon right now        ← the honest feedback line
 [ Check my sky ]                                    ← guided calibration, §1.5
 ▸ Customize                                         ← power users, §1.7
```

- **Auto uses** the light-pollution lookup (§1.3) for *site*, plus the computed terms. **Auto is
  deferred** (§10): presets ship first, and until Auto exists the default is *no limit* (today's
  behaviour), so nothing changes until the user picks a preset. Auto becomes the default only
  when it ships.
- Picking a preset **animates the limit over ~600 ms** instead of jumping, so the faint stars
  visibly drain away or fill in. That teaches what the control does without any words.
- When Auto changes the picture a lot (twilight, a bright Moon), a short chip appears once on the
  map, e.g. "Bright Moon tonight — faint stars hidden". It links to this sheet.
- The Tonight sheet gains a line: "Your sky tonight: suburban, Moon 82% — about 300 stars".

### 1.3 Auto site from a light-pollution map (L3)

An **offline grid** looked up from the location we already have. No network, so the privacy
policy doesn't change.

- **Source:** VIIRS nighttime-lights annual composites (Earth Observation Group; to my knowledge
  CC BY 4.0 — *verify before use*). Upward radiance is **not** sky brightness, so the build tool
  convolves it with a distance-falloff kernel (Walker's law, ~d⁻²·⁵ out to ~200 km) to get
  zenith skyglow, then quantises to ~8 Bortle-like steps. Falchi et al.'s 2016 World Atlas
  already has this physics, but its licence needs checking (it may be non-commercial, which
  would rule it out).
- **Size:** at 0.05° (~5 km) and 3–4 bits per cell, the grid is 7200×3600. It is mostly ocean
  and dark land, so it compresses to a few MB. At 0.1° it is under 1 MB. The tool lives in
  `tools/`, and only its output ships. If it's too big for the APK it becomes a data pack
  (data-packs.md, D79).
- **It's a default, not a verdict.** If the user picks a preset while on Auto, we remember it
  *for that place* (within ~10 km). Home and the holiday cabin then each keep their own setting,
  and Auto stays useful.

### 1.4 The daytime floor (L4)

Taking twilight literally would leave the map empty at noon. That is honest, but as a map it is
useless ("where is Orion right now?"). **The limit never drops below ~mag 2 for stars**, which
leaves about 50 stars plus the constellation figures. The analytic sky gradient already reads
clearly as day, so the user isn't misled. An opaque or misleading "you can't see these" overlay
is not needed.

**This leans on the Sky coloring layer** (`layer_sky_gradient`, already in the Layers sheet).
If a user turns Sky coloring off, a Sun-driven limit would hide stars in daylight with nothing
on screen to say why. When the twilight term is built (listed under "Not yet broken down" in §10.2), decide whether it still
applies with the explanatory chip, or is skipped while Sky coloring is off. Until then there is
no Sun term and no interaction.

### 1.5 "Check my sky" — the calibration that works (L5)

This is the classic naked-eye limiting magnitude test, made tappable. The app picks a well-placed
constellation that is high in the sky now: the Little Dipper in the north, Crux or Orion in the
south. It then shows **four small star patterns of increasing faintness** (around mag 2, 3, 4
and 5) and asks *"Tap the faintest group you can see."* One tap sets the site value, with no
numbers shown. It takes about 15 seconds, and it is far more accurate than any sensor.

### 1.6 Binoculars (L6)

A "Looking with: Eyes / Binoculars" switch adds about +3 mag. **It's only worth showing once the
catalogue goes past mag 6.2.** The candidates:

- a Hipparcos-derived subset to about mag 8.5 (~40k stars, ~0.5 MB, also gives B−V for every
  star);
- Tycho-2 as a data pack.

The D19 perf gate already runs 100k points. Until then, hide the switch: a toggle that changes
nothing reads as broken (the same rule `LayerRegistry` applies to satellites).

**Binocular mode draws stars bigger and brighter.** The size ramp (§2.1) is defined on the aided
magnitude `m − aid`, so a mag 3 star draws like today's mag 0, and a mag 9 star like today's
mag 6. That is what binoculars do, and it stops everything past mag 6 collapsing onto the 1 px
floor. Only this switch moves the ramp: presets and the "Faintest object" slider never resize
stars.

### 1.7 Customize (power users)

**Where it lives.** The manual controls are built first, before presets. They go in a **"Sky"
section of the existing Layers sheet** (now the first row under Objects; see the end of this
section), with the "Faintest object" slider first. When presets
arrive, that section grows into the half-height sheet of §1.2, with the presets above and these
controls under "Customize". The limit is global, not a property of one layer, so it is **not** a
`LayerParameter` on the Stars layer. It is a small shared sky-settings object feeding
`RenderState.magnitudeLimit`.

**Considered and rejected: putting Sky coloring here.** Sky coloring (the day/night gradient and
ground colour) is a background layer, so it stays in the Layers sheet with the other layers.
Customize holds only settings that change *which stars you see*. The two are linked only through
the daytime floor (§1.4).

**Decided: the Sky section is collapsed, and star appearance lives on the Stars layer.** This
reverses the earlier call to keep Star colour (W11) and the first-magnitude glow (W12) in the Sky
section. Every new sky feature pushed the per-layer settings further below the fold when a layer
was long-pressed, so:

1. The sky-wide controls (Faintest object with its legend and live star count, Dim toward the
   horizon, and Zoom reveals) sit behind **one summary row**, e.g. "Faintest object: 5.5" with a
   chevron. It is collapsed by default and expands on tap.
2. **Star colors and Bright star glow move to the Stars layer's own options**, shown when its
   chevron is opened or its button is long-pressed. They change how stars are drawn, not which are
   shown, and neither applies with the Stars layer off.
3. **Zoom reveals** is sky-wide (it moves the limit for every layer), so it belongs in the
   collapsed Sky section.

Settings, persistence and `SkySettings` are unchanged; this is a UI move.

- A **"Faintest object" slider** (mag 1–6.5, or deeper with a deep pack) with a graded-disc legend
  under it. This is the only place the magnitude number appears. Its default is "show
  everything", which is today's behaviour.
- **Dim toward the horizon** (default on) and **Moon washes out stars** (default on).
- **Reveal fainter stars when zoomed in** (default **off**, see L7).
- **Show hidden objects as faint outlines** (default off): stars below the limit drawn as hollow
  rings at 30% alpha, like a chart's "fainter than" key.

**Decided: no "Sky" header and no sheet title; the summary row sits under "Objects".** The title
("Layers") and the "Sky" group header took about 200 px above the first toggle on a Pixel, so only
four rows showed at half height. The faintest-object limit decides which stars *and deep-sky
objects* show, so its summary row is the first row of the **Objects** group, above the Stars
toggle, and the "Sky" header is gone. The title is dropped too; it stays as the sheet's
accessibility pane title. The other groups (Reference, Display) keep their headers.

### 1.8 Zoom and the threshold (L7)

**My recommendation: zoom does not change the star limit by default.** The promise of the
preset is "the map shows what you can see", and zooming into Orion doesn't let your eyes see
fainter stars. Zoom keeps doing what it already does well: revealing **labels**, **DSO
markers**, and (new) the **extended constellation lines** (§4). Clutter at a wide field of view
is mostly fixed by the size ramp (§2), not by hiding more. Power users who want an atlas-style
"zoom reveals more" can turn it on: up to +1.5 mag at the narrowest field of view, ramping in
below 30°.

### 1.9 What hidden means (L8)

- Objects past the limit **fade** over a 0.5-mag soft edge (the existing `FADE_RANGE_MAGNITUDES`).
  The limit moves continuously through twilight, so stars come out one by one, the way they do
  in the real sky. Their labels go at the limit itself; only the dot, icon or image fades.
- **Search always wins.** Searching for a hidden object draws it, with its label and the search
  arrow. Its info card adds one line: "Too faint to see from here without binoculars".
- **Tap-to-identify ignores hidden objects.** Tapping empty sky never selects something you were
  told isn't there. The searched-for object is the exception: it stays tappable.
- **Hidden is judged where the object is.** "Dim toward the horizon" (§1.1) lowers the limit by
  up to 1.5 mag, the full 1.5 below the horizon. The search label, the info card's "too faint"
  line and taps all use that lowered limit, as the map does.
- **One limit applies to everything with a magnitude.** Planets, the Moon and the Sun use their
  live magnitude (`ephemeris.magnitude`), so Venus, Jupiter, the Moon and the Sun never drop out
  and need no exemption, while Uranus (~5.7) and Neptune (~7.8) hide like any faint star. Saturn
  (about 0 to 1.5, depending on ring tilt) can fade at the slider's bottom end; that is the
  rule working, not a bug. The slider keeps its full range, which the preset skies (W13) need. Mercury/Venus also obey the daytime floor. Search still finds a hidden
  planet, with the "too faint" line. (Rings for hidden objects, the old W9, were dropped:
  an unlabelled ring says something is there but not what.)
- **DSOs use surface brightness, not total magnitude.** Effective magnitude = `mag +
  min(1.5, 1.0·log10(size_arcmin))` (`DeepSkyVisibility`; no penalty at 1′ or less). The size
  is not in the app's catalog yet, so until it is loaded DSOs fade by total magnitude. In a city, M31's total magnitude of
  3.4 is misleading, because its light is spread over 3°, while M45 and M42 survive.

### 1.10 The phone's light sensor — honest opinion (L9): don't build it

- **It points the wrong way.** The ambient light sensor sits beside the front camera, facing the
  user. In map mode it sees your face and the ground, and in AR mode it sees your face.
- **It doesn't have the range we need.** A moonless sky is ~0.0002–0.002 lux, suburban skyglow
  ~0.01–0.05 lux, full Moon ~0.1–0.3 lux, and a streetlit pavement 5–30 lux. Typical sensor
  floors are 0.01–1 lux, and the phone's own screen contaminates the reading. It could tell "under
  a streetlight" from "not", but **not suburb from countryside, which is the distinction the
  presets need**.
- **iOS has no public ambient-light API**, so it would be Android-only, breaking parity for a
  weak signal.
- **The camera might work.** In AR mode we already have the rear camera. Pointed at the zenith,
  with exposure metadata (ISO, shutter, aperture), it can estimate sky brightness in
  mag/arcsec², the way dedicated sky-quality-meter apps do. Per-device calibration is the risk.
  *Worth a one-day prototype later as a power-user "Measure my sky", not a dependency.* For
  casual users, "Check my sky" (§1.5) is better.

---

## 2. How stars look (L10)

### 2.1 A continuous, absolute ramp

Use a **continuous** size from magnitude, plus a gentler brightness ramp. The shape follows
printed atlases (graded discs), compressed for a phone:

| mag | −1.5 | 0 | 1 | 2 | 3 | 4 | 5 | 6 |
|---|---|---|---|---|---|---|---|---|
| diameter (dp) | 7.5 | 6.4 | 5.6 | 4.8 | 4.0 | 3.2 | 2.4 | 1.7 |
| brightness | 1.0 | 1.0 | 0.95 | 0.88 | 0.78 | 0.66 | 0.54 | 0.45 |

Roughly `d = 6.4 − 0.78·m` dp, floored at 1 physical px. The ramp is **absolute**, not relative
to the limit. A mag-2 star is always the same size, so changing the sky preset only adds or
removes the faint end, and the stars you already know never change. (A ramp relative to the
limit would make every city star look "big", which is tempting but makes the map shift under the
user.)

The one exception is binoculars (§1.6). The ramp is really `ramp(m − aid)`, with `aid` = 0 for
eyes and about 3 for binoculars, and only the Eyes/Binoculars switch changes it.

GLES3 and Metal already take `gl_PointSize` per vertex, so this costs one function in
`StellarRamps` and the existing conformance/parity tests. Zoom invariance (D12) stays: sizes are
in dp, not angles.

### 2.2 The chart halo

Each star draws a **1–1.5 dp ring of translucent black** at ~70% alpha, *after* the
constellation lines. Lines then visibly stop short of their stars, as on a printed chart. This is
the single biggest legibility trick in cartography: overlapping things separate, and it makes
dense regions (Pleiades, Orion's belt) readable. It costs a few lines in `point.frag`. Over the
camera feed the halo is the same dark ring, which also lifts stars off a noisy background.

The ring is black on purpose, not the local sky colour: a dark gap reads as a gap on a dark
background, the camera feed included. On a lit sky gradient, though, it shows as a dark rim
around every star, so **the ring is drawn only on a dark sky** (W2b). `ChartHalo.strength` scales
its alpha from 1, with the Sun at or below −12°, to 0 at or above −6°, along a smoothstep, so it
fades out through twilight rather than popping. It stays at full strength wherever no sky dome is
drawn behind the stars: Sky coloring off, night mode, and over the camera. Only the ring fades;
the sprite and disc are unchanged, so with no ring a star draws as it did before the
halo. Stars draw in catalogue order, so a later star's ring can notch a neighbour
it overlaps; that separation is accepted.

### 2.3 First-magnitude accent

**Decision: on by default, with a Customize toggle.**

Only the first-magnitude stars (brighter than mag 1.5: 23 in the catalogue, Antares, Deneb and
Regulus included) plus the planets that bright get a faint soft glow at 2.5× diameter and 25%
alpha. This is the only "brightness" effect: no spikes, no bloom. It's optional. The mockup
shows it on and off, and I lean **on**, because it gives the eye entry points in a sparse city
sky.

As built (W12): `FirstMagnitudeGlow` in `:render:api`, drawn by the point shader under the chart
halo's ring, gated by `RenderState.firstMagnitudeGlow` and off in night mode. A planet is an
image, so `SolarSystemLayer` adds a glow-only point (`PointAppearance.Glow`) sized from the star
ramp, clear at its centre so it doesn't veil the disc. Glow-only points draw before their
layer's images, so a zoomed-in planet covers its own glow rather than wearing it as a ring. The
Sun and Moon don't glow. GLES1 draws nothing. Peak alpha is 25%, not the ~12% planned: on a phone
12% was invisible (tried on device with 12%, 25% and 35%).

A planet's glow is a point sprite under its image, sized from its magnitude, not from the disc.
With the default exaggerated discs (Disc size: Glyphs), and with Steady's floor, the drawn disc
is usually wider than the glow and covers it. The glow shows only when the disc is drawn near its
true size (True scale, or Steady past its switch-over). This is deliberate: an exaggerated glyph
already marks the planet, and the glow is there for when the planet is little more than a point.

### 2.4 Other objects by brightness

- **Planets** use the same size ramp from their ephemeris magnitude, so Venus visibly outshines
  Sirius. They keep their identity colour, and a thin ring distinguishes them from stars on the
  map. The existing disc imagery takes over when zoomed in.
- **DSOs:** marker opacity follows effective magnitude (§1.9). **When a DSO's true size exceeds
  its icon, draw its true outline** (an ellipse; needs axis ratio and position angle, which
  OpenNGC has — CC BY-SA 4.0, fine for data, credit needed). At 20° field of view, M31 should
  look 3° long, not like a 12 dp icon.
- **Satellites** keep their own styling. ISS brightness varies too much along a pass to grade
  usefully.

---

## 3. Star colour (L11)

- **Data:** join B−V from the Yale Bright Star Catalogue (public domain). `augment_names.py`
  already uses it for Bayer designations, so the HR-number join exists. Add a `bv` column to
  `stars.csv`. (The deep-star pack in §1.6 brings its own B−V.)
- **Saturation follows brightness.** Faint stars are near-white, and only bright stars carry
  visible colour (Betelgeuse orange, Rigel blue-white, Antares red). That matches the eye: rods
  don't see colour, so faint stars genuinely look white. It also declutters, because the
  colourful dots are the ones worth noticing.
- **Near-equal-luminance tints.** Normalise each tint to roughly the same luminance as white, so
  colour barely changes how bright a star *looks*. Without this, night mode's luminance
  conversion would noticeably dim red stars. Even so, the reddest tints land at about 0.90 of
  white, so night mode dims them by up to ~10%. That is small enough to ignore, but the claim
  is "barely", not "never".
- **Default on** with the restrained saturation above. Power users get a "Star colours" toggle.
  Colour is never the only carrier of meaning.

---

## 4. Constellation lines (L12)

### 4.1 Core shapes vs extended figure

Tag each figure's strokes as **core** (the shape people recognise) or **extended**:

- Big Dipper in Ursa Major
- Orion's belt, shoulders and knees
- Cassiopeia's W
- the Teapot in Sagittarius
- Scorpius' hook
- Leo's sickle and triangle
- Crux
- the Great Square of Pegasus
- …

| | width | alpha | shows |
|---|---|---|---|
| core | 2.0 dp | 65% | always (when the layer is on) |
| extended | 1.0 dp | 35% | when zoomed in past ~70° field of view, *and* both end stars are visible |

**Weight comes from curation, by common practice** (how atlases and planetarium apps draw the
recognisable shape), not from the brightness of the end stars. Brightness only decides whether a
line is *visible* (§4.2), never how heavy it is.

Curating 88 constellations is roughly a day's work, done in a new `core` flag on each stroke in
`iau.json`.

### 4.2 Lines follow their stars

At build time, snap each figure vertex to its catalogue star (brightest within 0.2°, so a double's faint companion never gates) so every
segment knows its two endpoint magnitudes. A segment fades when **either endpoint is below the
current limit**. Its width and alpha still come from the curated core/extended flag (§4.1). In a
city, Ursa Major then reduces to the Big Dipper on its own, because the bear's legs are mag 3–4
stars. **Visibility and declutter become the same mechanism**, and no user is ever shown lines
joining stars they can't see.

**Unsnapped vertices.** The review found 27 of 965 vertices with no star within 0.2°. Two
rules: (1) a vertex with no star **does not gate** its segment, so the segment follows its other
endpoint, and (2) the snap tool reports every unsnapped vertex and the data is fixed, either by
correcting the vertex or by naming the star by hand. The build fails if any remain unexplained.

### 4.3 Focus

The constellation nearest the centre of the view is drawn at full strength, and the rest at about
75%. The change takes 400 ms with hysteresis, so panning doesn't flicker. It's subtle on purpose:
the effect is "this one is in front", not a spotlight. Selecting a constellation (search, or a
tap on its name) makes the contrast stronger and also draws its boundary (§5).

### 4.4 Asterisms

The catalogue already has an `asterism` type, with one entry (`asterism/summer_triangle`, a
searchable point with no lines). Extend it with line data for the shapes casual users actually
know, many of which cross constellations: Summer Triangle, Winter Hexagon, Great Square, Northern Cross, Teapot, Keystone,
Big Dipper, Sickle. **Searchable by name.** When searched, the shape is drawn as a highlighted
overlay. A power toggle draws all of them as thin dotted lines. This is cheap and very casual-
friendly: more people search "Big Dipper" than "Ursa Major".

---

## 5. Constellation boundaries (L13)

- **Storage:** the IAU boundaries (Delporte 1930) in the standard J2000 digitisation, CDS
  catalogue VI/49 (Davenhall & Leggett). Store them as **unique edges**, each shared edge once
  with both neighbouring constellation ids, in `source-data/constellations/boundaries.json`.
  About 13k points, ~150 KB of source. Unique edges mean no double-drawn translucent overlaps,
  and one constellation's outline is just a filter by id.
- **Densify at the source.** The boundaries are arcs of constant RA and **constant
  declination**. A parallel of declination is a small circle, so `GreatCircleSubdivision` would
  draw it wrong. Pre-densify to ≤1° spacing so straight chords between points are accurate.
- **Look:** thin (1 dp), **dashed**, neutral warm grey at ~25% alpha, visibly different from
  figures without relying on colour. The dash period is set in screen space (an arc-length
  attribute scaled by a field-of-view uniform), so dashes don't stretch with zoom. Metal's
  line-width handling needs the same check as its other lines.
- **Enable:** **off by default.** It becomes a parameter on the Constellations layer
  (`LayerParameter`), next to Lines / Names / Art. **In context, regardless of the toggle:**
  selecting a constellation draws *its* boundary solid at ~40% with a very faint region fill,
  for as long as it's selected.
- **The bigger win is that the HUD and tap can say where you are.** Point-in-boundary on B1875
  coordinates (the classic Roman 1987 lookup, CDS VI/42) gives "You're looking at Taurus" for
  the centre of view, and tapping empty sky opens the constellation's info card instead of
  nothing.

---

## 6. Extended objects — the Milky Way and friends (L14)

### 6.1 Representing the Milky Way

- **A stylised isophote band, not a photograph.** Three or four smooth brightness levels in a
  cool, desaturated grey-blue at 6–18% alpha, the way Sky Atlas 2000 draws it. The Great Rift
  and the Cygnus/Sagittarius star clouds should read clearly.
- **License-clean source we process ourselves:** ESO's all-sky panorama
  [eso0932a](https://www.eso.org/public/images/eso0932a/) (ESO/S. Brunier, CC BY 4.0), with the
  stars median-filtered out, then smoothed and quantised to levels. The dust lanes are in the
  picture, so the rift comes for free. Summing Tycho-2 star flux was the first plan, dropped
  because Tycho-2 is CC BY-NC 3.0 IGO (non-commercial). The tool lives in `tools/milky-way/`, and
  the reproducible output keeps F-Droid happy.
- **Texture:** a galactic-coordinate band (longitude 0–360°, latitude ±35°), ~2048×400, one
  channel. A few hundred KB. Single-channel means it's tinted at draw time, and night mode is
  free.
- **Drawn as a sky patch (§6.4), not sampled in the sky shader.** An earlier draft sampled the
  texture per pixel in the sky pass. That pass does not run in night mode or with Sky coloring
  off (`RenderState.drawnSkyGradient` is null), which is exactly when people go looking for the
  Milky Way, and it would tie the band to a background setting rather than a layer of its own.
- **Visibility follows the limit:** opacity ramps from 0 at limit 4.0 to full at 6.0. A city
  user doesn't see it by default, which is honest. Power users can force "show the Milky Way
  even when I can't see it" as a faint outline.

### 6.2 Search and tap for extended objects

Search has found the Milky Way since search slice F: it is `dso/milky_way`, with a 90° search
field of view (search.md). Its catalog position is the galactic centre, which has nothing drawn
at it and is below the horizon for much of the year, so search aims by an **extent** on the
catalogue object and a **search anchor rule** instead (issue 1525).

- **Extents, three kinds,** optional on any catalogue object in `objects.json`:
  - **ellipse** (centre, axes, position angle) for DSOs, from `size_arcmin` (issue 1428) and a
    position angle where one is known;
  - **polygon** for constellation boundaries (§5) and dark nebulae like the Coalsack;
  - **band** (a great circle's pole and a half-width) for the Milky Way, on the galactic
    equator (pole RA 192.859°, Dec +27.128°, J2000) with a half-width of about 10°. The
    zodiacal light (§6.5) is the same shape on the ecliptic.
- **Anchor rule.** The search target is a direction computed from the extent, at search time and
  again when the sky time or the observer's location changes. For a band it is the **brightest stretch that is well up**: along
  the centre line, maximise band brightness × sin(altitude), so Cygnus or Sagittarius when either
  is up, and the highest point of the faint half when both are down. Ellipses and polygons use
  their centre.
- **Framing.** In manual mode the view slews and zooms to the object's `search_fov` (90° for the
  Milky Way, the widest there is). In sensor mode the arrow goes to the anchor, and the target
  counts as in view when the anchor is on screen.
- **The search highlight replaces the ring** whenever an extent can be highlighted. The Milky
  Way's band pulses, drawn by `SearchPinLayer` while the target is held, even with its layer off or
  the limit hiding it, as W9b does for points; over the camera too, as nothing else marks it there.
  A highlighted target never gets the ring, on any renderer. Classic (GLES1) draws no patches, so
  there a searched Milky Way gets neither.
  The guide arrow and angle stay, as they are what leads in sensor mode. Outlines for ellipses and
  polygons come with their extents. The info card is ordinary.
- **Tap-to-identify** falls back in order: point object near the tap → extended object
  containing the tap → the constellation containing it. The last two are not built. The Milky Way
  is not an extent to tap: a band that wide would answer most taps on blank sky, which are how
  the controls are toggled. It is tapped like a point, near one of its labels (§6.3), and only
  while they are drawn: the experiment, its layer and its labels on, a limit above 4.0, and not
  over the camera.

### 6.3 Where it lives: its own layer

The Milky Way is a **new layer, `catalog/milky_way`**, with its own "Milky Way" toggle in the
Objects group of the Layers sheet, after Deep sky. Default on: it follows the limit, so once the
presets or Auto land, a city sky hides it without a setting. Not drawn over the camera feed,
where a grey band adds nothing.

It sits behind the Remote Config experiment `milky_way_enabled` (`Experiment.MILKY_WAY`). With it
off there is no layer, no row, no labels and so nothing to tap, and no search highlight (search
keeps its ring). The search anchor rule is not gated. It is on by default while it is tested, and
is to be switched off before the Euclid launch.

Not in the Deep sky layer, and not in Sky coloring:

1. **Draw order is per layer.** Layers draw in `LayerScene.depth` order (grid 0, constellations
   10, deep sky 20, stars 30). Inside Deep sky the band would draw over the grid and constellation
   lines. It needs the lowest depth, below the grid's 0, so everything else sits on top.
2. **Independent switches.** Turning off deep-sky icons should not take the Milky Way with them.
   The band is what most people want; the icons are clutter to many of them.
3. **Sky coloring is the background pass,** off in night mode (§6.1).

The layer also names the band "Milky Way", with the catalogue object's localized name, at four
points on the galactic equator, so that there is always a name in reach to tap:

| Longitude | Region | Nearest labelled or carded object |
|---|---|---|
| 3° | Sagittarius, by the galactic centre | Sgr A*, 3.1° |
| 65° | southern Cygnus | χ Cygni, 4.8° |
| 153.5° | Perseus and Auriga | Mirfak, 9.1° |
| 281° | Carina | Markeb (κ Velorum), 6.2° |

Each is at least 3° from every object with a map label or an info card, other than the Milky Way's
own card, so that a name neither overprints another nor takes its taps. `BundledCatalogTest` checks it. The centre side is crowded:
3° is nearly the only longitude near it with that much room.

They are styled as deep-sky labels, fade with the band, and have the layer's Labels switch. Like
the band they are left out over the camera. The classic (GLES1) renderer draws the labels though
it has no band.

The catalogue entry `dso/milky_way` stays where it is, for search, the info card and its
extent. The layer draws the band; search reads the extent. Other extended objects belong to
their own object's layer: DSO ellipses and large DSO images to Deep sky, region fill and art to
Constellations. The search highlight is drawn by `SearchPinLayer` from the extent, so it works
whichever layer owns the object, and when that layer is off.

### 6.4 The sky patch primitive

A new `:render:api` primitive: a mesh of unit vectors on the celestial sphere with UVs, one
single-channel `ImageRef` (coverage in the red channel), a tint, an opacity and whether it draws
over the camera feed (`SkyPatch.kt`). It is the **spherical patch** render-gles3 §7.3
asks for, so constellation art (§7) uses it too, with its three-star registration done on the
CPU when the mesh is built. GLES3 and Metal only, like everything else here.

- **The Milky Way band** is a 5° grid in galactic coordinates (72 × 14 cells, about 2,000
  triangles), rotated into equatorial once at load.
- **Opacity and tint per frame,** so the limit fade, the search pulse and night mode cost no
  rebuild.
- **Draw order within its layer:** lines → patches → glow-only points → images → points →
  labels. Within the Milky Way layer it draws the patch and its four names over it.
- **Night mode** shifts the patch to red and leaves its opacity alone (§8.3).

### 6.5 Other uses for extents and patches

In order of payoff:

1. **Constellation art** (§7), on the same primitive.
2. **DSOs at their true size.** The LMC and SMC, M31, the Pleiades, the Hyades, the Orion Nebula
   and the Coalsack show at their real extent instead of as an icon (needs issue 1428).
3. **Constellations and asterisms as regions** (§4.4, §5): framing in search, a faint fill when
   selected, and "You're looking at Taurus" on a tap.
4. **Zodiacal light and the gegenschein:** a dim band on the ecliptic, best near the equinoxes,
   with the same limit rule and a Sun-elongation brightness profile.
5. **"Where to look" for aurora announcements:** a glow on the poleward horizon while one is live.
6. **Comet tails,** later: a flat `ImagePrimitive` distorts once it spans tens of degrees.

---

## 7. Large images — constellation art (and the Milky Way)

### 7.1 Style

- **Monochrome line art, tinted at draw time.** Public-domain engravings already are line art,
  so cleaned up they become a single-channel mask (R8 / EAC R11): small, tintable (a pale warm
  ivory, ~25% default opacity), and night mode is free.
- **One atlas for all figures,** for consistency. Bode's *Uranographia* (1801) covers nearly all
  modern constellations including Lacaille's southern ones. Hevelius (1690) lacks them and is
  **mirror-reversed** (a globe view). Either way the cleanup (removing engraved stars, grids and
  lettering) is the long pole: budget it as an art project. Classify the cleaned derivatives in
  `ASSET-LICENSES.txt` as `[third-party]` (public-domain source). render-gles3 §7.3's suggestion
  of `[arr]` predates the current licensing rule and conflicts with it.
- **Spike first.** Before any art work, check whether clean Bode scans exist for a handful of
  figures (Orion, the Bears, Cassiopeia). If clean ones can't be had, the art phase is not
  started. The outcome is a go/no-go note, not code (task S1, §10.2).
  Result: go, on the SLUB Dresden copy, with Orion as a pilot gate
  ([constellation-art-sources.md](constellation-art-sources.md)).
- **Registration** follows render-gles3 §7.3: three anchor stars per figure on the spherical
  patch primitive.

### 7.2 What keeps it uncluttered

1. **Default: only the focused constellation's art,** and only after the view settles (~500 ms
   dwell). It fades in over 600 ms and fades out on pan. Neighbours stay off.
2. **"All art" is a power option.** In that mode the focused figure shows at full opacity and
   the others at about a third.
3. **Art hands over to lines as you zoom.** It's full below ~90° field of view, fades out by
   ~25°, and lines and stars take over.
4. **The info card entry point:** a constellation's card gets "Show the figure", which selects
   it and shows the art even if the layer is off. That's how casual users discover it.
5. **Night mode halves its opacity.** Large bright areas cost dark adaptation. The sky patch
   does not do this for it (§8.3), so the art layer has to.
6. **Delivery:** 88 figures at ~1024² single-channel is ~10–15 MB as WebP. Ship the ~12 zodiac
   figures plus a few famous ones (Orion, the Bears, Cassiopeia, Cygnus, Crux) in the APK, and
   the rest as a data pack (D79).

---

## 8. Labels and transitions (cross-cutting)

### 8.1 Labels

- **Labels obey the visibility limit.** The pre-filter becomes `min(FOV threshold, local
  limit)` for stars. DSO and planet labels skip the FOV threshold and hide at the limit; the
  icon or image fades out unlabelled over the next 0.5 mag (§1.9).
- **Three type styles, not three colours:**
  - constellations in spaced small caps at lower contrast (region names);
  - stars in regular weight;
  - planets in medium weight with their identity colour.
  Different typography reduces perceived clutter more than removing labels does.
- **Priority flips with zoom.** At wide fields constellation names outrank star names (they
  label regions); as you zoom in, star names outrank them.
- **A density budget** on top of overlap rejection: at most about one label per 1.5 cm² of
  screen. This prevents the "label carpet" that can occur with no overlaps at all.
- **Try four positions** (right, left, above, below) before rejecting a label. This is standard
  cartographic placement, and it keeps more labels without adding overlap.

### 8.2 How things appear and disappear

| What drives the change | How it transitions | Why |
|---|---|---|
| A continuous quantity (limit through twilight, Moon) | **Per-object fade by value** — the 0.5-mag soft edge | Stars come out one by one, as in the real sky. No timers, no lag |
| Zoom (extended lines, art hand-over, labels' FOV threshold) | **Fade by field of view, tied to the gesture** | Reversible mid-pinch. Nothing "catches up" after you stop |
| Pan / focus (focused constellation, art dwell) | **Time-based, 400–600 ms, with hysteresis** | Prevents flicker when sweeping across a boundary |
| User toggles a layer or preset | **Fast fade (~200 ms) or animated limit (~600 ms)** | Instant changes read as glitches; slow ones read as lag |
| Off-screen | **Hard cull** | Nothing to see, nothing to fade (as `LabelDeclutterer` already says) |

Time-based fades need frames, so `RENDERMODE_WHEN_DIRTY` gets brief continuous bursts while a
fade is running, as `LabelFader` already does. A still device still draws nothing.

### 8.3 Night mode checklist

- Hierarchy survives the luminance-only red: size ramp, halo and brightness ramp; dashed
  boundaries vs solid figures; core vs extended by width.
- Star tints are luminance-normalised (§3), so red stars dim by at most ~10%.
- The Milky Way is not dimmed beyond the red shift. It was capped at 50% of its normal opacity
  until on-device testing (2026-12-26) showed it was then barely visible.
- Art is capped at 50% of its normal opacity, and the glow accent is off.
- Turning on night mode is a strong hint the user is outdoors in the dark. If Sky is on a manual
  preset, offer "Match my sky?" once.

---

## 9. Bang for the buck — recommended order

| # | Item | Cost | Impact | Notes |
|---|---|---|---|---|
| 1 | Continuous star ramp + chart halo (§2.1–2.2) | **S** | **Very high** | Pure renderer + `StellarRamps`. Fixes most of the clutter on its own |
| 2 | Faintest-star slider, then presets, wired to `magnitudeLimit`; labels obey it (§1.2, §8.1) | **S–M** | **Very high** | Uniform already plumbed. Manual slider first, then presets, Auto later (§10) |
| 3 | Star colour from BSC B−V (§3) | **S** | Medium | Data join + existing `colorForIndex` |
| 4 | "Check my sky" (§1.5) | **S–M** | High | Makes presets accurate with no sensor or data |
| 5 | Twilight, Moon and horizon terms (§1.1) | **M** | High | Shader + one Kotlin function. Stars emerge at dusk, time travel gets better |
| 6 | Core/extended lines + lines follow stars (§4.1–4.2) | **M** | High | Mostly curation and a build-time snap |
| 7 | Asterisms, searchable (§4.4) | **S–M** | Medium-high | Casual users search for these |
| 8 | Boundaries + "you're looking at Taurus" (§5) | **M** | Medium-high | The HUD and tap fallback are the real value |
| 9 | Auto site from light-pollution grid (§1.3) | **M–L** | High | Tooling + licence check. Makes Auto truly auto |
| 10 | Milky Way band + extended-object search (§6) | **M–L** | Medium-high | Generated texture, galactic-coordinate shader |
| 11 | DSO true outlines + surface-brightness visibility (§1.9, §2.4) | **M** | Medium | OpenNGC join |
| 12 | Deep-star pack + Binoculars (§1.6) | **L** | Medium (power) | Also brings B−V for all |
| 13 | Constellation art (§7) | **L** (art) | Medium-high (delight) | Patch primitive + an art project + a data pack |
| — | Light sensor (§1.10) | — | — | Don't build. Camera "Measure my sky" maybe, as a later experiment |

**Suggested phases** (the detailed, PR-sized breakdown is in §10.2):

1. **"A calmer map"**: items 1–3, with the manual power-user controls first.
2. **"Matches my sky"**: presets and item 4, then items 5 and 9 (Auto) later.
3. **"Shapes you know"**: items 6, 7 and 8, after presets.
4. **"Pictures"**: items 10, 11 and 13.
5. **Binoculars**: item 12, whenever the deep catalogue is worth its size.

## 10. Decisions and work plan

### 10.1 Decisions

From the maintainer's review of the design (PR #1359):

| Topic | Decision |
|---|---|
| Daytime floor (L4) | ~mag 2 is right. |
| Zoom (L7) | Off by default, as recommended. |
| Build order | **Manual power-user controls first, presets after.** Build very incrementally, one small PR at a time. |
| Auto and its default | **Deferred.** Presets first. Until Auto ships the default is no limit (§1.2). |
| Light-pollution / OpenNGC licences | Deferred until Auto or DSO outlines is actually started. |
| Night-mode tints (§3, §8.3) | Claim softened. Red tints dim by up to ~10%, which is accepted. |
| Unsnapped vertices (§4.2) | Fallback rule plus a data fix. |
| Constellation line weight (§4.1) | Chosen by curated common practice, not by end-star brightness. Brightness only drives visibility. |
| Binocular star size (§1.6, §2.1) | Binocular mode draws stars bigger via `ramp(m − aid)`. Only the Eyes/Binoculars switch changes the ramp. |
| First-magnitude glow (§2.3) | On by default, with a toggle. |
| Phone light sensor (L9) | Dropped. |
| Constellation art (§7) | Bode, if clean scans can be obtained. Start with a spike (S1). APK size budget still open. |
| Asterism list (§4.4) | Deferred. |
| Numbering | Keep L-numbers. No README note needed. |
| Sky coloring in Customize (§1.7) | **Rejected.** It stays a layer. |
| Black chart halo at dusk (§2.2) | **Resolved by W2b.** Kept after comparing builds on a phone, but drawn only on a dark sky: it fades out between a Sun altitude of −12° and −6°. |

Still open: the APK size budget for art (§7.2 item 6).
Star colour and the glow moved to the Stars layer, and the Sky section is collapsed by default (§1.7).

### 10.2 Work tasks

One row per PR, each delivering something visible or testable. Each task lands on the Kotlin
reference in `:render:api` and on **both** `:render:gles3` and `:render:metal` (GLES1 gets
nothing), with parity tests. New strings are US English only; flag stale translations afterwards
and ask before running `tm translate`.

**Phase A: "A calmer map" (manual controls, no presets)**

| # | Task | What it delivers | Notes |
|---|---|---|---|
| W1 | Continuous star size ramp | Stars scale smoothly with magnitude (§2.1 table) instead of two sizes. No UI. | `StellarRamps.sizeDp`/`magnitudeShade`; ramp takes `aid` (0 for now); 1 px floor; before/after screenshots in the PR. |
| W2 | Chart halo | Constellation lines visibly stop short of their stars; dense areas separate. | Halo ring in the point fragment shader, drawn after lines (check draw order); also checked over the camera feed and in night mode. |
| W2b | Halo on a dark sky only | The black ring no longer rims stars on a twilight or daytime sky; at night and over the camera it is unchanged. | **Done.** `ChartHalo.strength` in `:render:api`, one uniform on GLES3 and Metal; smoothstep from Sun −12° (full) to −6° (none). |
| W3 | Sky settings + "Faintest star" slider | A "Sky" section in the Layers sheet with the slider; stars fade out live past the limit. | New shared sky-settings object, persisted, feeding `RenderState.magnitudeLimit`; default "show everything"; 0.5-mag soft edge already exists. |
| W4 | Labels obey the limit | Dragging the slider also removes labels of hidden stars. | Pre-filter becomes `min(FOV threshold, limit)`; DSO and planet labels skip the FOV threshold (see W9b). |
| W5 | Search and tap rules for hidden objects (§1.9) | Search still finds hidden stars (with the "too faint to see from here without binoculars" line); tapping empty sky never selects a hidden one. | Search wins for any hidden object, planets included. |
| W6 | Slider legend and live count | Graded-disc legend under the slider, and "About N stars above the horizon right now". | **Done.** The count is of stars at or brighter than the limit and above the horizon: a hard cut, not the renderer's 0.5-mag fade, which rounding to tens hides. `VisibleStarCounter` caches the star list, so a deeper star pack would need that cache refreshed. |
| W7 | Horizon dimming toggle | "Dim toward the horizon": low stars thin out naturally. | **Done.** `HorizonDimming` in `:render:api`: the limit drops by 1.5·t² mag, t = 1 − alt/15° (full at and below the horizon). Zenith uniform on GLES3 and Metal, `HorizonDimming.limit` for labels. Default on (§1.7); the switch is disabled while the slider is at "show everything". |
| W8 | Zoom-reveals toggle (L7) | Optional "zoom shows fainter objects" (up to 1.5 mag past the limit), default **off**. | **Done.** `ZoomReveal` in `:render:api`: up to +1.5 mag below 30° field of view (smoothstep on log fov, full at 3°), added to the scalar limit on the CPU, then horizon dimming. Tap and the search pin use the same limit (`SkySettings.effectiveLimit`). Smaller gain where the catalogue runs out (about mag 6.16). Default off; inactive at "show everything". |
| W9 | ~~Hidden objects as faint outlines~~ | **Dropped** (PR #1421 closed). Unlabelled rings don't say what is hidden, and they undercut the slider. | Replaced by W9b. |
| W9b | Planets and DSOs obey the limit | Planets, Moon and Sun fade by live magnitude; DSO icons fade, and their labels hide at the limit, by an effective magnitude (`mag + k·log10(size_arcmin)`, capped). | **Done.** `ObjectFade.alpha` fades images and icons on the CPU (same ramp and horizon dimming as stars), so GLES3 and Metal share one function and need no vertex attribute. Labels use `LabelPrimitive.skyLimitMagnitude`; `DSO_LABEL_MAGNITUDE_BONUS` is gone. The slider keeps its full range (the presets, W13, need it). A searched object the limit hides is drawn anyway, with a "Name · too faint" label (`SearchPinLayer`, and the pinned body in `SolarSystemLayer`). Open: the catalog does not load `size_arcmin` yet, so the DSO size penalty is dormant (issue 1428). |

**Phase B: colour and accents**

| # | Task | What it delivers | Notes |
|---|---|---|---|
| W10 | B−V data join | `stars.csv` gains a `bv` column from the Yale Bright Star Catalogue. **No visible change.** | Reuses the HR join from `augment_names.py`; coverage report for stars with no match. |
| W11 | Star colour | Betelgeuse orange, Rigel blue-white; faint stars stay white. Toggle in Customize, default on. | Saturation falls with brightness; near-equal-luminance tints (§3); night-mode check. |
| W12 | First-magnitude glow | Soft halo on the ~20 brightest stars and planets. Toggle, default on. | 2.5× diameter, ~25% alpha (12% was invisible on a phone), off in night mode (§8.3). Threshold mag 1.5 (§2.3). |

**Phase C: presets**

| # | Task | What it delivers | Notes |
|---|---|---|---|
| W13 | City / Suburb / Country / Dark presets | Four chips above the slider that set it (about 3.5 / 4.5 / 5.5 / 6.5), animated over ~600 ms. | No preset is selected by default (no limit). Orion thumbnails; "About N stars" line from W6. **In progress (PR draft).** `SkyPreset` in `:shared:model` (City 3.5, Suburb 4.5, Country 5.5, Dark 6.4: 6.5 is the slider's "Everything" end, so Dark sits just under it). Chips drive the existing preview/commit path over 600 ms. A preset is selected only while the stored limit equals it. The presets describe what an eye can see (a healthy dark-adapted eye tops out near 6.5, a few exceptional sites 7 to 7.5), not what the catalogue holds: a deeper star pack must not raise Dark, and the slider's top end grows with the pack instead. |
| W14 | "Check my sky" | Tap-the-faintest-group calibration that sets the limit in about 15 seconds. | **Done.** `SkyCheck` picks the highest of the Little Dipper, Orion, the Pleiades and Scorpius (at least 30° up), and only when the Sun is below −12°; the dialog shows a chart with lettered groups (about mag 2.5, 3.5, 4.5, 5.5 as their faint edge), plus "I can't see any of these" (1.5). The answer goes through `SkySettings.setLimit(…, animate = true)` like a preset, so a result equal to City, Suburb or Country lights that chip. The button sits under the chips and is disabled, with a one-line reason (after dark / no suitable stars up / needs location), when it cannot run. No numbers shown. |

**Phase D: "Shapes you know" (constellation lines)**

| # | Task | What it delivers | Notes |
|---|---|---|---|
| W15 | Vertex-to-star snap tool | Every figure vertex carries a star id. A report lists the 27 unsnapped ones and they are fixed. | Build-time tool in `tools/`; build fails on unexplained misses. **No visible change.** |
| W16 | Core flag and line weights | Recognisable shapes drawn heavier (2 dp, 65%), the rest thinner (1 dp, 35%). | Curate all 88 in `iau.json` by common practice (§4.1); all strokes still visible. |
| W17 | Extended lines by zoom | Extended strokes appear only when zoomed in past ~70° field of view. | Fade tied to the gesture (§8.2). |
| W18 | Lines follow their stars | A segment fades with its end stars, so a city sky reduces Ursa Major to the Big Dipper. | Unsnapped vertices don't gate (§4.2); same limit function as stars. |
| W19 | Constellation focus | The constellation nearest the view centre draws at full strength, the rest at ~75%. | 400 ms with hysteresis. |

**Independent**

| # | Task | What it delivers |
|---|---|---|
| S1 | Bode scan spike | A go/no-go note on whether clean Bode scans exist for Orion, the Bears and Cassiopeia, with licence status of each source. No code. |

**Phase E: the Milky Way (§6)**

Can start before phase D; it needs nothing from it.

| # | Task | What it delivers | Notes |
|---|---|---|---|
| W20 | Milky Way anchor rule | Searching "Milky Way" points at the brightest stretch of the band that is well up, not the galactic centre. | **Done.** Band extent on `dso/milky_way` (catalog schema 5); search works the anchor out again as the sky time or location changes (issues 1663–1665). No rendering. |
| W21 | Sky patch primitive | A textured mesh on the sphere, drawn on GLES3 and Metal. Seen only in the renderer test activity. | `:render:api` primitive and parity tests; mirror the shader in `.metal`. **Done.** `SkyPatchPrimitive`, drawn by GLES3 (`SkyPatchDrawer`) and Metal. |
| W22 | Band texture tool | `tools/` script: ESO panorama eso0932a, stars removed, smoothed and quantised to a single-channel band texture, plus a brightness profile by longitude. **No visible change.** | **Done.** `tools/milky-way/`; `assets/sky/milky_way_band.webp` and `source-data/milky_way_profile.csv`, loadable as `sky/milky_way_band`. The WebP is grey stored as RGB (R = G = B): consumers read the red channel. Classified `[third-party]`, credit ESO/S. Brunier, CC BY 4.0. Tycho-2 was dropped as CC BY-NC 3.0 IGO. |
| W22b | Band profile in the catalog | The generator reads `source-data/milky_way_profile.csv` into `dso/milky_way`'s band extent. **No visible change.** | **Done** (issue 1670). No schema change; the CSV reader skips `#` comment lines. |
| W23 | Milky Way layer | The band on the map, its own toggle after Deep sky, fading with the limit. | **Done.** `MilkyWayLayer`, depth −10, behind the `milky_way_enabled` experiment (§6.3); night mode only shifts it to red (§8.3); not drawn over the camera. |
| W24 | Search highlight for extents | A searched Milky Way pulses, and manual mode frames it. | **Done.** The band pulses in `SearchPinLayer` in place of the ring, held even with the layer off (§6.2). |
| W25 | Name and tap the Milky Way | Four "Milky Way" labels on the band (§6.3); tapping one opens the card. | **Done.** Replaces tapping anywhere on the band (§6.2). |

**Not yet broken down.** These get the same treatment once phase D lands: the computed terms
(twilight, Moon, daytime floor, and the Sky coloring question in §1.4), asterisms, boundaries and
"you're looking at Taurus", Auto with the light-pollution grid (needs the licence check first),
DSO outlines at true size, constellation art, the zodiacal light, and the deep-star pack with
binoculars.
