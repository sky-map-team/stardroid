# Detailed Design: Time Travel — anchors, scrubbing, and trails

**Status: PROPOSED, anchors implemented** — a redesign of the shipped time-travel feature
(D42, polished in D50 and D53). The ground and sky anchors (Part 1) are built; object
anchors and everything else here are still proposed. The open questions are collected at
the end and the decisions entry is reserved as **D112**.

Four interactive mockups accompany this doc:

- **[`mockups/time-travel.html`](mockups/time-travel.html)** — the four concepts compared
  side by side: the scrubber, the anchor set, trails, and the shipped ladder for
  reference. Use this one to understand *what* is being proposed.
- **[`mockups/time-travel-chrome.html`](mockups/time-travel-chrome.html)** — the bottom-anchored
  player, fling-to-play, the ladder as a menu, the popular-dates sheet, and an explicit pixel
  budget. Use this one to understand *how much screen it costs*. Superseded on the player's
  controls (2026-12-15, #1601): the speed menu opens on a tap, not a long press; an exit ✕
  replaces Now; the track has its own row; and the collapsed chip sits at the bottom. The
  built player is the reference for those.
- **[`mockups/trails.html`](mockups/trails.html)** — trails and reference frames: the two
  frames on a live sky, the star-collapse case, the rotation machinery, and the info-card
  affordance. Use this one for Part 3.
- **[`mockups/trails-management.html`](mockups/trails-management.html)** — finding and
  clearing trails: four options compared on the same three live trails, with a verdict.

All three run a live simplified sky simulation (real sidereal rotation, rise/set geometry,
twilight from true solar altitude, lunar phase; circular coplanar planet orbits) so the
concepts demonstrate themselves rather than being described. The anchor and frame math in
the mockups is the real math — see "What the mockups verify" below.

## The problem

Three complaints, one root cause.

**Reaching a time is laborious.** The common question is "what will be up in the next few
hours?" Answering it today means: open the dialog → set a date → set a time → Go, or
travel and then work the speed ladder — accelerate, watch, decelerate, overshoot, reverse,
creep back. The ladder is a *transport* control (a tape deck) being used to answer a
*position* question.

**What stays still when time moves was never decided.** It falls out of an implementation
detail. `MapViewModel._camera` holds `lineOfSight`/`up` as **geocentric** vectors:

- In **manual mode** nothing rewrites those vectors as the clock ticks, so **RA/Dec is
  pinned** and the horizon slides across the screen.
- In **sensor mode** the clock-bus collector updates the local frame and re-resolves the
  last sensor sample against it every tick, so **alt/az is pinned** and the stars wheel
  past.

Neither behavior was chosen, and manual mode's is the wrong default: "what will be over
that tree at 10pm?" is a ground-frame question, and manual mode answers it in the sky
frame.

**Motion is invisible.** You can watch the sky move, but you cannot see the *path*
anything takes — where a planet rises, where it transits, whether it clears the roofline.

## What we're building

1. **A time scrubber** — a position control that doubles as an information display, with
   playback started from it by a fling (or the play button) and pinned at a named speed.
2. **An explicit anchor** — ground / sky / object, exposed in manual mode only, defaulting
   to ground.
3. **Trails** — the path an object takes, drawn in a chosen frame. **A standalone
   feature**: it works in real time, in sensor mode, with no time travel involved.
4. **A re-housed player** — collapsed to a chip at rest, expanding at the bottom of the
   screen to a readout, a row of controls and the track; the ladder and the popular-dates picker both move to menus that
   cost no permanent pixels.

## Part 1 — The anchor

### The three anchors

| Anchor | Camera holds | What moves | Answers |
|---|---|---|---|
| **Ground** (alt/az) | Horizon + compass | Stars, Sun, planets wheel past | "What will be over that tree at 10pm?" |
| **Sky** (RA/Dec) | The stars | The horizon sweeps | "How do planets drift against the constellations?" |
| **Object** | A chosen body | Everything else, relative to it | Retrograde loops, elongations, the Moon's march |

The Sun and Moon are available as *camera* anchors. Note that the Sun is deliberately
**not** offered as a *trail* frame — see Part 3 for why the two diverge.

**Ground is the default while time travelling**, in both manual and sensor mode. It matches
physical intuition and it is what sensor mode already does. Outside time travel nothing
changes: manual mode keeps holding RA/Dec as it does today, so an object you have zoomed in
on does not drift off screen.

### Why sensor mode gets no choice

In sensor mode the camera is a *function* of device orientation — the phone's orientation
**is** an alt-az measurement, so the camera is pinned to the ground by physics. There is
no degree of freedom to expose. Sky-anchoring there would rotate the map away from where
the phone points: aim at a tree, travel six hours, and the app claims that tree is
somewhere else in the sky, breaking the one promise auto mode makes.

So the anchor control is **manual-mode only**, and greys out in sensor mode with a short
explanation. Switching auto → manual mid-travel **inherits ground**, so the sky behaves
consistently across the mode switch and sky-anchoring is always opted into deliberately.

### Object anchors are universal, not a curated list

The mechanism needs one thing per tick: the target's direction at time *t*. Every catalog
object can answer that — a star or DSO returns a constant `RaDec`, a solar-system body
goes through `Ephemeris`. A curated list would be the same code with an arbitrary filter
bolted on, plus a permanent argument about its membership.

Therefore: **capability is universal, prominence is not.**

- **Sun and Moon are hardcoded** in the anchor menu — everyone wants them and neither
  should require a search first.
- **Everything else arrives through selection.** The object info card (D45) gains a
  **Track through time** action, so "track Betelgeuse" is search → tap → track. The menu's
  last slot shows whatever was last selected.

Most of the universe is a dull thing to track, and the failure is quiet rather than loud:
anchor to a fixed star and you have re-created sky-anchoring with extra steps. That earns
a hint, not a restriction. The interesting targets are the ones that move.

### What exactly stays fixed

Not the target centred — that yanks the camera every tick and prevents looking at
something *near* the object while it tracks. Instead, when the anchor engages, record the
rotation from the target direction to the current line of sight, and re-apply it each
tick. Engage while centred and it stays centred; engage off to one side and it stays off
to one side. This makes "anchor the Sun, watch where Venus will be" work.

Two consequences:

- **Roll must rotate with it.** The `up` vector rotates by the same delta rotation rather
  than re-levelling, or the field twists relative to the object being held still. Object
  anchors therefore **suppress the auto-level spring** (`levelJob`) while engaged — a small
  interaction with existing behavior, not a new mechanism.
- **The camera can go below the horizon.** Track the Sun forward twelve hours and you are
  staring at the ground. This should not be prevented — it is honest, the horizon layer
  makes it legible, and trails (Part 3) make it readable rather than confusing. It does
  need the same degenerate-pole handling `HorizonLeveler` already has: a large captured
  offset can drive the camera toward the zenith, where `up` is undefined.

### The implementation shape

One step per clock tick, `MapViewModel.reanchor(time)`, a sibling of
`refreshLocalFrame(time)` in the existing `timeFlow` collector. No new timing machinery,
and it inherits the phase-locking that keeps the dome, horizon, and layers agreeing under
fast travel (D42).

- **Ground** (manual mode) — rotate `lineOfSight` and `up` by whatever turns the previous
  tick's true-north local frame into this tick's, both built at the current location.
  Whatever pan, zoom, fling or levelling happened between ticks is carried along, and
  because `up` rides the same rotation there is no degenerate case at the zenith. Sensor
  mode needs nothing: `resolveSensorCamera` already rebuilds the camera from the new frame.
- **Sky** — no-op on the stored geocentric vector. Today's accidental manual-mode behavior
  becomes the deliberate non-default.
- **Object** (not built yet) — resolve the target at the tick's time, apply the stored
  offset rotation.

The step runs while `TimeController.trip` is set, from Go until the glide home lands.
That lasts longer than `TimeTravelState` stays off `REAL_TIME`, so a ground-anchored view
comes home pointing where it left. A trip's first tick carries the camera from the trip's
departure instant rather than from the last real-time tick, which can be a minute old. The
glide home's last tick is still carried if the trip clears before the map handles it.

## Part 2 — The scrubber, and how it absorbs the ladder

### The scrubber is the ladder

They are the same control read two ways. The thumb has a **position** and a **velocity**.
Dragging sets position. Releasing while still moving sets velocity — and a velocity on a
time axis *is* a playback rate. Fling the thumb and the player starts; tap the track to stop
dead.

**As built (#1566): a fling is just another way to start the player.** The
release velocity picks one of the named speeds, which is then pinned exactly as if chosen from
the speed menu: no decay, the pill shows it, the window pages along, whole-day playback holds
the time of day at 1 day/sec and beyond, and Play resumes it after a stop. The first design had
a flung rate decay to a stop like the map's own fling, at any rate between the named ones (with
an "About …" label); the maintainer chose the simpler model, and on a device it worked well.

**Dragging seeks the clock, with no glide.** Each drag move calls `TimeController.seekTo`,
which lands the clock on the instant at once (a 2.5 s sweep per move would trail the thumb),
cancels an outbound glide still running, and pauses playback; time stays paused after
release. The trip and its departure are untouched. A seek on the wall clock, including the
glide home, is ignored. A seek, or a newer picker event, drops a picker event's pending
search target, since the user has moved on.

### The velocity mapping is the critical calibration

The naive linear map (thumb px/s → sim-seconds/s through the window scale) **does not
work**, and this is worth recording because it was found by measurement, not by eye. Over
a ±12h window a gentle 150 px/s flick comes out at ~10 hours/sec and crosses the entire
track in about a second. Compressing that with a sub-linear curve overshoots the other
way: a hard fling then takes minutes to cross, which reads as broken.

The correct model is that velocity maps to **window-crossings per second**, not absolute
time units:

```
rate = (pxPerSecond / trackWidth) * windowSpan * GAIN     // GAIN ≈ 0.35
```

What the user is manipulating is the span they can see, so the gesture feels identical at
every zoom — only the sky moves faster. With that gain a gentle ~150 px/s flick crosses
the visible window in ~14 s and a hard ~1200 px/s fling in ~1.7 s, before rounding to a named
speed, whether the window is ±12 h or ±4 months.

As built (`ScrubberFling`): the rate from that formula rounds *down* to the fastest named
speed not faster than it, since the ladder's steps are up to 24x apart and rounding up
overshoots. A release slower than half a track width a second is a drop, not a fling, so an
ordinary drag still ends paused. A gentle flick over ±1 d plays at 1 hour/sec and a hard one
at 1 day/sec; at ±3 h every realistic fling is 1 hour/sec; at ±1 mo and ±1 y, 1 week/sec. A
broken velocity (NaN) is no fling.

Two edge cases that must be handled or the gesture misfires:

- **Stale velocity** — drag, pause with the finger down, then lift. That is a stop, not a
  fling at the velocity from a second ago. Compose's velocity tracker already decays a still
  finger toward zero; as a backstop, a finger still for more than 120 ms before lifting is no
  fling.
- **Running off the end** — a flung speed is pinned, so it pages the window along like any
  menu speed rather than clamping at the edge.

### The ladder survives as a menu

**Tap the speed pill** for all thirteen v1 speeds, named, one tap each — the existing
`time_travel_week_speed` … `time_travel_second_speed_back` strings, unchanged. The pill only
opens the menu (a long press was dropped as undiscoverable); play/pause stops and starts time,
and the exit button returns to the present. While paused the pill shows the speed Play resumes at.

Nothing is lost from the shipped feature, and reaching a *named* rate becomes strictly
fewer taps than stepping to it. The distinction that matters:

- A rate picked from the menu is **pinned** — it does not decay, because it was asked for
  precisely.
- A flung rate was to **decay**, as a gesture rather than a declaration. As built it is a
  named speed and pinned too (see above).

This also preserves ≥ 1 day/sec whole-day playback, which is genuinely different
behavior — it shows the annual procession of the stars instead of a dizzying blur — and
deserves deliberate access rather than being reachable only by flinging hard enough.

### The track is an information display

This is the half of the scrubber that earns its pixels without being touched, and the part
to defend hardest in review. The track is shaded with:

- **Twilight bands** from true solar altitude: daylight, civil, nautical, astronomical
  twilight, full night. The rise/set solver from D50 already computes what this needs.
- **An object-up strip** showing when the selected object is above the horizon.
- **Event marks** at sunset/sunrise crossings, and the D50 preset events as tappable ticks.

**Two paths, by window.** Short windows (±3h to about ±1d) draw the track from spans sampled
every 5 minutes: `skyBrightnessSpans` and `objectUpSpans` in `core/events/SkyBrightness.kt`, on
`runs()`'s 5-minute grid with boundaries refined to 30 s (a run under five minutes can be
missed). At ±1mo and ±1y a day is a pixel or less, so the track is per-day *texture* instead:
`dailySkyBrightness` gives each local day's fraction of time at each level (30-minute Sun
samples, about 17k evaluations for a year), and `dailyDarkHoursUp` gives the hours the object is
up while the Sun is below nautical twilight, the hours that matter for seeing it. Those hours are
to the nearest half hour: a pass under 30 minutes can read as zero. The levels are DAY / CIVIL /
NAUTICAL / ASTRONOMICAL / NIGHT, thresholds at the Sun's rise/set altitude, -6, -12 and -18.

