# Detailed Design: Search rework — find, go to, hold

**Status: BUILDING "go to" and "hold"; "find" (the search view) not yet reviewed.**
Tracks issue #1183 ("Field testing the search functionality": do not build until there is
a proper UX design). No decision number is reserved yet. Progress is in
[Build status](#build-status) at the end.

Mockup: **[`mockups/search.html`](mockups/search.html)**. Open it from a checkout. It
has an interactive phone (drag the sky, switch target, guidance style, ring colours,
Zone B placement, mode, time travel, AR and night) and 18 storyboard frames, numbered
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

## What ships today

Search is v1's design, ported closely. Almost every constant in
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
  - **Recent** searches (#40);
  - **Up now**, which should reuse the Tonight highlights (D151) and is open question 4;
  - a one-line coordinates tip, which replaces today's supporting-text hint.
- **Each result row:** a type glyph, the name with the matched part bold, any alias it
  matched (e.g. "α Orionis"), what the object is, and a **visibility line with a status
  dot**. The visibility states are: up now / passes soon / below the horizon / too
  faint (#1402).
- **ⓘ on each row** opens the card without going to the object.
- **Near misses** show "No match for 'betelguese'. Did you mean:" with the close
  spelling. This needs fuzzy matching in the catalog query; today it is FTS prefix
  matching only.
- **Typed coordinates** become a result row ("RA 05h 35m, Dec −5°"), followed by **Near
  there** objects.
- **While time travelling:** a band reads "Searching the sky on <date>", and visibility
  is computed for that time.

### 2. Go to — the ring, or a slew (frames 5–8b, 9)

**Sensor mode:**
- No dim, no mode, and the chrome stays.
- **v1's centre ring and arrow** (frame 5): the arrow points the way to turn, the angle
  sits under the ring, and the tint runs from the accent amber (near) to blue (far).
  Today's `SearchUi.kt` already draws the ring in v1's red↔blue; the change is the
  colours, removing the dim and the control bar. Night mode stays flat red, as today, so
  there the angle carries the distance.
- **Not yet** (frame 6): a target that is on screen but near an edge doesn't count. The
  ring stays in the centre and points at it.
- **Arrival** (frames 7, 7b): once the target is *clearly* in view, the ring leaves the
  centre and flies to it, shrinking from 58 to about 20 dp over about 650 ms and picking
  up v1's crosshair ticks as it lands. One haptic tick on landing. It pulses for about
  2.5 s, then holds still. This replaces today's ring that expands *away* from the target.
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

### Zone B, centred vertically (decided, frames 10, 12, 12b)

The mockup moves Zone B (Search, Time travel, Night, Auto/Manual, ⋮) from the bottom
edge to a column on the right edge, **centred vertically** to mirror the layer rail.
Today it is a bottom-right row in portrait and a bottom-anchored right column in
landscape (`ActionCluster` in `MapChrome.kt`; placement in `map-hud.md`).

- The bottom edge is then left for whatever is happening now: the search chip, the
  time-travel player, the AR shutter. None of them has to stack on Zone B (12b shows
  the bottom-anchored column riding up on the player, with the chip squeezed beside it).
- Two centred side columns framing the sky is closer to v1 (one button, centred on the
  right) and less like the bottom toolbars other apps use.
- Cost: the columns take about 110 dp from the middle band of a portrait screen, where
  labels near the edges can fall under them. The chrome auto-hides, which softens it.
- The HUD stays top-right; the centred column doesn't reach it.
- Needs a landscape check: the rail already uses most of the height there (D57's
  budget), and Zone B's five buttons are about 250 dp.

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

## Open questions

1. **Zone B in landscape:** check that five centred buttons fit beside the rail's D57
   budget on short screens.
2. **Up now source** (search view, later): Tonight highlights (D151) or a separate up-now
   list? Tonight's **Find** should open this same go-to.
3. **The Search button while a target is held:** reopen with the target's name or empty?
4. **Things that aren't points:** Milky Way (#1292), asterisms and constellations
   (sky-legibility §4.4, §6.2) need a "frame this region" target, not a point.
   Probably later work.
5. **Analytics:** `search` / `object_locked` events change shape (e.g. a "did you mean"
   accepted, the browse chip used). Any change must update `PRIVACY_POLICY.md` per
   AGENTS.md.

## Slicing

A, B and C are being built now (see Build status). D–F wait for the maintainer to review
the search view (frames 1–4, 11).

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
  they replace `isTargetFound`. A haptic tick on landing (`LocalHapticFeedback`, common
  code), behind a new **Haptic feedback** setting, on by default. Expose the guidance
  phase (seeking, landing, held, settled) so the chip can compact.
- **C. The chip; the chrome stays.** `SearchControlBar` gives way to the chip (crosshair
  glyph, name, status in words, ⓘ, ✕; compact once settled). Searching no longer hides
  the chrome, and the chip does not auto-hide with it. The chip sits above whatever owns
  the bottom edge, computed from the real insets rather than hard-coded, so A's move
  flows through. Status words ("Up and to the left · 75°", "Behind you", "In view",
  "Below the horizon") come from a pure, unit-tested function in `SearchGeometry`. Back
  and ✕ end the search; nothing else does. Manual mode slews to the target (the glide
  time travel uses). Time-travel presets must arrive with the player expanded, and the
  AR shutter must stay clear.
- **D. Find, part 1:** the search view, result rows with visibility (at the travelled time
  when travelling), ⓘ, coordinates as a result.
- **E. Find, part 2:** recents (#40), Up now, browse chips.
- **F. Matching:** did-you-mean / fuzzy matching, substrings (#971), and the #1199 aliases.

B and C both edit the search block of `MapScreen.kt` and `SearchGeometry`; whichever
merges second resolves the conflict and wires B's guidance phase into C's `compact`
(until then C compacts after about 2.5 s on screen). A and C meet at the bottom edge the
same way. New strings are English only; translations happen at release. Analytics events
keep their shape, so `PRIVACY_POLICY.md` is unchanged.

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
- **Test build:** `.worktrees/stardroid-iota`, detached, local-only merge of all three PRs
  (heads `0471e8348`, `489887c2e`, `36190a934`) at `6c984aa98`, with **AR forced on**
  in `MapRoute.kt` (marked "LOCAL TEST BUILD ONLY"; never push it). Installed on the Pixel 5
  for the maintainer to test the ring, AR and haptics. Reset the worktree with
  `git -C .worktrees/stardroid-iota switch --detach origin/master` when done.
- **To revisit:** whether search should carry an ARR brand glyph (the chip's crosshair is
  v1's design drawn in code, so GPL); the maintainer will come back to this.

To resume after losing context: `herdr agent list` shows the agents if the tab still
exists; otherwise check each branch and its PR (`gh pr list --head <branch>`), and pick up
whatever is missing: finish the code, open the PR, or run `battle-of-the-bots` on it.
