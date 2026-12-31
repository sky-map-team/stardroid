# Design: Compass expectations — warn early, interrupt gently

**Status: C3–C6 implemented (work items 1 and 2: the Compass screen and its rename, the
snackbar and its snooze rule); C8's snackbar events done; C1, C2, C7, C9 and the rest of C8
proposed.** Low accuracy now raises the snackbar; the Compass screen never opens itself, and
`calibration_low_accuracy_toast`, `calibration_toast_shown_ev` and
`calibration_auto_triggered_ev` are gone. Decisions are numbered C1–C9 and stay C-numbers,
because they are specific to this design. Mockups are on a private design canvas
(https://claude.ai/artifact/DEjhXGKg6zeL3p3wR1aFKH): welcome slide 3, the map snackbar (both
variants), and the new Compass screen.

**The problem.** Most "the map is wrong" complaints are the phone's compass, not Sky Map. Today a
user first learns that when a full-screen page titled "Your Phone's Compass Needs Attention"
interrupts them, which reads as the app failing. The good explanation (calibrated ≠ accurate,
interference from cases and metal) exists, but only on that page and in Help, both reached
after something has already gone wrong. The one onboarding line about it —
*"give your phone a quick figure-8 wave every once in a while"* — sets the wrong expectation:
it makes the figure-8 sound like routine maintenance that keeps the compass accurate.

**The goal.** Set expectations once, during the warm welcome, so that the later warning is
recognised rather than alarming. Then make that warning a snackbar instead of a page, and
turn the Compass screen into somewhere the user goes by choice.

---

## 0. What the data says (GA4, 28 days to 2026-12-04)

| | Android | iOS |
|---|---|---|
| Users who started the warm welcome | 399k | 4.3k |
| Completed / skipped | 56% / 19% | 80% / 19% |
| Users the low-accuracy page auto-opened for (`calibration_auto_triggered_ev`) | **153k** | 114 (~3%) |
| Users who opened Calibrate from the menu (`menu_item` = `calibration_opened`) | **24k** — 5th most-used menu item, ahead of Gallery | n/a (no menu entry) |

The Android figures include v1, which logs the same event names (welcome starters outnumber
`first_open` 3:1), so read them as proportions, not as v2 totals. Three conclusions hold anyway:

1. **The low-accuracy interruption reaches a large share of Android users.** Warning them first
   is worth a slide.
2. **About a quarter of Android users leave the welcome without finishing or skipping.** An
   extra slide would cost completions, so the message must fit in the existing slide 3.
3. **People go looking for Calibrate.** It can move, but the place it moves to must still be
   findable, and the move must ship together with the explanation that replaces it.

