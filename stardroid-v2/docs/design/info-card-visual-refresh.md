# Info card visual refresh

**Status: PROPOSED.** The look is agreed in mockups and still needs a device check (§8). Build it
in the order in §7.

Mockups: [`mockups/info-card-refresh.html`](mockups/info-card-refresh.html) (open it in a
browser from this folder; it loads the real card images from `app/src/main/assets`). That file
shows the exact sizes and colours. This doc says what to build and where, and wins where the
two disagree.

This changes only how the card looks. What the card says, and where the data comes from, is
[info-card-live-content.md](info-card-live-content.md) (D141); keep its `CardLive` model as it is.

## 1. The problem

The card is `ObjectInfoCard`/`ObjectInfoBody` in
`shared/ui/src/commonMain/kotlin/com/google/android/stardroid/ui/objectinfo/ObjectInfoUi.kt`,
shared by Android and iOS. On a device the Moon card reads as a wall of text:

- The description and the fun fact are two full-size paragraphs in a row. The fun fact differs
  only by 74% opacity.
- `DataRow` puts each value straight after its label, so no column lines up. Some live facts
  ("Waning Crescent", "7% illuminated", "Day 28") have no label at all. Fixed facts (distance,
  mass) and tonight's facts (rise, set) are mixed together.
- "Upcoming" is a `titleSmall` heading with no edge around the section. Its dates are
  right-aligned and ragged. The eclipse is one long sentence
  (`object_info_eclipse_greatest`, "%1$s — peaks %2$s at %3$s"), so it wraps and breaks the list.
- The widget promo uses `surfaceVariant`, which is the same colour as the dialog
  (`surfaceContainerHigh`), so it looks like loose text.
- Cards without a photo (meteor showers, the ~5,900 stars with no written card) begin with bare
  text.

## 2. Card kinds the design must cover

