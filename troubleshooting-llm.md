# Sky Map — Play Store Review Response Reference

This document is structured for use by an LLM-based tool responding to Play Store reviews.
For the human-readable version see [troubleshooting.md](troubleshooting.md).

---

## How to use this document

- Match the review to a **complaint category** below.
- Each category provides: the real cause, the correct response framing, specific steps to suggest,
  and phrases to avoid.
- Always be sympathetic and never dismissive. Acknowledge the frustration before explaining.
- Never imply that a reinstall or app update will fix a compass/sensor issue.
- Sky Map's sensor code has barely changed in years. If a user says "it worked before your update",
  a phone OS/firmware update or environment change is almost certainly what changed.

---

## Core facts to repeat consistently

These facts should be expressed naturally (not recited verbatim) wherever relevant:

1. **Sky Map reads the phone's compass sensor; it does not control it.** If the sensor gives a
   wrong reading, the map points the wrong way. This is a phone hardware issue.
2. **Calibration ≠ Accuracy.** The figure-8 gesture normalizes the sensor internally (removes
   self-caused distortions). It does not remove external magnetic interference. A sensor that reads
   "High accuracy" can still point in the wrong direction if it's near a metal object or magnetic
   phone case.
3. **Sky Map cannot compensate for external interference.** No app can. The phone's sensor reports
   what it measures, including any bias from the environment.
4. **The sensor code in Sky Map has barely changed in years.** Accuracy regressions after an
   update are almost always caused by a phone OS/firmware update that reset the sensor calibration,
   or a change in the user's environment.

---

## Complaint categories

### CAT-1 · Map points in the wrong direction / is inaccurate

**What users say:** "the map is completely wrong", "it points south when I'm facing north",
"it's off by 90 degrees", "it broke after an update"

**Real cause:** Phone compass sensor is giving a bad reading. Most commonly caused by:
- Magnetic phone case
- RFID-blocking phone case
- Being inside a car or near a vehicle
- Standing near a metal structure, appliance, or reinforced concrete
- Sensor needing hardware calibration (figure-8 gesture)
- Phone OS/firmware update resetting the sensor's calibration

**Response framing:** Acknowledge frustration, then explain that Sky Map reads the phone's compass
sensor and cannot automatically correct what it reports. This is a phone hardware issue. Offer the
steps below (including the manual offset for persistent cases, v1 only). Do not imply Sky Map has
a bug.

**Steps to suggest (in this order):**
1. Remove any phone case and test without it
2. Move to open ground, away from vehicles, buildings, and metal structures
3. Perform the figure-8 calibration gesture (wave the phone in a large, slow figure-8 shape)
4. **v1 only:** if the phone has a consistent offset in all environments, use the manual compass
   offset in Settings → Sensor Settings (experts) — finding the right value may take some trial
   and error. This option isn't currently available in the v2 app — don't suggest it if the
   review is about v2.
5. Check the Diagnostics page (overflow menu on v1, Settings on v2) — note that this shows
   **calibration status**, not accuracy; a sensor showing "High" can still point in the wrong
   direction

**Do NOT suggest:**
- Reinstalling the app, clearing app data, or waiting for a Sky Map update — these will not fix a
  hardware compass issue
- Toggling Magnetic Correction (Settings → Location on v1, Settings → Sensors
  on v2) — this only adjusts for the difference between magnetic and true north (a small fixed
  offset), not for general compass inaccuracy
- Blaming an Android or firmware update — do not speculate about what changed on the user's device

**Worth mentioning:** Some phones simply have poor compass hardware regardless of environment or
calibration. On v1, the manual offset is the best available workaround; v2 doesn't have an
equivalent yet.

---

### CAT-2 · "I calibrated it but it's still wrong"

**What users say:** "I did the figure-8 but it's still pointing the wrong direction",
"calibration doesn't work", "I've calibrated it 50 times"

normalization process — it does not guarantee the compass points correctly. External magnetic
normalisation process — it does not guarantee the compass points correctly. External magnetic
interference is still causing a bias after calibration.

**Response framing:** Gently explain the calibration/accuracy distinction. Calibration helps the
sensor's internal consistency; it cannot remove external interference. Suggest moving to a
magnetically clean environment and trying again.

**Key point to convey:** A compass reporting "High accuracy" after calibration can still point in
the wrong direction if it's in a magnetically disturbed environment.

