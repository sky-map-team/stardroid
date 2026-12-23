# Detailed Design: Tonight Sheet Redesign

**Status: APPROVED design, built (W1–W9).** Decision: **D151**. Issue: #1469. Builds on the Tonight
sheet as it is today ([tonight-sheet.md](tonight-sheet.md), D149).

Companion files:

- [tonight-pick-pool.md](tonight-pick-pool.md): the objects that can be tonight's pick, with
  their equipment, interest and drafted observing notes.
- [mockups/tonight-sheet-redesign.html](mockups/tonight-sheet-redesign.html): three phone
  screens. Open it in a browser from a checkout (it loads two images from `app/src/main/assets`).

## 0. For implementers: read this first

This doc is written so that each work item in §11 can be built from it alone. Before starting
one:

1. Read the repository's `AGENTS.md` and `stardroid-v2/AGENTS.md`. They set the rules that every
   item here follows: a feature branch in a free worktree, the GPLv3 header on every new `.kt`
   file, the 100-column limit, `./gradlew check` passing before any commit (run from
   `stardroid-v2/`), and the privacy-policy rule for analytics.
2. Read §1–§3 and §10 of this doc, then the sections your item names.
3. **Strings:** new user-visible text goes in `shared/ui/src/commonMain/res/values/strings.xml`,
   in US English, each with a `translation_description` attribute saying where it appears and
   what each `%N$s`/`%N$d` placeholder is. Escape apostrophes as `\'`. Do **not** add the string
   to any other locale and do **not** run `tm translate`: translations happen in the release
   pass. Composables read strings as `stringResource(Res.string.<name>)`, or
   `formattedStringResource(Res.string.<name>, args...)` for placeholders (both already used in
   `TonightSheet.kt`).
4. **Tests:** `:shared:ui` has no Compose UI test harness. Put every decision (what to show, where
   a bar starts, which object is picked) in a plain function or a view-model field, and test that
   in `commonTest` with `kotlin.test` plus `:core:testing`'s `assertThat`. Keep composables thin.
   `shared/viewmodels/src/commonTest/kotlin/com/google/android/stardroid/ui/tonight/TonightViewModelTest.kt`
   shows how the view model is tested with fakes.
5. **Both apps:** the sheet is shared Compose code, but each app builds the view model and wires
   its callbacks (§10). A change that adds a constructor parameter or a callback must be wired on
   Android **and** iOS in the same PR.
6. **Don't touch the widget or the digest.** Everything here is for the sheet only (D151a). Leave
   `tonightSky`'s existing behaviour and the `TonightSky` fields the widget reads as they are; add
   new functions next to them instead.
7. Each item ends with acceptance criteria. Say in the PR description how each was met.

## 1. Why

The sheet shipped in Android 2.4.0 (from 2026-12-03) and iOS 2.1.3. On 2026-12-05 and 06, about
**3.4% of Android 2.4.0 daily users opened it from the map menu** (472 of 13,918, then 698 of
20,426), and about 5% on iOS 2.1.3 (21–24 users of about 435). Over its first days more Android
users opened it than the gallery (1,455 against 973), though fewer than time travel (3,813).
These count **menu opens only**: opens from the widget, the digest and notifications are not
logged (fixed by §9).

What it lacks:

- **Nothing to act on.** A row opens the info card. Outdoors, people want the map pointed at the
  object.
- **Nothing on a quiet night** but "Quiet sky tonight" and the next countdown.
- **No sense of when.** The sunset line is plain text with no icon; there is no sunrise, no
  Moon, and no way to see when each highlight is up.
- **Nothing to look forward to.** What's next only appears on a quiet night.

## 2. Scope

In the Tonight sheet only (D151a). How the sheet opens does not change (D149 §3).

1. A header with icons: sunset, the dark-sky span, sunrise (§4).
2. A **Find** button on each highlight (§4.4).
3. A **night timeline** from sunset to sunrise, under the header (§5, D151d).
4. **Tonight's pick**: one object, with its picture, that the user can really go and find tonight
   (§6). The section is called "Tonight's pick".
5. **Coming up**: the next three events (§7).
6. Analytics for opens from every entry point and for what people tap (§9).

Not in scope: weather, an observing log, the widget, the digest (§8).

## 3. The sheet, top to bottom

| # | Section | Shown when | Spec |
|---|---|---|---|
| 1 | Title "Tonight", with the date beneath it (and the share button at the end) | always | §4.1 |
| 2 | Header: sunset, dark sky, sunrise, with icons | a location is known | §4 |
| 3 | Night timeline | a location is known and the Sun sets | §5 |
| 4 | "From the Sky Map team" and its notices | a notice is active (its Search is now Find, D151q) | D149 §5, §4.4 |
| 5 | Highlights, each with Find | any highlight | §4.4 |
| 5′ | "Quiet sky tonight" and "No planets or events stand out." | no highlights | §4.5 |
| 6 | "Tonight's pick" heading and card | a pick qualifies | §6 |
| 6′ | "Set your location to see tonight's pick" | no location | §6.6 |
| 7 | "Coming up" heading and up to three rows | any event ahead | §7 |
| 8 | Add-widget row for the Tonight widget (D151o) | Android only | §7 |

The sheet scrolls as now (`verticalScroll` in `TonightContent`). On a typical phone, sections 1–5
and the pick's image are visible when the sheet opens; the pick's text is below the fold. The
mockup's screen 1 shows that, screen 2 the sheet scrolled down, and screen 3 a quiet full-Moon
night. The highlight wording in the mockup is illustrative: the rows keep today's wording from
`NotificationText`, unchanged.

Colours come only from `MaterialTheme.colorScheme`, so the night-mode scheme turns everything
red. That includes the highlight dots and the timeline's bars: `primary`, `secondary` and `outline`
are the same colours as the widgets' gold, blue and grey dots by day.

## 4. Header, highlights and the quiet state

The header, timeline, highlights and "Coming up" show as soon as the sheet opens, as D149 has
them; only the pick may still be loading (D151m, §6.6).

### 4.1 Title row

"Tonight" (existing `tonight_sheet_title`, `titleLarge`) with today's date beneath it as a
subtitle, in the device's short format (for example "Mon 7 Dec"), `titleSmall`,
`onSurfaceVariant`. When the share action is on (share-object-card.md section 9a), a 48 dp
filled-tonal circular icon button ends the row, centred on the title block: icon only, with
`tonight_share_button` as its content description, disabled while the pick loads. The title block
takes the remaining width, so a large font wraps the date instead of pushing the button away, and
the row mirrors under RTL. Format
it the way the widget formats `tonight_widget_header`'s date: the formatter goes in
`TonightWords` beside `formatTime`, as `formatDate: (LocalDate) -> String`.

### 4.2 The night window (engine)

Add a pure function in `:core:events`, new file `NightWindow.kt`:

```kotlin
enum class NightKind { NORMAL, NO_FULL_DARKNESS, MIDNIGHT_SUN, POLAR_NIGHT }

data class NightWindow(
    val kind: NightKind,
    /** Start and end of the span the timeline draws. */
    val start: Instant,
    val end: Instant,
    val sunset: Instant?,
    /** Sun 12° below the horizon (nautical), evening and morning. Null when it never gets there. */
    val darkStart: Instant?,
    val darkEnd: Instant?,
    /** Sun 18° below (astronomical). Null when it never gets there. */
    val astroStart: Instant?,
    val astroEnd: Instant?,
    val sunrise: Instant?,
)

fun nightWindow(
    now: Instant,
    location: LatLong,
    ephemeris: Ephemeris = KeplerianEphemeris,
): NightWindow
```

Algorithm (sample and bisect, which copes with polar latitudes better than the rise/set solver):

1. Sun altitude `a(t) = altitudeDeg(ephemeris.topocentricPosition(SUN, t, location), t, location)`
   (`altitudeDeg` is in `core/astronomy/.../RiseSet.kt`). "Set" means
   `a < horizonAltitudeDeg(SUN)` (−0.83°), the same horizon the rise/set code uses for the Sun.
2. Sample `a` every 5 minutes over `[now − 30 h, now + 30 h]`, on a grid fixed to the epoch (a
   multiple of 5 minutes since 1970), so two opens a minute apart refine the same crossings and
   give the same times. (30 h back, not less: at 65°N in December a night lasts over 20 h, and
   opened near its end it must still be found whole.)
3. The night is the run of "set" samples that contains `now`; if `now` is in daylight, the first
   such run that starts after `now`. Refine its two ends to within 30 s by bisection on `a`.
   That gives `sunset` and `sunrise`, and `start = sunset`, `end = sunrise`.
4. Inside the night, the first run below −12° and the first below −18° give
   `darkStart`/`darkEnd` and `astroStart`/`astroEnd`, refined the same way. No sample below −12°:
   `NO_FULL_DARKNESS`, both null. Being sample-based, a dip below −12° shorter than 5 minutes
   (near the latitude where the Sun only just reaches it) can be missed and read as
   `NO_FULL_DARKNESS`.
5. No night containing `now` and none starting within 24 h of it: `MIDNIGHT_SUN`; `start`/`end`
   are `now`/`now + 24 h` and everything else is null. The night containing `now` reaches either
   end of the sampled span (so it has no sunset or sunrise to refine, including every sample
   "set"): `POLAR_NIGHT`; `sunset`/`sunrise` are null, `start`/`end` run from the local solar noon
   before `now` to the next one (the nearest local maxima of `a`, not the highest sample over a
   day: around polar night the noon height changes from day to day, so a day's edge can beat its
   noon), and the twilight fields come from the runs as above. A twilight run that reaches
   `start` or `end` is clamped to it.