| Kind (`ObjectInfo.type`) | Count | Photo | Tonight | Details | Upcoming |
|---|---|---|---|---|---|
| `star` (with a written card) | 78 | most | rise/set, magnitude | distance, size, mass, spectral class | — |
| `star` (no written card) | ~5,900 | none | rise/set, magnitude | — | — |
| `galaxy.*`, `nebula.*`, `cluster.*` … | 138 | most | rise/set (not the Milky Way, a band), magnitude | distance, size, mass | — |
| `constellation` | 89 | **IAU chart** (white diagram) | rise/set | size | — |
| `planet`, `dwarf_planet`, the Sun | 11 | yes | rise/set, live magnitude | yes | well placed; solar eclipse (Sun) |
| `moon` (the Moon and planets' moons) | 16 | yes | Moon: phase, age, illumination | yes | Moon: new/full Moon, lunar eclipse |
| `meteor_shower` | 13 | none | radiant rise/set | — | peak |
| `satellite`, probes | 5 | yes | — (no rise/set) | yes | passes, or "no passes"/"data too old" |

**Every section hides when it has nothing to show.** A star with no written card must still
look finished: header, other names, Tonight. The mockup's Almach card is that case.

## 3. Decisions

- **V1. Section order.** Header → other names → description → fun fact (with the chart image,
  if any, before the description) → **Tonight** → **Details** → **Upcoming** → promo row
  (Moon/Sun widget) → **See also** → buttons.
- **V2. Two header styles, chosen by one function.** `PHOTO` when the object has an image and
  the image is not a chart; `BAND` otherwise. A chart is an `imageRef` starting with
  `constellations/`. A chart is then shown inset as the first body element, using the
  existing `CelestialImage` unchanged. Why: the IAU charts are white diagrams, and a title
  over them cannot be made legible.
- **V3. Title over the photo.** The photo fills the top of the card edge to edge. A vertical
  gradient fades it into the card colour, and the kind label and title sit on the faded part,
  with a soft text shadow. The card shows no image credit, on the photo or under an inset
  chart; the expanded photo viewer carries it. While the photo decodes, the header keeps its
  height and shows the card colour, so the card doesn't jump when the photo arrives.
- **V4. Kind label and icon on every card.** The label is the object's type name, already
  translated in `source-data/types.json` ("Spiral galaxy", "Meteor shower"). The icon is one
  of the app's own layer icons (§6.3). The label is hidden when it equals the title ignoring
  case, so the Moon card shows no "MOON" above "Moon".
- **V5. Band header for cards without a photo.** A strip in `surfaceContainer` with the kind
  label and title at the bottom left, no text shadow, and an `outlineVariant` hairline under
  it. It is not a tap target. It has art only when the art is specific to the object, and is
  then at least 150 dp tall:
  - a star: a glow in its B−V colour on the right;
  - a constellation: its own IAU stick figure on the right, oriented as seen looking up (north
    up, east left), in `secondary` at 60% alpha. The view model passes it on `CardLive.figure`.

  Everything else, including a constellation with no figure, gets the compact band: kind label
  and title only. The device check rejected a large generic kind icon.
- **V6. Fun fact in a tinted box** (`secondaryContainer`) with a lightbulb icon, not a second
  paragraph. Drop the "Fun fact: " prefix.
- **V7. Facts as aligned two-column tables** under small uppercase section headings, **Tonight**
  and **Details**, with a hairline under each row.
- **V8. Magnitude always goes under Tonight**, including catalog magnitudes of stars and deep-sky
  objects. It answers "can I see it?", and the "too faint" line already lives there.
- **V9. Upcoming is a bordered panel of calendar-badge rows.** Each event is a date badge
  (month abbreviation over the day number), a title and one or two grey lines. Satellite
  passes use the same rows instead of the four-column table, which is too cramped at phone
  width. A second pass on the same day leaves its badge blank, so passes group by day. Today's
  badge is filled gold. Event rows say "today", "tomorrow" or "in 75 days", which makes a year
  unnecessary.
- **V10. Meteor shower rise/set rows say "Radiant rises" / "Radiant sets"**, because they are
  the radiant's times.
- **V11. Moon phase panel.** At the top of the Moon's Tonight section: a drawn phase disc, the
  phase name, "Day 28" and a thin illumination bar over "7% illuminated".
- **V12. Compact widget promo box.** An icon beside the title and subtitle, with an outlined
  "Add widget" button below them, right-aligned, in a `surfaceContainerHighest` box. The text
  wraps and is never cut off. Not one row: in the dialog that left the text about 80 dp wide on
  a Pixel 5. `WidgetPromoRow` is in the `app` module.
- **V13. Buttons.** "Find in sky" becomes a filled `Button`; "Close" stays a `TextButton`.
- **V14. Bookmark** (search.md, decision 9; added with the search rework). A bookmark button at
  the right end of the title row, on photo and band headers alike, saves the object to search's
  **Saved** list or removes it; it is the only place to do either. It is outlined in `onSurface`
  when the object isn't saved and filled in `primary` when it is, with no snackbar: the fill is
  the feedback. It sits on the photo's faded foot, so it needs no scrim. A constellation's
  figure steps left of it (end padding 56 dp, not 20), because the figure reaches down past the
  title row's top. The warm welcome's sample card has none. A bookmark rather than a star or a
  heart: search.md, decision 9, says why.

## 4. Anatomy

```
┌──────────────────────────────────────┐  Surface, 28 dp corners, surfaceContainerHigh
│ [photo, full width, 220 dp]          │  PHOTO header, or a BAND (V5)
│ ░░░░░░░ fade to card colour ░░░░░░░░ │
│ ◌ PLANET                             │  kind row: 14 dp icon + label
│ Jupiter                           🔖 │  title, headlineMedium; bookmark (V14)
├──────────────────────────────────────┤  ── everything below: 20 dp side padding, 20 dp gaps
│ Io · Europa …   (other names, grey)  │
│ Description, bodyLarge               │
│ ┌ 💡 fun fact, secondaryContainer ─┐ │
│ TONIGHT                              │  section heading, secondary colour
│ Rises        7:52 PM                 │  label column 128 dp, value fills the rest
│ Sets         10:41 AM                │
│ Magnitude    −2.6                    │
│ DETAILS                              │
│ Distance     778 million km (avg)    │
│ ┌ UPCOMING ────────────────────────┐ │  panel: surfaceContainer, outlineVariant border
│ │ [DEC] Well placed from 10:30 PM   │ │  badge 44×48 dp
│ │ [ 7 ] E · 38°                     │ │
│ └──────────────────────────────────┘ │
│ SEE ALSO  (chips, as today)          │
│                     Close [Find in sky]
└──────────────────────────────────────┘
```

## 5. Colours and type

**No `Color(0xFF…)` literals in `ui/`.** Use the theme roles, so night mode follows from the
theme. The mockup's day hexes map as follows.

| Element | Role | Day hex in the mockup |
|---|---|---|
| Card | `surfaceContainerHigh` | `#1B2340` |
| Upcoming panel, band header | `surfaceContainer` | `#141C36` |
| Hairlines, panel border, badge border | `outlineVariant` | `#2A3355` |
| Chip and "Add widget" button border | `outline` | `#5A6486` |
| Body text | `onSurface` | `#E0E1DD` |
| Labels, grey lines | `onSurfaceVariant` | `#A9B4D0` |
| Section headings, badge month, band figure (60% alpha) | `secondary` | `#7EC8E3` |
| Fun fact box / text and icon | `secondaryContainer` / `onSecondaryContainer` | `#1E3A4C` / `#9ED4EC` |
| Kind label | `onSecondaryContainer` | `#CFE6F2` |
| Today's badge / its text | `primaryContainer` / `onPrimaryContainer` | `#5A4200` / `#FFDF9C` |
| "Add widget" button label | `primary` | `#FFC107` |
| Widget promo box | `surfaceContainerHighest` | `#232C4C` |
| Header fade | transparent → `surfaceContainerHigh` | |
| Solar eclipse safety line | `error` | |

**Night mode.** `NightColors` in `ui/theme/Theme.kt` sets the `surfaceContainer*` ramp and
`outlineVariant` in dark reds. It does not yet set `error`, so the solar eclipse safety line
would use Material's default colour at night. Other rules for night:
- photos keep their `NightPhotoTint`;
- the star glow uses `onSurface` instead of its B−V colour;
- the band icon uses `secondary` as in day mode.

Type: title `headlineMedium`, description `bodyLarge`, fun fact and table rows `bodyMedium`,
section headings and the kind label `labelSmall` in medium weight with 1.2 sp letter spacing.
Uppercase headings with `toUpperCase(LocaleList.current)`, never bare `uppercase()`; Turkish
needs the locale. Badge month `labelSmall`, badge day `titleMedium`. Grey lines `bodySmall`.

Sizes:
- Photo header 220 dp tall. Use 140 dp when the window is under 480 dp tall (landscape phones,
  via `LocalWindowInfo.current.containerSize` as `MapChrome.kt` does).
- Band with art 150 dp. The constellation figure fits a 112 dp box; the star glow is an 84 dp radial gradient.
- Both header heights are minimums, so a title that wraps to three lines at a large font scale
  grows the header instead of being clipped.
- Badge 44×48 dp with 10 dp corners. Panel corners 16 dp, fun fact box corners 12 dp.
- Table rows have 9 dp vertical padding. The label column is a fixed 128 dp, and long labels
  wrap; that keeps the columns aligned without measuring.

## 6. Code changes

### 6.1 Data: the type's display name

`ObjectInfo` (`core/catalog/.../CatalogRepository.kt`) has `type: TypeCode` but no display
name. The generator already writes localized names into the `type_name` table
(`TypeNameEntity`: `code`, `locale`, `name`), but nothing reads them.
1. Add a DAO query that returns `TypeNameEntity` rows for one code and a locale chain, shaped
   like `infoCardsFor`.
2. Add `typeName: String? = null` to `ObjectInfo`, filled in `RoomCatalogRepository` (next to
   `card = dao.infoCardsFor(...)`) with `pickByChain(locale)`.
3. If the exact code has no name in the chain, walk up `TypeCode` parents ("galaxy.spiral" →
   "galaxy") using `object_type.parent_code`.
4. Update `FakeCatalogRepository` (`shared/testing`), and add a `data` commonTest next to the
   existing catalog tests.

### 6.2 Pure helpers (`shared/ui` commonMain, tested in commonTest)

- `enum class CardHeaderStyle { PHOTO, BAND }` and `fun headerStyle(info: ObjectInfo)` per V2.
  Also `fun isChart(imageRef: String) = imageRef.startsWith("constellations/")`.
- `fun kindIcon(type: TypeCode): DrawableResource` per §6.3.
- `fun showKindLabel(info): Boolean`: `typeName != null && !typeName.equals(name, ignoreCase = true)`.
- `fun relativeDay(today: LocalDate, date: LocalDate): RelativeDay` (`Today`, `Tomorrow`,
  `InDays(n)`), using calendar days in the device time zone. `TonightViewModel` already does
  `today.daysUntil(...)`, so follow it.
- `fun showBadge(index: Int, dates: List<LocalDate>): Boolean`: false when the previous pass
  is on the same day.

### 6.3 Kind → icon

Reuse the layer icons in `shared/ui/src/commonMain/res/drawable/`:

| `TypeCode.isA(...)` | Icon |
|---|---|
| `star` | `ic_layer_stars` (the band shows a star glow instead, V5) |
| `planet`, `dwarf_planet`, `moon` | `ic_layer_solar_system` |
| `galaxy`, `nebula`, `cluster`, `star_cloud`, `black_hole` | `ic_layer_deep_sky` |
| `constellation`, `asterism` | `ic_layer_constellations` |
| `meteor_shower` | `ic_layer_meteor_showers` |
| `satellite` | `ic_layer_satellites` |
| anything else (`other`, probes) | `ic_layer_solar_system` |

Star glow colour: use `StellarRamps.colorForIndex(colorIndex)` from `render/api`, the map's
B−V ramp, so the card and the map agree. `shared/ui` already depends on `:render:api`. Use
white when `colorIndex` is null.

### 6.4 Date formatters (expect/actual in `ui/common/DateTimeFormat*.kt`)

Add these beside `rememberDateFormatter`:
- `rememberBadgeDateFormatter(): (Instant) -> Pair<String, String>` returns the month
  abbreviation and the day number. On Android use
  `DateFormat.getBestDateTimePattern(locale, "MMM")` and `"d"`. On iOS use
  `setLocalizedDateFormatFromTemplate("MMM")` and `"d"`. Do not uppercase it.
- `rememberWeekdayFormatter()` ("Mon") with skeleton `"EEE"`.
- `rememberWeekdayTimeFormatter()` ("Wed 1:52 AM"). On Android use skeleton `"EEE"` plus `"Hm"`
  or `"hm"`, following `rememberIs24HourClock()`. On iOS use template `"EEEjmm"`.

### 6.5 The dialog shell and header

1. `AlertDialog` pads its content, so a photo cannot reach the card's edges. Replace it in
   `ObjectInfoCard` with `BasicAlertDialog` holding a `Surface`
   (`shape = MaterialTheme.shapes.extraLarge`, `color = surfaceContainerHigh`). Inside goes a
   `Column`:
   - the scrolling body, `Modifier.weight(1f, fill = false).verticalScroll(...)`;
   - the button row, pinned below the body with 24 dp padding as `AlertDialog` had.
   **Keep `ObjectInfoCard`'s signature unchanged.** Android (`MapScreen`, `SkyMapNavHost`) and
   iOS (`SkyMapScreen`) call it.
2. The title moves into `ObjectInfoBody` as a new `ObjectInfoHeader(info, nightMode, onImageTap)`.
   The header is full-bleed; everything after it gets 20 dp horizontal padding inside
   `ObjectInfoBody`, so callers must not pad the body.
3. `WelcomeScreen.SampleInfoCard` currently draws its own title `Text` and pads the body by
   16 dp. Remove both. Leave the sample's `typeName` null: it has no catalog row to read a
   translated type name from, so its kind row is simply hidden. Give its `Card`
   `surfaceContainerHigh`, the real card's colour: the header fades into that, and the `Card`
   default (`surfaceContainerHighest`) leaves a seam at the foot of the photo.
4. Tapping the photo header still opens `ImageExpandOverlay`.
5. **Scroll cue.** While more content is below, the foot of the scrolling area fades into the
   card colour and an `outlineVariant` divider shows above the buttons. Both change by alpha
   only, so nothing moves, and the fade takes no touches. The fade is 72 dp, at most a third of the
   scrolling area.

### 6.6 Sections

- Other names: one `bodySmall` line in `onSurfaceVariant`, names joined with " · ". Drop the
  "Also known as" label.
- **Tonight:**
  - the Moon phase panel (V11);
  - then the rows: rise/set (or the radiant rows, V10), magnitude (live if there is one, else
    the catalog magnitude);
  - the full-width lines (too faint, always above or below the horizon) take one row spanning
    both columns, in `onSurfaceVariant`.
- **Details:** distance, size, mass, spectral class. These are the catalog strings, unchanged.
- **Upcoming:** a panel containing badge rows (§6.7), or a single grey line for "no good
  passes" and "orbit data too old".

### 6.7 Upcoming rows

| Event | Badge | Title | Grey line(s) |
|---|---|---|---|
| `MoonPhaseTonight` | date | phase name | weekday+time · relative day |
| `LunarEclipseUpcoming` | greatest eclipse date | eclipse type (`tonight_lunar_eclipse_*`) | "Peaks" weekday+time · relative day; then totality if any |
| `SolarEclipseUpcoming` | date | type (`tonight_solar_eclipse_*`) | "Deepest" weekday+time · relative day; then covered %/totality/ring of fire; then the safety line in `error` |
| `ShowerPeak` | peak date | "Peak" | weekday · moon note (`tonight_dark_skies` / `tonight_trailing_moon`) · relative day |
| `WellPlacedPlanet` | today (gold) | `upcoming_well_placed` | `tonight_trailing_direction` |
| `SatellitePassTonight` | pass date, blank if same day as previous; gold if today | start time | "From WSW · up to 64° · mag −3.4"; then `satellite_pass_shadow` in `onSecondaryContainer` |

Join the parts of a grey line with " · " in code. The app's existing strings already use that
separator.

### 6.8 Strings (`shared/ui/src/commonMain/res/values/strings.xml`)

New strings, in US English, each with a `translation_description`. The project uses no
`<plurals>` (compare `tonight_shower_days`), so follow it.

| Name | English |
|---|---|
| `object_info_tonight` | Tonight |
| `object_info_details` | Details |
| `object_info_radiant_rises` | Radiant rises: |
| `object_info_radiant_sets` | Radiant sets: |
| `object_info_today` | today |
| `object_info_tomorrow` | tomorrow |
| `object_info_in_days` | in %1$d days |
| `object_info_peaks_at` | Peaks %1$s |
| `object_info_deepest_at` | Deepest %1$s |
| `upcoming_shower_peak_title` | Peak |
| `satellite_pass_summary` | From %1$s · up to %2$d° · mag %3$s |
| `object_info_fun_fact_label` | Fun fact (the lightbulb's content description) |

The existing data labels end in a colon ("Distance:"). Strip a trailing ":" or "：" when
showing them in the table, rather than duplicating 10 strings across 28 locales. The radiant
labels above follow the same colon convention.

Delete what is no longer used:
- `object_info_also_known_as`
- `object_info_fun_fact`
- `object_info_eclipse_greatest`
- `object_info_solar_eclipse_greatest`
- the four `satellite_pass_col_*` strings
- `upcoming_shower_peak` (only the card uses it today; grep again before deleting)

Translations are done in the release pass. Do not run `tm translate` in these PRs.

## 7. Build order

Make three PRs. Each one runs `./gradlew check` and is tried on a device in day and night mode.

1. **Data and helpers.** §6.1, §6.2, §6.4, plus their tests. No visible change.
2. **Shell, header and sections.** §6.5 and §6.6, the night-colour check in §5, V12 and V13.
   - Build the band art (V5).
   - Put screenshots of the §8 cases in the PR description.
   - Upcoming may keep its current rendering in this PR.
3. **Upcoming.** §6.7 and the strings in §6.8. Delete the dead strings and the old
   `PassTableRow`.

In practice the work went out as seven stacked PRs: 1/7 kind label, 2/7 night colours and the
widget promo row (V12), 3/7 shell and header (§6.5, V13), 4/7 the band
art, 5/7 sections (§6.6), 6/7 Upcoming (§6.7) and 7/7 satellite passes and
the cleanup (§6.8). The full-screen photo viewer was a separate PR.

## 8. Device check (maintainer)

Decided: band art is the star glow and the constellation figure only (V5), and constellation
charts stay inset (V2).

Check:
- The ISS: a bright photo all the way down. Is the title still legible?
- The Sun with an eclipse coming, in night mode.
- A long title wrapping to two lines (Large Magellanic Cloud).
- German, where labels are long and wrap in the 128 dp column.
- A landscape phone (140 dp header).
- iOS: the same card from the map and from the gallery.
- The warm welcome's sample card.
