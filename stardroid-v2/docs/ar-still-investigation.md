# AR share still vs. drawn sky — investigation notes

Working notes from 2026-11-21/22. Status: **in progress**. Written so the work can resume
from a cold start. Related design doc: [`design/camera-ar-mode.md`](design/camera-ar-mode.md).

Branch `feature/ar-photo-debug-stamp`, worktree `.worktrees/stardroid-iota`
(commits `8c78b27f`, `18552205`, pushed; no PR yet). Phone: Pixel 9 Pro (Android API 37),
main camera.

## 1. The question

The user shot real photos through Sky Map's AR mode (mostly the "Night photo" still on the
Pixel 9 Pro) and shared them with the side-by-side layout (camera still left, drawn sky right).
Goal: find what could be improved. Findings so far fall into four groups: the camera still is
more zoomed than the overlay, night stills drift/blur, the noise and exposure paths differ,
and the overlay is cluttered.

## 2. Headline finding: the still is ~15% tighter than the overlay

Across every shot, features in the camera still are **larger than the drawn sky by 1.11–1.25×**,
with no meaningful rotation (≤ ~3°).

| Shot | Measured ratio (photo ÷ overlay) | Notes |
|---|---|---|
| Leo/Jupiter (first), night on | ~1.1 (eyeballed) | star matching uncertain |
| Taurus: Aldebaran–Pleiades | 1.18 | ~3° rotation, one frame |
| Orion, zoomed-in map | 1.14 | Betelgeuse–Rigel |
| Orion, wide, night on, noisy | **1.245** | Betelgeuse–Rigel; Sirius then *predicted* within ~5 px, so it is not a fit error |
| Jupiter/Mars/Regulus/Algieba, after midnight, night on | 1.11–1.13 | several pairs agree |
| Xiaomi 13T Pro (tester), Orion–Sirius, night on, 4 shots | **0.99** | scale matches; see "Xiaomi 13T Pro result" |
| Indoor, Sky Map plain vs night still | **1.01** | same scale: the night extension is not the cause |
| Indoor, Sky Map plain vs stock camera 1× | **1.15–1.18** | TV, tissue box and mug all scale by the same factor, so it is a real FOV difference, not parallax from moving the phone |

Measurements are by eye from shared images, ±3% for the indoor set, worse for the star set.
Drag-to-match was possibly used on some early star shots, so *translation* offsets from those
are not trustworthy (scale and rotation are not affected by a drag).

### What is consistent on paper

- The app's map FOV is 35.3° short-side (≈ 22–26 px/deg at the shared size), equal to lens FOV
  at 1× divided by zoom: `applyArFov` in `MapViewModel` does `baseFov / zoomRatio`.
- The still is 4080×3072 (12.5 MP), rotated 90°, scaled to a 2048 long edge (1542×2048), then
  centre-cropped to the map's aspect (918×2048 = **59.5% of width**). A 24 mm-equivalent frame
  is ≈ 56.5° across the short side, so the crop should show ≈ 35.5°: matches the map's 35.3°.
- So crop maths and the formula agree with each other. The still apparently covers ≈ 15% less
  sky than the sensor-derived 56.5° implies (≈ 49° instead).

### Hypotheses and status

1. **Aspect mismatch between FOV calc and share crop** — *rejected for the share crop*
   (`SkyShare.drawCameraColumn` centre-crops to the map bitmap's own aspect), but see 6: the
   FOV calc's own aspect input came from `displayMetrics` and is **wrong on the Pixel 5**.
2. **Night extension crops tighter than the preview** — *rejected indoors:* plain (`ext=none`)
   and night stills have the same scale. (Could still differ for dark astro scenes; unverified.)
3. **CameraX still crop / `ImageProxy.cropRect` / camera pipeline crop** — *rejected (22 Nov
   night shots, both phones):* `cropRect` is the full sensor frame (4080x3072 / 4032x3024) and
   the sensor-to-buffer matrix is identity. `SCALER_CROP_REGION` also reads ~100% at zoom 3.2,
   so zoom is applied via `CONTROL_ZOOM_RATIO` and that line says nothing about zoom.
4. **FOV formula inputs** (`LENS_INFO_AVAILABLE_FOCAL_LENGTHS.firstOrNull()` and
   `SENSOR_INFO_PHYSICAL_SIZE` on what is a logical multi-camera) — *less likely:* the stamp
   shows `id 0, sensor 9.792x7.3728 mm, focal 6.9 mm`, matching the camera's EXIF (6.9 mm,
   24 mm-equivalent). Worth keeping in view if (3) shows no crop.
