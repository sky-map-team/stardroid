# Detailed Design: Layer System and `:app` Decomposition

**Status: IMPLEMENTED** (through slice 23 / D58; comets still to come) — detailed
design increment 3. `SkyLayer` + `CatalogLayer` (three instances) are implemented per D35; the
grid, ecliptic, horizon, and solar-system layers per D37 (with `LayerStrings` where this doc
sketched a `nameRes`/`strings` dependency), restyled per D40 (upstream color scheme, graduated
ecliptic; colors centralized in `SkyColors`); the
Compose map screen, `MapViewModel` + `LayersViewModel`, `LayerRegistry`/DataStore toggles, and
the `RenderBinder` (this doc's "RenderConnector" role) per D38, with the singleton graph on
Hilt since D59; the sky-gradient render state per D41; time travel and the shared clock bus per
D42; search per D43; location (`LocationViewModel` + the app-scoped `LocationController` bus)
per D44; object info (`ObjectInfoViewModel` + `IdentifyGeometry`) per D45; settings
(`SettingsViewModel` + the consumer wiring) per D46; the meteor-shower layer per D58 (slice
23). Comets are still to come.

Source baseline: v1 `DynamicStarMapActivity` (1,456 lines), `ControllerGroup`, `LayerManager`,
the ten active layers, `touch/`, `views/`, and the dialog fragments.

## The layer system

Layers are plain classes — no Android types in their constructors beyond what interfaces
hide — so they unit-test against fake contexts. They started in `:app` (per the high-level
design); in iOS port phase 3 they moved to `:shared:layers`, a multiplatform module, with no
code changes beyond two visibilities. Each app keeps its own `ResourceLayerStrings` (the
`LayerStrings` the layers label with): `:app` reads `R.string`, `:app-ios` Compose resources. Their tests run on
the JVM and the iOS simulator.

```kotlin
interface SkyLayer {
    val id: LayerId
    val depth: Int                            // v1 depth table carried over
    val nameRes: StringRef                    // for the toggle UI
    fun scenes(): Flow<LayerScene>
}
```

**Layers declare their dependencies via their constructors** — there is no shared
"LayerContext" bundle. A context object handing every layer everything (ephemeris included)
would be a service locator in disguise: static layers don't need an ephemeris, and hiding
which layer uses what defeats both testing and the constructor-injection principle the core
modules follow. Instead each layer takes exactly what it consumes:

```kotlin
class CatalogLayer(id, depth, kind: LayerKind, catalog: CatalogRepository,
                   locale: Flow<LocaleSpec>, mapping: PrimitiveMapping) : SkyLayer
class SolarSystemLayer(ephemeris: Ephemeris, clock: Flow<Instant>,
                       locale: Flow<LocaleSpec>) : SkyLayer
class GridLayer(strings: LayerStrings) : SkyLayer
class HorizonLayer(strings: Flow<LayerStrings>) : SkyLayer   // ground frame, placed by the camera
```

`LayerRegistry` owns the set; visibility toggles live in DataStore (new keys; v1
`source_provider.N` keys are not migrated, per D1). Toggling subscribes/unsubscribes the
layer's flow and `submit(id, null)`s on disable. The registry is constructed in DI but
designed so a future downloaded pack can contribute catalog-backed layers as data.

### The ten v1 layers in v2 terms

| v1 layer | v2 implementation |
|---|---|
| Stars, Deep-sky, Constellations | **One `CatalogLayer` class, three instances** — each with its own `LayerId`, depth, name, and DataStore toggle, so they remain independently toggleable exactly as in v1. Parameterized by `LayerKind` + a primitive mapping (stellar points / icon points / figure lines + labels). Re-emits on catalog or locale change; ignores the clock. |
| Solar System | `SolarSystemLayer`: per-body positions from `Ephemeris`; re-submits when any body moves past a threshold (derived from `maxAngularVelocityDegPerDay`, so the Moon updates often, Neptune almost never); images ordered by descending Earth-distance per D18; Moon image picked by phase bucket; Pluto included (D16). |
| Meteor Showers | `MeteorShowerLayer`: radiant icon points, active-window logic on the clock (date-dependent, not per-frame). Radiant data moves to the DB as catalog objects with an `active_from/to` sidecar table — it's static annual data, no reason to stay code. |
| Comets | `CometsLayer`: v1's time-interpolated entries, ported as-is with its hardcoded data (transient-object downloads are the future replacement; not worth a schema detour now). |
| Grid | `GridLayer`: computed RA/Dec graticule lines + coordinate labels; depends only on locale (label text); static otherwise. The equator label at RA 0h reads "0" — it doubles as the ecliptic's vernal-equinox degree label (D38). |
| Horizon | `HorizonLayer`: horizon great circle + cardinal labels from `SkyModel.localFrame`, sharing one green. Reference geometry only — the glow that used to hang below the line became the `Ground` render-state block, so this layer's toggle governs "where am I pointing" while the sky-gradient preference governs "draw the atmosphere". Submitted once as `SceneFrame.GROUND` geometry; the camera's `groundToSky` places it each frame, so it moves with the camera snapshot rather than on its own clock path (#1586, render-api.md). Zenith/nadir labels moved to `AltAzGridLayer` (#1022). |
| Ecliptic | `EclipticLayer`: static graduated Star Gold line — opaque, ticked every 10° with degree labels at the 30° zodiac boundaries — at depth 5 so it stays behind the catalog layers (D38). |
| — (new in v2) | `AltAzGridLayer` (#1022): the horizontal graticule — azimuth meridians through the zenith and nadir plus altitude circles, for naked-eye/manual alt-az-mount observers. Off by default (`LayerRegistry.defaultEnabled`); azimuth line count is a D87 `Choice` parameter (8/12/24), altitude circles fixed every 10°. Owns the zenith/nadir labels (moved here from `HorizonLayer`), the same relationship `GridLayer` has with the celestial poles; azimuth labels skip the four cardinal directions, which `HorizonLayer` already labels. Ground-frame geometry like `HorizonLayer`'s, rebuilt only when its settings or strings change. |
| — (new in v2) | `MilkyWayLayer` (sky-legibility.md §6): the band as one sky patch at depth −10, behind the grid (0) and everything else, fading in between limiting magnitudes 4 and 6 and not drawn over the camera, with the catalog's localized name for it at four points along it that can be tapped for the card. Toggle after Deep sky in the Layers sheet only, no rail slot. Exists only with the `milky_way_enabled` experiment. |
| — (new in v2) | Per-layer **Labels** switch: a D87 `Toggle` (on by default) on every toggleable layer; `RenderBinder` strips `LayerScene.labels` when it is off. Deliberately uniform: Horizon's cardinals and the grids' pole and degree labels hide too. |
| Sky Gradient | **Not a layer.** See below. |

### Sky gradient: a render-state, not a scene

v1's `SkyGradientLayer` draws a sun-altitude-dependent gradient dome. When this section was
first written the primitive set (points/lines/images/labels) had no mesh primitive, and
inventing one for a single internal use would have been API surface without a producer. D38
once carried a `GlowPrimitive` for the horizon glow, since removed in favour of the `Ground`
render-state block — and the sky gradient likewise remains a render-state, not a scene: it is a
whole-sky
dome keyed to the sun's *horizontal* position, camera-independent per frame, and alpha-blended
rather than additive, so the backend still owns its geometry exactly as v1's renderer did.

```kotlin
data class RenderState(..., val skyGradient: SkyGradient? = null)
data class SkyGradient(val sunDirection: Vector3)   // unit, celestial coords
```

The app computes the sun's geocentric direction (ephemeris) on the slow tick; the backend
owns the dome geometry/colors exactly as v1's renderer did. The direction is a celestial
vector, not alt/az — the backend draws in celestial coordinates and has no local frame to
convert horizontal coordinates with (D41; an earlier sketch here said alt/az). The user's
show-sky-gradient preference simply leaves it null. Textured meshes on the sphere now exist
(`SkyPatchPrimitive`, which the Milky Way layer uses), but the gradient has not moved to them.

### Search arrow and crosshair

The whole search overlay — the guide ring, its arrow, and the crosshair it lands as
(search.md, "Go to") — is *screen-space 2D UI*: one Compose Canvas above the GL surface,
recomputed per camera update (implemented per D43). It uses the **same pure `SkyProjection`
the backend uses** (D21, G2): `worldToScreen(target)` places the landed ring and decides
whether the target is clearly in view or lost, and the camera's right/up axes give the arrow
bearing — one projection implementation, so the overlay and the rendered sky never disagree.
No GL involvement (the projection is CPU-side), trivially previewable, and the night-mode
tint is applied directly. v1's `SearchArrow`/`CrosshairOverlay` GL specials are deleted, per
the render-api doc.

An earlier sketch here made the crosshair a sky-anchored one-icon overlay `LayerScene`; D43
rejected that — v1's 1 Hz crosshair pulse would need ~30 Hz scene resubmission and an icon
tint the render API deliberately lacks, while the Canvas already redraws with every camera
frame. The ring's flight and pulse step on the frame clock while they run, and a still ring
waits for the camera to move.

## `:app` decomposition

v1's `DynamicStarMapActivity` mixes ~16 responsibilities. v2 is a single-activity Compose
app; the map screen splits into focused ViewModels (constructed by hand, no GL/sensor types).
Since iOS port phase 3 they live in `:shared:viewmodels` on androidx.lifecycle's multiplatform
`ViewModel`, so the iOS app can hold the same classes; the platform edges they need arrive as
constructor parameters (Android's `Choreographer` frame ticker, its `Log`), and the Compose
screens stay in `:app`. `GalleryViewModel` stays in `:app` too: it holds Compose `ImageBitmap`s.

| ViewModel | Owns | v1 origin |
|---|---|---|
| `MapViewModel` | Reference frame (D14: sensor/manual), camera resolution from orientation+frame+FOV, zoom, auto/manual toggle, pointing state for the UI | `ControllerGroup`, `RendererModelUpdateClosure`, `setAutoMode`, touch handlers |
| `SearchViewModel` | Query → ranked hits, target selection/resolution (own→parent position), search-mode state, arrow bearing derivation | `doSearchWithIntent`, search fields, dialogs |
| `TimeTravelViewModel` | Time state machine (normal ↔ transitioning ↔ travelling), rate stepping, preset events (incl. `nextLunarPhaseEvent`) | `setTimeTravelMode`, `TimeTravelClock` wiring, time player UI state |
| `LayersViewModel` | Toggle states ↔ DataStore, registry wiring | `LayerManager` + preference listening |
| `LocationViewModel` | Location flow, permission state machine, manual-entry, warnings | `wireLocationController`, permission launcher, location dialogs |
| `ObjectInfoViewModel` | Card content per id + locale, see-also links, tap-to-identify hit results | `education/`, `showObjectInfoDialog`, `onSeeAlsoClicked` |

Screens beyond the map (Settings, Gallery, Diagnostics, onboarding) are Navigation-Compose
destinations with their own ViewModels; all v1 dialog fragments become Compose dialogs or
bottom sheets owned by their feature's state.

### What remains outside ViewModels (thin, single-purpose)

- **`OrientationSource`** (sensors → `Flow<Matrix3>`, rotation-vector + legacy fusion +
  damping) and **`MagneticDeclinationSource`** — Android edges from the core design doc.
- **`RenderConnector`**: collects enabled layers' scenes into `SkyRenderer.submit`, camera
  flow into `setCamera`, and night mode/label scale/magnitude limit/sky gradient into
  `setRenderState`. The only class that touches both Flows and the renderer.
- **Gestures**: v1's `touch/` package (drag/fling/pinch interpreting, `Flinger` momentum)
  ports behind Compose `pointerInput`, emitting pan/zoom/rotate deltas to `MapViewModel`.
- **Effects**: wake-lock holder, screen-flash composable, immersive-mode/auto-hiding controls
  (v1 `FullscreenControlsManager` becomes Compose state + insets APIs), session analytics.
  (Time-travel's sound player was removed — D111.)

### Details that must not get lost in the port

- **Pole text-angle freeze**: v1's render closure freezes label orientation within ~20° of
  the celestial poles (unfreezing at 30° — deliberate hysteresis) to stop labels spinning
  wildly. This is per-frame, camera-derived → it moves into the backend's label drawing,
  recorded here so it survives.
- **Night mode** spans both worlds: Compose theme (UI chrome) + `RenderState.nightMode`
  (sky). One DataStore preference drives both.
- **Sensor-absence fallback**: no-sensor devices boot into manual mode with the v1 warning
  (now a dialog driven by `MapViewModel` capability state).
- **System search integration** (`SearchTermsProvider` content provider, `searchable.xml`)
  is retained: the provider queries `CatalogRepository.searchByPrefix` directly.

## Testing

- Layer tests: collect `scenes()` with fake context flows; assert primitive contents and
  re-submission cadence under accelerated clocks (time-travel behavior, D13).
- ViewModel tests: pure JVM with fake repositories/sources — the point of the decomposition.
- `RenderConnector` integration test against the recording fake renderer from the render-api
  doc.
- One Compose UI test per screen for the critical path (map controls, search flow, time
  travel), Espresso retired with the XML it tested.