**The overlay's data** is `ScrubberOverlay` (`shared/viewmodels`): the bands, the object strip and
the event ticks for a window and selected object, computed on an injected dispatcher
(`Dispatchers.Default` in the app) and cached per window. The caller passes a stable window, since
every cache is keyed on the exact one. Queued work is dropped when the window changes; a search
already running finishes, and is cached, before the next window starts. Windows up to 3 days use
the fine path, longer ones the daily path. The bands and the object strip come first. The ticks
are a separate stage keyed by window, location, zone and meteor showers, so changing the selected
object recomputes only the strip; until they arrive the window shows none. Ticks are the picker's
presets, searched from just before the window start; only occurrences inside the window are kept,
and each type stops at a cap sized for the widest (±1y) window. The fixed historical events inside
the window are added, and Sun rise/set ticks appear only on windows up to 3 days. Eclipse searches
are the dear ones, hence off the main thread and cached.

**As drawn** (`TimeScrubberTrack`, `ScrubberTicks.kt` in `shared/ui`). The layers, bottom to top:
trough, bands, object strip, ticks, now mark, thumb. The first four sit in one canvas that
redraws only when the overlay or window changes; the now mark and thumb are in the canvas above
it, which also takes the touches. Every colour is from `MaterialTheme.colorScheme`, so night mode
is red only: the five levels are one ramp from the trough colour (full night) toward `secondary`
(day: sky blue, changed from the gold `primary` on 2026-12-16 because gold day bands looked
muddy and fought the gold thumb), the strip is `onSurface` at 70% alpha (starlight, since a warm
hue read as daytime) and the ticks `secondary`. The ticks now share the day bands' hue, so they
need a new colour if they are turned back on. With blue days a gold strip is possible again, to
tie it to the search chip; to try on a device after the blue bands. Only the overlay computed for the
window shown is drawn, so a window still computing is bare rather than showing the last one's.
On the fine path the bands are rects and the strip is a 5 dp bar along the bottom. On the daily
path each local day is a column: the five levels stacked by their share of the day, brightest at
the top, with the strip a bar up from the bottom, 12 dark hours up filling the trough. That scale
is fixed, so polar winter nights saturate and short summer nights nearly vanish. The
object is the search target's (`setScrubberObject`; none draws no strip). A band target (the
Milky Way) draws none either: half of its great circle is always up, so there is no one position
whose rising and setting would say anything. The open info card does not drive it: the card
covers the track in portrait. The strip carries the object it was computed for and is drawn only
for the current one, so a changed object shows no strip until its own arrives. The overlay is
fed the app's `MeeusEphemeris`, a location rounded to 0.05 degrees (about 5 km) and debounced by
a second after the first (so GPS jitter rarely refills the caches; a fix on a cell boundary can
still flip cells), and runs on `Dispatchers.Default`.