5. **Zoom reapplied after the night rebind maps differently** — *open, weak:* the ratio
   varied (1.11 to 1.245) which could be zoom dependent, but reported zoom is 1.00 in the
   shots stamped so far. Needs zoomed shots (see test plan).

6. **View aspect given to the FOV formula** — *confirmed on the Pixel 5, not the cause on the
   Pixel 9 Pro.* See "Pixel 5 result" below.

### Pixel 5 result (22 Nov night, no Night mode on that phone)

Stamp: sensor 5.6448x4.2336 mm, focal 4.38 mm, still 4032x3024, map 945x2048 (aspect 2.167),
yet `lens@1x 37.1`. 37.1 implies a view aspect of ~1.92, i.e. `displayMetrics` (which can
exclude system bars the view still fills) rather than the 2.167 the GL/preview view really
has. With 2.167 the formula gives 33.2 deg at 1x (18.8 deg at zoom 1.77).

Measured in `sky_map_1795391418365.png` (Leo, zoom 1.77): Jupiter and Mars are both in the
still (Mars is a faint dot, easy to miss in a downscaled view; crop and enlarge). Still
separation 135.6 px at 29 deg, map separation 122.8 px at 30 deg: the still is **1.10x
tighter** than the map. Still width works out at ~19.0 deg vs predicted 18.8 deg (formula
with the real aspect) vs 21.0 deg claimed by the map. So the still is right and the map's FOV
is wrong, because of the aspect input. This also skews the **live** overlay on such phones.

Fix applied in `MapRoute.kt`: bind after layout and pass the PreviewView's measured
long/short ratio (`doOnLayout`) instead of `displayMetrics`. Not yet run on a device.

On the Pixel 9 Pro the formula and map agree (aspect 2.231 = display), yet the measured
mismatch is still ~1.11-1.16x. That is **unexplained** and may be a different cause. The new
stamp lines (`fov in`, `result`) are there to settle it.

Other Pixel 5 observations: Jupiter sat ~1.4 deg right of the map's position in that shot
(0.9-2.5 deg across shots, varying) while drift was only 0.1-0.4 deg, so it looks like
compass error, which drag-to-match corrects. Plain stills are capped at ~1/28 s (ISO 3.5-7k)
and stars barely register at zoom 1.0-1.77; at zoom 3.27 the sky is grainy but Jupiter shows.

### Xiaomi 13T Pro result (user tester, 14 Dec 2026, Dawn beta 2.6.0)

Four stamped share images from a tester's phone (model code `23078PND5G`, API 36), taken
21:51–21:52 UTC looking SE (Az ≈ 138°, Alt ≈ +28–31°) at Orion/Canis Major from a hazy, lit
suburban spot. Two side-by-side, two overlay. Measured by eye from downscaled images, so
±0.5° on offsets and ±1–2% on scale.

Stamp: sensor 9.99x7.5 mm, focal 6.92 mm, still 3072x4096 → 1536x2048, crop 921x2048 (60% of
width), `lens@1x 36.0`, zoom 1.00, `img cropRect` full frame, sensor→buffer identity,
`scaler crop n/a (extension session)`, `ext=night` with `camerax: night; platform: night`.
The night extension takes **1.5–1.8 s** here (6–7 s on the Pixel 9 Pro).

- **Scale matches.** Sirius–Betelgeuse separation, still ÷ map: 0.986–0.993 in all four
  shots (assuming the two stars were identified correctly in the still). The
  60% crop of the 7.5 mm side gives exactly 36.0°, and the vertical (≈ 71.7°) agrees between
  camera and a rectilinear map. So the **~15% tighter still seen on the Pixel 9 Pro is not
  universal**: this phone's night extension shows the sky at the sensor-derived FOV. The
  Pixel's pipeline (or its stamp inputs) is the odd one out.
