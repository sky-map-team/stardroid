# Sky legibility (2.5.0) — bug and simplification plan

**Scope:** the v2 code merged between the 2.4.0 release merge (`d195194e`, 2026-12-01) and
`0d153cc2` (2026-12-05): the sky-legibility work (faintest-object slider, presets, Check my
sky, star size/brightness/colour ramps, chart halo, first-magnitude glow, horizon dimming, zoom
reveals, hidden-object rules, search pin) plus the smaller PRs that landed beside it. About 140
code files. Data, tooling scripts and translations were not reviewed.

**Method:** read every changed non-test source file, traced the limit and search-pin wiring
end to end on both platforms, and compared the GLES3, Metal and GLES1 render paths.

**Progress:** B1–B3 (with D3, including the horizon-aware "too faint" label) in PR 1442.
D2 + S5 in PR 1443. S1, S7, N3 in PR 1445. S2, S3, S4, X2, X3, N1, N2, N8 in PR 1446.
S6, S8, S9, S10, S11, N4–N7, N9 in PR 1451. X1 phases A–B in PR 1454. N10 in PR 1456
(Material's disabled colour everywhere). X1 phase C in PR 1458, phase D in PR 1460. S7b
(measured, then fixed) in PR 1463. None open.

**No code was changed when this was written.** Line numbers are as of `0d153cc2` and will
drift: find each place by the quoted text, not by the number.

---

## How to use this plan (rules for the model doing the work)

1. **Decisions first.** Items marked *needs D1*, *needs D2* or *needs D3* wait for the
   maintainer's answer in [Decisions](#decisions-for-the-maintainer). Do not pick an option
   yourself.
2. **One PR per group** in [Suggested PR sequence](#suggested-pr-sequence). Work in a free
   Greek-letter worktree on a feature branch, as the root `AGENTS.md` says. Never commit to
   `master`.
3. **Do not change:** DataStore keys (`faintest_star_magnitude`, `dim_toward_horizon`,
   `star_colors`, `zoom_reveals`, `first_magnitude_glow`), string resource names, analytics
   event or parameter names (`AnalyticsEvents.kt`; the privacy policy describes them), or any
   shader file. Nothing in this plan needs a new string, so no `tm translate` is needed.
4. **Conventions:** GPLv3 header on every new `.kt` file (see `stardroid-v2/AGENTS.md`);
   100-character lines; no inline trailing comments inside argument lists; short comments that
   say *why*.
5. **Verify** each PR with `./gradlew check` from `stardroid-v2/` (unit tests, ktlint, Konsist,
   and the iOS simulator tests on a Mac with Xcode). Run `./gradlew ktlintFormat` first if
   ktlint fails. For render changes, also run
   `./gradlew :render:gles3:connectedDebugAndroidTest` when a device or emulator is attached,
   and say in the PR whether you could.
6. **Stop and ask** if the code no longer matches what an item describes, or if a step would
   change behaviour the item does not mention.

---

## Summary

| ID | What | Kind | Size | Needs |
|---|---|---|---|---|
| B1 | Search-pin star fades to nothing near the horizon | Bug | S | — |
| B2 | Pinned planet judged by the raw limit, not the zoom-revealed one | Bug | XS | — |
| B3 | Check-my-sky analytics fired from inside composition; stale availability | Bug (minor) | S | — |
| D1 | GLES1 fallback ignores most of the new limit rules | Decision | — | maintainer |
| D2 | DSO/planet labels outlive tappability by half a magnitude | Decision | — | maintainer |
| D3 | Searched star faded by horizon dimming gets no pin | Decision | — | maintainer |
| X1 | GLES3 keeps its own copies of the shared point/icon/label builders | Duplication | M→L | done: PRs 1454, 1458, 1460 |
| X2 | Both apps wire three SkySettings flows into ObjectInfoViewModel by hand | Duplication | S | — |
| X3 | Satellite search aliases written twice (Android lambda, iOS function) | Duplication | XS | — |
| S1 | One per-frame `FrameLimit` instead of re-deriving limit + zenith everywhere | Simplify | M | — |
| S2 | SkySettings: duplicate limit alias, pass-through switches, recomputed preset | Simplify | S | — |
| S3 | LayersViewModel switch boilerplate and small dead code | Simplify | S | — |
| S4 | Check my sky: pass `Ready`, share `groupLetter`, non-null group limit | Simplify | XS | — |
| S5 | Drop `LabelPrimitive.obeysMagnitudeLimit` | Simplify | S | D2 = A |
| S6 | Four copies of `smoothstep` in `:render:api` | Simplify | XS | — |
| S7 | Metal image uniforms: magic slot, stale comment | Simplify | XS | — |
| S8 | SolarSystemLayer small duplications | Simplify | XS | — |
| S9 | Three hand-rolled "draw a star like the map does" routines in the UI | Simplify | S | — |
| S10 | MapViewModel.renderState's Triple/Pair destructuring | Simplify (optional) | S | — |
| S11 | LayersSheet's two copy-pasted LayerRow loops | Simplify (optional) | XS | — |
| N1–N10 | Stale comments and nits | Nit | XS | — |

---

## Decisions for the maintainer

**Answered 2026-12-05:**
- **D1 = A.** GLES1 is deprecated and will be deleted. Do no GLES1 work at all, and don't
  write tests for GLES1 behaviour. Only fix its stale KDoc (N7).
- **D2 = A.** DSO and planet labels hide at the limit, as star labels do (then S5).
- **D3 = A.** While a search pin exists and a limit is set, always draw the pin; the
  "too faint" label appears only where the map drops the object's own label (the limit as
  lowered toward the horizon). This applies to stars and deep-sky objects alike.
- **Simplifications:** approved, on condition that moving GLES3 onto the shared code costs no
  performance. X1 phases C–D need a before/after frame-time comparison on a device (the D19
  perf gate plus a manual pinch-and-pan check) before they merge.

### D1 — How much of the new limit should the GLES1 fallback honour?

GLES1 is no longer the default (`Experiment.GLES3_RENDERER` ships `true`, so new installs get
GLES3), but it is the path for devices without GL ES 3.0, for users who chose it in Settings,
and for everyone if the remote kill switch is flipped. The design doc says "GLES1 gets nothing
new", but the shared layers and ViewModels now assume a backend that does. On GLES1 today:

- **Star labels outlive their stars.** GLES1's `LabelDrawer` ignores
  `LabelPrimitive.obeysMagnitudeLimit`, so with a limit set, a hidden star's dot is gone but
  its name still draws over empty sky.
- **Planet images and DSO icons never fade** (GLES1's `ImageDrawer`/`IconDrawer` have no
  `ObjectFade`), and DSO/planet labels ignore `skyLimitMagnitude`, yet taps ignore those objects
  once "hidden". A visible, labelled Uranus or M33 cannot be tapped. Searching for a hidden DSO
  draws a second icon over the still-visible original.
- **Zoom reveals and horizon dimming do nothing**, but taps and search use the zoom-revealed
  limit, so on GLES1 a star the zoom "revealed" is tappable but not drawn. B1 and D3 below fix
  the search side of this.

Options:

- **A. Accept it** (recommended if the kill switch is not expected to be used). Only fix the
  stale `RendererBackend` KDoc (N7). B1 already stops search leading to empty sky on GLES1.
- **B. Label parity only.** GLES1's `LabelGlyph` gains `obeysMagnitudeLimit` and
  `skyLimitMagnitude`, and its pre-filter applies the same rule as `LabelFrame`, using
  `state.magnitudeLimit` with no horizon or zoom term. About 20 lines; no per-frame cost.
- **C. Full parity** (labels, ObjectFade on images and icons, zoom reveal). Zoom reveal means
  rebuilding GLES1's baked point buffers whenever the revealed limit changes, which is on every
  pinch frame. Not recommended.

### D2 — When does a fading DSO or planet stop being "there"?

Stars use one rule everywhere: past the limit they are hidden. Their dot fades over the next
0.5 mag, but their label goes, taps ignore them, and the card says "too faint".

DSOs and planets use two rules. `LabelDeclutterer.passesMagnitude` keeps their label until
`skyMagnitude < skyLimit + FADE_RANGE_MAGNITUDES`, that is while any trace of the icon or image
is drawn. But `HiddenObjects.isHidden` (taps, card, search pin) calls them hidden as soon as
they pass the limit. In that half-magnitude band the object is drawn and labelled but cannot be
tapped, which is what §1.9 says must not happen ("tapping empty sky never selects something you
were told isn't there" holds, but the converse fails).

- **A. Labels hide at the limit, like stars** (recommended). Change the `skyMagnitude` clause
  to `skyMagnitude <= skyLimit`. One rule for every object, and it enables S5.
- **B. Taps accept objects up to limit + 0.5.** Keeps labels on faded objects; tap, card and
  search-pin rules all have to move together.
- **C. Leave it.**

### D3 — Should search pin a star that horizon dimming has faded?

`HiddenObjects` deliberately ignores the horizon term (taps and search use
`SkySettings.effectiveLimit`). So a searched star near the horizon that is within the limit but
faded by "Dim toward the horizon" (on by default) gets no pin, and the search arrow leads to an
empty patch of sky. The same happens on GLES1 for a star only the zoom reveal brings in.

- **A. Always draw the pin point while a pin and a limit exist** (recommended). The
  "too faint" label still appears only when `HiddenObjects` says hidden. With B1's fade-immune
  appearance, the pin then shows through any horizon or backend fade. When the star is visible,
  the pin must be drawn at the star's own magnitude (`minOf(magnitude, limit)`) and with the
  "Star colours" setting applied. It is opaque and draws above the Stars layer, so a pin at the
  limit's size would cover a bright star's centre with a small, dim disc.
- **B. Leave it.** Matches the documented "horizon dimming stays out of it", at the cost above.

---

## Bugs

### B1 — The search-pin star fades to nothing near the horizon

**Where:** `shared/layers/.../layers/SearchPinLayer.kt` (`PointAppearance.Stellar(magnitude =
limit, ...)`, around line 70; `scenes()` around line 42).

**Problem.** A hidden searched-for star is drawn as `Stellar(magnitude = limit)`, where `limit`
is `SkySettings.effectiveLimit`, which has no horizon term. Both point shaders lower the limit
per vertex by `horizonPenalty` (up to 1.5 mag below 15° altitude), so the pin's overshoot equals
the penalty. Below about 6° altitude the overshoot passes `FADE_RANGE_MAGNITUDES` (0.5) and the
pin's alpha is 0. Only its "too faint" label is left, over empty sky. "Dim toward the horizon"
is on by default. On GLES1 the same happens when zoomed in with zoom reveals on, because GLES1
fades by the raw limit and the pin's magnitude is the revealed one.

**Fix.**

1. Draw the star pin with `PointAppearance.Fixed`. It carries `PointVertices.NO_MAGNITUDE`, so
   no backend fades it (and it gets no chart-halo ring, which is acceptable for a pin):
   ```kotlin
   val drawn = minOf(pinned.magnitude, limit)
   val brightness = StellarRamps.starBrightness(drawn)
   val tint = StellarRamps.starTint(pinned.colorIndex.takeIf { starColors }, drawn)
   PointAppearance.Fixed(
       Rgba(tint.r * brightness, tint.g * brightness, tint.b * brightness),
       StellarRamps.starSizeDp(drawn).toDouble(),
   )
   ```
   `drawn` and `starColors` (a new `Flow<Boolean>` parameter, wired to `Settings.starColors`)
   matter once D3 draws the pin over visible stars: the pin is opaque and above the Stars layer,
   so it must match the star exactly.
   Update the comment above it to say why it is `Fixed` (immune to the limit fade, including
   the horizon term).
2. Append `.distinctUntilChanged()` to `scenes()`. `LayerScene` is a data class, so this stops
   identical scenes (for example the empty scene on every zoom frame) from re-emitting. Every
   new scene makes GLES3 rebuild the layer's buffers and label atlas.
3. **D3 = A (decided):** return the pin point whenever `pinned != null && limit != null`, for
   stars and deep-sky objects alike, and add the "too faint" label only when
   the object is hidden **at its position**: judged against the limit lowered toward the
   horizon (`HorizonDimming.limit` with `SkySettings.horizonZeniths`), the rule the map's own
   labels follow. A DSO near the horizon is faded by `ObjectFade`'s horizon term just as a star
   is, so it needs the pin too. With no limit (`limit == null`) nothing is hidden or faded, so
   the layer stays empty. Where the map still shows the object's own label, add **no** label:
   the pin's label sits at a different offset (`LABEL_OFFSET_DP`), so it would show the name
   twice.
   *Found on device:* judging "hidden" by the plain limit left Rasalhague (2.08) near the
   horizon under a 2.2 limit with a dot and no name at all. Horizon dimming had removed the
   Stars layer's label, and the pin did not consider the star hidden.

**Tests** (`shared/layers/src/commonTest/.../SearchPinLayerTest.kt`):
- Update `a searched star past the limit is drawn at full strength with its label` to expect
  `PointAppearance.Fixed` with `sizeDp == StellarRamps.starSizeDp(limit)`.
- Add: `PointVertices.build(scene.points)` writes `PointVertices.NO_MAGNITUDE` in the magnitude
  slot (index 8 of the vertex), so no backend can fade it.
- If D3 = A, add: a pinned star within the limit yields one point and no label.

**Done when:** tests pass; on a device with a limit of 4.5 and "Dim toward the horizon" on,
searching for a 5th-magnitude star a few degrees above the horizon shows a dot.

### B2 — A pinned planet is judged by the raw limit, not the one the map draws

**Where:** `shared/layers/.../layers/LayerRegistry.kt` (the `SolarSystemLayer.create(...)` call
passes `skySettings.magnitudeLimit`, around line 150); the KDoc of `SolarSystemLayer`'s
`magnitudeLimit` constructor parameter.

**Problem.** `SearchPinLayer`, taps and the info card all use `skySettings.effectiveLimit`
(limit plus zoom bonus). `SolarSystemLayer` decides whether a pinned body is "too faint" with
the raw `magnitudeLimit`. With zoom reveals on and the view zoomed in, a pinned Uranus (5.7)
under a 4.5 limit is labelled "Uranus · too faint" while the card (effective limit 6.0) says
nothing. This came from two PRs merged the same day: `b19ca6b9` moved the search pin onto
`effectiveLimit`, while `028cbed7` wired the solar-system pin to `magnitudeLimit`.

**Fix.** Pass `skySettings.effectiveLimit` there. Reword the parameter KDoc: "The limit as the
map draws it now (zoom bonus included), which decides whether the pinned body is marked too
faint." The layer already rebuilds only while a body is pinned (see the `Pin` comment), so the
per-zoom-frame change costs nothing otherwise.

**Tests:** in `shared/layers/src/commonTest/.../LayerParameterWiringTest.kt`, which already
builds a real `LayerRegistry` with `SkySettings(settings)`, add a test. Set the limit to 4.5,
turn zoom reveals on, `reportFov(3.0)`, pin Uranus through `skySettings.searchPin.pin(null,
SolarSystemBody.URANUS)`, and assert that its label text does not carry the too-faint marker.
Use whatever `LayerStrings` fake that test file already has, and check how it renders
`tooFaintLabel`.

### B3 — Check my sky: analytics in composition, availability frozen at sheet open

**Where:** `shared/ui/.../ui/map/MapChrome.kt`
(`val skyCheck = remember(layersViewModel) { layersViewModel.skyCheckShown() }`, around line
1199); `LayersViewModel.skyCheckShown()`.

**Problem.** `skyCheckShown()` logs an analytics event, and it runs inside `remember` during
composition. Side effects belong in effects. It also re-fires whenever the sheet is recreated,
for example on rotation. The availability is computed once, so if dusk passes or a location
arrives while the sheet is open, the button never changes. Pressing a button that is no longer
valid silently does nothing (`openSkyCheck()` returns null).

**Fix.**
1. In `LayersViewModel`, split `skyCheckShown()` into the pure `skyCheckAvailability()` (already
   exists) and `reportSkyCheckShown(availability: SkyCheck.Availability)`, which only logs the
   "unavailable" event. Delete `skyCheckShown()`.
2. In `LayersSheet`:
   ```kotlin
   var skyCheck by remember(layersViewModel) {
       mutableStateOf(layersViewModel.skyCheckAvailability())
   }
   LaunchedEffect(layersViewModel) { layersViewModel.reportSkyCheckShown(skyCheck) }
   ```
   Keep computing the first value synchronously. Starting at null would hide the row for a
   frame, and a sheet resize drops an expanded sheet to half height (#1122).
3. In `onCheckMySky`: `val ready = layersViewModel.openSkyCheck(); if (ready != null)
   checkReady = ready else skyCheck = layersViewModel.skyCheckAvailability()`, so a stale
   button greys out with its reason instead of doing nothing.

**Tests:** update `LayersViewModelSkyAnalyticsTest` for the renamed method. The "unavailable"
event must still fire exactly once per call with the same reason parameter.

---

## Cross-platform duplication

### X1 — Move GLES3 onto the shared `:render:api` builders

**Why.** Metal draws through `PointVertices`, `IconSprites`/`SpriteInstances`, `LabelFrame` and
`ScreenSpace` in `:render:api`. GLES3 still has its own copies: `PointDrawer.build`,
`IconDrawer`'s layout loop, `LabelDrawer.draw`'s candidate loop, and a second `ScreenSpace.kt`.
`render-metal.md` §2 already lists "GLES3 moves onto them" as a follow-up. The sky-legibility
work showed the cost: the glow-first partition, the `ObjectFade` calls and the label
sky-limit expression were each written twice, and `PointDrawerTest` exists mainly to check that
the two point builders still agree.

Do phases A and B now. They are mechanical, and existing tests already pin the output. Phases
C and D change how GLES3 draws text and need on-device, pixel-level checking, so schedule them
as their own supervised piece of work.

**Phase A — screen-space helpers (XS).**
1. Delete `render/gles3/src/main/kotlin/.../gles3/ScreenSpace.kt`. It is byte-for-byte the same
   as `render/api/.../ScreenSpace.kt`.
2. In `IconDrawer.kt` and `LabelDrawer.kt`, call `ScreenSpace.frustumDotThreshold`,
   `ScreenSpace.pixelsPerDegree` and `ScreenSpace.PIXEL_SNAP`
   (`import com.google.android.stardroid.render.api.ScreenSpace`).
3. Delete `IconDrawer.PIXEL_SNAP` (`const val PIXEL_SNAP = 0.25f`) and replace its uses in
   `LabelDrawer` with `ScreenSpace.PIXEL_SNAP`.

**Phase B — points (S).**
1. Make `PointDrawer.build` delegate:
   ```kotlin
   fun build(allPoints: List<PointPrimitive>): PointBuffers {
       val vertices = PointVertices.build(allPoints)
       val data = directFloatBuffer(vertices.data.size)
       data.put(vertices.data).rewind()
       return PointBuffers(data, vertices.vertexCount, vertices.glowCount)
   }
   ```
   Delete the hand-written interleaving loop and its now-unused imports. Keep `PointDrawer`'s
   class KDoc about what is baked and what is a uniform, but point it at `PointVertices`.
2. In `PointDrawerTest`, keep one test that `build` equals `PointVertices.build(...).data` for
   a mixed list (Stellar, Glow, Fixed, Icon). Delete the per-appearance layout tests that
   `VertexBuildersTest` already covers in `:render:api`. Check that each deleted assertion has
   an equivalent there first, and move any that don't.
3. `PointBuffers.glowCount` keeps its default only if other callers need it. Check with grep.

**Phase C — icons (M, later).** Replace `IconDrawer`'s `IconGpuData`/`IconSprite` and its
layout loop with `IconSprites.build`/`layout` writing into a `SpriteInstances`, and teach
`SpriteBatch` to draw a `SpriteInstances` run by run (Metal's `drawSprites` is the model).
Needs a render comparison on device before and after.

GL ES 3.0 has no base-instance draw (`glDrawArraysInstancedBaseInstance` is ES 3.2 or an
extension). So for each run, bulk-copy that run's slice of `SpriteInstances.data` into the
existing direct buffer (`FloatBuffer.put(array, offset, length)`), call `glBufferData`, then
draw. That is the same number of uploads and draw calls as today's per-texture flush. Don't
re-point the vertex attributes per run instead: it is more GL state for no gain.

**Phase D — labels (L, later).** Replace `LabelDrawer`'s atlas and candidate loop with
`LabelAtlas` (behind an Android `GlyphRasterizer` using `Paint`/`Canvas`, as
`UIKitGlyphRasterizer` does for iOS) and `LabelFrame`. The largest single deduplication
available, but it changes text rendering on Android: pixel-compare on device.
`GlyphRasterizer.rasterizePage` already draws a whole page at once, so Android keeps one
`Canvas` per page. The one new cost is copying the `ALPHA_8` bitmap into a `ByteArray`, about
1 MB per page, and it is paid only when a layer's labels are rebuilt.

**Performance (maintainer's condition: no regression).** Expected cost of each phase:

| Phase | Per-frame cost | When a scene is rebuilt |
|---|---|---|
| A | None: the functions are identical | None |
| B | None: same buffer, same draw | One extra `FloatArray` plus a bulk copy. Small layers (planets, search pin) rebuild often; the star layer rarely |
| C | Writes into a `FloatArray` and bulk-copies it, where today each float is `put` into the direct buffer one at a time. Same uploads and draws. Expected neutral or slightly faster | `IconSprites.build` does what `IconDrawer.build` does |
| D | `LabelFrame` is a transcription of `LabelDrawer.draw`'s loop; same as C for the sprite upload | An extra page copy (about 1 MB) per atlas rebuild. Measure it |

Gate for C and D: run the D19 perf test (`RendererPerfTest`, `connectedAndroidDeviceTest`) on
the same physical device before and after, and compare the frame-time percentiles it reports.
For D, also time `cachedLabel` (the atlas rebuild) with a trace section or log, on the star
layer and on the planet layer, before and after. Attach the numbers to the PR. If p95 frame time
or the rebuild time is worse by more than noise, stop and report; don't tune it in the same PR.

**Baseline** (before X1; Pixel 9 Pro at 120 Hz, master `b8fcea5f`, three runs of
`RendererPerfTest` on the fdroid debug build). Frame rate saturates at 120 fps on this panel,
so compare the GLES3 draw time it reports:

| GLES3 draw time | mean | p50 | p90 | p99 |
|---|---|---|---|---|
| Opaque | 7.38–7.42 ms | 7.3–7.4 ms | 8.0–8.4 ms | 8.9–10.0 ms |
| Translucent | 7.44–7.47 ms | 7.4 ms | 8.2–8.5 ms | 9.7–10.1 ms |

First frame after scene submission: 553–663 ms. Within one sitting, runs agree to about
±0.3 ms at p90. Between sittings, though, master's opaque p90 moved from 8.0–8.4 ms to
8.2–9.2 ms with no code change (the phone's temperature and load differ). So compare builds
interleaved in one sitting, not against this table. On this phone the debug and release builds
share a package name but not a signing key, so a run means uninstalling the installed app first.

**X1 A–B result:** no regression. Master and the X1 branch alternated in one sitting (master,
X1, master, X1), GLES3 draw time:

| Run | Opaque mean / p90 / p99 | Translucent mean / p90 / p99 |
|---|---|---|
| master | 7.52 / 9.2 / 10.7 ms | 7.49 / 9.2 / 11.4 ms |
| X1 | 7.41 / 8.0 / 9.4 ms | 7.51 / 8.5 / 10.6 ms |
| master | 7.39 / 8.2 / 9.6 ms | 7.50 / 9.2 / 10.5 ms |
| X1 | 7.60 / 8.3 / 9.1 ms | 7.70 / 8.6 / 10.0 ms |

**X1 C result:** pixel-identical, and faster. `IconRenderTest` renders icons offscreen (mixed
images, the magnitude limit, night mode, and 289 icons over three images) and logs each frame's
SHA-256. All four hashes matched master's. `RendererPerfTest`'s scene has no icons, so
`SpritePerfTest` (opt-in: `-e glBenchmarks true`) times frames of 2,000 icons over eight images.
Master and phase C alternated, three runs each:

| Build | mean | p50 | p90 | p99 |
|---|---|---|---|---|
| master | 9.7–11.8 ms | 8.6–12.6 ms | 13.8–14.2 ms | 15.4–17.8 ms |
| X1 C | 2.8–6.6 ms | 2.8–4.5 ms | 4.3–11.8 ms | 5.4–12.7 ms |

The old drawer wrote each float into the direct buffer one `put` at a time, about 26,000 calls
a frame here. `IconSprites` fills a `FloatArray`, and `SpriteBatch.drawRuns` bulk-copies each
run.

**X1 D result:** pixel-identical and faster per frame, but a large atlas rebuild is slower;
the maintainer accepted that for the simplification. `LabelRenderTest` renders labels
offscreen and logs each frame's SHA-256. Its six frames cover sizes and colours, the dimmer
label without an info card, the halo over an icon, the sky limit, night mode, a larger font and
1,500 labels over many pages. All six hashes matched master's. `SpritePerfTest` gained label
frames (1,500 labels) and atlas rebuilds, timed as the first frame after a new label set.
Master and D alternated, six runs each with the order swapped every round (average of the
runs):

| Benchmark | master | X1 D |
|---|---|---|
| Label frames, mean / p90 | 8.4 / 9.8 ms | 5.9 / 7.7 ms |
| Rebuild, 10 labels, mean | 3.9 ms | 3.3 ms |
| Rebuild, 1,500 labels (14 pages), mean | 77 ms | 96 ms |

Timing each phase of the large rebuild (median of 90) found two causes. The shared
`GlyphRasterizer` returns each page as a `ByteArray`, and copying an `ALPHA_8` bitmap into a
heap array took 13.1 ms over 14 pages, against 7.8 ms into the direct buffer `LabelDrawer`
used. `LabelAtlas` also scans every label once per page (+3.6 ms). Real layers are far smaller
(324 named stars, probably about two pages) and rebuild rarely: on a locale or star-colour
change, the font-size preference, and each new GL context (app start, rotation, returning to
the app). If it ever matters: make `LabelAtlas` layout-only and let each backend rasterize and
upload each page in its own memory. That would also stop the cached atlas holding every page's
pixels, which iOS already does and Android now does.

### X2 — ObjectInfoViewModel and SearchViewModel take the shared limit state, not loose flows

**Where:** `ObjectInfoViewModel` constructor (`magnitudeLimit`, `searchPin`, `searchPinBody`,
all defaulted to `flowOf(null)`); `SearchViewModel` (`searchPin: SearchPin = SearchPin()`);
the wiring in `app/.../ui/MainActivity.kt` and `app-ios/.../ios/IosAppGraph.kt`.

**Problem.** Both apps repeat the same three lines
(`magnitudeLimit = skySettings.effectiveLimit, searchPin = skySettings.searchPin.pinned,
searchPinBody = skySettings.searchPin.body`). Because the parameters have defaults, forgetting
one compiles and silently disables the feature. `LayersViewModel`'s own comment warns against
exactly that ("A defaulted gate is one nobody has to wire"). Passing loose flows is also how B2
happened: nothing makes a caller pick the effective limit rather than the raw one.

**Fix.**
1. `ObjectInfoViewModel`: replace the three parameters with `private val skySettings:
   SkySettings` (no default). Internally read `skySettings.effectiveLimit`,
   `skySettings.searchPin.pinned` and `skySettings.searchPin.body`.
2. `SearchViewModel`: drop the default on `searchPin`.
3. Update both apps' wiring to pass `skySettings` / `skySettings.searchPin`.
4. Tests: construct `SkySettings(FakeSettings())` and set the limit through
   `fakeSettings.faintestStarState.value = …`. **Watch out:** `SkySettings` normalises to tenths
   and treats ≥ 6.5 as "no limit", so a test that passed e.g. `flowOf(7.0)` must pick a value
   below 6.5 or be rewritten. Tests that relied on the zoom bonus need `skySettings.reportFov(...)`
   and `fakeSettings.zoomRevealsState.value = true`.

### X3 — One satellite search-alias function for both apps

**Where:** iOS `IosAppGraph.satelliteSearchAliases` (private function); Android
`MainActivity`'s inline `satelliteAliases = { norad -> when (norad) { ... } }` lambda.

**Fix.** Move the iOS function into `shared/ui/.../ui/gallery/SatelliteGalleryLabels.kt`, which
already holds `TIANGONG_ABBREVIATION` and `satelliteGalleryLabel`, as
`suspend fun satelliteSearchAliases(noradId: Int): List<String>`. Use Compose resources'
`getString(Res.string.satellite_search_name_iss)` and so on, as the iOS version does. Pass
`::satelliteSearchAliases` on both platforms. Delete the Android lambda and the iOS private
function. Optionally rename the file to `SatelliteNames.kt`. If you do, keep the
`satelliteGalleryLabel` name unchanged.

**Check:** Android's lambda used `getString(Res.string...)` from Compose resources too, so the
result does not change. Confirm with grep before deleting.

---

## Simplifications in shared code

### S1 — One `FrameLimit` per frame instead of re-deriving limit and zenith at every call

**Problem.** Each frame, every backend needs the same two values: the zoom-revealed limit
(`state.revealedLimit(camera.fovDeg)`) and the unit horizon zenith
(`HorizonDimming.activeZenith(state)`, which allocates a normalised vector each call). Today:
- GLES3 computes the revealed limit four times per layer (two `drawPoints` calls, images,
  icons), plus once more inside `LabelDrawer` via `ZoomReveal.limit`. It computes
  `activeZenith` once for `PointUniforms`, then again for images and icons on every layer, and
  again in `LabelDrawer`.
- Metal computes `state.revealedLimit(camera.fovDeg)` once per *image* inside `drawImages`'
  loop.
- The APIs disagree. `IconSprites.layout`, `IconDrawer.draw` and `ImageDrawer.draw` take an
  already-revealed `magnitudeLimit` plus `zenith`. `LabelFrame.layout` takes the raw
  `magnitudeLimit`, `horizonZenith` and `zoomReveals`, and reveals it itself. Passing the raw
  limit where the revealed one belongs is the bug class `b19ca6b9` fixed.

**Fix.**
1. Add `render/api/src/commonMain/kotlin/.../render/api/FrameLimit.kt` (GPL header):
   ```kotlin
   /** One frame's magnitude limit, resolved once from the state and camera (sky-legibility §1.1). */
   class FrameLimit(
       /** [RenderState.revealedLimit] at this frame's field of view; null for no limit. */
       val limit: Double?,
       /** [HorizonDimming.activeZenith]: unit length, or null when the horizon term is off. */
       val zenith: Vector3?,
   ) {
       /** The limit in [direction], lowered toward the horizon. */
       fun at(direction: Vector3): Double? = HorizonDimming.limit(limit, direction, zenith)

       /** [ObjectFade.alpha] for an object of [magnitude] at [direction]. */
       fun fade(magnitude: Double?, direction: Vector3): Float =
           ObjectFade.alpha(magnitude, direction, limit, zenith)

       companion object {
           val NONE = FrameLimit(null, null)

           fun of(state: RenderState, fovDeg: Double) =
               FrameLimit(state.revealedLimit(fovDeg), HorizonDimming.activeZenith(state))
       }
   }
   ```
   (Format the KDoc to 100 columns; ktlint will reflow the expression bodies.)
2. Change the shared helpers to take it:
   - `IconSprites.layout(camera, projection, viewport, out, limit: FrameLimit = FrameLimit.NONE)`,
     using `limit.fade(sprite.magnitude, sprite.pos)`.
   - `LabelFrame.layout(atlas, fader, camera, projection, viewport, out, limit: FrameLimit =
     FrameLimit.NONE)`: delete the `magnitudeLimit`, `horizonZenith` and `zoomReveals`
     parameters and the `ZoomReveal.limit(...)` line; the eligibility expression uses
     `limit.at(glyph.pos)`.
3. GLES3:
   - `GLES3SkyRenderer.onDrawFrame` (the per-frame draw body): compute
     `val limit = FrameLimit.of(state, camera.fovDeg)` once, next to where `PointUniforms` is
     built. Put `limit` in `PointUniforms` in place of `horizonZenith`. `drawPoints` loses its
     `state` and `fovDeg` parameters and takes `nightMode`.
   - `PointDrawer.draw`: replace `magnitudeLimit: Double?` and `horizonZenith: Vector3?` with
     `limit: FrameLimit`. Keep the uniform names (`uMagnitudeLimit`, `uZenith`,
     `uHorizonDimming`); `ShaderConstantParityTest` reads `point.vert` and must not change.
   - `ImageDrawer.draw` and `IconDrawer.draw`: replace `magnitudeLimit`/`zenith` with
     `limit: FrameLimit` (default `FrameLimit.NONE` only if a test needs it).
   - `LabelDrawer.draw`: build `FrameLimit.of(state, camera.fovDeg)` at the top in place of the
     `horizonZenith`/`magnitudeLimit` locals, or take it as a parameter from the renderer
     (preferred, so it is computed once).
4. Metal (`MetalSkyRenderer`): compute `limit` once per frame. Use it in `frameUniforms`
   (`limit.limit`, `limit.zenith`), in `drawImages` (`limit.fade(image.magnitude,
   image.center)`; this also hoists the per-image recomputation), in `gpu.icons.layout(...)` and
   in `labelFrame.layout(...)`.
5. Tests:
   - Add `FrameLimitTest` in `render/api/src/commonTest`: `of()` equals `revealedLimit` and
     `activeZenith`; `NONE.fade(...)` is 1; `at()` matches `HorizonDimming.limit`.
   - `LabelPipelineTest`: its local `layout(...)` helper builds a `FrameLimit` from the values
     it used to pass (`ZoomReveal.limit(limit, zoomReveals, camera.fovDeg)` and the normalised
     zenith). The test bodies should not need to change.
   - Fix any GLES3/Metal test call sites the signature change breaks; do not change what they
     assert.

### S2 — SkySettings: one name for the limit, derived preset, no pass-throughs

**Where:** `shared/model/.../settings/SkySettings.kt`.

1. **One name.** `faintestStarMagnitude` and `magnitudeLimit` are the same flow (`val
   magnitudeLimit get() = faintestStarMagnitude`, "Only the manual limit feeds it so far").
   Keep `magnitudeLimit` (the name `RenderState` uses) with the `combine(...)` body, and delete
   `faintestStarMagnitude`. Update `LayersViewModel` (two uses: `faintestStar` and
   `visibleStarCount`) and the tests.
2. **Derived preset.** `selectedPreset` repeats the preview-or-stored logic. Rewrite it as
   ```kotlin
   combine(magnitudeLimit, animatingTo) { live, target ->
       SkyPreset.matching(target?.magnitude ?: live)
   }.distinctUntilChanged()
   ```
   This is equivalent: `magnitudeLimit` is already "preview if any, else stored".
3. **Drop pass-throughs.** `dimTowardHorizon`, `setDimTowardHorizon`, `zoomReveals` and
   `setZoomReveals` only forward to `Settings`. Meanwhile `LayersViewModel` reads `starColors`
   and `firstMagnitudeGlow` from `Settings` directly, so the four Sky/Stars switches currently
   go through two different objects. Delete the four members. `horizonDimmingActive` reads
   `settings.dimTowardHorizon`, and `LayersViewModel` reads and writes all four switches on
   `settings`.
4. **Drop `zoomRevealsActive`.** `ZoomReveal.limit` already returns null for a null limit, so
   "on and there is a limit" is the same as "on" for both consumers. `effectiveLimit` combines
   `settings.zoomReveals`, and `MapViewModel.renderState` passes `settings.zoomReveals` as
   `RenderState.zoomReveals`. Keep `horizonDimmingActive`: it stops `MapViewModel` from
   computing a local frame every tick when there is no limit.
5. Fix the KDoc on `searchPin` ("The star being searched for" → "The star, deep-sky object or
   planet being searched for").
6. Tests: `SkySettingsTest` and `LayersViewModelSkyTest` lose their uses of the deleted members.
   Exercise the same behaviour through `FakeSettings` state instead (e.g.
   `fakeSettings.zoomRevealsState.value = true`).

### S3 — LayersViewModel: switch helper and small dead code

**Where:** `shared/viewmodels/.../ui/layers/LayersViewModel.kt`.

1. Six setters repeat "track a toggle, then launch a write" (`setHudEnabled`,
   `setDimTowardHorizon`, `setStarColors`, `setZoomReveals`, `setFirstMagnitudeGlow`,
   `setSkyGradientEnabled`, and `setEnabled` for layers). Add
   ```kotlin
   private fun toggle(name: String, enabled: Boolean, write: suspend (Boolean) -> Unit) {
       trackToggle(name, enabled)
       viewModelScope.launch { write(enabled) }
   }
   ```
   and make each setter one line, e.g.
   `fun setStarColors(enabled: Boolean) = toggle("star_colors", enabled, settings::setStarColors)`.
   **Keep every analytics name string exactly as it is** (`"hud"`, `"dim_toward_horizon"`,
   `"star_colors"`, `"zoom_reveals"`, `"bright_star_glow"`, `"sky_gradient"`, `id.id`).
2. Likewise a `private fun <T> Flow<T>.eager(initial: T) = stateIn(viewModelScope,
   SharingStarted.Eagerly, initial)` shortens the seven `stateIn(... Eagerly ...)` properties.
   Optional; do it only if it reads better.
3. `trackLimit`: `if (magnitude == null || SkySettings.normalize(magnitude) == null)` reduces
   to `if (SkySettings.normalize(magnitude) == null)`, because `normalize(null)` is null.
4. `applySkyCheck` is public only for tests. Make it `private` and change the two
   `LayersViewModelSkyTest` calls to `completeSkyCheck(asterism, group)` /
   `completeSkyCheck(asterism, null)`. Pick the group whose `SkyCheck.limitForGroup` is the
   value the test expects.
5. Use `SkyCheck.groupLetter(group)` (S4) in place of `('A' + group).toString()`.

### S4 — Check my sky tidy-ups

1. Move `groupLetter` from `CheckMySkyDialog.kt` into `SkyCheck` as
   `fun groupLetter(group: Int): String = ('A' + group).toString()`, and use it in the dialog
   and in `LayersViewModel.completeSkyCheck` (the analytics value must stay the same letter).
2. `CheckMySkyDialog(asterism, direction, onChoose, onDismiss, northDown)` →
   `CheckMySkyDialog(ready: SkyCheck.Availability.Ready, onChoose, onDismiss)`. `Ready` already
   carries all three, and the call site in `MapChrome.kt` passes exactly `ready.asterism`,
   `ready.direction` and `ready.northDown`.
3. `SkyCheck.limitForGroup` returns `Double?` but cannot be null (`LIMITS` are all below
   `MAX_FAINTEST_STAR`). Return `Double` as `LIMITS[group]` (they are already in tenths) and
   delete the `?: return` in `LayersViewModel.completeSkyCheck`. In `SkyCheckTest`, drop the
   `!!` after `limitForGroup(...)` and keep the existing assertion that every limit is in the
   slider's steps (`SkySettings.normalize(limit) == limit`).

### S5 — Drop `LabelPrimitive.obeysMagnitudeLimit` *(needs D2 = A)*

With D2 = A, every object uses the same sky rule: drop the label past the (horizon-lowered)
limit. A label then has two independent, nullable gates:
- `magnitudeForThresholding` — the zoom-dependent FOV gate (stars only);
- `skyLimitMagnitude` — the sky limit (stars, DSOs, planets).

Star labels set both to the star's magnitude, which is exactly today's `min(fovLimit, skyLimit)`
rule. The boolean is then redundant.

1. `Primitives.kt`: delete `obeysMagnitudeLimit`; rewrite the `LabelPrimitive` KDoc paragraph
   on the two gates.
2. `CatalogLayers.label(...)`: delete the `obeysMagnitudeLimit` parameter. Stars pass
   `skyLimitMagnitude = obj.magnitude` *and* keep `magnitudeForThresholding = obj.magnitude`.
   Today `magnitudeForThresholding` is `obj.magnitude.takeIf { skyLimitMagnitude == null }`;
   make it an explicit parameter `fovGate: Boolean` or pass the value directly, so DSOs still
   get `null`.
3. `LabelDeclutterer.passesMagnitude` (the 5-argument overload) becomes
   ```kotlin
   fun passesMagnitude(fovMagnitude: Double?, fovLimit: Double, skyMagnitude: Double?, skyLimit: Double?) =
       passesMagnitude(fovMagnitude, fovLimit) &&
           (skyMagnitude == null || skyLimit == null || skyMagnitude <= skyLimit)
   ```
4. `LabelFrame` (and GLES3 `LabelDrawer` until X1-D) compute `limit.at(glyph.pos)` only when
   `skyLimitMagnitude != null`, and drop the `obeysMagnitudeLimit ||` from the condition. Remove
   the field from GLES3's `LabelGlyph`.
5. Tests: `LabelPipelineTest` and `CatalogLayersTest` assertions about the flag become
   assertions about `skyLimitMagnitude`. Add one test: a DSO label at `limit + 0.2` is not
   eligible (the D2 change).

### S6 — One `smoothstep` in `:render:api`

`GroundRamp.smoothstep` (Double, internal), a private Float→Float wrapper in `ChartHalo`, an
identical one in `FirstMagnitudeGlow`, and a private Double→Float one in `StellarRamps`. Move
`GroundRamp.smoothstep` (with its KDoc about `edge0 > edge1`) to a new top-level
`internal fun smoothstep(edge0: Double, edge1: Double, x: Double): Double` in
`render/api/.../Smoothstep.kt`, add a Float overload beside it, and delete the three private
copies. `ZoomReveal.bonus` can use it too (`MAX_BONUS_MAGNITUDES * smoothstep(0.0, 1.0, t)`).
Leave `SkyPreset.transition` alone: it is in another module, and its one line of polynomial is
clear. Pure refactor; existing tests must pass unchanged.

### S7 — Metal image uniforms

`MetalSkyRenderer.imageUniforms` writes `out[24] = alpha` while the frame uniforms use named
slots. The `IMAGE_UNIFORM_FLOATS` KDoc still says "Six float4s", but there are seven now. Add
`internal const val IMAGE_FADE_SLOT = 24` next to the other slot constants (with a comment
naming `ImageUniforms.fade.x` in `image.metal`), use it, and fix the KDoc to list `fade`. If
`MetalShaderConstantParityTest` checks the frame slots against `common.metal`, add the same
check for this slot against `image.metal`.

**S7b (optional, measure first).** `MetalSkyRenderer.drawSprites` allocates a new
`MTLBuffer` (`newBufferWithBytes`) on every call. That is once per layer with icons or labels,
every frame, where GLES3's `SpriteBatch` reuses one buffer grown to a high-water mark. Apple's
guidance is to reuse buffers through a small ring, one per frame in flight. Only do this if
Instruments shows the allocation in a pinch or pan trace. Today's cost is unmeasured, and a
ring needs care because the GPU may still be reading the previous frame's buffer.

*Measured (2026-12-06), then fixed.* No Instruments trace was taken: a pinch or pan trace
needs a person at a device, and the simulator is enough to count allocations. Instead, a
temporary probe (not committed) counted and timed every `newBufferWithBytes` call in
`drawSprites`, and timed every `encode`. The iOS app (Debug build) was made to redraw at every
display refresh on the iPhone 18 Pro simulator (iOS 27.2), showing its default view: Saturn,
Neptune, Algenib, the grid and constellation lines. Each figure is an average over a 300-frame
window, eight windows each:

| | Before | After (ring) |
|---|---|---|
| Sprite buffers allocated per frame | 7 (3.1 KB in all, largest 1.5 KB) | 0 (3 at startup) |
| CPU time writing sprite instances per frame | 0.94–1.08 ms | 0.017–0.019 ms |
| CPU time in `encode` per frame | 2.07–2.35 ms | 1.14–1.36 ms |

There is one allocation for each `drawSprites` call that has sprites, so the count follows how
many layers show icons or labels, not how many labels there are: a label-heavy view adds bytes,
not calls. The simulator runs Metal on the Mac's GPU through a translation layer, so an
allocation there probably costs more than on an iPhone. Even so, allocation took nearly half
of `encode`'s time, which was reason enough to build the ring without waiting for a device trace.

`SpriteBufferRing` keeps one shared buffer for each frame in flight (three, CAMetalLayer's
default drawable count). A frame packs all its sprite draws into its slot's buffer at
increasing offsets, and the slot grows to its high-water mark. A slot stays busy until the
command buffer of the frame that used it completes. If the GPU still holds the next slot, that
frame falls back to one-off buffers (the old behaviour) rather than block the main thread.
`SpriteBufferRingTest`, which runs on the iOS simulator, covers packing, reuse, growth and the
busy fallback.

### S8 — SolarSystemLayer small duplications

In `buildScene`:
1. `if (body !in NO_GLOW && magnitude < FirstMagnitudeGlow.MAX_MAGNITUDE)` repeats
   `FirstMagnitudeGlow.applies`. Use `body !in NO_GLOW &&
   FirstMagnitudeGlow.applies(magnitude.toFloat())`.
2. `minScreenFraction(body, time, discSize)` is computed twice per body (for the image and for
   the label clearance). Compute it once into a local.

### S9 — One "draw a star like the map does" helper for the UI

`AsterismChart` (`CheckMySkyDialog.kt`), `OrionThumbnail` (`SkyPresetChips.kt`) and
`StarLegend` (`SkySection.kt`) each turn a magnitude into a disc with
`StellarRamps.starSizeDp`, `StellarRamps.starBrightness`, a scale and a minimum radius.

1. Add `shared/ui/src/commonMain/kotlin/.../ui/map/StarDrawing.kt` (GPL header):
   ```kotlin
   /** A catalogue star drawn at the map's size and brightness; returns the radius drawn, in px. */
   internal fun DrawScope.drawCatalogueStar(
       magnitude: Double,
       center: Offset,
       color: Color,
       scale: Float = 1f,
       minRadius: Dp = 0.dp,
   ): Float {
       val radius = maxOf(StellarRamps.starSizeDp(magnitude).dp.toPx() * scale / 2f, minRadius.toPx())
       drawCircle(color.copy(alpha = StellarRamps.starBrightness(magnitude)), radius, center)
       return radius
   }
   ```
2. `AsterismChart`: use it with `scale = CHART_STAR_SCALE, minRadius = 1.5.dp`, and pass the
   *returned* radius to `drawLetter`. Today the letter is offset by the unclamped radius, so it
   can overlap a clamped faint star.
3. `OrionThumbnail`: use it with `scale = THUMBNAIL_STAR_SCALE, minRadius =
   THUMBNAIL_MIN_RADIUS`, and drop `.coerceIn(0.0f, 1.0f)` (`starBrightness` is already
   0.45–1). The `isNew` colour choice stays at the call site.
4. `StarLegend` lays out Compose `Box`es rather than drawing on a canvas. Convert it only if the
   result is simpler; otherwise leave it.
5. No behaviour change except the letter offset in 2. Check the chart and the thumbnails on a
   device or in a preview.

### S10 — MapViewModel.renderState without Triple/Pair *(optional)*

`renderState` nests `combine(..., ::Triple)` and `combine(..., ::Pair)` to get past the
five-flow `combine` limit, then destructures `(night, limit, zenith), (font, glow), gradient,
ar, (scrim, zoom)`. Readability, not behaviour: add a private `data class SkyStyle(val limit:
Double?, val horizonZenith: Vector3?, val zoomReveals: Boolean, val glow: Boolean)` built by a
private `skyStyle()` flow, and pair `_arMode` with `effectiveArScrim()` in one `arState()`
flow. The top-level `combine` then takes nightMode, fontSize, skyGradients(), arState() and
skyStyle(). `MapViewModelTest` must pass unchanged.

### S11 — LayersSheet's duplicated LayerRow loops *(optional)*

The Objects and Reference loops in `LayersSheet` build the same `LayerRow(...)` with the same
eight arguments. Extract a local `@Composable fun ToggleRow(toggle: LayerToggle, extraOptions:
(@Composable () -> Unit)? = null)` inside the sheet's column, so each loop is one call. Keep
`SatelliteEmptyStateCard` and the Stars `extraOptions` at the Objects call site.

---

## Nits and stale comments

- **N1** `MapChrome.kt` (~line 1262): the comment "First, because it decides which stars every
  layer below shows; presets will join it here" sits above `CheckMySkyDialog`, is out of date
  (presets have joined), and repeats the comment above `SkySection`. Delete it.
- **N2** "Reveal fainter stars when zoomed in" in KDoc at `Settings.kt` (~156),
  `SkySettings.kt` (~80; gone if S2 deletes it) and `LayersViewModel.kt` (~318). The switch is
  "Reveal fainter objects when zoomed in" and applies to planets and DSOs too.
- **N3** `ZoomReveal.kt` line 21 is 123 characters; reflow the KDoc to 100.
- **N4** `ObjectInfoViewModel.candidates`: the comment "Stars and deep-sky objects past the
  limit are hidden or fading out, so their patch of sky finds nothing." runs past 100 columns;
  reflow it.
- **N5** `SkySection`: `SkySummaryRow(label, valueText, expanded, { ... }) { ... }` passes two
  lambdas, one positional and one trailing. Name them (`onInfo = ..., onToggle = ...`).
- **N6** `CheckMySkyDialog.drawLetter` takes `androidx.compose.ui.text.TextStyle` fully
  qualified; import it. In `ChartFrame.offset`, `cx`/`cy` are recomputed per star; make them
  `private val`s.
- **N7** `Settings.kt`'s `RendererBackend` KDoc says GLES1 is "The default" and GLES3 an
  "Opt-in beta". With `Experiment.GLES3_RENDERER` shipping `true`, `AppModule` makes GLES3 the
  default for new installs. Reword both lines (GLES1: fallback without GL ES 3.0 and the kill
  switch's target; GLES3: default where supported).
- **N8** `SearchViewModel.performSearch` (the `searchPin.pin(...)` block): `pinnable.layerKind
  ?: LayerKind.STARS` can never take the fallback, because `pinnable` was filtered by
  `layerKind in PINNABLE_KINDS`. Restructure with `val kind = info?.layerKind?.takeIf { it in
  PINNABLE_KINDS }` and use `kind` directly.
- **N9** `SkySection.StarLegend`: `LEGEND_DISC_BOX = 8.dp` is "room for the biggest disc".
  Either derive it (`StellarRamps.starSizeDp(LEGEND_MAGNITUDES.first.toDouble()).dp`, about
  5.6 dp) or keep the literal and say it must be at least that. Optional.
- **N10** Disabled styling differs. `SwitchRow` greys a disabled title with `outline`, while
  `CheckMySkyEntry` uses `onSurface` at 38% (Material's disabled colour). This is a visual
  choice: **ask before changing it.** *Decided:* Material's colour everywhere. The same
  `outline` pattern was also in Settings' preference rows and the Layers sheet's rows, so all
  of them now use `ColorScheme.disabledContent`, for the title, the hint and the icon.

---

## Considered and rejected (do not do these)

- **Removing the dormant `sizeArcmin` plumbing** (`CatalogObject`, `ObjectInfo`,
  `PinnedObject`, `HiddenObjects`, `DeepSkyVisibility`). It is always null today, but
  `811c7059` deliberately pointed it at issue 1428, so it stays.
- **Hoisting settings defaults into shared constants.** `DataStoreSettings`, `FakeSettings` and
  the ViewModels' `stateIn` initial values repeat each default. That is the file's existing
  pattern for every setting; changing only the new ones would be inconsistent, and changing all
  of them is out of scope.
- **One `ResourceLayerStrings` for both apps.** Android reads `R.string` live; iOS loads Compose
  resources up front. Moving Android to Compose resources' non-composable `getString` risks
  ignoring the per-app language on Android, and that needs device verification first.
- **Sharing GLSL and Metal shader source.** They are hand-transcribed by design
  (`stardroid-v2/AGENTS.md`), and the parity tests cover the constants.
- **GLES3 `LineDrawer` → `LineStrips`.** Not duplication but a deliberate design choice.
  `render-gles3.md` §3.1 keeps GLES3 on `glLineWidth` ("Lines stay as lines") and names a
  mitered strip as the fix only if wide lines are ever measured being clamped. Switching would
  change how every line looks on Android (feathered edges, as on Metal), so it needs that
  measurement first, not a refactor.
- **Renaming `faintestStar*` identifiers, string keys or the DataStore key** to match
  "Faintest object". DataStore keys are persisted, string keys touch 28 locales, and the
  identifier churn buys little. (S2 still deletes the duplicate alias.)
- **Moving `VisibleStarCounter` construction into `LayersViewModel`.** Both apps build it the
  same way, but the inputs it needs are platform-specific (catalogue access, locale, logger), so
  the saving is a few lines.
- **A helper for the `HiddenObjects.isHidden(kind, magnitude, limit, size)` call sites.** Three
  callers with three different types (`CatalogObject`, `ObjectInfo`, `PinnedObject`); an
  interface just for this adds more than it removes.

---

## Suggested PR sequence

| PR | Items | Notes |
|---|---|---|
| 1 | B1, B2, B3 (+ D3 if A) | Small bug fixes; candidates for the 2.5.0 launch build. No strings. |
| 2 | D2 change + S5 | Only if D2 = A. |
| 3 | S1, S7, N3 | Render API tidy. Touches GLES3 and Metal: run iOS simulator tests and, if possible, `:render:gles3:connectedDebugAndroidTest`. |
| 4 | X1 phases A–B | Mechanical; `PointDrawerTest` and `VertexBuildersTest` guard it. |
| 5 | S2, S3, S4, X2, X3, N2, N8 | State and wiring. Touches both apps' wiring files. |
| 6 | S6, S8, S9, N1, N4–N7, N9 (+ S10, S11 if wanted) | Cleanup. |
| 7 | D1 per the decision | Option A is only N7, so it folds into PR 6. |
| later | X1 phases C–D | Separate supervised work with on-device render comparison. |

PRs 3 and 4 both edit `GLES3SkyRenderer.kt` and `PointDrawer.kt`: land them one after the
other, not in parallel. PR 2 and PR 3 both edit `LabelFrame.kt`, so the same applies.

## Verification checklist (every PR)

- [ ] `./gradlew check` passes from `stardroid-v2/` (say if the iOS simulator tests were skipped
      for lack of Xcode).
- [ ] No DataStore key, string resource name, analytics name or shader file changed.
- [ ] New `.kt` files carry the GPLv3 header.
- [ ] For render PRs: GLES3 instrumented tests run on a device, or the PR says they were not.
- [ ] For B1/B2/D2/D3: the behaviour described under "Done when" was checked on a device, or
      the PR says it was not.