**Ticks are built but off** (`EVENT_TICKS_ENABLED` in `ScrubberTicks.kt`: no presets reach the
overlay, so nothing is searched or drawn, and the screen-reader hint is skipped). See "Open". When
on: drawn 1.5 dp wide, touched 24 dp wide. A press within 12 dp of a tick (`tickAt`, the
nearest wins, the earlier on a tie) waits: moving past touch slop turns it into a drag, as a
press anywhere else is at once; each tick's reach is also capped at a quarter of the distance to
its nearest neighbour, so the middle half of every gap still seeks; lifting inside the slop is a tap, which calls `goTo` on the
tick's instant and search target, with the picker entry's analytics key.

So "when should I go outside to see Mars?" is answered by *looking at the control* — the
amber strip overlapping the dark band. No dragging required, and it turns a control into
the answer to the question the user actually has.

### Window zoom

Chips select the span: **±3h / tonight / ±1d / ±1mo / ±1y** (the mockup uses ±6h / ±12h /
±1w / ±4mo to exercise the range). "Tonight" is the one worth calling out — not an instant
like "next sunset" but a *window*, sunset → sunrise, which is the single most common real
question and is currently three interactions away.

### Where the scrubber is centred

On the time you travelled to. After a jump to 1969 the window sits around 1969; the "now"
mark is drawn only when the present falls inside the window.

### Window and drag rules (as built)

- Spans are ±3h, Tonight, ±1d, ±1mo and ±1y (a month is 30 days, a year 365). The span is ±1d
  at first and lasts as long as the view-model, not across restarts. Choosing one recentres the
  window on the app clock's current time.