6. A coming night (it starts after `now`) that runs off the end of the span is the Sun's last
   setting before polar night: the Sun was up today. It keeps its `sunset`, has `sunrise = null`
   and `end` = the last sample, and its kind follows the twilight rules in step 4. The header then
   shows sunset and dark sky with no sunrise.

Add `ASTRONOMICAL_TWILIGHT_SUN_ALT_DEG = -18.0` to `core/astronomy/.../RiseSet.kt` beside the
civil and nautical constants, and use the existing constants for −12°.

Opened at 23:00 this gives the night already under way; opened at 02:00, the same night; opened at
10:00, the coming one. That is what the sheet wants. **Don't** use `TonightSky.sunset` for the
sheet: it is the *next* sunset, which after dark is tomorrow's, and the widget relies on that.

### 4.3 Header row

One row, three items spread across the width (`Arrangement.SpaceBetween`), each a 22 dp icon and a
two-line label (time in `titleSmall`, caption in `labelSmall`, `onSurfaceVariant`):

| Item | Icon (§4.6) | Icon colour | Time | Caption string |
|---|---|---|---|---|
| Sunset | `SunsetIcon` | `colorScheme.primary` | `sunset` | `tonight_header_sunset` = "Sunset" |
| Dark sky | `DarkSkyIcon` | `colorScheme.secondary` | `tonight_dark_span` = "%1$s – %2$s" with `darkStart`, `darkEnd` | `tonight_header_dark` = "Dark sky" |
| Sunrise | `SunriseIcon` | `colorScheme.primary` | `sunrise` | `tonight_header_sunrise` = "Sunrise" |

By `NightKind`:

- `NORMAL`: all three.
- `NO_FULL_DARKNESS`: sunset and sunrise only, and under the row, `tonight_no_darkness` = "No
  full darkness tonight" (`bodySmall`, `onSurfaceVariant`).
- `MIDNIGHT_SUN`: no row; one line, `tonight_midnight_sun` = "The Sun doesn\'t set tonight".
- `POLAR_NIGHT`: the dark-sky item only, and `tonight_polar_night` = "The Sun doesn\'t rise
  today". When the Sun stays below −12° from noon to noon (above about 78.5°N at midwinter) there
  is no span worth a time, so the dark-sky item is dropped and only the line shows.
- No location: no header (as today).

This replaces the `SunTimes` composable and its use of `tonight_widget_sun_times` and
`tonight_widget_sunset_only` in the sheet. The widget keeps using those strings.

Which items show is decided in the view model, not the composable: `TonightState` carries
`window: NightWindow?` and `header: TonightHeader?`, the latter built by
`tonightHeader(window, formatTime)` (`shared/viewmodels/.../ui/tonight/TonightHeader.kt`) with
its times already formatted, plus `date: String?` for the title row. `TonightState.sunset` and
`darkness` are gone: only `SunTimes` read them.

### 4.4 Highlights and Find

Rows keep today's look and wording (dot, `TonightRow.text`, `TonightRow.trailing`, tap opens the
card). Each gains a trailing **Find** button:

- An `OutlinedButton` at least 44 dp tall, the `FindIcon` (16 dp) and `tonight_find` = "Find",
  in `colorScheme.primary`. It is one composable, `FindButton`, which the pick and a notice use
  too (D151q).
- Tapping it closes the sheet and calls a new `TonightSheet` parameter
  `onFind: (objectId: String) -> Unit` with the row's `targetId`. Tapping the rest of the row
  still opens the card.
- **Back returns to the sheet (W9, D151p).** The sheet's Find, the pick's Find, image or "More
  about it", and a Coming up row close the sheet with `TonightViewModel.leave(TonightExit.FIND
  or CARD, objectId)`, which remembers the trip, keyed to the object. `MapScreen` reports, by
  object id, each card shown and each card gone (however it went: Back, Close, a tap outside or
  a dismiss from code), and each search started and ended, with whether Back ended it. The
  sheet comes back when the card it opened closes (after any see-also chips in that card, which
  move the key along) or when its Find is ended by Back. A different card shown before the
  sheet's own, or a search for any other object, ends the trip without a return; so does a
  Find ending any other way (the cancel button, since the user is done with the arrow and wants
  the sky, not the sheet, or a clear from code). `open` and `close` clear the trip too, so a
  second Back closes the reopened sheet as normal. A card opened during a Find (the search bar's
  info button, a sky tap) doesn't end it: closing that card doesn't bring the sheet back, and
  Back from the Find still does. The trip is keyed by id alone, so the same object's card or
  search from elsewhere would count as the sheet's, but only if the sheet's own went unreported.
  The reopened sheet isn't logged as an open; it rebuilds, the pick from the
  cache, and keeps the old pick in place of the placeholder until the new one is in, so the pick
  doesn't flash while everything else is fresh. Both apps wire the `MapScreen` callbacks to the
  view model, so iOS gets the same: the info card and the search there are the same shared
  composables over the map, and the sheet a `ModalBottomSheet` over them, so returning needs
  nothing iOS-specific (Back is the edge swipe).

A notice with a search query (D149 §5) gets the same button, left-aligned under its text,
replacing its old Search text button. A notice carries a free-text query, not an id, so
`SearchViewModel.resolveObjectId` resolves it the way a submit would choose: an exact name, else
a sole hit (coordinates and no or several inexact hits resolve to nothing). One object: it acts
as a row's Find (logs `TONIGHT_ACTION_FIND` with the id, `leave(FIND, id)`, then `onFind(id)`), so
Back returns to the sheet. Anything else runs the search as before and sets no return trip
(`TonightViewModel.findForNotice`).

### 4.5 Quiet state

When there are no highlights: `tonight_quiet` ("Quiet sky tonight", existing, `bodyLarge`) and
under it `tonight_quiet_detail` = "No planets or events stand out." (`bodyMedium`,
`onSurfaceVariant`). Drop the sheet's "Next: … in N days" line (`Quiet` composable,
`tonight_quiet_next`): Coming up does that job now. The widget keeps that string.
`TonightState.next` and `daysToNext` can go once nothing in the sheet reads them.

### 4.6 Icons

`material-icons-core` (the only icon set the project includes) has no sunset, sunrise or
binoculars icons, and the extended set is too big to add for a few. Write them as `ImageVector`s
in a new file `shared/ui/src/commonMain/kotlin/com/google/android/stardroid/ui/tonight/TonightIcons.kt`
with `ImageVector.Builder` and `PathParser` (or `addPathNodes`). They are Kotlin code, so they
need no `ASSET-LICENSES.txt` entry. All: 24×24 viewport, stroked with `SolidColor(Color.Black)`
(tinted by `Icon(tint = ...)`), stroke width 1.8, round caps and joins, no fill unless stated.

| Name | Path data |
|---|---|
| `SunsetIcon` | `M3 19h18` · `M7 19a5 5 0 0 1 10 0` · `M12 4v7` · `M9.5 8.5 12 11l2.5-2.5` |
| `SunriseIcon` | `M3 19h18` · `M7 19a5 5 0 0 1 10 0` · `M12 11V4` · `M9.5 6.5 12 4l2.5 2.5` |
| `DarkSkyIcon` | `M19 14.5A7.5 7.5 0 0 1 9.5 5a7.5 7.5 0 1 0 9.5 9.5z` · `M18 3v4M16 5h4` |
| `FindIcon` (stroke 2) | circle at 12,12 r 6 (`M6 12a6 6 0 1 0 12 0a6 6 0 1 0 -12 0`) · `M12 2v4M12 18v4M2 12h4M18 12h4` |
| `NakedEyeIcon` (stroke 2) | `M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6S2 12 2 12z` · circle at 12,12 r 2.5 |
| `BinocularsIcon` (stroke 2) | circles at 6.5,15 and 17.5,15 r 4 · `M10.5 15h3M5 11l2-6h3l1 4M19 11l-2-6h-3l-1 4` |
| `TelescopeIcon` (stroke 2) | `M3 13l12-6 2 4-12 6z` · `M15 7l2.5-1.2 2 4L17 11` · `M10 15l-3 6M10 15l3 6` |
| `BrightMoonIcon` (stroke 2) | circle at 12,12 r 7 |
| `StarIcon` (filled) | `M12 3l2.6 5.6 6 .6-4.5 4 1.3 6L12 16.2 6.6 19.2l1.3-6-4.5-4 6-.6z` |

Decorative icons get `contentDescription = null`; the text beside them says the same.

## 5. Night timeline

A strip under the header that answers "when should I go out?" (D151d). Mockup screens 1 and 3.

### 5.1 What it shows

Inside a card (`surfaceContainer`, 16 dp corners, 12 dp padding), a `Canvas` the card's width and
a fixed height: 16 dp band + 22 dp per lane + 20 dp hour labels.

- **Span:** `NightWindow.start` to `.end` (§4.2). Not drawn for `MIDNIGHT_SUN` or without a
  location.
- **Sky band** (top 16 dp): coloured by Sun altitude across the span: civil twilight (0 to −6°),
  nautical (−6 to −12°), astronomical (−12 to −18°), dark (below −18°). Four fixed shades from
  `surfaceBright` (lightest) down to `surfaceContainerLowest` (darkest). The word
  `tonight_timeline_dark` = "Dark" centred in the dark stretch, `labelSmall`.
- **Moon lane:** a 6 dp rounded bar while the Moon is above the horizon, in `onSurface` with
  alpha `0.3 + 0.6 × illumination`. Label above its start:
  `tonight_timeline_moon` = "Moon %1$d%% · rises %2$s", or `tonight_timeline_moon_up` = "Moon
  %1$d%% · up all night" when it is up for the whole span. No lane when the Moon is down all
  night.
- **One lane per highlight**, in the order the rows are listed, in the row's dot colour, labelled
  with the object's name above the bar's start:
  - `WellPlacedPlanet`: a bar at 40% alpha while the planet is above 10°, overlaid by a solid bar
    while it is at or above 25° (`WELL_PLACED_MIN_ALT_DEG`).
  - `SatellitePassTonight`: a 4 dp-radius dot (`TimelineMark.Point`) at `pass.culmination`,
    labelled "Name hh:mm".
  - `ShowerPeak`: a bar while the radiant is above 20° and the Sun below −12°.
  - `MoonPhaseTonight`, `BrightMoon`, lunar and solar eclipses: no lane (the Moon lane covers the
    Moon; eclipses have their own row text).
- **Tonight's pick:** a lane in `colorScheme.secondary` over its window (§6.3), labelled with its
  name. Added by W8.
- **Hour ticks** every two hours on even local hours, labelled with the hour only ("18", "20"…,
  or "6 PM" style in 12-hour locales, using the platform time format), `labelSmall`. A label
  that would touch another is left out and its tick kept; one pushed off its tick by the card's
  edge is the first to be dropped.
- **Now:** a dashed 1 dp vertical line at `now` when it is inside the span, and the part of the
  card before it dimmed (a 45% `surfaceContainerLow` overlay).

At most five lanes: the Moon, three highlights, the pick.

As built (W5):

- The Moon's label has a third form, `tonight_timeline_moon_sets` ("Moon 40% · sets 23:10"),
  for a Moon already up at sunset that sets during the night: neither "rises" nor "up all
  night" is true then, and it is the common case for a waxing Moon.
- `TonightState` carries `timeline: NightTimeline?` and `timelineLabels: TimelineLabels?`
  (hour ticks, the Moon label's inputs, one label and dot-quality per lane, `now` when inside
  the span, and the description as a function of the platform's sentences). Both are null for
  `MIDNIGHT_SUN`, without a location, or when the build fails.
- The hour labels come from a new `TonightWords.formatHour: (Int) -> String` ("18" or "6 PM"),
  wired on both apps; `hourTicks` does the placement (every even local hour inside the span).
- The description is built in the composable from `tonight_timeline_description_*`, because
  the view model cannot read Compose resources.

As built (W8):

- The pick's lane is `NightTimeline.pick`, not one of `lanes`, so it is drawn in
  `colorScheme.secondary` rather than a dot colour and never counts against the three
  highlight lanes. It is drawn last, solid over the pick's window clamped to the span, and
  labelled with `TimelineLabels.pick` (the object's name). The screen-reader sentence doesn't
  mention it: the card below says the same.

### 5.2 Model

In `:core:events`, new file `NightTimeline.kt`, pure:

```kotlin
data class TimeSpan(val start: Instant, val end: Instant)