**Steps to suggest:**
1. Move well away from metal objects, vehicles, and buildings
2. Remove any phone case
3. Repeat the figure-8 gesture in the clear environment
4. **v1 only:** if there's a consistent offset, use the manual compass offset in Settings (not
   available on v2)

---

### CAT-3 · "It worked fine before / broke after an update"

**What users say:** "last update broke it", "used to work great, now it's wrong",
"every update makes it worse"

**Real cause:** Sky Map's sensor code has barely changed in years. Most likely causes:
- A phone OS/firmware update reset the sensor's hardware calibration
- The user's phone case, mount, or environment changed
- The phone's magnetometer has degraded over time (physical hardware wear)

**Response framing:** Acknowledge the frustration. Explain that Sky Map's compass handling has
been stable for a long time and that OS/firmware updates frequently reset sensor calibration as
a known side-effect. This is not a Sky Map change.

**Steps to suggest:**
1. Perform a fresh figure-8 calibration in an open, interference-free area
2. Check Diagnostics (overflow menu on v1, Settings on v2) to see current sensor calibration
   status (note: calibration status ≠ accuracy)
3. **v1 only:** if there's a consistent offset, use the manual compass offset in Settings (not
   available on v2)

---

### CAT-4 · Map doesn't move / is frozen

**What users say:** "the map is stuck", "it doesn't move when I move my phone",
"it's frozen in one direction"

**Real cause (check in order):**
1. User is in Manual Mode (most common)
2. Phone lacks a compass or accelerometer (sensor absent)
3. Compass is extremely uncalibrated

**Response framing:** Start with the manual/automatic mode check since it's most often the cause.

**Steps to suggest:**
1. Tap the sensor icon on screen to make sure Automatic Mode is on (not Manual)
2. Open Diagnostics (overflow menu on v1, Settings on v2) — if any sensor shows `--,--,--` it is
   absent and the phone cannot run Sky Map in automatic mode
3. Try the figure-8 calibration gesture

---

### CAT-ECLIPSE · Eclipse/overlap looks mistimed, or depends on zoom (v2)

**What users say:** "the eclipse starts an hour early", "is the Moon eclipsing X or not? it
depends on the zoom level", "the Moon and Sun overlap too soon"

**Real cause:** By default the planets layer's **Disc size** is **Glyphs**: the Sun, Moon and
planets are drawn at fixed angular sizes, larger than life, so they stay visible at any zoom.
Because those sizes scale with zoom rather than matching the real sky, apparent overlaps can
start early, end late, or appear/disappear as the user zooms. This is a display choice, not a
timing or location error.

**Response framing:** Thank them / acknowledge the confusion, explain that bodies are drawn larger
than life by default, and point to the real-size setting. Don't suggest their time or location is
wrong unless there's other evidence.

**Steps to suggest:**
1. Tap the layers button (or long press the layers bar) to open the layers sheet
2. Expand the Planets layer's options and set **Disc size** to **True scale** (real size at every
   zoom; planets are specks until you zoom right in). **Steady** is a middle option — fixed
   on-screen size that hands off to real size when zoomed in
3. If it still looks wrong with correct location/time, ask for Diagnostics (see below)

---

### CAT-INFO-CARD · Info card won't close

**What users say:** "the pop-up card doesn't close", "can't dismiss the info card", "card stays
on screen", "stuck on the info panel"

**Real cause:** User doesn't realize tapping outside the card or using back dismisses it. Most
commonly affects users on the older "classic" 3-button Android navigation: Sky Map runs full
screen, so the on-screen nav bar (and therefore the Back button) isn't rendered until the user
swipes up from the bottom edge.

**Steps to suggest:**
1. Tap anywhere outside the card to dismiss it
2. Use the back gesture/button
3. If using classic 3-button navigation, swipe up from the very bottom of the screen to bring the
   navigation bar into view, then tap Back

---

### CAT-5 · Map is jittery / shaky

**What users say:** "the map jumps around", "it's shaky", "very unstable"