- The window recentres on every `goTo` and `goToNow` (a preset, a picked date, "start from
  now").
- Tonight is `nightWindow`'s sunset to sunrise: the night containing the time, or the next one.
  In the midnight sun it is the 24 hours centred on the time, so it can be scrubbed back; in the
  polar night, solar noon to noon.
- Dragging calls the view-model's `seekTo` with the fraction clamped to 0..1, so playback stops
  and stays paused, and a pending preset search is dropped. On release, below 0.1 or above 0.9
  recentres on the time under the thumb. Tonight cannot recentre inside one night, so it steps
  to the next or previous night (in the midnight sun, 24 hours) and seeks the clock to that
  night's near edge: its start going forward, its end going back. A step never starts before
  the current window ends, nor ends after it starts. The middle 80% leaves the window alone.
- At ±1mo and ±1y a drag moves in whole days: the target snaps to the nearest whole local day
  from where the clock was when the drag began, at that time of day, so the same sky can be
  compared night to night. The calendar day is added in the user's zone, so a DST change keeps
  the wall-clock time. ±3h, Tonight and ±1d stay continuous. The release recentre is unchanged.
- The track's ends are labelled with the window's start and end: times for ±3h, Tonight and
  ±1d (with the weekday when the ends fall on different days), dates for ±1mo and ±1y (with the
  year when it is not the current one). The span pill sits between them, centred under the
  track (moved there 2026-12-16: alone on a wrapped row it wasted a row in portrait), and names
  the total span: 6 hours, Tonight, 2 days, 2 months, 2 years. The labels stay on one line and
  ellipsize when the pill and a large font leave too little room.
- The now mark is the present's fraction across the window, null when it is outside.
- `nightWindow` runs on the calling thread at a span change, a trip or a release (one to three
  calls, each about 720 samples). Move it to `Dispatchers.Default` if a profile shows it.

### Whole-day playback

At 1 day/sec and faster the sky must not whirl. Run the clock straight through and the Earth
turns once a second at 1 day/sec, seven times at 1 week/sec: the horizon spins, and the
daylight sky flashes between day and night at 1 to 7 Hz. Above 3 Hz a full-screen flash
breaks the WCAG photosensitivity threshold. Holding the sky fixed doesn't help: it moves the
spin onto the ground and the daylight.

v1 stepped in whole days, and so did v2 at first: the clock held for a whole day's worth of
wall time, then jumped a day. The time of day held, but everything that moves against the
stars jumped. The Moon moved 13° once a second at 1 day/sec, and 7 times a second at
1 week/sec. That is worst exactly where the motion is the point: the sky anchor, and later
the object anchor.

**As built: the date glides, the time of day holds.** Each tick carries two times
(`SkyTime`, in `:core:astronomy`):

- **`instant`**, the exact clock time, runs straight through. The Sun, Moon and planets are
  computed at it, so they glide: at 1 day/sec the Moon moves about 0.4° per 32 ms tick.
- **`rotation`**, the instant the Earth's spin is taken from, holds the time of day playback
  started at. Between whole days it only creeps by the sidereal drift (0.99° a day), so the
  stars turn slowly against the horizon (the seasons rolling) instead of spinning.

Every whole-day frame is a real instant. The frames in between are a smooth path through
them, not real moments: "22:00 on day 3.4" doesn't exist. Nobody can read that difference
at these speeds.

The details:

- **The time on screen** is the nearest whole day to the exact time, counted from where the
  speed began. The readout, the scrubber thumb and the window paging follow it
  (`TimeController.times`), so the date ticks with the time of day fixed. Nearest, not
  floor, so the readout names the day the planets are closest to.
- **Pausing or changing speed lands on the time shown**, so it always stops on a real
  instant. The planets settle by up to half a day's motion when it does, and the horizon by
  up to 0.5° (the held rotation's drift). Picking the same speed again changes nothing.
- **The info card and search use the time shown.** They take a snapshot, and the time the
  readout names is a real moment; the gliding frames between whole days are not. The
  exception is the search ring on a planet or the Moon: like `SolarSystemLayer`, it uses
  `skyTimes` and `observerFor`, so it glides with the body instead of stepping a day at a time.
- **The rotation instant** is `shown + (exact − shown) × 0.98564737 / 360.98564737`. When
  the day shown moves on it jumps by one sidereal day (a day less 236 s): exactly one turn,
  so local sidereal time stays continuous.
- **Who reads which time.** The map's local frame, the ground anchor, the horizon and
  cardinals, the sky gradient's zenith and the horizon dimming take `rotation`; the sky
  gradient's Sun and the solar system take `instant` (`TimeController.skyTimes`). The Moon's
  parallax depends on the Earth's turn, so `SolarSystemLayer` computes it for the observer
  moved in longitude by the held rotation's sidereal offset (`SkyTime.observerFor`). An
  observer's place in the equatorial frame depends on longitude only through local sidereal
  time, so this is exact, with no change to `Ephemeris`. Without it the Moon would wobble
  by up to a degree once a day.
- **Satellites and meteor showers keep the time on screen.** A satellite gliding at 1 day/sec
  would lap the sky 16 times a second, which is no better than one position per day, and
  its elements go stale within days anyway.
- Below 1 day/sec both times are the same instant, and nothing changes.

The 2.5 s glide to a date picked from the jump-to sheet still spins the Earth for distant
dates. Holding the rotation there too is possible, but it is a separate change.

### Playback model (as built)

- `TimeTravelClock.setRate` sets any of the thirteen ladder speeds directly; anything else is
  refused. The ladder array stays private: callers pass the public rate constants (negated for
  backward), ±1 or 0, so `rateLabel` matches every one of them.
- A speed set this way is pinned: nothing decays it. At 1 day/sec and beyond the exact time
  keeps running and the time shown is the nearest whole day (see "Whole-day playback"), so
  the clock neither runs slow nor stalls.
- Every speed change (set, a ladder step, pause) first banks the time played at the old speed,
  then starts the new one from the wall's now. A speed chosen after a long frozen spell no
  longer multiplies that whole gap. Leaving a whole-day speed starts the new one from the time
  on screen, the nearest whole day; setting the same speed again keeps the exact time. A
  change during the outbound glide banks nothing, since arrival starts play from the target.
- `TimeController.play` resumes the last non-zero speed used this session, from the menu or a
  ladder step; the first time it is 10 minutes/sec. Pausing, a seek, returning to the present
  and a new trip all stop time but keep that speed for the next Play. `setRate` and `play` are
  ignored on the wall clock, including the glide home, so nothing reads as playing there.
- `TimeTravelViewModel`: `setRate`, `play`, `pauseTime`, `togglePlay`, and `playRate`, the speed Play resumes
  at. Dragging stops playback and time stays paused after release.
- While playing, the window pages along: when time leaves it, it recentres on that time. This
  runs on the readout's ticks (`currentTime`), so only while the player collects them. Tonight
  holds whole nights: going forward, past a night's end it moves to the night containing the
  time or the next one, and waits there through the day; going back, past a night's start it
  moves to the night containing the time or the one before. The midnight-sun window is the 24
  hours centred on the time, like any recentre. A flung speed is pinned, so it pages too.

## Part 3 — Trails

**Trails are a standalone feature that time travel makes more powerful — not a time-travel
accessory.** This was mis-filed in the first draft of this doc. A trail needs an object, a
window, and a frame; all three exist without time travel. The clock is an input, and in
real time that input is "now". Time travel changes *where* the window sits and *how fast*
it moves; it does not change the computation.

A third mockup covers this part: **[`mockups/trails.html`](mockups/trails.html)** — the
frames compared on a live sky, the star-collapse case, the rotation machinery, the info-card
affordance, and the frame-vs-camera-anchor question.

### What it is for in real time

- **"Where will this be later tonight?"** — the trail from now to dawn, over the sky you
  are actually pointing at. The real question is rarely "where is Jupiter" but "will
  Jupiter clear next door's roof by eleven".
- **"Where do I look for the sunset?"** — the Sun's forward trail meets the horizon at the
  bearing it will set at. Same for moonrise. Hard to know otherwise, and it needs no
  interaction at all.
- **Rise and set as a place, not a time.** The info cards already show "Rises: 04:32"
  (D51). A trail turns that into a *direction on screen* — where the line crosses the
  horizon. The number says when; the trail says which way to face.
- **In AR mode it is a genuine sight line.** With the camera underlay on (D64), the Sun's
  trail is drawn over the actual tree line. That is the feature at its best, and it has
  nothing to do with time travel.

### A trail is a path in a frame

The key move is to stop treating a trail as "the object's path" and treat it as a path *in
a frame*. Same ephemeris samples, different transform before projection:

```
trailPoint(t) = R(t) · d(t)
```

`d(t)` is the object's direction — the same call in every frame. `R(t)` is the rotation
carrying the frame's reference at time *t* back to where it sat at *t₀*:

| Frame | R(t) | Over its span |
|---|---|---|
| **Against the stars** | Identity — no transform | Stars collapse to points; planets trace retrograde |
| **Against the horizon** | Rotation about the celestial pole by the sidereal angle | Everything traces a circular arc |

So the horizon frame is the general (object-referenced) form with the celestial pole as its
reference, and the star frame is the trivial case. Building the general form means a
third frame is a different *argument*, not different code.

**The two frames answer different questions and both are needed.** Over six hours the
Earth's rotation dominates every other motion, so the horizon frame *cannot* show
retrograde; and the star frame *cannot* show rise and set. Verified in the mockup: a star's
horizon-frame trail is exactly a constant-declination circle (declination spread 1.1 ×
10⁻¹⁶, machine epsilon), and Mars over the same six hours deviates by 6 × 10⁻⁴ — invisible.

**Span travels with the frame**, because the frame *is* the question: hours for a diurnal
arc, months for retrograde. Six hours of retrograde is invisible; 300 days of diurnal arc
is a scribble. Span is also object-dependent for fast movers — the Moon laps the sky every
27 days, so a long star-frame span closes into a loop around the whole sphere that no
camera can frame.

### A star's trail collapses to a point — that is the mechanism

In the star frame a fixed star's trail spans < 0.0001° over 300 days, while Mars spans 133°.
This is not a degenerate case to guard against; every star collapsing is exactly what makes
the background static enough for a planet's loop to read against it.

The UI consequence is that offering "against the stars" for a star is offering to draw
nothing, so **that row is disabled for stars and DSOs**, with the reason stated. Availability
is derived from the object, not configured.

### The Sun frame was considered and cut

An earlier draft offered a Sun-referenced trail. It is dropped, for three reasons:

- The Sun is below the horizon whenever the app is in use, so the thing being held fixed is
  underfoot and the camera would have to point at the ground.
- The resulting trail is dominated by Earth's orbital motion rather than by anything about
  the object, which is a hard picture to read.
- Its real question — elongation, "how far from the Sun is Venus?" — is a **number, not a
  shape**, and belongs as an info-card row beside the D51 rise/set rows.

**The Sun survives as a camera anchor** (Part 1), where "keep the Sun centred while I
scrub" is coherent. Only the *trail* frame is cut. Two trail frames remain, which map
cleanly onto the two questions people ask and give each a sensible camera.

### The roll subtlety (for the general object-referenced form)

A rotation carrying one direction onto another leaves the **roll about that axis free**, so
the construction must pin it with a secondary reference (the ecliptic pole).

Worth being precise, because the obvious justification is wrong: for a **Sun** reference it
makes no difference at all — the Sun moves along the ecliptic, so both directions lie in
that plane, their cross product is parallel to the ecliptic pole, and the naive minimal
rotation is already the pinned one (measured divergence over 240 days: 0.000°). It bites
for an **off-ecliptic reference**: with the Moon (5.1° inclined) the unpinned rotation lets
the ecliptic pole wander up to **116°** over a year. This matters for the camera anchor,
which does allow the Moon and planets.

### The other two "paths"

- **Analemma** — a trail with a one-solar-day sample step. Free.
- **Diurnal circle** — the full 24 h circle for a fixed star; shows what is circumpolar.
  Probably a grid-layer option rather than its own feature.

### Presentation, scope, cost

**Presentation.** Fade the line with distance in time from the current instant so "now"
stays legible — and give the present a distinct dot, which matters more in real time where
there is no motion to indicate it. Hour ticks, labels at the ends, and a marker where the
trail crosses the horizon.

**Scope.** The **selected object plus the Sun and Moon**. All-planets-always is visual
noise; selection-only misses the two bodies most people ask about. Default **off**,
discovered through the info card rather than switched on globally — clutter is a real risk
in real time, where a trail is permanent rather than obviously transient.

**Cost.** A trail's *shape* changes only when the window, frame, or selection changes, so
compute the polyline on those events and cache it; per-frame cost is re-projection, which
the renderer already does for every star. One correction to the first draft: in **real
time the window slides continuously**, so "recompute when the window changes" would mean
every tick. A real-time trail's shape is nearly static, so recompute on a coarse cadence
(the existing minute-scale real-time tick) and let the endpoints extend.

**Where the math lives.** Pure vector math on 3-vectors and rotations — no Android, no
renderer. It belongs in `:core:astronomy` beside the rise/set solver, unit-testable
without a device.

### The affordance — and why there is no Layers toggle

**There is no Layers-sheet row for trails.** The first draft proposed one; it was wrong.
Every other Layers row governs a category the app draws from its own data (stars, DSOs,
grid, horizon) — you never chose those individually, so a master switch is the only control
that makes sense. A trail is the opposite: it exists *because* you picked an object. A
global toggle would be an off-switch for a set of things you individually turned on, and it
cannot express what a trail needs — an **object and a frame**, which a boolean cannot
carry. To remove a trail, clear it on the object you set it from.

The frame choice therefore lives on the **object info card** (D45), as rows named by the
question rather than the frame — "sky-anchored" means nothing to most people, "against the
stars" does:

- **Against the horizon** — where does it rise and set?
- **Against the stars** — drift and retrograde (disabled for stars and DSOs)

### Finding and clearing trails

Removing the Layers *toggle* left a real gap: with no global list, how do you find a trail
set an hour ago? Four options were mocked
([`trails-management.html`](mockups/trails-management.html)); two ship.

| Option | Discovery | Chrome cost | Scales | Verdict |
|---|---|---|---|---|
| Chips on the map | Best | A permanent row | Poor | Cut |
| **Trails list in the Layers sheet** | Adequate | None | Good | **Ship** |
| Rail item with a count badge | Best | One rail slot | Good | Defer |
| **Tap the trail itself** | None | None | n/a | **Ship** (shortcut) |

**A Trails section in the Layers sheet is the home.** This is not the control D113 rejected:
the objection was to a global *boolean*, which cannot carry object-plus-frame. A **list** of
individually-created trails — one row each, showing object and frame, each with its own ✕,
plus Clear all — is the "active filters" pattern, and it reintroduces nothing. It costs no
permanent pixels, scales past three trails, and puts trails where the canonical list of
drawn things already lives. Its empty state does discovery work for free: *"No trails. Tap
an object and choose Trace its path."*

**Tapping the trail itself is the shortcut.** `IdentifyGeometry`'s inverse projection
already hit-tests the sky for tap-to-identify (D45), so a trail hit-test is one more branch
in an existing handler, and direct manipulation is the right verb for something drawn on the
sky. It cannot stand alone — a trail below the horizon is untappable, and nothing signals
that a line is tappable — but as a second route it is nearly free. It needs a tie-break rule
against tap-to-identify when a trail passes near an object.

**Chips are cut on collision**, not on principle. They are the best discovery surface, but
the bottom strip now belongs to the time player (Part 4), and stacking a chip row under it
recreates the jumble D56/D57 removed.

**The rail badge is deferred, not rejected.** It is the best answer to the real problem —
which is *"I forgot a trail was on"*, not *"clearing is hard"* — but it costs a slot the D57
rail budget cannot spare, and an `ifroom` item that vanishes in landscape is a poor home for
the only discovery signal. If usage shows people lose track of trails, promoting the Layers
row to a badged rail item is a clean follow-up. Interim: the trail-created snackbar reads
"Trail added — manage in Layers", teaching the route once, when it becomes relevant.

**Trail frame vs. camera anchor.** They are the same concept applied to different things:
one holds the camera still, the other draws a path. **Keep them independent, defaulting the
trail frame to the current camera anchor.** Coupling would force a star-frame trail to put
the camera into sky-anchoring — impossible in sensor mode, which is exactly where the best
trail case lives (the AR sight line). A trail drawn in a frame the camera is not holding
translates across the screen as a rigid shape, which is geometrically correct and needs a
visual cue — the mockup dashes and dims the horizon to say "this is no longer held".

## Part 4 — The chrome, and the pixel budget

The concepts mockup stacked four rows permanently over the sky (~158 dp). That was a
comparison surface, not a design. The shipping shape:

| State | Cost | Where |
|---|---|---|
| **Real time** | 0 dp — does not exist | — |
| **Travelling, collapsed** | ~30 dp (one chip) | **Bottom**, collapsed in place where the player sits |
| **Travelling, expanded** | ~150 dp (header, controls row, track) | **Bottom**, thumb-reachable |

Expanded, the player is a header (clock readout over the rate line, exit, collapse chevron), a
row of play/pause and the speed and anchor pills, and the full-width track over its end labels
with the span pill between them.

**Built:** the bottom player, the chip, the scrubber track and the transport controls.
Top to bottom: (1) the clock readout over the rate line, at the left, with the exit button
(a close icon: it returns to the present and ends the trip) and the collapse chevron at the right;
(2) a centred, wrapping row of play/pause, the speed pill and the anchor pill;
(3) the track at the player's full width with nothing beside it, and under it the end labels
with the span pill centred between them.
The speed pill shows the direction glyphs, sized by speed (while paused, those of the speed Play
resumes at), and a tap opens the thirteen named speeds, fastest forward at the top; it carries a
"Choose speed" accessibility click label. The readout slides per
change only while the clock is slow enough for a slide to finish (`readoutAnimates`); at 10
min/sec and faster it swaps at once, since overlapping slides showed two dates. The track draws a
trough, bands, the object strip, a dashed now mark when the present is in the window, and the
thumb; drags seek with no glide, clamp at the ends and recentre on a release in the outer 10%.
The player arrives expanded on every trip; collapsing it is never remembered. Collapsed, it
becomes the chip in the same place (decided 2026-12-15 after a device test: a chip somewhere
else makes the way back hard to find). It sits 16 dp above the bottom edge in portrait and 8 dp in
landscape, where it is inset on both sides by the action column's width so it stays centred. In
portrait the layer rail moves up out of its way (the chip's height when collapsed), shedding
`ifroom` items on short screens. Both forms claim the bottom edge, so the search chip sits above
them, and the AR shutter and snackbars stack above whichever is up.

### Why the expanded player moved to the bottom

Three reasons, in order of weight:

1. **It is a drag target**, so it belongs under the thumb.
2. **It stops covering the sky being watched** — the top of the screen is where you are
   looking when the phone tilts up.
3. **It dodges the HUD.** The map HUD is top-right (D65/D66) and the player is top-centre;
   an expanded ~330 dp scrubber fights it for the same band on a narrow phone. Both
   already share that strip after R2.2 added `displayCutoutPadding` to the player. This is
   the R2.2 collision in a new costume, and moving down avoids it rather than negotiating
   it.

The collapsed chip stays at the bottom, where the player was. It was top-centre in the first
build, because it is a status indicator, but on a device the way back to the controls was hard to
find; collapsing in place keeps the control where the thumb already is, and the HUD no longer
needs to step down for it.

### Where the four rows went

- **Step buttons → deleted.** Exact reversibility was the argument for them (tap +1h four
  times, −1h four times, land exactly where you started, which a rate ladder can never do),
  but "Now" covers undo and the scrubber can snap to hours. If they return they belong as
  ± affordances at the track's ends, not as a row. A **1 sidereal day** step is the
  astronomy-specific one worth revisiting — the stars land in exactly the same place and
  only the planets and Moon move, isolating solar-system motion.
- **Transport row → play/pause and the speed menu**, with a fling as another way to start the
  player.
- **Anchor chips → one pill** showing the current anchor, opening a menu. Most users will
  never leave Ground, so the common case shows one short word.
- **Hint row → onboarding.** Show it the first few times an anchor changes through the
  existing `SnackbarHost` (D53), then never again. Built: the first three changes.

### Visibility

The expanded player follows the chrome's visibility, so it inherits tap-to-show, auto-hide on
the `INITIAL_CHROME_FLASH_MS` linger — the same argument `map-hud.md` makes for the HUD. Travel is never left without a status indicator: whenever the expanded player
is hidden, the chip shows instead. Tapping the chip brings back the controls. A search no longer
collapses the player or is ended by it: the search chip sits above the player, so the two share
the bottom edge. The one new piece of state is whether the user collapsed the player. It pops in and out rather than sliding with the chrome zones.

## Time travel with AR mode

The two must work together. The case to design for: point the camera at your house, travel
to this evening, see where the Sun will go down, and photograph it.

- **Anchor.** AR forces sensor mode, so the view is ground-anchored and the drawn sky moves
  against the real scene. Nothing to choose.
- **The shutter is never hidden or covered.** In portrait it keeps its place at bottom centre:
  above the player when that is expanded, otherwise where it was. Snackbars and the search chip
  stay above it, and the AR panel's height reserve includes both. In landscape the shutter
  moved beside the action column (`camera-ar-mode.md`, Part 3), which leaves the bottom edge to
  the player and the search chip; the AR panel, which steps left of the column when it is
  tall, stops above the shutter and scrolls. Checked on a Pixel 5 on 2026-12-13: the player
  does not need to start collapsed in AR.
- **A shared photo says what time it shows.** While travelling, the camera image is the
  present and the drawn sky is not, so the shared image is labelled with the simulated date
  and time.
- **Gestures.** A one-finger drag on the sky stays drag-to-align; drags that start on the
  player or scrubber never reach it.

## Part 5 — Popular dates

The shipped picker is richer than a scrubber can replace and must not be lost: **12
events** — 8 computed (`NOW`, next sunset, next sunrise, next full moon, next new moon,
next lunar eclipse, next solar eclipse, and the next major meteor shower) and 4 historical (Apollo 11, the 2024 North American eclipse, the 2016 Mercury transit,
the 2020 Jupiter–Saturn conjunction).

Crucially **each carries a `searchTarget`** (D50): the meteor shower entry aims the map at
its shower's radiant, Apollo 11 at the Moon. A preset is not a timestamp, it is a **destination** — a
time plus something to look at. That is why the scrubber does not subsume it.

What changes:

- **The dialog becomes a sheet**, sibling to the Layers and ⋮ sheets (D57). It is the one
  place to jump to a time, opened by **tapping the date readout**. The readout sits in a tonal
  box with a calendar icon before the date, so it reads as a control: the icon leads so it never
  moves as the date ticks, and it stays apart from the exit (✕) and collapse (⌄) buttons on the
  same row, which a ▾ would have been confused with. A separate "Jump to…" pill in the controls
  row was planned; it is left out to try the readout alone (decided 2026-12-19), and comes back
  if the events turn out hard to find.
- **The clock button opens the player directly** (decided 2026-12-16), at now and paused, with
  no dialog first: the scrubber is the main way to move in time, and the old dialog put a
  choice and a tap ("Start from now") in front of it. Cancel and "Start from now" go; ✕ exits.
  The events move one tap further away; a sheet that opens itself on the first trip was
  rejected as likely to grate. Pressing the clock mid-trip only reopens the player.
- **Pick date and pick time stay**, at the top of the sheet, reusing the current pickers.
- **The date and time are staged; an event is a jump.** The date and time buttons show the
  destination, starting at the clock, and their pickers change it in place; **Go** travels
  there and closes the sheet, and is off until something changed. An event is a whole
  destination, so tapping one travels at once (decided 2026-12-19, after a first build jumped
  on each pick, which closed the sheet between the date and the time). Opening the sheet pauses
  playback, since the rows are measured from the clock as it opens.
- **Grouped by how you reach for them** — *Tonight* (computed, relative to where the clock
  already is), *Coming up* (dated, future), *From the past* (historical). The flat dropdown
  put a 1969 Moon landing adjacent to tonight's sunset.
- **Relative times on the computed rows** ("in 15 h", "in 12 days"), because that is the question.
  *Tonight* is sorted soonest first, Now on top (decided 2026-12-19: sunset listed above an
  earlier sunrise read as a bug). It sorts once all its rows have resolved, so they move at most
  once.
- **Past events go under *From the past*** rather than greying out (the grouping says it). A
  row greys out only while it resolves, or for good when there is nothing to go to, with the
  reason ("The sun will not set…") in place of the old snackbar.
- **A jump recentres the scrubber on where it lands**, so you arrive with context: the
  twilight bands and the hours either side of the eclipse, rather than an unmoored instant. The
  span is kept, except that Tonight widens to 2 days when the jump lands in daytime (a solar
  eclipse), where the Tonight window would leave it out. It stays widened after; the span pill
  sets it back.

Relative presets keep D50's behavior of resolving from the *app clock's* now, so while
travelling "next full moon" looks forward from the visited time.

## What the mockups verify

The mockups run real geometry rather than canned animation, and the numbers were checked
rather than eyeballed:

- **Sky model** — Polaris parks at alt 51.2°, az ≈ 0° at all times; a star returns to the
  same alt/az after one sidereal day to five decimal places; solar noon lands at 12:03 with
  sunrise 04:33 and sunset 19:33 for 51.5°N in early August; the Moon drifts +14.4°/day
  eastward; Mars retrogrades on 73 of 730 days.
- **Anchor math** — the sky anchor round-trips camera → RA/Dec → camera to four decimal
  places and then correctly sweeps the horizon as time advances; the object anchor
  preserves its captured offset to four decimals across six hours while the Moon climbs
  from −15° to +20°.
- **Preset solvers** — the next-sunset/sunrise solver returns 19:32 / 04:32; the lunar
  phase solver lands on phase 0.501 (full) and 0.000 (new).
- **Frame math** (`trails.html`) — a star's horizon-frame trail is exactly a
  constant-declination circle (declination spread 1.1 × 10⁻¹⁶, machine epsilon) while Mars
  over six hours deviates by 6 × 10⁻⁴; a star's star-frame trail spans < 0.0001° over 300
  days against Mars's 133°; the ecliptic-pinned and minimal rotations agree to 0.000° for a
  Sun reference but diverge by up to 116° for the Moon. All twelve object/frame
  combinations were checked to render on screen.
- **Fling curve** — measured across three window scales to arrive at the crossings-per-
  second model above.

Deliberately faked, and noted in the mockups: planet positions use circular coplanar orbits
(retrograde is qualitatively right, not ephemeris-accurate) and the star field is a
deterministic scattering around 15 real bright stars. Nothing the concepts depend on rests
on the faked parts.

Neither mockup has been verified in a browser — the checks above are static analysis plus
independent ports of the math, not a live render.

## Slicing

Reuse what has been built since this design was drafted (shared UI, info card, Tonight
sheet, event solvers) wherever it makes sense, rather than building to the mockups.

0. **Events** — replace the hand-dated 2026 entries with computed ones.
1. **Anchors, ground and sky** — `reanchor` in `MapViewModel`, ground default while
   travelling, sensor-mode greying.
2. **The player re-housed** — bottom anchoring, collapse/expand, the chip, and fitting it
   with the AR shutter. The time label on shared photos goes with this.
3. **The scrubber** (needs 1 and 2), in three parts:
   a. drag-to-position, window zoom, centring;
   b. twilight bands, object-up strip, event marks;
   c. play/pause and the speed menu; then fling-to-play as a separate change, so it can be
      tried on a device and dropped.
4. **Jump-to sheet** (needs 0 and 3a) — the clock button opens the player directly; the
   readout opens the sheet: date and time pickers, grouped presets, recentre-on-arrival.
5. **Object anchor** — "Track through time", auto-level suppression. Deferred past Euclid
   (2.8.0), decided 2026-12-18: its best use is with trails.
6. **Trails**, last, also deferred past Euclid — frame math in `:core:astronomy`, drawing and
   info-card rows, then the list in the Layers sheet and tap-to-remove.

## Open questions

1. **Fling-to-play** — decided 2026-12-16 after a device test: kept, as a way to start the
   player at a named speed (see "The scrubber is the ladder").
2. **Trails**, to be settled when slice 6 starts: whether they survive a restart and how many
   are allowed; how long each trail is per object and frame; whether satellites get them;
   sample density (fixed or adaptive).
3. **Which objects the object anchor offers**, to be settled when slice 5 starts. Proposed
   2026-12-18: only bodies that move against the stars (Sun, Moon, planets, comets), and not
   satellites. Anchoring to a star or galaxy is exactly the sky anchor, so offering it is a
   dead end. This would reverse "Object anchors are universal" above. The entry point would
   be the selected object, from search or a tap on the map, not search alone.

### Decided 2026-12-11

- **Ground is the default only while time travelling.**
- **The scrubber centres on the time travelled to.**
- **Nothing here persists across sessions**, the anchor included.
- **No "back to 10pm"** after returning to now, for now.
- **The 2.5 s transition sweep stays as it is.**
- **Whole-day steps at 1 day/sec and faster stay.** Revised 2026-12-18: the time of day
  still holds, but the date glides instead of stepping (see "Whole-day playback").
- **Tap-to-travel from the Tonight timeline or an info card's Upcoming rows** is deferred.
- **Trails are built last.**

### Resolved this round

- **Trails are standalone**, not a time-travel sub-feature — they work in real time and in
  sensor mode, and are built last (slice 6).
- **No Layers-sheet toggle.** A boolean cannot carry object-plus-frame, and a global
  off-switch for individually-created things is a control without a job.
- **The Sun is cut as a trail frame** (it is below the horizon in use, its trail is
  dominated by Earth's orbital motion, and its real question is a number) but **kept as a
  camera anchor**, where "keep the Sun centred while I scrub" is coherent.
- **Trail frame and camera anchor stay independent**, with the trail frame defaulting to
  the current anchor — coupling would forbid the AR sight-line case in sensor mode.
- **A trail's frame stays as set.** The camera anchor supplies the *default* at creation
  and is never consulted again: changing the anchor later leaves existing trails alone. The
  frame was a deliberate per-trail choice answering a specific question ("where does this
  rise?"), and silently re-framing it would change the answer without being asked. It also
  lets two trails hold different frames at once, which a follow-the-anchor rule could not
  express.

## Build status (2026-12-19)

Enough to pick this work up cold. Delete this section once the open items have moved into the
design above.

### Pull requests

| Slice | PR | State |
|---|---|---|
| 0, computed events | #1512 | merged |
| 1, ground and sky anchors | #1513 | merged |
| 2, player at the bottom | #1514 | merged |
| 3, the scrubber | #1557 (tracking issue) | merged: all nine items and the fade |
| 4, jump-to sheet | — | in review (`feature/time-travel-jump-sheet`) |
| 5, object anchor | — | deferred past Euclid (2.8.0) |
| 6, trails | — | deferred past Euclid (2.8.0) |
| Whole-day glide | #1607 | merged |

Slice 3 is nine items. Merged:

1. `TimeController.seekTo`, a seek with no glide (#1575).
2. The window model and view-model state (#1577).
3. The track, span pill and end labels in the player (#1579).
4. Twilight levels and object-up spans in `:core` (#1576).
5. Cached overlay data, computed off the main thread (#1578).
6. The bands, object strip and tappable event ticks (#1591). The ticks are built but off
   (`EVENT_TICKS_ENABLED`), and the strip follows the search target only.
7. The playback model with pinned named speeds (#1594), see "Playback model (as built)".
8. Play/pause, the speed pill and menu, the exit button, and the span pill between the end
   labels; day bands ramp to sky blue (#1601).
- Fade while scrubbing (#1603): while the thumb is dragged, everything but the readout, the
  track and its end labels fades, the player's fill turns see-through, and the layer rail,
  action column and HUD fade too, as the Faintest object slider does. The search chip and
  ring stay.
9. Fling to play (#1566): a release still moving starts the player at a pinned named speed;
   see "The scrubber is the ladder" (#1604).

Plus #1587, which moved the ground frame into the camera so the horizon and cardinals no
longer jitter when time jumps (found while dragging on a device). And #1600: a planet search
target (or a card-only moon, through its parent) was a snapshot from the search's instant, so
the ring sat degrees off the body once time moved. It now follows `skyTimes`, as
the Solar System layer does.

Still to build:

- The play button points the way it will play when the speed is reverse (#1602).
- Try a gold object strip now that day bands are blue, to tie it to the search chip.

### Scrubber model

Built: `ScrubberWindow.kt` (the maths) and `TimeTravelViewModel`'s scrubber state (`span`,
`window`, `setSpan`, `onScrub`, `onScrubEnd`, `nowMark()`). The rules are under "Window zoom"
and "Where the scrubber is centred".

`TimeScrubberTrack` (shared/ui) takes the window, time and now fraction as plain values, plus the
overlay state, the selected object (for the strip) and `onTickTap`. It draws in layers (trough,
bands, object strip, ticks, now mark, thumb; see "As drawn"). A press seeks at once, except on a
tick, where it waits to tell a tap from a drag. Colours come from `MaterialTheme.colorScheme`
only, so night mode stays red. `TimeTravelSpanControl` is the pill and menu of the five spans.

### Decided during the build

- "Next eclipse" and "Next major meteor shower" always move past the event the clock is
  already at.
- One "Next major meteor shower" entry replaced the Lyrids, Perseids and Geminids ones
  (decided 2026-12-13). Major means ZHR 20 or more, as in Tonight's "Coming up"; it picks the
  soonest such peak whose radiant gets above 20° in a dark sky that night from the user's
  location (the timeline's test for a shower's lane), and aims at that shower's radiant.
- "Next lunar eclipse" only picks eclipses with the Moon up here at some point during them.
- It lands on greatest eclipse even when the Moon is down then (was open item 2, decided
  2026-12-13).
- The ground stays held during the sweep back to now.
- Picking a new date mid-trip keeps the chosen anchor; it resets to ground after returning to
  now. (As built; not yet confirmed.)
- The speed pill's tap opens the speed menu, with no long press (undiscoverable); an exit
  button (close icon, "Exit time travel (back to now)") replaces the Now text button and does
  the same, and the track has its own full-width row (decided 2026-12-15 after a device test of
  the first build, where the track was cramped). The maintainer found the old cassette-style
  buttons easier to use and is happy to keep iterating on this layout.
- The player arrives expanded and collapses in place to a chip at the bottom (changed from top
  centre 2026-12-15, after a device test).
- In landscape the player is inset on both sides by the action column's width (was open
  question 2; checked on a device 2026-12-13).
- Planet parade, conjunction, occultation and supermoon presets were dropped: nothing computes
  them.

### Open

1. **Time travel and search.** Presets with a target start search mode, which hides the
   chrome, so the player arrives collapsed. The maintainer may rethink search altogether in
   separate work. Proposed meanwhile, not agreed: in manual mode just slew to the object, with
   no search UI; in sensor and AR mode keep only the arrow, with a dismissible label above the
   player, and drop it once the object has been on screen for a moment.
   *2026-12-12:* answered by [`search.md`](search.md) (mockups in `mockups/search.html`):
   searching no longer hides the chrome (slice C), so a preset's player stays expanded.
   #1512–#1514 rebase onto it. When the player moves to the bottom it must call
   `Modifier.claimsBottomEdge` so the search chip sits above it.

2. **Event ticks: built but off (#1591).** Leaning towards ticks that follow the selected
   object (the Moon's phases and eclipses, a shower's peak, none with nothing selected); revisit
   after slices 4–6.

### Review findings on #1514 not yet fixed

- `mockups/map-hud.html` still draws the player at the top.
- A photo shared during the 2.5 s glide home has no time label; label while a trip is active.
- If an AR still fails, the map-only fallback keeps the label from the moment of the tap.
- Anchor hints queue, so a stale hint can contradict the selected anchor.

### Ideas raised, not yet agreed or scheduled

Suggested order:

- **More historical events:** discovery of Uranus (1781-03-13) and Neptune (1846-09-23), the
  1919-05-29 eclipse that tested relativity, the 2012-06-06 transit of Venus. Check exact
  times. Eclipses only look right from where they were visible.
- **Remote Config events**, alongside the jump-to sheet (slice 4): one parameter listing date,
  target and per-language title, like `remote-announcements.md`. fdroid gets none.
- **Conjunction prediction:** find closest approaches between planets and the Moon, skipping
  pairs too near the Sun. Its own PR; the Tonight sheet could use it too.