- **Azimuth offset, camera right of map** (reported Az too high by this much), no drag
  alignment in any shot (`drag az +0.0 sensor`): shot 1 (decl off, still held) ≈ 0.6°;
  shot 2 (decl off, `MOVED`) ≈ 1.7°; shots 3 and 4 (decl **on**, +2.5°) ≈ 4–5° and ≈ 3.7°.
  Altitude within ≈ 1°.
- **What `decl` is.** The stamp's `decl` is the WMM magnetic declination at the user's location
  with "magnetic correction" on, or 0 with it off (`MapViewModel.declinationFor`), shown
  *without* the drag offset. The tester toggled that setting between shots 2 and 3; nothing
  was dragged.
- **Reading it.** 1–5° is within normal phone-compass error (see `sensor-correction-model.md`),
  so the offset on its own is not alarming. The point of interest is that switching the
  correction on moved the offset the *wrong* way by about the declination (+2.5°). With two
  shots per setting, a balcony full of rebar and no way to know the true heading, that is
  weak evidence for a sign or double-application bug and it could equally be a local anomaly.
  A cheap check: re-shoot on/off at a second heading, away from buildings, and read the sign
  convention in `SkyModel.localFrame`.
- **Motion is not the cause of the offset.** `moved dAz` was +1.63 (shot 2) and −0.96 / −1.04
  (shots 3, 4) but the offset was to the right in all four. The `track` lines do show the
  phone still drifting up to ~1.6° during the 1.5–1.8 s capture in shots 2–4; shot 1
  (`moved` −0.25/−0.37) is the cleanest.
- **Night extension works and is fast** on this phone; luma 7–8%, scrim 0, stars to roughly
  mag 3–4 visible through light pollution. `subj dist` is n/a (JPEG has no exposure tags), so
  focus quality on stars is still unknown.
- Overlay label collisions seen again: Aldebaran/Hyades, Arneb/Lepus, Saiph/−10°.

### Galaxy S26 Ultra result (user tester, 14 Dec 2026, Dawn beta 2.6.0, Android 17)

Two stamped shots (`SM-S948B`, API 37, Italian UI), Orion/Canis Major at Az ≈ 146–151°,
Alt ≈ +32–37°, from a balcony, 22:22 UTC (side by side) and 22:33 UTC (overlay). Reading
done by cropping the side-by-side shot and matching Betelgeuse, Rigel, the belt and Sirius by
eye (±~10 px at 945 px wide, ≈ ±0.4°).

Stamp: sensor 9.792x7.344 mm, focal 6.5 mm (EXIF agrees: 6.5 mm, 23 mm-eq, f/1.4), still
4080x3060 rot90 → 1536x2048, crop 945x2048 (62%), `lens@1x 38.3` (matches the sensor maths),
`img cropRect` full frame, identity transform, `ext=night` (extension offers night, bokeh,
face), capture **6.4–6.7 s**, EXIF 1/4 s ISO 1600. `subj dist n/a` so focus on stars is still
unverified, but the stars are sharp and Orion's sword is resolved in a lit suburb.

- **Scale:** the still is ≈ **1.06–1.08x tighter** than the map (Betelgeuse–Sirius,
  Betelgeuse–Rigel, belt–Sirius). Between the Xiaomi (0.99) and the Pixel 9 Pro (1.11–1.25).
- **Azimuth:** the still's stars sit ≈ **250–290 px left of the map's (≈ 10–13°)**, *after* the
  tester's drag alignment (`drag az -2.7 alt +3.8`, same in both shots; decl +3.9 on). The
  opposite direction to the Xiaomi, so the Xiaomi's "decl made it worse" reading does not
  generalise: a one-sided declination bug would push both phones the same way. Compass
  error (balcony metal, heading-dependent) fits better. Altitude: stars ≈ 1.5–5° higher in
  the still than the map.
- **Apparent rotation ≈ 7°** between the star pattern in the still and the map. An 11° azimuth
  shift at Alt 32° turns a pattern by roughly 11 × sin 32° ≈ 6°, so most of it is the azimuth
  error. The map horizon is drawn tilted 2.5° (stamp roll +2.7) while the still's rooflines
  look level, so the roll sensor may carry a couple of degrees of its own.