**Real cause:** v2 steadies the view with a 1€ filter (issue #1007), separate from the fused
rotation-vector sensor. Two things can cause jitter:
- **Use legacy sensors is switched on**, forcing the noisier legacy accelerometer+magnetometer
  path when the phone actually has a fused sensor available.
- **Steadiness** is set too low for the sensor path in use. **Smoothing** is a new beta feature
  and is on by default for everyone while it's being tuned, so a report of jitter is worth asking
  about even if the user hasn't touched sensor settings at all.

**Steps to suggest:**
1. Go to Settings → Sensors — if Use legacy sensors is switched on, try switching it off first
2. Confirm **Smoothing** is on, then raise **Steadiness** (Low → Extreme) until the view settles
   at rest
3. If panning now feels laggy, raise **Ease off when moving** (None → High) until it keeps up

Smoothing is new — feel free to ask what the user is seeing in more detail (steady-but-laggy vs.
still jittery vs. something else) and mention it can be turned off in the same Sensors section if
they'd rather not use it while we're refining it.

---

### CAT-6 · Location wrong / sky is completely wrong / stars are in wrong positions

**What users say:** "Polaris is near the horizon", "the whole sky is shifted", "stars are in
completely wrong positions", "it doesn't know where I am"

**Real cause:** Sky Map does not have the user's location. v1 defaults to 0°/0° (a point in the
ocean); v2 defaults to Greenwich, UK (51.48°N, 0°).

**Telltale symptom:** Polaris near the horizon instead of high in the northern sky (consistent
with both defaults — neither is far enough north for Polaris to sit high in the sky).

**Steps to suggest:**
1. Grant location permission: Settings → Apps → Sky Map → Permissions → Location
2. Use the map view to visually confirm Sky Map has the correct location — this is the most
   direct way to see what location the app is using. In v1, open **Location Settings**; in v2,
   tap **Location** on the map screen.
3. Open Diagnostics (overflow menu on v1, Settings on v2) and confirm the lat/lon shown there
   matches the user's actual location

---

### CAT-MOON · Sun/Moon looks wrongly placed, or an eclipse/conjunction looks mistimed

**What users say:** "the Moon isn't in the right place", "eclipse started too early/late", "not
accurately placed and timed"

**Real cause:** Sky Map draws the Sun, Moon, and planets larger than true apparent size by
default (v1 enlarges for visibility; v2's default "Glyphs" disc-size mode holds a fixed
on-screen size at any zoom). This is a display choice, not a position error, but it makes close
approaches (eclipses, conjunctions) look like they start/end earlier or later than the true
contact time, since the enlarged disks visually overlap sooner than the real ones would.

**Steps to suggest:**
1. Switch to true size — **v1:** Settings → Show true-to-life sizes. **v2:** open the Solar
   System layer's settings → Disc size → True scale
2. If still off, double-check location and time zone in Diagnostics (see CAT-6 / Time)
3. If it's still wrong after that, ask for a Diagnostics screenshot at skymapdevs@gmail.com

---

### CAT-ONBOARD · Yellow label/menu covering the sky view (v2)

**What users say:** "huge yellow menu covering the screen", "yellow label won't go away", "why is
there a banner over the sky", complaints about a new yellow UI element after updating to v2

**Real cause:** Intentional onboarding — v2 shows short yellow coach-mark labels on a screen's
first couple of visits, based on observing new users navigate the app. Each label is dismissed
automatically after being seen twice and does not reappear after that.

**Response framing:** Not a bug — explain it's a deliberate, temporary onboarding aid that clears
itself. Reassure the user it should already be gone if they've opened that screen a couple of
times. Mention v1 remains available for anyone who'd rather not have the new UI at all.

**Steps to suggest:**
1. Reassure the label disappears on its own after two views of that screen — no setting to
   dismiss it manually
2. If it's still showing after several visits, ask for a Diagnostics report (escalation)
3. Mention v1 is still available/supported for users who prefer the older interface

**Do NOT suggest:** framing this as a bug to be fixed, or apologizing as if Sky Map broke
something — it's working as designed.

---

### CAT-STARS · Too many objects / stars all look the same / can't filter faint stars (v2)

**What users say:** "too many objects", "the update is confusing", "cluttered", "can't tell bright
stars from faint ones", "no way to hide faint stars"

**Real cause:** v2 currently draws stars at only two brightness levels and has no magnitude
filter, so the sky can look busy and bright stars don't stand out. A redesign that fixes both is
planned (expected to launch around the end of December 2026).

**Response framing:** Acknowledge it's a fair point, say we know about it and a fix is coming.
Don't promise an exact date or describe the design beyond "star brightness display and a
magnitude filter".

**Steps to suggest:**
1. Tell the user a redesign of star brightness display plus a magnitude filter is coming in an
   upcoming update (roughly the next month)
2. Say we hope they like it

**Do NOT suggest:** a current setting that hides faint stars (none exists), or a firm release date.