iOS rarely reports low accuracy at all (as measured on an iPhone 13 in
[screens-and-startup.md](screens-and-startup.md#ios-compass-calibration-measured)). iOS users
still suffer interference from magnetic cases and MagSafe mounts, so the welcome message applies
to both platforms; the snackbar will simply fire less on iOS.

---

## 1. Decisions

### C1. Welcome slide 3 becomes "About your phone's compass"

The slide keeps its place (still three slides, C2) and its job of checking the sensors, but
leads with expectations. Three glanceable rows, each an icon tile, a short bold line and one
sentence:

| Row | Line | Sentence |
|---|---|---|
| Compass | **It's approximate** | Phone compass hardware is often a few degrees off, sometimes more. Sky Map can only follow what it reports. |
| Magnet | **Magnets and metal throw it off** | Magnetic cases, car mounts, railings and electronics nearby. If the sky looks wrong, try it out of the case. |
| Figure-8 | **Figure-8 when asked** | It resets the sensor, but it can't remove interference. |

The first row states, from day one, that the hardware sets the accuracy and Sky Map can't
correct it. That has to be said; the welcome is the place to say it calmly, before anyone is
frustrated.

No figures beyond "a few degrees, sometimes more": precise numbers vary by phone and would date.

### C2. The sensor check collapses to one chip

The 2.4 s staged check (spinner → tick per sensor, with haptics) only reveals what the app
knows instantly. It becomes one line — *"✓ Compass and motion sensors ready"* — in three cases:

- **Everything present:** the three C1 rows and the ready chip.
- **Compass and accelerometer present, gyroscope missing:** the three C1 rows, and the chip
  becomes a gentle warning-colour line, *"No gyroscope: the sky will move less smoothly"*.
  Tracking works, so nothing more is said, but the degraded experience is not hidden.
- **Compass or accelerometer missing:** rows 1–3 of C1 are replaced by the Manual Mode
  reassurance (`warm_welcome_slide3_no_sensors`), which is the case it matters for, and the
  chip expands to today's per-sensor rows.

The per-sensor haptics are gone (with `SensorCheckHaptics` and the `VIBRATE` permission); the
missing-sensor path does not buzz either.

### C3. The low-accuracy page becomes a snackbar

When `SensorAccuracyMonitor` reports low accuracy, the map shows a snackbar instead of
auto-opening the Compass page:

> 🧭 Your phone's compass may be off. A figure-8 can help.  **Show me** ✕

- **Show me** opens the Compass screen (C5).
- **✕** or a swipe dismisses it, which snoozes it for the rest of the session.
- **The snackbar closes itself** when accuracy recovers to High while it is showing, so a user
  who just waves the phone never needs to touch it. No "sensors have high accuracy" message
  follows: nobody asked for one.

The existing `calibration_low_accuracy_toast` (shown today when the page is turned off) is
replaced by this; it stops being a separate path.

*Implemented:* the reminder is `CompassCalibrationViewModel.reminder`, raised by
`monitorLowAccuracy()` (which the map runs while bare and started) and drawn by
`CompassReminderSnackbar` on the map's shared snackbar host, so it queues behind any other
notice rather than overlapping it. Choices the design left open:

- **Show me also snoozes for the session**, without counting as a dismissal: the user has
  just been shown what to do.
- **Unanswered, it times out** after the host's long duration (10 s) like any other map
  notice. A timeout is neither a snooze nor a dismissal, so the next warning (no sooner than
  `SensorAccuracyMonitor`'s three minutes) shows it again. An indefinite snackbar would hold
  up every other map notice behind it.
- **It hides while something covers the map** and comes back when the map is bare again,
  because it is ViewModel state rather than a one-shot; a recovery to High while it's hidden
  clears it as soon as the monitor resumes.
- A swipe is a horizontal drag past 96 dp; anything shorter springs back.
- No leading compass icon: the shared module has only Material's core icons.

### C4. Repeated dismissals offer "Stop reminders"

After the user has dismissed the snackbar **three times** (across sessions), the next one
changes its wording and actions:

> 🧭 Your phone keeps reporting low compass accuracy. Want to stop these reminders?
> **Stop reminders**  **Show me**

**Stop reminders** sets the existing "don't show again" preference, renamed in code to
`compassRemindersStopped` to match what it now does. It is not offered on the first warning, so new users don't turn the
reminder off before they know what it is for.

A count is preferred over a separate "snooze forever" button: two actions plus a close button
don't fit on one snackbar line in most locales.

To make this reversible, the Diagnostics row "Auto calibration prompt" becomes a switch
("Compass accuracy reminders"), not just a read-out.

*Implemented:* the preference is `Settings.compassRemindersStopped`, still stored under the
`dont_show_calibration_dialog` key so earlier opt-outs carry over, and the count is
`compassReminderDismissals`. The repeat snackbar has no close button but can still be swiped
away, which counts (four, five, ...) and snoozes as usual. Turning the Diagnostics switch back
on resets the count to zero, so the user is not offered Stop reminders straight away.

### C5. The Compass screen is redesigned, and always user-opened

Replaces v1's layout: figure-eight GIF, a coloured "Calibration: Poor" line, two paragraphs of
HTML and a checkbox. The new screen, top to bottom:

1. **Animated figure-8** — a phone outline tracing the path (Compose `Canvas` + path animation,
   shared by both platforms; retires `calib.gif` and the `FigureEightAnimation` expect/actuals).
2. **"Your phone reports"** with the level in large type and a 4-step meter (Uncalibrated, Poor,
   OK, Good), using the existing `statusColors`.
3. **An instruction that follows the reading**: Uncalibrated/Poor → *"Wave your phone in a
   figure-8"*; OK → *"Nearly there"*; Good → *"No need to calibrate. Your phone is happy with its
   compass. Waving more won't improve it."* Plus **Watch how** (the existing demo-video link).
4. **A callout card, "Good doesn't always mean accurate"**: *"Sky Map can only point where your
   phone's compass hardware says, and it can't correct it. If the sky still looks off, something
   nearby is probably bending the magnetic field:"* then three bullets — take it out of a
   magnetic case or mount; step away from cars, railings and speakers; indoors, steel in the
   building can do it too.
5. **Done.**

Because the page is now only ever opened by the user (C3), it loses the auto-open behaviour:
no "don't show again" checkbox, no `calibration_heading_warning` title, no auto-close at High,
no `calibration_complete_toast`. `userInitiated` disappears from `CompassCalibrationScreen`,
`Routes.CALIBRATION` and iOS's `Page.CALIBRATION_PROMPT`.

### C6. Rename "Calibrate" to "Compass"

The screen can't calibrate anything; it shows status and instructions. The entry label, the
app-bar title and the Help section title become **Compass**. `skymap://calibrate` keeps working
as a link.

### C7. Android moves the entry from the overflow menu to Diagnostics

Matching iOS, which has no menu row: the Compass screen is reached
from the snackbar, from Diagnostics → Sensors, and from Help. Diagnostics rather than Settings,
because the screen is a live read-out, not a preference.

This ships **in the same release as C1 and C3**, never before: the menu entry is how 24k users a
month currently find the explanation.

### C8. Analytics: log every way in

`calibration_opened` is logged only from the map menu (`MapScreen.kt`), so Diagnostics and Help
opens are invisible — which is why iOS shows none. Add a source parameter
(`menu` | `snackbar` | `diagnostics` | `help`) and log the snackbar itself:

- `compass_snackbar_shown_ev`, `compass_snackbar_dismissed_ev` (with the dismiss count),
  `compass_reminders_stopped_ev`.
- Retire `calibration_auto_triggered_ev` and `calibration_toast_shown_ev` with the page they
  measured.

This changes analytics events, so `PRIVACY_POLICY.md` is updated in the same PR (see
`stardroid-v2/AGENTS.md` → Privacy). The parameter carries no user data.

*Implemented:* the three snackbar events are logged, `dismiss_count` carrying the running
total after the dismissal, and the two retired events are gone. `calibration_opened` carries
`calibration_source` (`diagnostics` | `help` | `snackbar`; `menu` was dropped with the menu
row) from every way in, including Show me.

What to watch after launch: whether `calibration_opened` reappears under `diagnostics` and
`snackbar` or simply disappears, the Show me rate on the snackbar, and how many users reach C4.

### C9. Later: point at drag-to-align once AR ships

Drag-to-align (D64, [camera-ar-mode.md](camera-ar-mode.md) Part 2) already corrects exactly the
error this design talks about — a constant compass yaw offset — but it lives in AR mode, which
has not launched. When it does, the Compass screen's card gains a last line ("Still off? Line
the sky up yourself") linking to it. Not in scope now.

### C10. A compass that is listed but silent

A magnetometer that Android lists but that delivers no events is a hung driver, not a
missing sensor; a reboot clears it. It is neither low accuracy (no event carries a level) nor
absent (`getDefaultSensor` returned it), so it needed its own treatment:

- **Detection** (`compassLiveness`): after the map starts monitoring, listen for 5 seconds. The
  compass is *silent* only if it sent nothing **and** the accelerometer did, which proves events
  can flow. Both silent (sensors switched off, an emulator) is *unknown* and blames nothing.
- **Diagnostics:** the row reads **No data** in red, apart from **Absent** in grey. Light is
  exempt: it reports only on change.
- **Snackbar:** "Your phone's compass isn't responding. Restarting your phone usually fixes
  this." with a close button and no Show me, since the Compass screen can't help.
- **No spam.** A phone with no compass is *absent* and never sees it. The notice shows once
  per session and at most twice in total until the compass next delivers (which resets the
  count). It is independent of the Stop reminders switch (a fault, not a calibration nudge),
  and closing it doesn't count toward C4. It clears itself if the compass starts delivering.

*Implemented:* behind the Remote Config flag `silent_compass_notice_enabled`
(`Experiment.SILENT_COMPASS_NOTICE`), on by default, as a kill switch: the 5-second threshold
can't be tried on every phone's sensor hub. Off, the check registers no listeners. The No data
row is not gated. The count is `Settings.silentCompassNotices`. No analytics event, so the
privacy policy is unchanged.

---

## 2. Strings

New or rewritten: the slide 3 title and three row pairs (C1), the sensors-ready chip (C2), the
two snackbar texts and their two new actions (C3, C4), the Compass screen's headings,
level-dependent instructions and callout (C5), the label rename (C6) and the Diagnostics switch
(C4). About 20 strings.

Deleted: `warm_welcome_slide3_compass_calib`, `calibration_heading_warning`,
`calibration_what_to_do`, `calibration_what_to_do_user`, `calibration_do_not_show_again`,
`calibration_low_accuracy_toast`, `calibration_complete_toast`, `warm_welcome_sensor_ok` /
`_missing` if C2 drops the per-sensor rows' descriptions.

The help text's calibrate section (`help_calibrate`) is reworded to match C5's language. The
troubleshooting entry was left as is: its wording (calibrated is not accurate; metal, dashboards
and magnetic cases; move to an open area) already matches C5. All of this leaves every primary locale stale: propose a
`tm translate --all-primary --include-stale` run in the PR rather than running it.

The meter's four level labels may not fit at 11 sp in German or Russian. If they don't, drop
them and rely on the large level label above the meter.

## 3. Work plan

1. **Compass screen redesign + rename** (C5, C6) — shared UI; removes the auto-open branch.
2. **Snackbar + snooze rule + Diagnostics switch** (C3, C4) — map screen and monitor wiring on
   both platforms. Depends on 1 (the auto-open path goes away).
3. **Welcome slide 3** (C1, C2) — shared UI only.
4. **Android menu move + analytics** (C7, C8) — small; ships in the same release as 2 and 3,
   with the privacy-policy update.

1–3 can be built in parallel once 1's screen signature is settled.
