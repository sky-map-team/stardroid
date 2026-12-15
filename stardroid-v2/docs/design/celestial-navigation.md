# Detailed Design: Celestial Navigation Aids

**Status: PROPOSED** — nothing is built. Answers issue #1060 ("Navigation stars, planets,
Aries, and SHA"). Decisions are marked **CN1…**; open questions are at the end. The decisions
entry is not yet assigned.

**Release:** after time travel (2.8.0 Euclid), so 2.9.0 at the earliest. The whole feature is
behind a Remote Config flag (CN6), so it can merge to master earlier, dark.

## The ask

The issue holds three separate ideas, which this design keeps separable:

1. **A navigation view** — label only the 57 navigation stars, the four navigation planets and
   the First Point of Aries (FPA).
2. **SHA on the map** — show Sidereal Hour Angle instead of, or beside, RA.
3. **Celnav coordinates on the info card** — SHA, GHA, LHA and Dec, plus the ordinary RA, Alt
   and Az (the reporter's second comment).

The limiting-magnitude control in `sky-legibility.md` already covers the "declutter the sky"
request, so it is not repeated here.

## Decisions

- **CN1. Navigation is a mode on the Stars layer, not a new layer.** The maintainer's call. It
  is a `LayerParameter.Choice` (D87) with `all` (default), `navigation` and `navigation_only`.
  `navigation` labels the navigation stars and planets and keeps every other label as today;
  `navigation_only` suppresses all other star and planet labels. Points are never hidden by the
  mode (that is the magnitude limit's job), so the sky is never emptied. The key is persisted,
  so it is API.
- **CN2. Navigation stars are data.** `source-data/stars.csv` gains a boolean `navigation`
  column, set for the 57 stars of the *Nautical Almanac* list (numbers 1–57), and for Polaris,
  the "+1". It rides through the catalog build into a flag on the object, not a new type, so
  the star keeps its type and every existing behaviour. The catalog DB schema version moves
  with it, as for any column.
- **CN3. The four planets are a fixed set in code.** Venus, Mars, Jupiter and Saturn; they are
  not catalog rows. `SolarSystemLayer` takes the same mode and labels only those four in
  `navigation_only`. The Sun and Moon are labelled in every mode (they are the other sights).
- **CN4. The First Point of Aries is a virtual object.** One catalog object at RA 0h, Dec 0°
  (J2000, precessed to the date like any fixed point), displayed with the ♈ glyph and the name
  "First Point of Aries". It is searchable (alias "Vernal equinox"), has a short info card, and
  draws with the `navigation` modes only, so it never appears for users who don't opt in. It
  is the point where SHA is 0° by definition, and is why the mode is useful for learning.
- **CN5. Coordinates are a display setting plus an info-card section.**
  - A Settings choice **Coordinates**: `Standard` (RA/Dec, today) or `Celestial navigation`
    (SHA/Dec). It changes the map HUD only. It is a setting, not a layer, because it changes how
    numbers are written rather than what is drawn.
  - The info card gains a **Coordinates** section, collapsed by default so the card stays calm.
    It always shows Alt, Az, RA and Dec; with `Celestial navigation` on it also shows SHA, GHA
    and LHA. It updates live from the same clock as the rest of the card
    (`info-card-live-content.md`), so time travel feeds it for free.
- **CN6. One kill switch.** A new `Experiment.CELESTIAL_NAVIGATION` (`celnav_enabled`) gates the
  whole feature: the Stars-layer mode, the Aries object's drawing, the Settings row and the card
  rows. With it off, none of the UI is reachable and any saved choice is ignored (read as the
  default), so a bad rollout can be pulled without a release. The shipped default is **off**;
  it is switched on remotely for the release that announces it. fdroid answers the shipped
  default, as for every flag (D49), so it flips on there by changing the default in the release
  that ships it. The catalog column and Aries row are inert data and ship regardless.

## The maths

Everything here is a rotation by the Greenwich sidereal angle, so it belongs in
`:core:astronomy` as pure functions with golden tests, next to `meanSiderealTimeDeg`.

| Quantity | Definition | Computed as |
|---|---|---|
| SHA | angle westward from the FPA to the body | `360° − RA` (RA in degrees, of date), wrapped to 0–360° |
| GHA of Aries | angle westward from Greenwich to the FPA | Greenwich mean sidereal time, in degrees |
| GHA of body | angle westward from Greenwich to the body | `GHA♈ + SHA`, wrapped to 0–360° |
| LHA | angle westward from the observer to the body | `GHA − west longitude` = `GHA + east longitude`, wrapped to 0–360° |
| Dec | as now | |

- **Of date, not J2000.** The *Nautical Almanac* tabulates SHA and Dec for the date, so the
  card must use positions precessed to the observation time, as the app already does for the
  sky. Showing J2000 values would be wrong by about 0.3° after 20 years.
- **Mean vs apparent.** The almanac uses apparent sidereal time (with nutation). Mean sidereal
  time differs by up to about 1.2 s of time (18 arcseconds), well below what a chart-reading
  user can use, so v1 of this uses mean sidereal time and says so in the card's help text.
  Open question 2 asks whether to go further.
- **Display.** Degrees and arcminutes (`123° 45.6′`), as the almanac prints them; not decimal
  degrees. LHA and GHA are 0–360°; Dec is signed.
- **Accuracy gate.** A unit test checks SHA/Dec for a handful of navigation stars and GHA♈ for
  a fixed time against published *Nautical Almanac* values, to within the almanac's 0.1′
  rounding. This is the main correctness risk, so the numbers are the reviewer's check.

## Where it touches the code

| Area | Change |
|---|---|
| `source-data/stars.csv`, catalog build, `core/catalog` | `navigation` column and flag (CN2); Aries virtual object (CN4); alias rows |
| `core/astronomy` | `siderealHourAngle`, `greenwichHourAngle`, `localHourAngle` and tests |
| `shared/layers` `CatalogLayers.kt` | navigation mode in the star label filter, beside `labelPriority` |
| `shared/layers` `SolarSystemLayer.kt` | the four-planet label set (CN3) |
| `shared/layers` `LayerParameter` | the Stars `Choice` (CN1) |
| `shared/model` `ExperimentConfig.kt`, `RemoteConfigExperimentConfig` | `CELESTIAL_NAVIGATION` (CN6) |
| `shared/ui` map HUD, info card | Coordinates setting and card section (CN5) |
| `PRIVACY_POLICY.md` | nothing expected: no new data, host or event. Any analytics event for the mode needs the policy updated in the same change, per `AGENTS.md` |

**Translations** are not part of the build. New strings (the mode names, the Coordinates
setting and card labels, "First Point of Aries", help text) are English only and picked up by
the release's translation pass. SHA, GHA and LHA are standard abbreviations and stay as they
are; the card shows the full name in the row's help text.

## Slices

1. **S1. Data and labels.** CN2, CN3, CN4 and the Stars-layer mode (CN1), plus the flag (CN6).
   Self-contained and the core of the request; touches the catalog, so it is the one that
   needs the DB regeneration.
2. **S2. Maths.** The three functions with the almanac tests. Independent of S1.
3. **S3. Display.** The HUD setting and the info-card section (CN5). Needs S2.

S1 and S2 can be built in parallel. All three merge dark behind the flag.

## Open questions

1. **Which star is number 58?** The issue says "57+1". The almanac's 57 are numbered; the extra
   is Polaris, which is not numbered but is listed. Confirm that Polaris is the one wanted.
2. **Apparent sidereal time.** Is mean sidereal time good enough (CN: the maths)? It is for
   chart learning. For a real sight-reduction aid the nutation term would be added; it is
   small, but it needs a nutation series in `:core:astronomy`.
3. **Aries without the mode.** Should the FPA be drawn at all when the flag is on but the mode
   is `all`? As written, no.
4. **Landscape and the HUD.** The HUD has a fixed width budget (`map-hud.md`). SHA/Dec strings
   are the same length as RA/Dec, so no change is expected, to be confirmed on a device.