- **Open:** how the tester dragged (against the live preview or the stamp's map?) and whether
  the live preview showed the same 10°. If preview and still agree after a drag and then the
  still is 10° off, something differs between the two paths; if the drag was against the map
  only, it just says nothing about the still.

### Star-matching prototype (17 Dec 2026, throwaway script, not in the repo)

Does matching the still's stars to the catalog work, starting from the stamp's pose? Script:
detect star blobs in the camera pane, project `source-data/stars.csv` (mag ≤ 5.2) with a
gnomonic projection about the stamp's RA/Dec at the stamp's map FOV, then vote on a
similarity transform (scale, rotation, shift) from pairs of detections and pairs of the
brightest catalog stars, and refit on the matches. No location needed (rotation is free).

| Still | Matches (rms) | Solved scale (still ÷ map) | Solved shift |
|---|---|---|---|
| Xiaomi, shot 1 (decl off) | 15 (2.8 px) | 1.00 | +0.6° right |
| Xiaomi, shot 3 (decl on) | 14 (3.5 px) | 0.99 | +5.6° right |
| S26 Ultra, side by side | 14–20 (2.7–5.5 px) | 1.04 | −13° left, −4° up |

It solved all three first time, and the numbers agree with the by-eye readings above (the
Xiaomi shift and scale to within ~0.5° and 1–2%; the S26 Ultra scale came out 1.04 against
the eyeballed 1.06–1.08). Matches include Sirius, Aldebaran, Alnilam, Saiph and sword stars.
Limits seen: with the match radius grown, Betelgeuse and Rigel sit 10–22 px (0.4–0.9°) off a
pure similarity fit on the S26 Ultra, so there is probably a little lens distortion or
projection mismatch to model; ~100–300 noise detections per frame (bright-first helps); the
horizon region is cut by hand. Adding one radial term (below) tightened the fit: Xiaomi shot 1 rms 2.8 → 1.6 px (k1 +0.065),
Xiaomi shot 3 3.5 → 2.4 px (+0.087), S26 Ultra 5.5 → 4.5 px (+0.033, 24 matches). Same sign on
both phones; k1 and scale trade off (S26 Ultra scale 1.04 → 1.02), so the per-device "FOV
factor" is really scale plus k1. Few stars, so k2 would overfit. Stampless Pixel 9 Pro shares (21 images, 18 Dec) did not solve: with a guessed pose and the
nominal 35.3° FOV, 1 of 12 usable camera panes solved plausibly (scale 1.16, in line with the
1.11–1.25 above, but k1 came out +0.33, which is not believable) and one gave a spurious 2.0.
Solving the map pane to recover its pose failed too. The starting pose from the stamp is what
makes the solve easy, so ask testers (and us) to keep the stamp on. The prototype scripts are in `tools/ar-still-solver/` (README there). Natural next steps are a distortion term, a proper star
detector in Kotlin, and checking the solved shift against drag-to-align.

### Reference: the stock camera frame

`PXL_20261121_010200461.NIGHT.jpg` (stock Night Sight, Orion), EXIF: 3072×4080, 0.348 s,
ISO 16899, f/1.68, 6.9 mm (24 mm eq), taken 2026-11-21 01:02 UTC at ≈ 53.20°N 3.07°W.
The 0.35 s / ISO 17k look like per-frame settings; the cleanliness comes from multi-frame
merging. Rough read of Orion star spacing gave ≈ 59° across the full width, consistent with
the 24 mm-equivalent expectation (≈ 57°). The shared PNGs carry no EXIF or text chunks.

## 3. How the camera and night-mode path works (from the code)

All in `app/src/main/kotlin/com/google/android/stardroid/camera/SkyCameraPreview.kt` unless
noted. Known from reading the code unless marked *inferred*.

- **Live session** (`bindSession(night = false)`): `Preview` + `ImageCapture`
  (`CAPTURE_MODE_MAXIMIZE_QUALITY`) + an `ImageAnalysis` luma probe. Sky tuning is applied to
  preview and capture (`applySkyTuning`): AF off, `LENS_FOCUS_DISTANCE = 0` (infinity), and
  Low Light Boost AE (`CONTROL_AE_MODE_ON_LOW_LIGHT_BOOST_BRIGHTNESS_PRIORITY`, Android 15+,
  devices that list it).
- **Extension probe** (`probeNightExtension`): CameraX `ExtensionsManager`, checks
  NIGHT/AUTO/HDR/BOKEH/FACE_RETOUCH on the back camera. `stillExtensionMode` = NIGHT if
  offered, else the vendor AUTO, else NONE. On this phone the report reads
  `camerax: night; platform: night`, so the night extension is offered.
- **Night still** (`takeNightStill`): sets `capturingNight` (UI shows the "hold still"
  message), **unbinds the live session** and binds a fresh session with
  `extensions.getExtensionEnabledCameraSelector(...)` and **only** `Preview` + `ImageCapture`
  (no analysis). Both are built with `tuned = false` — the extension owns its capture settings.
  After the rebind it reapplies zoom (`reapplyZoom`), tries `pinFocusAtInfinity()` (Camera2
  interop: AF off, focus distance 0), waits `NIGHT_SETTLE_MS` (400 ms), calls `capture()`,
  then rebinds the live session and `reapplyControls()`. The preview blanks during the swap.
  If the night bind or capture returns null, `takeStill` falls back to the plain still.
- **Camera2 interop is probably ignored in the night session.** The code comment says vendor
  extension sessions may ignore Camera2 options. Evidence it is ignored for focus: an indoor
  night still at ≈ 1 m was sharp, whereas the plain still (focus pinned at infinity, honoured
  because that session uses interop) was soft. So the extension autofocuses itself.
  *Whether it focuses well on stars is unknown* (the stamp's EXIF `subj dist` will tell).
- **Manual exposure and the exposure slider**: applied to the live session via
  `Camera2CameraControl`. They do **not** carry to the night session (only zoom and the focus
  pin do) and the extension would probably ignore them anyway. They are restored only after
  the night shot. For the plain still they are now kept (previously `takeAutoStill` dropped
  them and waited 600 ms for AE).
- **What the extension returns** (from the stamps): the capture is an in-memory JPEG with
  EXIF. Night indoor: `1/100 s ISO 353` and `1/3 s ISO 77` (two shots). Plain: `1/30 s ISO 568`.
  *Inferred:* for the night session those EXIF values summarise one frame of a multi-frame
  merge, not the total exposure; the night capture takes **6–7 s wall time** (observed 6.0,
  7.2 s). The extension plausibly aligns and merges frames (sharp results despite hand-hold),
  but how it picks the reference frame is **not known** and matters for drift compensation.
- **Plain still, dark sky** (night off, auto exposure) came out nearly black: a short exposure
  with none of the live preview's low-light handling.
- **Noisy night stills** (Orion): looked like a single high-ISO frame with heavy noise
  reduction, unlike the clean Night Sight original. Whether the extension ran or the code
  fell back to the plain still is **unknown for those shots** (taken before the stamp
  existed); the stamp's `still <path> ext=` line answers this from now on. The twilight shot
  of Leo/Jupiter looked clean, so the extension does produce good stills in some scenes.
- **Share composite** (`share/SkyShare.kt`): `captureMap` (PixelCopy of the GL view), the still
  is scaled to `MAX_SHARE_EDGE_PX`, then `drawCameraColumn` centre-crops it with
  `centerCrop(...)` (`share/CropRegion.kt`) to the map's aspect, dimmed by the scrim. The map
  bitmap is captured **before** the still starts, so its pose is the pose at the start.

## 4. Drift

- Handheld indoor night still: phone moved **dAz +4.5°, dAlt −6.1°** during a 6.0 s capture.
  Propped on a table: **dAz −2.7°** over 7.2 s. The plain still (0.8 s): −0.45°.
- The map is drawn from the start pose, so for long exposures the overlay is stale by however
  far the user drifts. The stock camera and, presumably, the night extension compensate by
  aligning frames; Sky Map's overlay does not.
- Users won't have tripods, so the goal is to compensate the way the native camera does.
  Direction: use the pose track (below) to find which moment the photo corresponds to (start,
  middle, end) and render/capture the map for that pose instead of the start pose. How to
  render at a computed pose (capture the map at the right time vs. re-render) is undecided.

## 5. Other observations (overlay and capture)

- **Label clutter**: collisions around Leo ("Leonids"/"Algieba"/"Adhafera"), "Aselus
  Borealis/Australis", "Orion Nebula"/"Hatysa", "Lepus"/"Arneb"/"Nihal", "Columba"/"Wazn",
  "Sagitta"/"Sham", and labels clipped at the edge. Galaxy icons overlap labels (Alterf, Leo).
  "Prima Hyadum" sits on a constellation line.
- **Planet discs**: Jupiter and Mars are drawn as ~65 px textured discs against pinpoints in
  the photo, hiding the star position underneath.
- **Overlay density**: constellation lines, equatorial grid and ecliptic all at once compete
  with faint stars in the share image.
- **Compass**: where drag-to-align was not used (Orion wide), the photo was ≈ 5° left of the
  overlay in azimuth after correcting scale, with altitude within ≈ 1°. Plausible compass
  error; not conclusive (Wales, declination ≈ −0.9° to +0.2°).
- **Star streaks**: some night shots show short same-direction dashes (stack misalignment),
  so star positions in night stills are good to tens of pixels only.

## 6. What the debug stamp records

Switch: **"Debug stamp on shared image"** under "Night photo" in the AR still controls
(`StillModeControl` in `ui/map/MapRoute.kt`), state in `ArCaptureViewModel.debugStamp`. Text
is drawn under both layouts by `SkyShare.appendStamp`. Code: `ArStamp.kt` (data + formatter,
`shared/viewmodels`), `ShareDebugStamp.kt` (app side), tests in `ArStampTest.kt`. Everything
is marked `TODO(ar-debug-stamp)` for removal.

Lines, top to bottom: app version and device; UTC and capture duration (plus `SKY TIME` if time
travel shifts the sky clock); magnetic declination (no location); RA/Dec, Az/Alt, roll;
drag-to-align offsets and sensor/manual frame; `moved dAz/dAlt` before→after (`MOVED` over
0.5°); **`track`** (up to five pose samples through the capture, time:dAz/dAlt/dRoll from the start);
map FOV rendered, lens FOV at 1×, zoom, expected lens/zoom, bitmap size, px/deg; still path
(`auto`, `auto (manual kept)`, `night`, `night failed -> auto`, `auto (night unavailable)`) and extension mode;
source size, rotation, share size and the centre-crop (% of width kept); camera-reported zoom
and EXIF **subject distance**; **`img cropRect`**; **`sensor->buffer`** transform;
**`scaler crop`** (plain session only; "n/a (extension session)" for night); EXIF exposure
line; lens/sensor summary; extension report; exposure index and manual ISO/shutter; scrim and
preview luma.

Privacy: the stamp prints no location (az/alt, RA/Dec and UTC are enough for the FOV question),
only app version, device model and pointing. Still temporary; remove it before the investigation
ships.

Diagnostics (EXIF read, result callback, result wait, the stamp report) and the
"manual options kept on the still" behaviour run only while the stamp is on; with it off the
plain still drops manual options and lets AE settle, as before.

## 7. Test plan and what we need from testers

**Ask for beta testers** (they only have the share button and the stamp switch): on a clear
night, phone propped or braced, stamp on, side-by-side layout, **Night on**, a target with two
bright, widely separated stars (Orion + Sirius). Take the same view at **1×, 2× and 3–5×
zoom**, plus one shot of a second target well away from the first. Say whether they used
drag-to-align (and against what), and share the images unedited. The zoom set is what tells
us whether the scale factor is constant per device or moves with zoom; nothing so far has
been shot above 1× except on the Pixels.

Lab plan (our own phones):

Same aim for each, phone propped, **no drag** (reset alignment first), side-by-side layout,
stamp on. Targets with two bright, widely separated stars (Orion + Sirius, or Jupiter +
Regulus).

1. Stock camera Night Sight (the FOV reference; keep the original JPEG for EXIF).
2. Sky Map, Night on, 1×.
3. Sky Map, Night off, **manual** ISO ≈ 3200 and shutter ≈ 0.5–1 s (auto gives black).
4. Sky Map, Night off, auto exposure (probably black; the stamp still reports crop/EXIF).
5. Repeat 3 at ≈ 2× zoom, 6. repeat 2 at ≈ 2× zoom (is the ratio zoom dependent?).
7. A second target ≈ 90° around the sky (does the azimuth offset vary with direction?).
8. Optional: repeat 2 after a figure-eight to see whether compass calibration changes it.

Reading the results: if `scaler crop` or `img cropRect` shows a ≈ 85% crop, that is the
cause of the 15% (fix: derive the real still FOV and crop the map to match, or fix the
stream). If crop fields are full-frame and the ratio persists, revisit hypothesis 4/5. An
indoor repeat with the phone **not moved** between the stock and Sky Map shots would give a
cleaner stock-vs-plain comparison than the first one did.

### Status 18 Dec 2026 (to resume from a cold start)

- Waiting on **stamped Pixel 9 Pro shots** (Orion at 1× and 2×, plus a second target): the 21
  stampless shares in `~/Downloads` (`sky_map_1794*`, `sky_map_1795*`) could not be solved.
  Enable "Debug stamp on shared image" under Night photo.
- Branch `feature/ar-stamp-roll-track` (worktree `stardroid-iota`): roll added to the stamp's
  `track` line, the solver prototypes, and these notes. Not pushed; no PR yet.
- Wanted next: make it work with the **Moon in shot**. It is the most visible target, and it
  swamps the frame, so star matching will often fail around it. Ideas: the Moon's ephemeris
  position is an exact one-point anchor (its disc centroid gives the shift, so the compass
  error, with no stars needed); its disc (≈ 0.52°, from the ephemeris) gives px/deg to
  maybe 5% and so a scale check; planets in frame (Saturn, Jupiter) add anchors; mask the
  glare halo before detecting stars; the horizon line gives roll. Two anchors (Moon + a
  planet or bright star) would give shift, scale and rotation.
- Then: proper star detector and solver in Kotlin (`shared`), distortion term, per-device
  scale/k1 table, optional "Label stars in photo" and "Align map to stars" switches (the second
  needs the map rendered at a computed pose).

## 8. Next steps (ordered)

1. Install the latest debug build on both phones (none was connected when last tried) and
   take stamped shots. Check the Pixel 5 map now matches its still (aspect fix) and read the
   new `result` (zoom ratio, stabilisation, distortion correction, focus distance, intrinsics)
   and `fov in` (aspect used, PreviewView size) lines on the Pixel 9 Pro to explain its 1.12x.
2. Pixel 9 Pro: if `LENS_INTRINSIC_CALIBRATION` gives a different FOV from the sensor maths,
   use it; also consider reading the still's real FOV from its own metadata and cropping the
   map capture to match, so the share composite is right whatever the pipeline does.
2a. Take a Pixel 5 shot with two known bright objects (e.g. Orion's belt) to confirm the
   scale directly after the fix.
3. Overlay pose for night stills: pick the correct moment from the pose track and render the
   map for it (design open).
4. Decide whether the plain (Night off) still should get a longer exposure so it is usable
   for sky shots (Pixel 5 has no Night mode and is capped near 1/28 s). Idea: choose the
   exposure time from gyro-measured motion so blur stays under a few pixels, or Low Light
   Boost; consider removing the Night off choice.
5. Check whether the extension's own autofocus is adequate for stars (`subj dist`).
6. Look at noise: stack several short frames ourselves if the extension is not engaging in
   dark scenes.
7. Overlay polish: label collision avoidance, smaller planet markers, calmer default layers
   for share images.
8. Remove the debug stamp; update `PRIVACY_POLICY.md` if anything of it ships.

## 9. Environment notes

- New worktree `.worktrees/stardroid-iota` was created (all other Greek worktrees were in
  use); the four build-critical untracked files were copied from the main checkout.
- `./gradlew check` passes (ktlint, Konsist, JVM and iOS-simulator tests). A first run failed
  at `iosSimulatorArm64Test` (`xcrun` exit 126) because the Gradle daemon predated the new
  Xcode (27.2); a fresh daemon fixed it.
- Debug build installed with `./gradlew :app:installGmsDebug` (Pixel 9 Pro `4C151FDAP000F6`;
  Pixel 5 `15271FDD4003KY`, where the old Play-signed app had to be uninstalled first). The
  commits after `b5cf871e` (result/fov-in stamp lines and the aspect fix) are not installed.
- Shared images and the stock original used here are in `~/Downloads`
  (`sky_map_17952*.png`, `PXL_20261121_010200461.NIGHT.jpg`, `PXL_20261122_000145630.jpg`).