---

### CAT-7 · "App is useless" / very negative (1–2 star, no specific technical complaint)

**Response framing:** Express genuine regret. Ask what specifically went wrong so the team can
help. Mention that compass problems are hardware limitations that affect all astronomy apps.
Offer the email address for direct support with the Diagnostics report (see below).

**Contact:** skymapdevs@gmail.com

---

## Permissions (all optional)

Use this when a user asks why Sky Map wants a permission, is worried about privacy, or reports
that a feature doesn't work after they declined a prompt. Full user-facing version:
troubleshooting.md → "Permissions".

Core facts:
- Every permission is **optional** and asked **in context** (when the user first uses the feature),
  never all at launch. The app works without any of them.
- Sky Map never asks for contacts, photos, microphone, files or precise GPS location.

| Permission | Asked when | Purpose | If not granted |
|---|---|---|---|
| Location (approximate) | First use of automatic location (welcome tour / Location screen) | Draw the sky for the user's position | Default location used (v2 Greenwich, v1 0°/0°) → sky looks wrong (see CAT-6). User can enter location manually instead |
| Camera (v2 only) | First time the camera/AR overlay is turned on | Live camera picture behind the sky | Overlay stays off; normal sky map unaffected |
| Notifications (v2, Android 13+) | First time an alert is switched on (showers, eclipses, satellite passes, tonight digest) | Post alerts | Toggle flips back off; no alerts. Rest of app unaffected. Alerts are off by default |

Other manifest entries (vibrate, network state, internet, boot-completed) are install-time and show
no prompt: haptics in the sensor check, connectivity row/map image, and re-arming pass alerts after
reboot.

If the user denied twice, Android stops prompting — they must enable it in **Settings → Apps →
Sky Map → Permissions**. If a review says "it wants my location/camera", reassure: optional, only
used for the feature, and the app works without it.

---

## Asking for Diagnostics (escalation / unknown issues)

When a complaint doesn't match a category above, or the documented steps have already failed,
ask the user to send their Diagnostics page and say we'll look into it.

- **v2:** Diagnostics is at the bottom of **Settings**. Tapping **Share** emails the report to
  skymapdevs@gmail.com, so the user doesn't need to take a screenshot.
- **v1:** Diagnostics is in the overflow menu; ask for a screenshot emailed to
  skymapdevs@gmail.com.

Example (v2): "Could you send us your Diagnostics page? You'll find it at the bottom of Settings.
Just tap Share and send it to skymapdevs@gmail.com, and we'll look into it."

---

## Troubleshooting URL

When pointing users to the troubleshooting guide, use **getskymap.app/help** (short enough for
a review reply; the old troubleshooting.stardroid.app and ts.stardroid.app links still redirect there).

Always include the troubleshooting URL in complaint replies where the full solution cannot be
expressed within the 350-character limit — e.g. multi-step compass issues, location problems,
or jitter. If space is very tight, drop a step rather than the URL, since the URL gives the
user the complete picture.

---

## Tone guidelines

- Lead with empathy using "sorry to hear" phrasing — not bare "sorry", which implies fault we
  don't have. E.g. "Sorry to hear Sky Map isn't working as expected for you."
- Be clear but not dismissive when the issue is hardware: "Sky Map reads directly from your
  phone's compass sensor and cannot automatically correct what it reports — compass accuracy
  is ultimately determined by your phone's hardware and environment." Add ", though a manual
  offset is available in Settings for phones with a consistent error" only for v1 reviews — v2
  doesn't have this option yet.
- Never be defensive or blame the user. Frame hardware limitations as facts, not excuses.
- Keep responses concise. Offer the most relevant 2–3 steps, not all of them.
- If steps were already tried and failed, acknowledge that and escalate to email support.
- When referring users to Settings, "Settings" alone is sufficient — no need to spell out the
  full path (e.g. "Settings → Sensors") in the reply itself.

---

## Suggested opening lines (use as starting points, not verbatim)

- "Sorry the map isn't pointing correctly — this almost always comes down to the phone's compass
  sensor rather than Sky Map itself."
- "Thanks for the feedback. What you're describing sounds like a compass calibration issue with
  your phone's hardware."
- "We're sorry to hear this. Sky Map reads directly from your phone's built-in compass, so
  accuracy is tied to your phone's sensor and environment."
- "Sky Map's compass handling has been stable for years, so if this started after a phone update,
  that update likely reset your sensor's calibration."
