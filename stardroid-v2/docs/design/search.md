# Detailed Design: Search rework — find, go to, hold

**Status: "go to" and "hold" built (#1521–#1523); "find" (the search view) reviewed
2026-12-12, its first part (slice D) built, the empty state (slice E) in review (#1533); E2 and F
next.**
Tracks issue #1183 ("Field testing the search functionality": do not build until there is
a proper UX design). No decision number is reserved yet. Progress is in
[Build status](#build-status) at the end.

Mockup: **[`mockups/search.html`](mockups/search.html)**. Open it from a checkout. It
has an interactive phone (drag the sky, switch target, guidance style, ring colours,
Zone B placement, mode, time travel, AR and night) and 19 storyboard frames, numbered
0a–12b below.

## Direction from the maintainer (2026-12-12)

- **v1 consistency is no longer a constraint.** A design that nods towards v1 is welcome
  but not required.
- **A pointer with no search mode, in sensor mode, is worth exploring.** That is the core
  of this proposal.

Second round, after the first mockups (same day). These are decided; the design below
reflects them.

- **Be distinctive.** Don't converge on what every other astronomy app does.
- **Keep v1's centre ring**, without the dim. It is already lightweight. The edge pointer
  is dropped: it is the generic off-screen-arrow pattern.
- **The ring flies to the target.** Once the target is *clearly* in view (not just inside
  the edge), the ring leaves the centre and shrinks around it, leading the eye there.
- **Haptics are fine**, if Settings can turn them off.
- **No time-travel offer for a target below the horizon.** It was arbitrary and added
  complexity.
- **A search ends only when dismissed** (✕). A new search replaces it.
- **Zone B is centred vertically** on the right edge (section below). "Much more
  pleasing."
- **The ring is tinted amber (near) to blue (far)**, the accent colour, not v1's
  red↔blue: v1's red is garish without the dim, and the ring alone keeps enough of v1.

## What shipped before this rework

Search was v1's design, ported closely. (The dialog below is gone since slice D.) Almost every constant in
`shared/ui/.../ui/search/SearchUi.kt` is annotated "v1 …".

1. **`SearchDialog`**: an `AlertDialog` with a text field, an RA/Dec format hint as
   supporting text, and up to 20 prefix-matched suggestions. Nothing is shown until you
   type.
2. **Search mode**:
   - `SearchOverlay` dims the sky to 60% black and puts a pulsing crosshair on the
     target. A centre guide ring and arrow are tinted red when near and blue when far.
   - On "found" the ring *expands*.
   - `SearchControlBar` shows "Looking for / Found", Info and Cancel. The chrome (rail,
     Zone B, HUD, time-travel player) hides for the whole search. Only Cancel or Back
     ends it.
3. `SearchViewModel` (`shared/viewmodels/.../ui/search/`) logs `search` and
   `object_locked` analytics, tracks moving satellites every `TRACK_INTERVAL`, and sets
   the hidden-object search pin (#1402, `SearchPinLayer`). `MapScreen.kt` owns the
   dialog and overlay wiring, and the Back handling (`onSearchStarted` / `onSearchEnded`).
4. Other features that reach search: time-travel presets
   (`timeTravelViewModel.searchTargets` → `searchViewModel.selectById`), Tonight sheet
   **Find**, info-card see-also, and the proposed Check my sky "Show me where" (#1431).

## Problems

From #1183:
- The dim hides what you are looking for.
- The found ring expands *away* from the target.
- The full UI stays after the target is found.

Found since:
- **Search is a mode, not an action.** Everything that wants "point me at X" inherits the
  mode. It hides the chrome, so a time-travel preset arrives with the player collapsed
  (time-travel.md, Build status, Open 1), and the AR shutter covers the search bar's
  buttons (time-travel.md, review findings on #1514).
- **Failed searches dominate.** #1199 measured about 46% of v2 searches failing (31% on
  2.2.0). The causes are typos, things that are not points (Milky Way #1292), asterisms,
  satellite names (#1202), catalog gaps (#1288) and word-prefix-only matching (#971). A
  visual redesign alone will not fix this.
- **The dialog does nothing before you type.** There are no recents (#40), no
  suggestions, and no browsing.
- **Results don't say whether you can see them.** This matters more under time travel:
  an object can be below the horizon or too faint at the chosen time (the lunar-eclipse
  open question in time-travel.md). There is also the "too faint" line from #1402.
- Search → tap → **Track through time** is how an object becomes a time-travel anchor
  (time-travel.md, Part 1), so search speed matters to that feature too.

## Proposal: three pieces instead of a mode

### 1. Find — a search view (frames 1–4, 11)

A full-screen M3 `SearchView` replaces the `AlertDialog`. As in the current dialog, there
is no lazy list inside a popup (see the #1104 note in `SearchUi.kt`).

- **Empty state:**
  - a row of browse chips: Planets, Constellations, Deep sky, Satellites, Meteor
    showers;
  - a one-line coordinates tip, which replaces today's supporting-text hint;
  - **Saved** objects, as result rows with their visibility line (decision 9);
  - **Recent** searches (#40);
  - **Up now**, from the Tonight highlights (D151; decision 1 below).
- **Each result row:** a type glyph, the name with the matched part bold, any alias it
  matched (e.g. "α Orionis"), what the object is, and a **visibility line with a status
  dot**. The visibility states are: up now / passes soon / below the horizon / too
  faint (#1402).
- **As built (slice D):**
  - *What it is* is the card's curated subtext where there is one ("Moon of Jupiter"),
    else the type's name ("Diffuse nebula"). The mockup's "in Orion" is dropped: the
    catalog has no constellation membership. Equipment ("binoculars") is not shown.
  - *Up* gives the way to face and how high: "Low in the west" (under 20°), "In the
    south-east" (under 50°), "High in the north" (under 75°), "Overhead". *Too faint* is
    "Up, but too faint for your sky", judged by the map's own limit toward the object
    (`SkySettings.limitToward`), as the card and the search pin judge it. *Below* is "Rises
    at 21:14" or "Below the horizon" (decision 5). A satellite gives its next good pass,
    "Passes at 19:42" within a day or "Next pass Wed 7:42 PM", and no line when no pass is
    known (the elements may be too old to time one).
  - The dot is green for up, amber for a pass coming and grey otherwise; night mode's
    status palette keeps "up" the brightest.
  - The visibility logic is pure common code (`SearchVisibility`, unit-tested); the
    matched-part bold is `SearchMatch`, which matches word starts as the catalog does.
  - The view is not a dialog: it is drawn in the map's own composition, so the list can be
    lazy without the #1104 crash.
- **As built (slice E):**
  - The chips sit under the field, in the rail's layer icons, and scroll sideways. Once one
    is on, it is the only chip shown, with ✓ (frame 2b); a tap turns it off. A query and a
    chip together list the query's matches in that category; typed coordinates ignore the
    chip. Browsing works out each row's visibility off the main thread. Constellations also
    takes the asterisms no layer draws (the Summer Triangle); those drawn as deep-sky objects
    (M73, the Coathanger) stay under Deep sky, and their rows take the deep-sky icon.
  - **Recent** is a row of chips (↺ and the name) under a heading with **Clear** at its end.
    Objects are stored by id with their name, and shown under the current language's name;
    a satellite keeps the name it was stored with. Coordinates are named as the target chip
    names them. Entries are kept in the settings DataStore (`SearchLists`, one JSON key per
    list), so Saved can sit beside them.
  - **Up now** lists the Tonight highlights' objects at the map's time, one row per object
    (the Moon can be the target of several highlights), at most four.
  - The tip reads "Tip: you can also type coordinates, like **5h35m −5**" and replaces the
    old supporting-text hint. It sits first, under the chips: at the bottom it was often
    under the keyboard, and it's for someone about to type.
- **As built (slice E2, decision 9):**
  - **Saved** sits above Recent: the three most recently saved, as result rows with the
    visibility line, then **All n** at the heading's end when there are more than three. The
    order is newest saved first, not what is up first, so the list doesn't move about through
    the night. Before anything is saved it shows one line, "Tap the bookmark on any info card
    to save it here.", since the card is the only way in.
  - **All n** swaps the empty state for the whole list, headed Saved, as a browse chip swaps
    in its category. Back, the field's ←, typing or a chip leave it.
  - The store is `SearchLists.saved`, beside Recent, with no cap. A saved satellite that
    isn't tracked now (the feature off, its elements gone) keeps its row under the name it
    was saved with.
  - The card's bookmark is described in `info-card-visual-refresh.md` (V14). Every card the
    app opens has it, on the map, in the gallery and on iOS; the warm welcome's sample card
    doesn't.
- **ⓘ on each row** opens the card without going to the object. A card opened from the
  search view offers **Find**, which goes there.
- **Near misses** show "No match for 'betelguese'. Did you mean:" with the close
  spelling. This needs fuzzy matching in the catalog query; today it is FTS prefix
  matching only.
- **Typed coordinates** become a result row ("RA 05h 35m, Dec −5°"), followed by **Near
  there** objects. As built, the row is labelled as the chip names the target ("5h 35m,
  -5.0°"), and Near there lists the named stars and deep-sky objects within 5°, nearest five
  first, each with its distance.
- **While time travelling:** a band reads "Searching the sky on <date>", and visibility
  is computed for that time.

### 2. Go to — the ring, or a slew (frames 5–8b, 9)

**Sensor mode:**
- No dim, no mode, and the chrome stays.
- **v1's centre ring and arrow** (frame 5): the arrow points the way to turn, the angle
  sits under the ring, and the tint runs from the accent amber (near) to blue (far).
  Today's `SearchUi.kt` already draws the ring in v1's red↔blue; the change is the
  colours, removing the dim and the control bar. Night mode stays flat red, as today, so
  there the angle carries the distance. v1 sized the ring at a fifth of the short screen
  side; it is now a fixed 58 dp with the mockup's narrower arrow, so it doesn't grow on a
  tablet.
- **Not yet** (frame 6): a target that is on screen but near an edge doesn't count. The
  ring stays in the centre and points at it.
- **Arrival** (frames 7, 7b): once the target is *clearly* in view, the ring leaves the
  centre and flies to it, shrinking from 58 to about 20 dp over about 650 ms and picking
  up v1's crosshair ticks as it lands. One haptic tick on landing, and the first landing
  of a search is logged (open question 5). It pulses for about 2.5 s, then holds still.
  This replaces today's ring that expands *away* from the target.
- **"Clearly in view"** is a smaller box than the screen: the mockup uses the middle 56%
  of the width, and from 15% below the top to clear of the chip. Losing the target is
  judged against the whole screen, so a target drifting outwards doesn't make the ring
  flicker.
- **Look away:** once the target leaves the screen, the ring flies back to the centre
  (about 400 ms) and points again.
- **Behind you:** past about 135° the chip's words switch to "Behind you".
- **Below the horizon** (frame 8): the arrow points down, the search pin draws the
  object, and the chip says "Below the horizon". Nothing else.
- **Haptics:** a new Settings switch, on by default. v2 has no haptics today, so this is
  the first; later haptics should share the switch.

Frame 5b keeps the dropped **edge pointer** for the record.

**Manual mode:** the map **slews** to the target, using the same glide as time travel's
"glide home". The ring closes in and the chip holds. If you drag the target out of view,
the ring returns to the centre and points.

### 3. Hold — one chip (all Go frames)

- The chip reads: crosshair glyph · **name** · status in words ("Up and to the left ·
  75°" / "In view" / "Below the horizon") · ⓘ · ✕.
- Once the object is settled in view it compacts to name · ⓘ · ✕.
- Tapping the chip body opens the info card. ✕ ends the search, as does Back (as it
  does today). Nothing ends it on its own, and opening another object's card doesn't
  either. A new search replaces the target.
- **Placement rule:** the chip sits directly above whatever owns the bottom edge, centred.
  That is nothing (18 dp up), the expanded time-travel player (above it), or the AR
  shutter (above it). It never covers them, and it does **not** auto-hide with the
  chrome.
- **As built:** the controls and notices that can own the bottom edge (Zone B, the AR
  shutter, snackbars) report their real bounds to a `BottomEdgeTracker` with
  `Modifier.claimsBottomEdge`, and the chip sits a gap above the highest one that overlaps it
  sideways and ends in the screen's lowest quarter. A column centred on the side edge
  therefore claims nothing. The time-travel player joins by adding the same modifier when it
  moves to the bottom. "Below the horizon" is judged against the live zenith and wins over
  "In view".

### Zone B, centred vertically (decided, frames 10, 12, 12b)

The mockup moves Zone B (Search, Time travel, Night, Auto/Manual, ⋮) from the bottom
edge to a column on the right edge, **centred vertically** to mirror the layer rail.
It used to be a bottom-right row in portrait and a bottom-anchored right column in
landscape (`ActionCluster` in `MapChrome.kt`; placement in `map-hud.md`).

- The bottom edge is then left for whatever is happening now: the search chip, the
  time-travel player, the AR shutter. None of them has to stack on Zone B (12b shows
  the bottom-anchored column riding up on the player, with the chip squeezed beside it).
- Two centred side columns framing the sky is closer to v1 (one button, centred on the
  right) and less like the bottom toolbars other apps use.
- Cost: the columns take about 110 dp from the middle band of a portrait screen, where
  labels near the edges can fall under them. The chrome auto-hides, which softens it.
- The HUD stays top-right; the centred column doesn't reach it.
- Landscape: the rail uses most of the height on the left edge (D57's budget), but Zone B's
  five buttons (about 256 dp) sit on the other edge. Only the HUD and AR panel contend for
  the room above the column, and they step left of it when it is short.

It is a chrome change in its own right: `map-hud.md`'s placement section (noted there)
and `shutterBottomPadding` change with it.

### How this resolves time-travel.md's open question 1

That question proposed: "in manual mode just slew, with no search UI; in sensor and AR
mode keep only the arrow, with a dismissible label above the player." This design is
that proposal, made general and applied to every search, with the ring as "the arrow".
Presets keep their `searchTarget` (D50) and call the same go-to. Nothing hides the chrome, so the player
stays expanded (frame 10) and the AR shutter stays clear (frame 12).

## Nods to v1

- v1's centre ring and arrow are the guidance, with its near/far tint in the accent
  colour.
- The ring lands as v1's crosshair glyph (a ring with four ticks).
- The pulse continues until the target settles.
- Zone B centred on the right echoes v1's single right-hand button.

## The search view: decided (2026-12-12)

The maintainer reviewed frames 1–4 and 11 and took these recommendations.

1. **Up now** reuses the Tonight highlights (D151), capped at about four rows. Tonight's
   **Find** opens the same go-to.
2. **The Search button while a target is held** opens the view with an empty field; the
   held target is first in Recent. A new search replaces it. (The alternative was the
   target's name pre-filled and selected.)
3. **Constellations and asterisms** (the catalog has asterisms, e.g. the Summer Triangle)
   go to their centre point. "Frame this region" (Milky Way #1292, sky-legibility §4.4,
   §6.2) is later work: #1525.
4. **Browse chips are filters** (frame 2b). With nothing typed, a chip lists its
   category, what is up now first, then by brightness. With text typed, it narrows the
   results; the chips stay visible while typing, and the selected one shows ✓ and clears
   on a tap. Deep sky is the Messier objects and the curated objects when browsing, the
   whole catalog when filtering a query. The Satellites chip shows only when the
   satellites flag is on.
   The chips, and the type glyphs on result rows, use the layer icons from the rail and
   Layers sheet (`ic_layer_*`), so a category looks the same everywhere.
5. **Below the horizon:** a row reads "Rises at 21:14" when the object rises within 24
   hours, otherwise "Below the horizon".
6. **Recent:** the last eight searches, coordinates included, kept on the device, with a
   **Clear** link.
7. **Analytics:** the `search` event gains a `search_source` parameter: `typed`, `recent`, `browse`,
   `up_now`, `saved` or `did_you_mean`. Not a bare `source`, which reads as GA4's traffic
   source. Fixed values, no user text; `PRIVACY_POLICY.md` changes with it. It is what will show whether the failed-search rate (#1199) drops.
   As built, a search that doesn't come from the search view (a time-travel preset,
   Tonight's Find, a card's see-also or Find outside the view, a deep link) has no `source`,
   so those searches can be told apart from typed ones.
8. **Did you mean** shows only when nothing matches (frame 3), not under real matches.
9. **Saved objects (favorites)** (added by the maintainer). A **bookmark** button in the
   info card's header adds or removes an object; that is the only place to change it.
   Not a star: in a star map a hollow star reads as "this is a star", the Stars layer
   icon was drawn to dodge it (D83), and Support uses a star for GitHub. Not a heart:
   Support uses one for Buy Me a Coffee. The bookmark is unused in the app and unlike
   anything in the sky, and it names the section: **Saved**, not Favorites. The search
   view's empty state shows a **Saved** section above Recent (frame 1): result rows with
   the visibility line, so it doubles as "is anything I saved up?", the first few and
   then **All n** (as built: three, newest first; All n opens the whole list in the view).
   Kept on the device, like Recent. Picking one logs `search` with `search_source` `saved`;
   adding or removing logs `bookmark_set_ev` (`object_name`, `on`), with the privacy-policy change.

Slice E's questions, answered the same day:

10. **What goes in Recent:** every go-to except a time-travel preset's: picks in the view,
    Tonight's Find, and a card's Find or see-also. A preset aims on its own; nobody searched
    for it.
11. **The Planets chip** lists what the Solar system layer draws: the Sun, the Moon, the
    planets and Pluto (not Earth). Narrowing a query keeps the same bodies.
12. **Chip order after "up now first":** brightness for planets and deep sky; constellations
    and satellites A–Z; meteor showers by how soon they peak, the next one first.
13. **Up now while time travelling** is the highlights at the travelled time. Satellite passes
    come from the real now, so only those that fall in the travelled night are kept, which is
    none unless the trip is short.

## Open questions

1. ~~**Zone B in landscape**~~ Resolved in slice A: the column is about 256 dp, and the rail
   is on the other edge, so the two never meet. On short screens the HUD and AR panel step
   left of the column when the room above it is too small (`map-hud.md`, Placement).
2. **Category words** ("meteor shower", "galaxy", "solar system", "white hole"): people
   type kinds of things, not objects. Options from slice F: match the catalog's translated
   type names and list objects of that type; send them to E's browse chips; or special
   answers (a line for "white hole"). Undecided.

Also from slice F (2026-12-12): the Milky Way (#1292) is a search-only object
(`dso/milky_way`) centred on the galactic centre with a 90° search field of view, the widest
manual mode allows; #1525 covers framing regions properly. Fixed catalog gaps (#1288) are added
in failed-search order; exoplanets are left out, as the catalog has no exoplanet type.

Foreign-language failures, sized in GA4 the same day: #1201 fixed what it targeted. What
remains is mostly local names missing from locale files, and romanized Indian names typed on
English devices (which want an `en-in` file, not `en.csv`). Two causes are not aliases:
announcement searches carry an English name, so they fail in every translated locale, and
D33 hides English names typed on non-English devices.

## Release plan (2026-12-12)

Dawn (2.6.0) is in beta from `release/2.6.0` and frozen except for minor fixes, which are
cherry-picked from master. Search merges to master as it is built and ships as the next
release, cut from master once D–F are in. The time-travel rebuild (#1512–#1514) stays
unmerged until that release branch is cut, then merges for the release after. No feature
flags: both rework existing UI, so a flag would mean keeping two versions in `MapScreen`.
If F lags, it can move to the time-travel release without one (it changes matching, not
the screens).

## Slicing

A, B and C are built (see Build status). D–F follow, decided above.

- **A. Zone B centred.** `ActionCluster` becomes a vertically centred right-edge column in
  both orientations, mirroring the rail. Move whatever kept clear of the old bottom row
  (`shutterBottomPadding`, snackbar and player insets, the chrome tour's targets) and
  update `map-hud.md`'s placement section. Check landscape on a short screen against the
  rail's D57 budget.
- **B. The ring.** In `SearchOverlay`: no dim; tint from the accent amber (near) to blue
  (far), night mode flat red as today; the ring flies from the centre to the target once
  it is clearly in view and lands with the crosshair ticks; flies back when the target
  leaves the screen; pulse about 2.5 s after landing, then still. The "clearly in view"
  and "lost" tests (with hysteresis) are pure functions in `SearchGeometry`, unit-tested;
  they replace `isTargetFound`. The ring's timing is a pure state machine
  (`RingGuidance`), also unit-tested. v1's pulsing crosshair no longer sits on the target
  while seeking: the ring becomes it on landing. A haptic tick on landing
  (`LocalHapticFeedback`, common code; Compose's iOS host maps it to UIKit's feedback
  generators), behind a new **Haptic feedback** setting, on by default. Landing also logs
  `search_target_reached_ev` (open question 5). Expose the guidance phase (seeking,
  landing, held, settled) so the chip can compact; it is `SearchRingState.phase`, hoisted
  to `MapScreen` and keyed on the search's `SearchTarget.session`, so a new search of the
  same object starts afresh.
- **C. The chip; the chrome stays.** `SearchControlBar` gives way to the chip (crosshair
  glyph, name, status in words, ⓘ, ✕; compact once settled). Searching no longer hides
  the chrome, and the chip does not auto-hide with it. The chip sits above whatever owns
  the bottom edge, computed from the real insets rather than hard-coded, so A's move
  flows through. Status words ("Up and to the left · 75°", "Behind you", "In view",
  "Below the horizon") come from a pure, unit-tested function in `SearchGeometry`. Back
  and ✕ end the search; nothing else does. Manual mode slews to the target (the glide
  time travel uses). Time-travel presets must arrive with the player expanded, and the
  AR shutter must stay clear.
- **D. Find, part 1** (built, see Build status): the full-screen search view replacing `SearchDialog` (frames 2, 4,
  11); result rows with type glyph, matched part bold, matched alias, what it is, and the
  visibility line and dot (decision 5; at the travelled time when travelling, with frame
  11's band); ⓘ opens the card without going there; typed coordinates as a result row
  with **Near there**. Adds `search`'s `search_source` parameter (`typed` here) and the
  privacy-policy change for all its values (decision 7). Leaves slots for E's empty state
  and F's near misses.
- **E. Find, part 2** (stacked on D): the empty state (frame 1): Recent (#40, decision
  6), Up now (decision 1), the browse chips (decision 4), the coordinates tip; the
  Search button's empty-field behaviour (decision 2). `search_source` values `recent`, `up_now`,
  `browse`.
- **E2. Saved** (decision 9; stacked on E): the info card's bookmark button (and
  `info-card.md`), the store, the Saved section and its **All n** list, `search_source` `saved`
  and `bookmark_set_ev`.
- **F. Matching** (from master, in parallel): fuzzy did-you-mean over the catalog's
  names, substring matching (#971), the #1199 aliases; works on both platforms' catalog.
  Then, on top of D, frame 3's near-miss section (decision 8) and `search_source`
  `did_you_mean`.

B and C both edit the search block of `MapScreen.kt` and `SearchGeometry`; whichever
merges second resolves the conflict and wires B's guidance phase into C's `compact`
(until then C compacts after about 2.5 s on screen). A and C meet at the bottom edge the
same way. B's overlay takes the bottom edge's owner as `bottomInsetPx` (today the search
bar's measured top), so C passes the chip's instead. New strings are English only;
translations happen at release. A and C keep the analytics events' shape; B adds one,
`search_target_reached_ev`, and updates `PRIVACY_POLICY.md` for it; D changes `search`
(decision 7).

The time-travel rebuild (time-travel.md, Build status: #1512–#1514) goes out after this
work and rebases onto it: its open question 1 is answered by C.

## Related issues

#1183 (umbrella), #1402 (hidden-object pin, done), #40 (history), #971 (substrings),
#1199 (failed searches, analytics), #1292 (Milky Way), #1202 (satellite terms), #1288
(catalog gaps), #1431 (Check my sky arrow), #1311 (landscape bar, closed), #1104 (iOS
dialog crash, closed).

## Build status

Started 2026-12-12. Delete this section once A–C have merged and anything open has moved
into the design above.

Each slice runs as a Claude Code agent in its own Herdr pane (tab "search build"), in its
own worktree, branched from `master`. Each runs `./gradlew check`, opens a PR, and then
runs `battle-of-the-bots` on it.

| Slice | Agent (model) | Worktree | Branch | PR |
|---|---|---|---|---|
| A. Zone B centred | `zoneb` (Sonnet) | `.worktrees/stardroid-gamma` | `feature/zone-b-centred` | #1521 |
| B. The ring + haptics | `searchring` (Opus) | `.worktrees/stardroid-eta` | `feature/search-ring` | #1523 |
| C. The chip; chrome stays | `searchchip` (Sonnet) | `.worktrees/stardroid-zeta` | `feature/search-chip` | #1522 |
| D. The search view | `searchview` (Opus) | `.worktrees/stardroid-lambda` | `feature/search-view` | #1528 |
| E. Empty state, chips | `searchempty` (Opus) | `.worktrees/stardroid-gamma` | `feature/search-empty-state` | #1533 |
| E2. Saved | `searchsaved` (Opus) | `.worktrees/stardroid-eta` | `feature/search-saved` | #1537 |
| F. Matching | `matching` (Opus) | `.worktrees/stardroid-mu` | `feature/search-matching` | #1527 |

D–F run in the herdr tab "search find". #1521, #1522 and #1523 (A–C) merged 2026-12-12.

**The D/F seam.** #1527 (F) and #1528 (D) conflict in `RoomCatalogRepository.kt`, and
once merged, F's new queries fail KSP. Whichever merges second: D's new `SearchHit` fields
(`primaryName`, `type`, `typeName`, `layerKind`, `magnitude`) go into F's shared
`toSearchHits`, which loads the display names itself with `dao.namesFor`, so did-you-mean
rows get them too. F's `searchJoinedNameRows` and `nameRowsFor` also select `o.type`.
A worked resolution is the local test build in `.worktrees/stardroid-iota` (commits
`04cf1b16d` and `7d22732eb`; never push it), installed on the Pixel 5 on 2026-12-12 with
AR and sharing forced on.

### State on 2026-12-12 (end of first session)

- **#1521 (A):** review converged; device-tested by the maintainer on a Pixel 5 in both
  orientations: looks good. Ready to merge.
- **#1522 (C):** in battle-of-the-bots. Device-tested on the Pixel 5 (with #1521): the
  chrome staying up works, and manual mode can now be switched on mid-search, which the
  maintainer wanted. AR untested (flag off in that build).
- **#1523 (B):** in battle-of-the-bots. Adds `search_target_reached_ev` (`object_name`,
  `mode`, `seconds_to_reach`), fired once per search when the ring first lands, with the
  privacy-policy update. `object_locked_ev` is unchanged: despite its name it fires when a
  target is *picked* (v1 and v2 alike). After release, register `seconds_to_reach` as a GA4
  custom metric.
- **Merge order and the seam:** #1522 and #1523 conflict in `MapScreen.kt`, `SearchUi.kt`
  and `SearchGeometry.kt`; whichever merges second resolves it. A worked resolution is the
  local test merge below: the chip's `found` becomes `searchRing.phase.onTarget`; `compact`
  becomes `phase == GuidancePhase.SETTLED && status.kind == IN_VIEW` (drop
  `rememberChipCompact`); the chip reports its top through `onGloballyPositioned` into the
  ring's `searchBarTopPx` (the ring's `bottomInsetPx`); `targetStatus` uses
  `separationDeg()` (the ring removed `normalizedSeparation`); `TargetStatus` moves after the
  `SearchGeometry` object; keep the chip's `drawCrosshair`.
- **Test build:** the maintainer device-tested a local merge of all three PRs (with AR and
  sharing forced on) on the Pixel 5; done, and the worktree was reset on 2026-12-12. #1523
  carries the same B/C resolution, plus ktlint fixes.
- **#1528 (D):** merged with master after #1527 (F), resolving the seam above as in the
  test build. Device-tested on the Pixel 5 (portrait, landscape, light, night, time travel);
  satellites untested on the device (flag off in that build).
- **To revisit:** whether search should carry an ARR brand glyph (the chip's crosshair is
  v1's design drawn in code, so GPL); the maintainer will come back to this.

### State on 2026-12-13

A–D and F are merged. Still open, each with its review loop converged (no blockers):

- **#1533 (E):** empty state, Recent, Up now, browse chips. Two iterations; CI green.
- **#1537 (E2):** Saved. Stacked on #1533, so merge it after #1533 with the merge-async
  REST endpoint, not `gh pr merge`.
- **#1529:** catalog: the Milky Way (#1292) and the #1288 gaps. Three iterations; CI green.
  The foreign-language alias proposals were reported, not built, and await the maintainer.
- **#1536:** an announcement's search names its object by catalog id. **Conflicts with E**
  in `SearchViewModel.kt`: keep E's `selectById` (its `source`, `addToRecent` and the
  dead-Recent drop) but look the hit up through #1536's `knownHit`, which replaces E's
  `hitFor` + `trackedSatelliteHit` pair there; keep both sides' other helpers (E's
  `recordRecent`/`guardedStore`, #1536's `findAnnounced`/`resolveAnnounced`/`knownHit`).
- **Test build:** a local merge of master + #1537 (with #1533) + #1529 + #1536 in
  `.worktrees/stardroid-iota` (commit `17b7f75f6`; never push it), with AR and sharing
  forced on, installed on the Pixel 5 on 2026-12-13 for the first device test of E and E2.

To resume after losing context: `herdr agent list` shows the agents if the tab still
exists; otherwise check each branch and its PR (`gh pr list --head <branch>`), and pick up
whatever is missing: finish the code, open the PR, or run `battle-of-the-bots` on it.