sealed interface TimelineMark {
    data class Bar(val spans: List<TimeSpan>, val strong: List<TimeSpan>) : TimelineMark
    data class Point(val at: Instant) : TimelineMark
}

data class TimelineLane(val objectId: String, val mark: TimelineMark)

data class SkyBand(val span: TimeSpan, val level: Int) // 0 civil .. 3 dark

data class NightTimeline(
    val window: NightWindow,
    val bands: List<SkyBand>,
    val moon: TimelineLane?,
    val moonIllumination: Double,
    val lanes: List<TimelineLane>,
)

fun nightTimeline(
    window: NightWindow,
    location: LatLong,
    highlights: List<SkyEvent>,
    objectId: (SkyEvent) -> String,
    ephemeris: Ephemeris = KeplerianEphemeris,
): NightTimeline
```

Sample every 5 minutes across the span and merge runs into spans, each change bisected. Both
`nightWindow` and `nightTimeline` use one internal sampler (`core/events/.../Sampling.kt`): a
5-minute grid fixed to the epoch, so the bands' edges are exactly the window's times. A planet's position comes from
`ephemeris.topocentricPosition(body, t, location)`; a radiant's or a pick's from its fixed RA/Dec.
The caller passes `objectId = { it.targetObjectId }` (`targetObjectId` is in `shared/surfaces`,
and `:core:events` must not depend on it); the Moon lane's id is `planet/moon` from
`SolarSystemIds`. W8 adds a `pick: TonightPick? = null` parameter when W7 has made the type.

As built (W4):

- A shower's `Bar` has `strong == spans`: it is drawn solid over its whole span, with no faint
  part. The Moon's `Bar` has no `strong` spans; its alpha comes from `moonIllumination`, taken at
  the middle of the span.
- A highlight whose bar would be empty gets no lane, and at most three highlight lanes are kept.
- For `MIDNIGHT_SUN` the timeline is empty (no bands, Moon or lanes): nothing is drawn.

As built (W8): `nightTimeline` takes `pick: TonightPick? = null` last, after `ephemeris`, and
returns its lane in a new field `NightTimeline.pick: TimelineLane?` (a `Bar` with
`strong == spans`, like a shower's), with the object's catalog id. The view model works the
pick out before the timeline so it can pass it in.

The view model maps it to drawing positions with one pure function, tested on its own
(`shared/viewmodels/.../ui/tonight/TonightTimeline.kt`), clamping times outside the span to
the edges:

```kotlin
fun timelineX(t: Instant, span: TimeSpan, widthPx: Float): Float
```

The composable only draws what it is given. Its `Modifier.semantics { contentDescription = ... }`
gets one sentence, for example "Dark from 17:58 to 05:42. Moon up from 21:10.", built by
`timelineDescription(timeline, formatTime, sentences: TimelineSentences)` beside `timelineX`.
"Dark" there is the band's dark stretch (`astroStart` to `astroEnd`, the stretch labelled
"Dark"); the Moon part is "up all night", "up from", "up until" or "up from … to …" for its first
time up. The wording comes in as `TimelineSentences`, so W5 adds the
`tonight_timeline_description_*` strings and builds it from them. Screen-reader gaps are nits
for this app, so one summary sentence is enough.

## 6. Tonight's pick

One object a night, with its picture, that the user can **really find tonight, from where they
are, with the eyes or equipment we name**. Mockup screens 2 and 3.

### 6.1 The pool

The curated list in [tonight-pick-pool.md](tonight-pick-pool.md): 87 objects (45 deep-sky, 19
stars, 23 constellations), each with an image and an English card. Planets and the Moon are never
picks: they are highlights. Constellations are in the pool (D151c) as the dependable naked-eye
fallback, held back by the rotation rules in §6.4.

Each candidate has a **kind**, used by the rotation rules and the Moon rule:

| Kind | Which objects |
|---|---|
| `CONSTELLATION` | `constellation/*` |
| `STAR` | `star/*` |
| `CLUSTER` | types under `cluster` in `types.json`, and `asterism` |
| `GALAXY_NEBULA` | types under `galaxy` and `nebula` |

### 6.2 Data

Through the existing catalog pipeline: `source-data/` → `:data:generateCatalogDb` (generator in
`data/generator/`) → the Room catalog in `data/` → `CatalogRepository` in `:core:catalog`. Read
[catalog-and-schema.md](catalog-and-schema.md) before changing the schema.

**`source-data/objects.json`**: a `featured` block on each pool object, from the pool doc:

```json
"dso/m45": {
  "image_ref": "deep_sky_objects/hubble_m45.webp",
  "featured": { "equipment": "naked_eye", "interest": 1.0 }
},
"dso/m33": {
  "image_ref": "(unchanged)",
  "featured": { "equipment": "binoculars", "interest": 0.6, "needs_dark_sky": true }
}
```

Keep each entry's other keys as they are. `equipment` is `naked_eye`, `binoculars` or
`telescope`; `interest` is 0 to 1; `needs_dark_sky` is optional, default false.

**`source-data/info_cards/en.json`**: an optional `observing_note` on each pool object's card,
from the pool doc (D151e). It is info-card data, not pick data: any card may have one, and only
cards with something useful to say get one. Add `"observing_note"` to
`.tmconfig.toml`'s `info-cards` source, `translatable_fields`, so the release pass translates it.

**Schema:**

- `CelestialObjectEntity` gains `featured_equipment: String?`, `featured_interest: Double?`,
  `featured_dark_sky: Boolean` (default false). `InfoCardEntity` gains
  `observing_note: String?`.
- Bump `CATALOG_SCHEMA_VERSION` in `data/.../SkyMapDatabase.kt` (a real schema change), and
  regenerate the exported schema JSON under `data/schemas/`. The generator writes the new columns
  (`SourceDataLoader.kt` reads them, `CatalogDbWriter.kt` writes them);
  `CatalogDbGeneratorTest` covers a featured object and a card with a note.
- `ObjectInfo` (`core/catalog/.../CatalogRepository.kt`) gains `observingNote: String?`, filled
  by `RoomCatalogRepository.objectInfo`.
- New in `:core:catalog`:

  ```kotlin
  enum class Equipment { NAKED_EYE, BINOCULARS, TELESCOPE }
  enum class PickKind { CONSTELLATION, STAR, CLUSTER, GALAXY_NEBULA }

  data class FeaturedCandidate(
      val id: CelestialObjectId,
      val name: String,
      val position: RaDec,
      val kind: PickKind,
      val magnitude: Double?,
      val equipment: Equipment,
      val interest: Double,
      val needsDarkSky: Boolean,
      val imageRef: String,
      val imageCredit: String?,
      val observingNote: String?,
      val description: String?,
  )
  ```

  and `suspend fun featuredCandidates(locale: LocaleSpec): List<FeaturedCandidate>` on
  `CatalogRepository`, implemented in `RoomCatalogRepository` with one DAO query over objects
  whose `featured_equipment` is not null, names and cards resolved by the same locale fallback
  `objectInfo` uses. A constellation's position is its label position, as search uses.
- `MeteorShower` (`core/catalog/.../CatalogModel.kt`) gains
  `constellationIds: List<CelestialObjectId>`, from the shower's `see_also` links (each
  `shower/*` entry lists its radiant's constellation). Needed for the shower-radiant reason
  (§6.5).

**Info card:** in `ObjectInfoBody` (`shared/ui/.../objectinfo/ObjectInfoUi.kt`), after the fun
fact, show `observingNote` when present as `object_info_observing_note` = "What you\'ll see:
%1$s", styled like the fun fact.

W9 (D151n): the note's icon is the pick chip's, not the fun fact's lightbulb: the eye, the
binoculars or the telescope for the object's `featured` equipment, with the equipment's name
(`tonight_equipment_*`) as its content description. `ObjectInfo` gains `equipment: Equipment?`,
filled from `featured_equipment` by `RoomCatalogRepository.objectInfo` (one repository for both
apps). A note on an object outside the pool falls back to the eye. The mapping is
`equipmentGlyph`/`observingNoteGlyph` in `shared/ui/.../ui/tonight/EquipmentGlyph.kt`, which the
pick's chip uses too.

### 6.3 Who qualifies tonight

Inputs: the night window (§4.2), the location, the Moon's position and illumination through the
night, the user's faintest-star limit (`Settings.faintestStarMagnitude`, null when unset), and the
candidates.

The **dark window** is `darkStart`–`darkEnd` for most objects, and `astroStart`–`astroEnd` for
`GALAXY_NEBULA`. Sample each candidate's altitude every 10 minutes across it.

A candidate qualifies when all of these hold:

1. **High enough for long enough.** At or above 30° (25° for `STAR` and `CONSTELLATION`) for at
   least 60 minutes of its dark window. Its **window** is the longest such run.
2. **Dark enough.** `GALAXY_NEBULA` needs an astronomical dark window (it is null on
   `NO_FULL_DARKNESS` nights, so they never qualify then).
3. **The Moon allows it.**
   - `GALAXY_NEBULA`: not if the Moon is more than 40% lit and above the horizon for more than half
     the window; not if it is more than 20% lit and within 30° of the object at the window's middle.
   - Every kind: not within 5° of a Moon more than 50% lit (glare), except that the Moon is
     *allowed* near a `CLUSTER`, `STAR` or `CONSTELLATION` for the "close to the Moon" reason in
     §6.5 when it is 50% lit or less.
4. **The sky allows it.** `needsDarkSky` objects are out when the faintest-star limit is set and
   brighter (numerically lower) than 5.5, or when the Moon is more than 25% lit and up for any of
   the window. `GALAXY_NEBULA` objects fainter than magnitude 5 are out when the limit is set and
   4.5 or brighter. Without a limit, rule 4 only applies the Moon part.
5. **No full darkness** (`NO_FULL_DARKNESS`): only `STAR` candidates of magnitude 1.5 or brighter,
   at or above 20° at the darkest moment of the night.

### 6.4 Choosing one

1. Keep the qualifying candidates whose equipment is `NAKED_EYE` or `BINOCULARS`. Only if none
   qualify, use the `TELESCOPE` ones (D151b).
2. Score each:

   `score = 0.45 × interest + 0.2 × (bestAltitude ÷ 90) + 0.15 × min(1, window ÷ darkWindow) + 0.2 × season + bonus`

   `season` is 1 when the object crosses the meridian at the middle of the dark window, falling
   linearly to 0 at six hours away. `bonus` is the topical reason's (§6.5). The maintainer set
   the weights from W7's simulation (D151j).
3. **Rotation** (D151c). Repetition is the main risk, constellations above all. Apply in order,
   relaxing a rule only when it would leave nothing:
   1. skip anything picked on any of the previous **30** nights;
   2. skip anything of the same **kind** as the previous night's pick;
   3. skip a `CONSTELLATION` if one was picked in the previous **6** nights (at most one in any
      seven).

   On a shower's peak night, a `CONSTELLATION` in that shower's `constellationIds` is exempt from
   all three rules (D151k). It must still qualify (§6.3), and it still has to win on score.
4. Highest score wins. Ties go to the lower value of a stable hash of `"<yyyy-MM-dd>|<id>"`
   (write the hash yourself, for example FNV-1a, so it is the same on JVM and iOS; never
   `String.hashCode` across platforms without checking).

   When rule 1 had to be relaxed, the object picked **longest ago** wins instead, so a forced
   repeat brings back what has rested longest (D151i). Ties between equally rested objects go
   to the score as above.

**Stateless history** (D151h). The picker stores nothing. To know the previous nights' picks, it
works forward from a fixed start at the same location, picking each night in turn with the rules
above. The start is 90 nights before the first night of tonight's **365-night block** (blocks
counted from 1970-01-01), not 90 nights before tonight: see §6.8. The answer then depends only on
the date and the location: it doesn't change when the sheet reopens, and Android and iOS agree.
Up to 455 nights × 87 candidates × about 80 altitude samples is a few million cheap evaluations
(about 100 ms on the JVM, more on a phone, §6.8): run it off the main thread (the view model
already builds the sheet in a coroutine). `pickHistory` replays a whole block once; cache it in
the view model keyed by block and by every other argument (location, pool, faintest-star limit,
showers), pass it to `pickTonight`, and cache the pick per night. A history that doesn't cover
the night is ignored and the replay is redone, silently.

### 6.5 Topical reasons

Worked out, not hand-written, so there is nothing per date to translate. Each adds a bonus to
the score and, for the winner, the chip under the note. If several apply, the one with the
highest bonus is shown.

| Reason | When | Bonus | String |
|---|---|---|---|
| Algol at minimum | `star/algol`, a minimum inside the window | 0.3 | `tonight_pick_algol` = "Fades to its dimmest around %1$s" |
| Shower radiant | a `CONSTELLATION` in a shower's `constellationIds`, on that shower's peak night; exempt from rotation that night (D151k) | 0.4 (D151j) | `tonight_pick_radiant` = "Home of the %1$s, peaking tonight" |
| Close to the Moon | `CLUSTER`, `STAR` or `CONSTELLATION` within 5° of the Moon at the window's middle, Moon 50% lit or less | 0.15 | `tonight_pick_near_moon` = "Close to the Moon tonight" |
| At its best | crosses the meridian within an hour of the dark window's middle | 0.1 | `tonight_pick_best` = "At its best this month" |
| Bright Moon | no other reason, and the Moon is more than 60% lit and up for over half the dark window | 0 | `tonight_pick_bright_moon` = "Bright Moon tonight, so a bright target" |

The bright-Moon chip is approved (mockup 3). It explains why the pick is a cluster or a star
rather than a galaxy.

**Algol's minima** recur every 2.867 days. The period is GCVS's; the epoch, 2026-11-06 22:42 EST,
is from Sky & Telescope's Minima of Algol, checked by the maintainer. Both are constants in
`:core:events` (§6.8), and a test checks the computed minima against two more times from the
same source.

Chip style: `StarIcon` on `tertiaryContainer` for every reason but the bright Moon, which uses
`BrightMoonIcon` on `surfaceContainerHighest`. Text `labelMedium`.

### 6.6 What the section shows

Heading: `tonight_pick_heading` = "Tonight\'s pick" (`titleSmall`, `onSurfaceVariant`), like
"Coming up". Then a card (`surfaceContainer`, 16 dp corners, content clipped):

1. **Image**: the full card width, 16:9, `ContentScale.Crop`, centred a little above the middle
   (the bundled pictures are 480 × 800 portrait). Decode with `rememberCelestialImage(imageRef)`
   (`shared/ui/.../common/CelestialImages.kt`, as the info card does). Tapping it opens the card.
2. **Credit** over the image's bottom-right corner, `labelSmall` on a 70% `surfaceContainerLowest`
   pill. Required: several images are CC BY or CC BY-SA, which need credit wherever they are
   shown.
3. **Name** (`titleLarge`) with an **equipment chip** on the right (`secondaryContainer`, icon and
   `tonight_equipment_naked_eye` = "Naked eye", `tonight_equipment_binoculars` = "Binoculars",
   `tonight_equipment_telescope` = "Telescope").
4. **Where and when** (`bodyMedium`, `onSurfaceVariant`): `tonight_pick_where` = "High in the %1$s
   from %2$s · best around %3$s": the compass point at the window's start (the same 16 points
   and strings the highlights use, `TextId.COMPASS_*`), the window's start, and when it crosses
   the meridian (or the window's middle if that is outside it). If the window started before now:
   `tonight_pick_where_now` = "High in the %1$s now · best around %2$s".
5. **Note** (`bodyMedium`): `observingNote`, or the card's `description` when there is none.
6. **Reason chip** (§6.5), when there is one.
7. **Buttons**: the shared outlined `FindButton` (§4.4, D151q), and a `TextButton`
   `tonight_pick_more` = "Read more", which opens the card. Find works as in §4.4, and Back
   from the card or the Find returns to the sheet (D151p, §4.4).

No location: instead of the card, one line `tonight_pick_no_location` = "Set your location to see
tonight\'s pick", opening the location screen (the map menu's location item does the same;
reuse its callback). Nothing qualifies: no heading and no card.

As built (W8):

- **State.** `TonightState.pick: PickState?`: `PickState.NoLocation`, `PickState.Loading`,
  `PickState.Card` (every text already worded but the strings: compass point, formatted times,
  note, and a `PickChip` for the reason), or null when nothing qualifies, on a midnight-sun
  night, or when the pick fails. That covers §10's planned `hasLocation`, which isn't added.
  `pickCard(...)` in `shared/viewmodels/.../ui/tonight/TonightPickState.kt` builds the card and
  is tested on its own.
- **Shown first, pick after (D151m).** The view model emits the sheet with the pick section
  `Loading`, then works the pick out and emits again with the card (or without the section when
  nothing qualifies), the timeline rebuilt with the pick's lane. While loading, the section shows
  its heading over an empty card of the image's 16:9 plus a typical text block's height, with no
  spinner, and the timeline keeps an empty lane for the pick, so the header, timeline and
  highlights don't move when it arrives. The placeholder's text block is 206 dp, measured on a
  card with a three-line note and no reason chip; other cards move "Coming up" a little, and
  nothing above it moves.
- **Cache.** `TonightPickCache` (same file) is one per app, shared by the view model (as its
  `pick` function) and the warm-up below. It keeps one `PickHistory` with the `PickInputs` it
  was built from (location, candidate list, faintest-star limit, showers) and reuses it while
  those are equal and `covers` the night, and it keeps the last night's pick, so reopening the
  sheet the same night costs nothing. A mutex serialises callers: the replay doesn't check for
  cancellation, so a cancelled caller still fills the cache, and the one waiting finds it there.
- **Warm-up (D151m).** `TonightPickWarmUp` (`.../ui/tonight/TonightPickWarmUp.kt`) works the pick
  out in the background 5 s after the app starts (`TONIGHT_PICK_WARM_UP_DELAY`, both apps) and
  again whenever the saved location settles (debounced by 1 s, since a replay can't be
  cancelled), so the first open usually finds it cached. The sheet and the warm-up both read the
  pick's inputs through `pickInputs(...)` (`TonightPickState.kt`), so their cache keys can't
  drift; a test checks they match. Nothing without a
  location; once per process (`start()` is idempotent), not on each resume. Android: a Hilt
  singleton (`AppModule`) on its own thread at `Thread.MIN_PRIORITY`, started from
  `MainActivity.onCreate`, so a widget or worker process never starts it. iOS: held by
  `IosAppGraph`, on `Dispatchers.Default.limitedParallelism(1)` (one core; Kotlin can't set a
  QoS class there), started from `skyMapViewController`. The sheet opened while it is still
  replaying waits on the cache's lock and then gets the result. On Android the sheet first calls
  `hurry()`, which raises the warm-up's thread to normal priority until that replay finishes: at
  the lowest priority, a busy one-core emulator starved it behind the map's GL thread for over a
  minute while the sheet waited.
- **Where and when.** The compass points are the highlights' (`NotificationText.compassPoint`,
  `TextId.COMPASS_*`), which are abbreviations, so the line reads "High in the NE from 19:00 ·
  best around 23:30", not the mockup's "east". `tonight_pick_where_now` is used while now is
  inside the pick's window, with the compass point taken now rather than at the window's start;
  opened after the window has ended, the line keeps the "from" form.
- **Credit.** The bare credit, as in the mockup (not the full-screen viewer's "Image: %1$s").
  The image box keeps its 16:9 size while the photo decodes or if it fails, and the credit
  shows over it either way. In night mode the photo gets `nightPhotoFilter`, as on the info
  card: `TonightSheet` takes `nightMode`. `SourceDataLoaderTest` checks that every pool object
  has an English credit.
- **No location.** The heading stays and the line replaces the card. The location sheet belongs
  to the map, so the line calls `LocationViewModel.requestSheet()`, a flag `MapScreen` turns
  into the same `showLocationSheet = true` the menu item sets (Android pops back to the map
  first, as Find does). It doesn't log the menu's `location_opened`. `MapScreen` always clears the
  flag when it sees it and drops it while something covers the map, so it can't open the sheet
  later, out of context.
- **Analytics:** "Read more" and the image log `pick_card`, Find logs `pick_find` (§9).

### 6.7 Simulation before UI

Before the pick is shown anywhere, W7 runs the picker over **every night of 2027** at latitudes
60°N, 51°N, 40°N, 20°N, 0°, 20°S, 35°S and 45°S (longitude 0, faintest-star limit unset), with
the real pool from the generated catalog or `source-data/`.

Put it in `:core:events`'s JVM tests behind a Gradle property, so `check` skips it:
`./gradlew :core:events:jvmTest -PtonightPickSimulation`. It writes
`docs/design/tonight-pick-simulation.md` with, per latitude:

- nights with no pick, by month;
- each object's pick count (and the objects never picked);
- the share of constellations, by month;
- how often each rotation rule had to be relaxed;
- the shortest gap between two picks of the same object;
- telescope picks;
- picks by Moon phase (new, crescent, quarter, gibbous, full).

**Stop and ask the maintainer to review the report before W8.** It will show whether the pool
needs more southern or summer objects, and whether the weights need tuning.

The report is [tonight-pick-simulation.md](tonight-pick-simulation.md). It also lists the reasons
shown, the shower peaks that missed the radiant reason, and how often a night's replayed history
disagreed with what the night before really showed (§6.8). The pool comes from `source-data/`
through `:data:generator:exportPickPool` (the same loader that builds the catalog), because
`:core:events` cannot read `source-data/` itself.

### 6.8 As built (W7)

`pickTonight` and `pickHistory` are in `core/events/.../TonightPick.kt`; the per-night rules
are in `PickEvaluator.kt`, Algol in `AlgolMinima.kt`. Where W7 had to choose or depart:

- **`TonightPick.window` is a `TimeSpan`.** W7 first had `windowStart` and `windowEnd`, because
  W4's `TimeSpan` and W7 were built in parallel; W8 swapped them for W4's type.
- **History replays from a fixed block start** (D151h). The doc's first plan, replaying the 90
  nights before tonight, starts from an empty history on a different night each time, so its
  idea of yesterday's pick was usually not what yesterday showed: the first simulation run had
  repeats a median 3 to 8 nights apart, with the 30-night rule in force. Now nights are grouped
  in **365-night blocks** counted from 1970-01-01, and every night of a block replays from **90
  nights** before the block's first night. Within a block the replay always agrees with what was
  shown; only a block's first night (once a year; 2027-12-18 in the simulation) can disagree with
  the night before.

  Two replays that start apart never converge, so after a block change the new replay has
  forgotten the old one's picks, and for its first month it repeats objects shown in the 30
  nights before. Longer blocks mean fewer block changes. The first sweep, over 2027 at the eight
  latitudes of §6.7 with the rules as first built (score order on relaxation, radiant bonus 0.2),
  counted the repeats a year the 30-night rule should have stopped:

  | Block | Warm-up | Repeats a year | `pickTonight` alone | `pickHistory`, once a block | `pickTonight` with that history |
  |---|---|---|---|---|---|
  | 90 nights | none | 42–60 | 12 ms (29 ms) | 24 ms (26 ms) | 0.1 ms (0.4 ms) |
  | 90 nights | 90 nights | 20–50 | 39 ms (57 ms) | 47 ms (52 ms) | 0.1 ms (0.4 ms) |
  | 180 nights | none | 23–27 | 20 ms (39 ms) | 40 ms (40 ms) | 0.0 ms (0.3 ms) |
  | 180 nights | 90 nights | 9–22 | 40 ms (59 ms) | 58 ms (60 ms) | 0.1 ms (0.3 ms) |
  | 365 nights | none | 7–13 | 40 ms (78 ms) | 78 ms (80 ms) | 0.1 ms (0.3 ms) |

  2027 holds only one 365-night boundary, so to choose the warm-up for 365-night blocks a
  throwaway probe (not committed) counted, with the final rules, the repeats in the first 30
  nights after each of 12 boundaries (2020–2031) at each of the eight latitudes:

  | Block | Warm-up | Repeats per boundary, mean of 96 | `pickTonight` alone | `pickHistory`, once a block | `pickTonight` with that history |
  |---|---|---|---|---|---|
  | 365 nights | none | 14.4 | 40 ms (81 ms) | 80 ms (82 ms) | 0.06 ms (0.33 ms) |
  | 365 nights | 30 nights | 11.1 | 46 ms (86 ms) | 85 ms (88 ms) | 0.05 ms (0.31 ms) |
  | **365 nights** | **90 nights (as built)** | **10.3** | **59 ms (97 ms)** | **99 ms (105 ms)** | **0.05 ms (0.29 ms)** |

  A 90-night warm-up cuts those repeats by about 30% for about 20% more replay, and it gives the
  rules more than their 30 nights of memory at a block's first night, so it stays. About ten
  repeats a year, all in the month after the block change, is the price of staying stateless.

  **Timing caveat.** Every time here is on the JVM with a warm JIT at 51°N, median (slowest),
  on a shared machine, so read them as relative. A phone will be several times slower, more so
  in a cold process. W8 timed `pickHistory` and `pickTonight` on a real Pixel (below).

  **On a Pixel 9 Pro (W8)**, 2026-12-08, with the bundled catalog's 87-object pool and its
  showers, faintest-star limit unset, eight runs in one fresh process, median (slowest; the
  slowest is the first, cold run). That night is the 356th of its block, so `pickTonight` alone
  replays nearly a whole block, about as much as `pickHistory`:

  | Place | `pickHistory` | `pickTonight` with that history | `pickTonight` alone |
  |---|---|---|---|
  | 51.5°N | 1,412 ms (2,264 ms) | 1.2 ms (1.9 ms) | 1,346 ms (1,513 ms) |
  | 35°S | 1,359 ms (1,376 ms) | 0.8 ms (0.9 ms) | 1,358 ms (1,367 ms) |

  The timings were taken in a temporary instrumented test in `:data`, whose test APK is
  debuggable, as a debug build is: ART runs debuggable code less optimised than a release
  build, so a release build will be faster. Even so, a sheet's first open after the app starts
  (or after the location, pool, limit or showers change) waits well over a second for the
  pick, off the main thread, and each later open in the same process takes about 1 ms. That is
  over the doc's 300 ms bar for an uncached pick, so the maintainer chose D151m over a disk
  cache: the sheet shows without waiting for the pick, and a background warm-up replays the
  block soon after the app starts (§6.6), so the first open usually finds it cached. Only
  Android runs the warm-up at low priority. iOS has no thread-priority control from Kotlin: its
  warm-up runs at normal priority on `Dispatchers.Default.limitedParallelism(1)`, one core of the
  shared pool, so it needs no `hurry()`.

  `pickHistory` replays a whole block once, and `pickTonight(..., history = it)` then answers
  each night of the block without replaying. With the app caching that history, a block costs
  one replay per process and location, not one per open.

  Storing the last 30 picks on the device would remove the repeats but make the pick depend on
  what that device happened to show before, so two phones at the same place could disagree. The
  maintainer chose to stay stateless (D151h).
- **A night's date** is its evening's date in local mean time (longitude ÷ 15 hours from UT): the
  picker has no time zone. It is used for a shower's peak night and the tie-break hash.
- **Sampling.** Every 10 minutes on a grid fixed to the epoch, inside the dark window. "At least
  60 minutes" means first to last sample of the run. The Moon's lit fraction is taken once, at
  the middle of the night; "up" means above 0° altitude, as `tonightSky` counts it; distances to
  the Moon are taken at the window's middle sample.
- **Season and "at its best"** use the candidate's own dark window (the astronomical one for
  galaxies and nebulae), measured to the upper transit nearest that window's middle.
- **Rule 4:** a galaxy or nebula with no catalog magnitude counts as fainter than 5.
- **Rule 5** (no full darkness) has no dark window to sample, so the stand-in is the part of the
  night with the Sun below −6°, or the whole night when it never gets that low. A star qualifies
  at 20° or more at the darkest moment; its window is the run at 20° or more around that moment.
  The other Moon and sky rules still apply.
- **Midnight sun:** no pick.
- **Algol:** the period is GCVS's (2.86730431 d, as used by Jetsu, arXiv:2005.13360). The epoch
  is 2026-11-07 03:42 UT (2026-11-06 22:42 EST), from Sky & Telescope Minima of Algol, checked
  by the maintainer. The test checks two more minima from the same source, each to ±10 minutes:
  2026-10-18 02:00 UT (2026-10-17 21:00 EST), seven cycles earlier, and 2026-11-04 06:53 UT, one
  cycle earlier.
- **Tie-break:** 64-bit FNV-1a over the UTF-8 bytes of `"<yyyy-MM-dd>|<id>"`.
- **Timing:** one `pickTonight` call without a history takes about 20–100 ms on the JVM with a
  warm JIT (median about 60 ms at 51°N), most of it the replayed nights' `nightWindow` calls.
  With a cached `PickHistory` a night costs about 0.05 ms (tables above; same caveat).
- **Forced repeats** (D151i): when the 30-night rule is relaxed, the object picked longest ago
  in the replayed history wins, not the top scorer.
- **Radiant bonus** (D151j): 0.4, up from 0.2. With the bonus alone the 2027 report showed the
  radiant reason only 0 to 2 times a year per latitude: on peak nights the radiant constellation
  was often the top scorer but was filtered out first by a rotation rule, most often one
  constellation a week.
- **Shower peak exemption** (D151k): so on its shower's peak night a radiant constellation skips
  all three rotation rules. The radiant reason now shows 3 to 8 times a year per latitude. Where
  it still doesn't, the radiant isn't in the pool (Aquarius, Draco, Puppis, Vela), doesn't
  qualify (Gemini sits beside the full Moon at the 2027 Geminids; northern radiants are too low
  in the far south), or loses on score. The exemption can bring a constellation back sooner than
  30 nights: Taurus, for instance, can be shown the night before the Southern Taurids peak, on
  the peak, and again at the Northern Taurids six nights later. The report counts these
  separately from block-boundary repeats.
- **Monthly repeats** (D151l). With 87 objects the picker brings each favourite back as soon as
  the 30-night rule allows: the median gap between two showings of the same object is 31 nights
  at every latitude, and 18 to 44 objects are never picked. The maintainer chose to ship with
  that; the pool grows later, with southern and summer objects first, under #1493.

## 7. Coming up

Heading `tonight_coming_up_heading` = "Coming up" (`titleSmall`, `onSurfaceVariant`). Up to three
rows, soonest first. Each: a dot, the name (`bodyLarge`) over a detail line (`bodySmall`,
`onSurfaceVariant`), and on the right `tonight_in_days` = "in %1$d days" (or `tonight_tomorrow`
= "tomorrow" for 1). Tapping a row opens its object's card; closing the card returns to the sheet
(D151p, §4.4). No Find: none of them is in tonight's sky.

**The widget row (W9, D151o).** Last in the sheet, after Coming up, on Android only: the Moon
and Sun cards' add-a-widget row, offering the Tonight widget (`TonightWidgetReceiver`). While no
Tonight widget is placed it is the pitch (the widgets icon, `tonight_widget_promo_title` = "Keep
tonight\'s sky on your home screen", `tonight_widget_promo_subtitle` = "Tonight\'s best sights at
a glance, updated every day", and an outlined "Add widget"); once one is, a quiet "Add widget"
button on the right. `TonightSheet` takes `widgetRow: (@Composable () -> Unit)?`, as `MapScreen`
takes `widgetPromoRow`; Android passes `TonightWidgetRow` (`app/.../ui/tonight/`), which asks
`WidgetScheduler.hasInstances` off the main thread each time the sheet opens and shows nothing
until it answers (the row is last, so nothing moves). It shares its layout with the Moon row
(`WidgetPitchRow` in `WidgetPromoRow.kt`). iOS passes null: it has no widgets to add from the app
yet. The pin logs `widget_pin_requested_ev` with `pin_source` = `tonight_sheet`
(`WIDGET_PIN_SOURCE_TONIGHT_SHEET`). Last rather than under the header: it's an offer, not
tonight's sky, and it shouldn't push the pick below the fold. The widget itself is unchanged
(D151a).

| Event | Name | Detail | Dot | Opens |
|---|---|---|---|---|
| Shower peak, ZHR 20 or more, within 45 days | `countdown_shower_peak` ("%1$s peak") | date, plus `tonight_dark_skies` when the Moon is under 30% lit at the peak | gold | the shower |
| Next new Moon | `countdown_new_moon` | date and `tonight_coming_up_new_moon_detail` = "Darkest skies of the month" | blue | `planet/moon` |
| Next full Moon | `countdown_full_moon` | date | blue | `planet/moon` |
| Lunar eclipse within 180 days, visible from the location | `tonight_lunar_eclipse_*` | date | gold | `planet/moon` |
| Solar eclipse within 180 days, visible from the location (D150) | `tonight_solar_eclipse_*` | date | gold | `planet/sun` |

Only events from tomorrow on are listed (anything tonight is already a highlight or the quiet
line): nothing on today's local date or already begun, no Moon phase within 24 hours (as
`tonightSky` counts it), and nothing equal to an event in `shown`, the highlights the sheet lists,
so a shower two days out isn't listed twice. The lunar eclipse is the first one from now with the
Moon up for part of it where the user is; only the next eclipse of each kind is fetched, since they
are about six months apart. Dates are in the device's short date format
(`TonightWords.formatDate`, §4.1).

Engine: in `:core:events`, new file `ComingUp.kt`. The shower and Moon-phase finders it shares with
`countdown` (`majorShowerPeaks`, `nextMoonExtremes`) are internal functions in `TonightSky.kt`:

```kotlin
sealed interface ComingUp {
    val time: Instant
    data class ShowerPeak(val shower: MeteorShower, override val time: Instant, val darkPeak: Boolean) : ComingUp
    data class MoonPhase(val phase: LunarPhase, override val time: Instant) : ComingUp
    data class LunarEclipse(val circumstances: LunarEclipseCircumstances) : ComingUp
    data class SolarEclipse(val circumstances: SolarEclipseCircumstances) : ComingUp
}

fun comingUp(now: Instant, location: LatLong?, showers: List<MeteorShower>, zone: TimeZone, limit: Int = 3, ephemeris: Ephemeris = KeplerianEphemeris, shown: List<SkyEvent> = emptyList()): List<ComingUp>
```

Reuse what `countdown` and the eclipse finders already use: `nextOccurrence` (make it `internal`),
`nextLunarPhaseEvent`, `nextLunarEclipse`, `nextSolarEclipse(from, location,
SOLAR_ECLIPSE_MIN_OBSCURATION)`. Without a location there are no eclipses (they depend on where
you are) but showers and Moon phases still show. Day counts use the same calendar-day count as
the countdown widget (`dayOffset` in `shared/surfaces/.../MoonWidgetSurface.kt`).

## 8. Left for later

Listed in #1469; not part of this design.

- Tap the timeline to time-travel to that moment; "Show me at 21:00" for a pick not up yet.
- Moon conjunctions as a highlight (changes `tonightSky`, so it reaches the widget and the
  digest: needs its own decision).
- The Milky Way core's window (seasonal; for photographers).
- Share tonight as an image.
- "I saw it", starting an observing log (#1468).
- The pick in the widget or the digest.
- Hand-written tie-ins for anniversaries and news.
- Weather (#1468): a new network service and a privacy-policy change. Now designed in
  [cloud-forecast.md](cloud-forecast.md).

## 9. Analytics

Constants go in `shared/model/.../analytics/AnalyticsEvents.kt`; the view model logs through the
`Analytics` interface (`shared/model/.../analytics/Analytics.kt`), passed in as a constructor
parameter like other view models do.

- **Opens:** `TONIGHT_SHEET_OPENED_EVENT = "tonight_sheet_opened_ev"` with
  `TONIGHT_SOURCE = "tonight_source"`: `menu`, `widget`, `notification` (digest or announcement)
  or `link` (iOS deep links, which can't yet tell the widget from the digest).
  `TonightViewModel.open` takes the source and logs it. The menu keeps also logging
  `menu_item_pressed_ev`/`tonight_opened` from `MapScreen`, so that series continues.
  - Android: the widget's and the notifications' `PendingIntent`s that set `EXTRA_SHOW_TONIGHT`
    also set a new `EXTRA_TONIGHT_SOURCE` string; `MainActivity` passes it to `open`.
  - iOS: `DeepLinks` handling `<scheme>://tonight` passes `link`.
- **Taps:** `TONIGHT_ACTION_EVENT = "tonight_action_ev"` with
  `TONIGHT_ACTION = "tonight_action"`: `find`, `card`, `pick_find`, `pick_card`, `coming_up`; and
  `OBJECT_INFO_ID` (`"object_id"`, already a registered GA4 dimension) for the object.
- **Share:** `TONIGHT_SHARE_EVENT = "tonight_share_ev"`, no parameters, logged when the share icon
  is tapped (share-object-card.md section 9a).
- Both parameters are prefixed. A bare `source` reads as GA4's traffic source and would share
  one custom dimension with other events' sources; a bare `action` is as vague. 2.6.0's betas
  sent `source` and `action` until the rename was cherry-picked to `release/2.6.0`.
- After release, the maintainer registers `tonight_source` and `tonight_action` as GA4 custom
  dimensions (they are not backfilled).
- **Widget pins (W9):** the widget row's "Add widget" logs the existing
  `widget_pin_requested_ev` with a new `pin_source` value, `tonight_sheet`. The privacy policy
  doesn't list pin sources, so it needed no change. A return to the sheet (D151p) logs no open.

**Privacy** (AGENTS.md, Privacy): adding events means updating `PRIVACY_POLICY.md` in the same PR.
Under "Feature interactions", add that the Tonight sheet records where it was opened from and
which of its buttons you tap, with the object's id; change the `Last Updated` line. These carry
no personal data. Say in the PR description that the policy, `TERMS.md` §3 and the iOS privacy
manifest were checked.

## 10. Where the code lives

| What | Where |
|---|---|
| Events engine (`tonightSky`, `SkyEvent`, `countdown`) | `core/events/src/commonMain/kotlin/com/google/android/stardroid/events/TonightSky.kt` |
| Rise/set, altitude, twilight constants | `core/astronomy/src/commonMain/kotlin/com/google/android/stardroid/astronomy/RiseSet.kt` |
| Row targets (`SkyEvent.targetObjectId`), dot colours (`highlightDot`) | `shared/surfaces/src/commonMain/kotlin/com/google/android/stardroid/surfaces/TonightWidgetSurface.kt` |
| Row wording (`NotificationText`) | `shared/surfaces/src/commonMain/kotlin/com/google/android/stardroid/surfaces/NotificationText.kt` |
| View model and state | `shared/viewmodels/src/commonMain/kotlin/com/google/android/stardroid/ui/tonight/TonightViewModel.kt` |
| Sheet UI | `shared/ui/src/commonMain/kotlin/com/google/android/stardroid/ui/tonight/TonightSheet.kt` |
| Strings | `shared/ui/src/commonMain/res/values/strings.xml` |
| Search (`selectById`, `select`) | `shared/viewmodels/src/commonMain/kotlin/com/google/android/stardroid/ui/search/SearchViewModel.kt` |
| Catalog model and repository | `core/catalog/src/commonMain/kotlin/com/google/android/stardroid/catalog/` (`CatalogRepository.kt`, `CatalogModel.kt`) |
| Room entities, DAO, repository | `data/src/commonMain/kotlin/com/google/android/stardroid/data/` |
| Catalog generator | `data/generator/src/main/kotlin/com/google/android/stardroid/data/generator/` |
| Android wiring | `app/src/main/kotlin/com/google/android/stardroid/ui/MainActivity.kt`: the `tonightViewModel` factory and the `TonightSheet(...)` call |
| iOS wiring | `app-ios/src/iosMain/kotlin/com/google/android/stardroid/ios/IosAppGraph.kt` (`tonightViewModel()`) and `SkyMapScreen.kt` (the `TonightSheet(...)` call) |

**Find on each app.** Model it on the info card's Find:

- Android (`MainActivity`, in the `TonightSheet` call):
  `onFind = { id -> navController.popBackStack(Routes.MAP, inclusive = false); searchViewModel.selectById(CelestialObjectId(id)) }`.
- iOS (`SkyMapScreen`):
  `onFind = { id -> pages = emptyList(); searchViewModel.selectById(CelestialObjectId(id)) }`.

**New `TonightViewModel` inputs**, all plain suspend functions as today, so tests use fakes:
`candidates: suspend () -> List<FeaturedCandidate>` (from `featuredCandidates(locale)`),
`faintestLimit: suspend () -> Double?` (from `settings.faintestStarMagnitude.first()`), and
`analytics: Analytics`. `TonightState` gains `window: NightWindow?`, `timeline: NightTimeline?`,
`pick: PickState?`, `comingUp: List<ComingUpRow>` and `hasLocation: Boolean`, each built in
`build()` inside its own `guarded { }` so one failure leaves the rest of the sheet.

## 11. Work items

Each is one PR. W1–W3 and W6 can start at once.

### W1: Header with icons

- §4.1–4.3, §4.6 (only the sun and dark-sky icons).
- `nightWindow` and `ASTRONOMICAL_TWILIGHT_SUN_ALT_DEG` in core; `TonightState.window`; the new
  header composable replacing `SunTimes`; `TonightWords.formatDate` on both apps.
- **Accept when:** the header shows all three items at a mid-latitude; each `NightKind` shows its
  wording; opening at 23:00 and at 02:00 shows the same night; the widget is unchanged.
- **Tests:** `nightWindow` at 51°N in December and June, 70°N in June (midnight sun) and
  December (polar night), 60°N in June (no full darkness), and at 23:00 vs 02:00 of the same night;
  sunset and sunrise within 2 minutes of `nextRiseSetTime`.

### W2: Find and analytics

- §4.4 (including the satellite fix), §4.6 (`FindIcon`), §9, the privacy-policy update.
- **Accept when:** every row has a Find button that closes the sheet and starts a search for
  that object on both apps, the ISS row included; the two events are logged with the right
  source and action; the policy is updated.
- **Tests:** `selectById` with a satellite id; `TonightViewModel.open(source)` logs the event
  (fake `Analytics`).

### W3: Coming up and the quiet state

- §4.5, §7.
- **Accept when:** up to three events show soonest first, none of them tonight's; a quiet night
  shows the two quiet lines and no "Next:" line; the widget still shows its "Next:" line.
- **Tests:** `comingUp` ordering, the ZHR cut, the eclipse horizon, no eclipses without a
  location, tonight's events skipped.

### W4: Timeline model

- §5.2. Depends on W1 (`nightWindow`).
- **Accept when:** `nightTimeline` returns bands, the Moon lane and highlight lanes as specified,
  and `timelineX` maps the span onto the width.
- **Tests:** band boundaries match `nightWindow`'s times; Moon lane against Moon rise and set from
  `nextRiseSetTime(MOON, ...)`; a planet's weak and strong spans; a pass's instant; a shower's span;
  `timelineX` at start, end, middle and outside the span.

### W5: Timeline in the sheet

- §5.1. Depends on W4.
- **Accept when:** the card draws as in mockups 1 and 3, in day and night mode; the now line and
  dimming appear only when now is inside the span; nothing is drawn for midnight sun or without a
  location.

### W6: Pick data and the observing note on the card

- §6.1–6.2, using [tonight-pick-pool.md](tonight-pick-pool.md) exactly. Independent of W1–W5.
- **Accept when:** the generated catalog has the 87 `featured` objects and their notes;
  `featuredCandidates` returns them with names in the requested locale; the info card shows
  "What you'll see" for a pool object and nothing for others; `tools/check_asset_licenses.py`
  and `./gradlew check` pass.
- **Tests:** generator test for the new columns; a repository test for `featuredCandidates` and
  `observingNote` (data tests in `data/src/commonTest` run as instrumented and iOS-simulator
  tests).

### W7: The picker and the simulation

- §6.3–6.5, §6.7. Depends on W1 (`nightWindow`) and W6 (`FeaturedCandidate`).
- `pickTonight(night: NightWindow, location, candidates, faintestLimit, showers, ephemeris,
  history: PickHistory? = null): TonightPick?` with `TonightPick(candidate, window: TimeSpan,
  bestAltitudeDeg, meridianTime, reason: PickReason?)` (W7 built it with `windowStart` and
  `windowEnd`; W8 swapped them for W4's `TimeSpan`, §6.8), and `pickHistory(...)` with the same
  first six arguments.
- **Accept when:** the simulation report is committed; **the maintainer has reviewed it** and
  any pool or weight changes it called for are made.
- **Tests:** each rule in §6.3 alone; telescope only when nothing else; each rotation rule and
  its relaxation; the same answer twice for the same date and place; each reason in §6.5;
  Algol minima against two published times (Sky & Telescope, checked by the maintainer).

### W8: The pick in the sheet

- §6.6, and the pick's lane on the timeline (§5.1). Depends on W5 and W7.
- **Accept when:** the section looks like mockups 2 and 3 on both apps; Find and More work; the
  credit is always shown; the no-location line opens the location screen; nothing shows when no
  pick qualifies.
- **Built.** Where it departs from the above, see "As built (W8)" in §5.1, §5.2 and §6.6, and
  the Pixel timings in §6.8. New `TonightViewModel` inputs: `pickInputs` (the pool, the
  faintest-star limit and the showers, through the shared `pickInputs(...)`) and `pick` (the
  app's `TonightPickCache`, §10), wired on both apps, plus `TonightSheet`'s
  `nightMode` and `onSetLocation`. After review the sheet shows before the pick and a warm-up
  replays the block in the background (D151m, §6.6).

### W9: Follow-ups

- Asked for by the maintainer after trying W8. Depends on W8.
- The observing note's icon follows the object's equipment (§6.2, D151n); an add-widget row for
  the Tonight widget at the bottom of the sheet, Android only (§7, D151o); Back from a card or a
  Find started in the sheet returns to the sheet, on both apps (§4.4, D151p).
- **Accept when:** a pool object's note shows the eye, binoculars or telescope its pick chip
  shows, and other notes the eye; the sheet ends with the pitch while no Tonight widget is
  placed and with a quiet "Add widget" once one is; Back from a card or a Find opened from the
  sheet brings the sheet back, and a second Back closes it; a card or search not started in the
  sheet never opens it.
- **Tests:** the equipment-to-icon mapping and its fallback (`EquipmentGlyphTest`); the return
  set by `leave`, consumed by the sheet's card closing (after a see-also too) or its Find ended
  by Back, dropped by another card or search, the search's cancel, `open` and `close`, never set
  from elsewhere, not logged, and keeping the pick while the rest refreshes
  (`TonightViewModelTest`); `ObjectInfo.equipment` from the bundled catalog
  (`BundledCatalogTest`).

## 12. Strings added (English)

All in `shared/ui/src/commonMain/res/values/strings.xml`. Text and meaning are given in the
sections above; this is the checklist.

| Name | Text | Item |
|---|---|---|
| `tonight_header_sunset` | Sunset | W1 |
| `tonight_header_dark` | Dark sky | W1 |
| `tonight_header_sunrise` | Sunrise | W1 |
| `tonight_dark_span` | %1$s – %2$s | W1 |
| `tonight_no_darkness` | No full darkness tonight | W1 |
| `tonight_midnight_sun` | The Sun doesn\'t set tonight | W1 |
| `tonight_polar_night` | The Sun doesn\'t rise today | W1 |
| `tonight_find` | Find | W2 |
| `tonight_quiet_detail` | No planets or events stand out. | W3 |
| `tonight_coming_up_heading` | Coming up | W3 |
| `tonight_in_days` | in %1$d days | W3 |
| `tonight_tomorrow` | tomorrow | W3 |
| `tonight_coming_up_new_moon_detail` | Darkest skies of the month | W3 |
| `tonight_timeline_dark` | Dark | W5 |
| `tonight_timeline_moon` | Moon %1$d%% · rises %2$s | W5 |
| `tonight_timeline_moon_up` | Moon %1$d%% · up all night | W5 |
| `tonight_timeline_moon_sets` | Moon %1$d%% · sets %2$s | W5 |
| `tonight_timeline_description_dark` | Dark from %1$s to %2$s. | W5 |
| `tonight_timeline_description_moon_all_night` | Moon up all night. | W5 |
| `tonight_timeline_description_moon_from` | Moon up from %1$s. | W5 |
| `tonight_timeline_description_moon_until` | Moon up until %1$s. | W5 |
| `tonight_timeline_description_moon_between` | Moon up from %1$s to %2$s. | W5 |
| `object_info_observing_note` | What you\'ll see: %1$s | W6 |
| `tonight_pick_heading` | Tonight\'s pick | W8 |
| `tonight_equipment_naked_eye` | Naked eye | W8 |
| `tonight_equipment_binoculars` | Binoculars | W8 |
| `tonight_equipment_telescope` | Telescope | W8 |
| `tonight_pick_where` | High in the %1$s from %2$s · best around %3$s | W8 |
| `tonight_pick_where_now` | High in the %1$s now · best around %2$s | W8 |
| `tonight_pick_more` | Read more | W8 |
| `tonight_pick_no_location` | Set your location to see tonight\'s pick | W8 |
| `tonight_pick_algol` | Fades to its dimmest around %1$s | W8 |
| `tonight_pick_radiant` | Home of the %1$s, peaking tonight | W8 |
| `tonight_pick_near_moon` | Close to the Moon tonight | W8 |
| `tonight_pick_best` | At its best this month | W8 |
| `tonight_pick_bright_moon` | Bright Moon tonight, so a bright target | W8 |
| `tonight_widget_promo_title` | Keep tonight\'s sky on your home screen | W9 (in `app/src/main/res/values/strings.xml`, beside the Moon row's) |
| `tonight_widget_promo_subtitle` | Tonight\'s best sights at a glance, updated every day | W9 (the same) |

Plus `observing_note` for the 87 pool cards in `info_cards/en.json` (W6).

## 13. Decisions

- **D151a**: sheet only; the widget and the digest are unchanged.
- **D151b**: telescope objects only when nothing else qualifies (§6.4).
- **D151c**: constellations are in the pool, with rotation rules against repetition (§6.4).
- **D151d**: the timeline sits directly under the header (§3).
- **D151e**: `observing_note` is optional info-card data, shown on the card as well as in the
  pick (§6.2).
- **D151f**: the section is called "Tonight's pick", and the bright-Moon reason chip is shown
  (§6.5).
- **D151g**: the observing notes in the pool doc are drafts; the maintainer reviews them before
  W6 merges (pool doc, "Fact checks").
- **D151h**: the pick stays stateless: its history is replayed in 365-night blocks with a
  90-night warm-up, and nothing is stored on the device (§6.4, §6.8). W8 timed it on a Pixel;
  no disk cache (D151m).
- **D151i**: when the 30-night rule has to be relaxed, the object picked longest ago wins, not
  the top scorer (§6.4).
- **D151j**: the shower-radiant bonus is 0.4 (§6.5); the other weights and the pool are
  unchanged.
- **D151k**: on a shower's peak night, a constellation in its `constellationIds` is exempt from
  all three rotation rules; it must still qualify (§6.3) and win on score (§6.4, §6.5, §6.8).
  That includes being the previous night's pick: a shower peak is a big enough event to show
  the radiant two nights running (2 to 4 times a year per place).
- **D151l**: ship with objects returning about monthly (median gap 31 nights); the pool grows
  later under #1493 (§6.8).
- **D151m**: the first pick of a block takes about 1.4 s on a Pixel 9 Pro (§6.8), so the sheet
  no longer waits for it: it shows at once with the pick's space kept, and the pick fills in
  when ready. This changes D149's "held back until loaded" for the pick only. An app-wide
  `TonightPickCache` is warmed in the background after start-up and after a location change,
  on both apps (§6.6). No disk cache.
- **D151n**: the info card's "What you'll see" box shows the eye, binoculars or telescope of the
  object's pick-pool equipment, as the pick's chip does, with the equipment's name as its
  description; the eye when the object has a note but no equipment (§6.2).
- **D151o**: the Tonight sheet ends with an add-widget row for the Tonight widget, on Android
  only, following the Moon card's row: the pitch until one is placed, then a quiet "Add widget".
  Pins log `pin_source` = `tonight_sheet` (§7, §9).
- **D151p**: leaving the sheet for a card or a Find (highlights, the pick, Coming up) remembers
  it, keyed to the object, and Back (or any close of that card) brings the sheet back, once; the
  search bar's cancel button, or another card or search, drops it. Both apps, through
  `MapScreen`'s card and search callbacks (§4.4).
- **D151q**: one Find button style everywhere: the outlined `FindButton` on highlight rows, the
  pick and notices (the pick's was filled, a notice's a plain Search text button). A notice's
  Find resolves its query and acts like a row's Find when it names one object (§4.4).
