# Changelog

All notable changes to Sky Map are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/).

## [2.5.0:Curiosity] (v2) - 2026-12-10

<img src="stardroid-v2/assets/release-icons/2.5.0_curiosity_icon.png" width="80" alt="Curiosity" />

### Added
- Choose how faint the sky goes: presets from a bright city to a dark country night and a
  "Faintest object" slider in the Layers sheet, plus "Check my sky" to set it from the stars you
  can actually see.

### Changed
- Stars vary smoothly in size, show their real colours and thin out toward the horizon.
- Info cards show current magnitudes for the planets, the Moon and the Sun.
- The compass help is reworked: a clearer welcome slide, a redesigned Compass screen that no
  longer opens by itself, and a dismissible warning when accuracy is low.
- Announcements are on by default, and background Remote Config fetches are much less frequent.
  (#1498)
- iPhone: Sky Map follows the iOS per-app language setting.

### Fixed
- The Moon's phase angle compared the Sun and Moon in different coordinate frames. (#1485)

## [2.4.0:BepiColombo] (v2) - 2026-12-01

<img src="stardroid-v2/assets/release-icons/2.4.0_bepicolombo_icon.png" width="80" alt="BepiColombo" />

### Added
- Solar eclipses: an eclipse visible from your location gets optional alerts, a row on the Sun's
  info card and a row in the Tonight sheet, alongside lunar eclipses. The lunar eclipse alert now
  names the time the eclipse begins instead of the peak. (#1373, #1370)
- A Tonight sheet gathering what is worth seeing now: the Moon, visible planets, and any meteor
  shower or satellite pass coming up. (#1320)
- The Moon phase widget can be widened to show a Sun column (sunrise, sunset and day length), and
  the Moon and Tonight widgets adapt their layout to the size you choose. Renamed "Moon & Sun" in
  the widget picker, which now previews both columns. (#1372, #1385, #1318, #1324)
- Info cards for Voyager 1, Voyager 2 and BepiColombo, TON 618 in the catalog, and an Info button
  in search that jumps to an object's card. (#1327, #1326)
- Search finds Orion's Belt, the Small Dipper and Tres Marias by name, and ranks an exact name
  match first. (#1293, #1289)
- Meteor showers: the Taurids and Draconids join the list, existing entries follow the IMO working
  list, and showers whose window crosses 31 December (the Quadrantids) now show correctly.
  (#1366, #1368, #1369)
- The new graphics engine is now the default, still switchable to Classic under Settings →
  Appearance → Graphics engine.
- Gallery tiles for the ISS and Tiangong are labelled. (#1351)

### Changed
- The overflow menu is grouped, the Support page is reworked, and Tonight and Location are tracked
  in analytics. The two grids sit together in the Layers sheet after the ecliptic. (#1356, #1371)
- Satellites are being switched back on gradually through Remote Config under a new flag key,
  `satellites_v2_enabled`. They download only for people who use the feature, back off when
  CelesTrak is unreachable, fetch the ISS and Tiangong as separate requests, and no longer have a
  Refresh button. (#1298, #1279, #1280, #1281, #1286, #1300)
- Analytics: every successful satellite fetch is now logged (it was sampled 1 in 100), circuit-
  opening CelesTrak timeouts are reported, and the running renderer backend is a user property.
  (#1363, #1362, #1294, #1364)
- Russian is now a complete translation. (#1267, #1268)

### Fixed
- The new wide Moon widget no longer shows "Can't show content": it declared more layout sizes than
  Android 12 and later allow. (#1385)
- A pass-alert wake-up no longer crashes the app on a storage or posting error, and alerts you
  never saw expire. The boot receiver is only enabled while an alert is armed. (#1379, #1283)
- The permission dialog no longer flashes at startup when already granted, and the onboarding
  analytics for rejecting the terms are fixed. (#1338, #1337)
- The landscape Location sheet no longer jitters, duplicate location toasts are removed, and
  snackbar colours are dimmed in day mode. (#1333, #1332, #1355)
- The bundled catalog is refreshed when its content changes, not only its schema. (#1328)
- F-Droid reads v2's store metadata instead of v1's. (#1380)

## [2.1.3:Izzie] (v2 iOS) - 2026-12-01

### Added
- Solar eclipses: optional alerts and rows in the Tonight sheet and on the Sun's info card, and the
  lunar eclipse alert names the time the eclipse begins. (#1373, #1370)
- The Moon widget can be widened to show a Sun column. (#1372, #1385)
- Info cards for Voyager 1, Voyager 2 and BepiColombo, and TON 618. (#1327, #1326)
- The Taurids and Draconids meteor showers. (#1366)
- An explainer for the Widgets menu row. (#1357)

### Fixed
- The iPad share sheet opens centred instead of pointing at a corner. (#1374)

## [2.3.0:Cassini] (v2) - 2026-11-04

<img src="stardroid-v2/assets/release-icons/2.3.0_cassini_icon.png" width="80" alt="Cassini" />

### Added
- Satellites: the International Space Station (ISS) and Tiangong (CSS) on the map, with a table of
  upcoming good passes and pass alerts. (#1142, #1174, #1175, #1178, #1179, #1193)
- Info cards show live facts and an Upcoming section for the Moon (phase, illumination, age),
  planets and meteor showers. (#1187, #1189, #1195, #1196)
- A new graphics engine, opt-in as a beta under Settings → Appearance → Graphics engine: a more
  realistic daytime and twilight sky and clearer labels. Off by default. (#1058, #1203)
- Grid line brightness option and more grid labels. (#1177)
- A compact 1x1 size for the Moon widget. (#1157)
- Search finds asterisms and Earth. (#1201)
- A Support screen. (#1197)

### Changed
- "Tell a friend" shares getskymap.app instead of the Play Store URL. (#1229)
- Satellites and the new graphics engine are enabled by default in Remote Config.

## [2.2.0:Buran] (v2) - 2026-10-21

<img src="stardroid-v2/assets/release-icons/2.2.0_buran_icon.png" width="80" alt="Buran" />

### Added
- Sky alerts, on by default: meteor shower peak alerts and a nightly "Tonight's sky" digest,
  configurable under Settings → Notifications or from the Meteor showers layer. (#1084, #1092)
- Help popups for each layer, and a customizable RA/Dec grid. (#1082, #1086)
- The Moon phase widget now shows the Moon's age. (#1124)

### Fixed
- Notifications no longer overwrite each other or open the wrong screen when tapped. (#1147)
- The CAMERA permission no longer hides the app from Chromebooks. (#1116)
- Persian star names and lost inline markup in translated help strings. (#1126, #1134, #1137)
- Assorted small fixes. (#1097, #1098, #1099, #1103, #1108, #1111)

## [2.1.4:Artemis] (v2) - 2026-10-13

<img src="stardroid-v2/assets/release-icons/2.1.0_artemis_icon.png" width="80" alt="Artemis" />

### Fixed
- The terms screen no longer clips the Accept button at large font or display sizes; the bottom
  bar now grows with its content. (#1101)

## [2.1.3:Artemis] (v2) - 2026-10-12

<img src="stardroid-v2/assets/release-icons/2.1.0_artemis_icon.png" width="80" alt="Artemis" />

### Fixed
- The map could stop following the phone after a single invalid reading from the orientation
  sensors, staying frozen until the app was sent to the background. Invalid readings are now
  dropped before smoothing, and the smoothing filter restarts if its output ever goes bad.
  Refs #1109. (#1110)

### Added
- A **Map** section in Diagnostics showing whether the map is following the sensors or in manual
  mode, how long ago it last received an orientation, how many sensor readings were rejected, and
  the app's lifecycle state. The Gyro row now shows which sensors are actually in use rather than
  the setting, and reads "None" on devices with no usable orientation sensors. (#1110)

---

## [2.1.2:Artemis] (v2) - 2026-09-30

<img src="stardroid-v2/assets/release-icons/2.1.0_artemis_icon.png" width="80" alt="Artemis" />

This is the first stable release since 2.0.8 and includes everything from 2.1.0 and 2.1.1 below.

### Added
- Searchable Help page, with results that jump straight to the relevant part of the app. (#1068)
- A **Widgets** menu item opening a shared add-widget sheet, so any of the three home-screen
  widgets can be added from one place instead of only the Moon's info card. (#1065)

---

## [2.1.1:Artemis] (v2) - 2026-09-21

<img src="stardroid-v2/assets/release-icons/2.1.0_artemis_icon.png" width="80" alt="Artemis" />

### Fixed
- Location now works properly on devices without Google Play services (de-Googled ROMs such as
  GrapheneOS, and F-Droid builds). Sky Map seeds its position from a location another app has
  already obtained, so a fix can arrive immediately; a device with no usable location provider is
  reported straight away instead of after a 30-second timeout; and the place search shows a
  specific reason when it fails, or is disabled up front when there is no geocoder, instead of a
  blanket "No internet". Refs #937. (#1062)
- Fixed the Moon, Tonight's sky and Sky countdown widgets all re-rendering as the Moon widget after
  an update in release builds, caused by R8 merging the three widget classes. (#1057)

---

## [2.1.0:Artemis] (v2) - 2026-09-19

<img src="stardroid-v2/assets/release-icons/2.1.0_artemis_icon.png" width="80" alt="Artemis" />

### Added
- Home-screen widgets: **Moon phase** (phase, illumination, moonrise and moonset), **Tonight's sky**
  (sunset, when the sky is fully dark, and tonight's well-placed planets, meteor showers and moon
  events) and **Sky countdown** (days until the next meteor shower peak or moon event). They are
  now on by default (`moon_widget_enabled` and `tonight_widget_enabled`, the latter also gating the
  countdown); on Play Store builds a Remote Config value can still override this. Add them from the
  launcher's widget picker, or with **Add widget** on the Moon's info card. A new Help section
  describes them. (#1049)

### Changed
- Zooming out now sheds star labels: the label magnitude limit falls from 4.0 at 45° to 3.0 at
  the widest 90° zoom, so a wide view is less cluttered. Deep-sky labels thin out at wide zoom too.
  Partial fix for #1046. (#1050)

---

## [2.0.8:Apollo] (v2) - 2026-09-19

<img src="stardroid-v2/assets/release-icons/2.0.3_apollo_icon.png" width="80" alt="Apollo" />

### Changed
- The system navigation bar is now filled with black instead of the OEM default (often white),
  so it no longer ruins night vision. (#1036, closes #1033)

### Fixed
- Fixed a crash in the diagnostics sensor row on devices set to Persian (fa) or Ukrainian (uk),
  caused by the translation pipeline corrupting the `%2$.1f` format specifier in those
  locales. Shipped in 2.0.7. (#1048)

---

## [2.0.7:Apollo] (v2) - 2026-09-18

<img src="stardroid-v2/assets/release-icons/2.0.3_apollo_icon.png" width="80" alt="Apollo" />

### Added
- New off-by-default alt/az grid layer, alongside the existing celestial grid. (#1022, #1038)
- The diagnostics report sent from "Send to developers" now includes richer sensor and
  pointing-jitter data. (#1043)
- Galician (gl) translation added. (#1031)

### Changed
- Sensor smoothing now uses a 1€ filter instead of SLERP, tuned for both the gyro and
  legacy sensor paths — steadier while still, more responsive while moving. (#1026)
- Manual location entry now uses N/S/E/W hemisphere buttons instead of a sign toggle. (#1023,
  #1025)
- Search now ranks the Sun, Moon and planets above stars when they match. (#1042)
- minSdk dropped to 28; Android 9 is now supported on a best-effort basis. (#1041)

### Fixed
- Region-only Chinese locale tags (e.g. zh-CN without a script subtag) now resolve to the
  correct Han script in the catalog's locale fallback chain. (#1040)
- Fixed a crash in the search dialog's focus handling. (#1020)

---

## [2.0.5:Apollo] (v2) - 2026-09-11

<img src="stardroid-v2/assets/release-icons/2.0.3_apollo_icon.png" width="80" alt="Apollo" />

### Fixed
- Fixed catalog search crashing on Android 10, caused by a missing FTS tokenizer in the
  stock system SQLite. (#1013, closes #1003)
- Fixed illegible N/S/E/W/zenith/nadir labels blending into the horizon glow. (#1018,
  closes #1014)

### Changed
- The legacy (non-gyro) sensor path now smooths the fused orientation with the same
  quaternion smoother as the rotation-vector path, instead of smoothing the accelerometer
  and magnetometer separately beforehand — the two no longer drift out of sync with each
  other during motion. (#1011)

---

## [2.0.4:Apollo] (v2) - 2026-09-09

<img src="stardroid-v2/assets/release-icons/2.0.3_apollo_icon.png" width="80" alt="Apollo" />

### Added
- The diagnostics report sent from "Send to developers" now includes the app's own recent
  log lines, giving full stack traces for caught-and-logged exceptions.

---

## [2.0.3:Apollo] (v2) - 2026-09-08

<img src="stardroid-v2/assets/release-icons/2.0.3_apollo_icon.png" width="80" alt="Apollo" />

### Added
- Optional smoothing for the fused rotation-vector sensor path.

### Fixed
- Search catalog queries no longer crash the app on exception.

---

## [2.0.2:Apollo] (v2) - 2026-09-05

<img src="stardroid-v2/assets/release-icons/2.0.2_apollo_icon.png" width="80" alt="Apollo" />

### Fixed
- Enabled true edge-to-edge display in the main activity.
- Fixed the Time Travel dialog's "Set date"/"Set time" buttons squeezing into an unreadable
  sliver when a long translation didn't fit both on one row — they now wrap instead.

---

## [2.0.1:Apollo] (v2) - 2026-09-03

<img src="stardroid-v2/assets/release-icons/2.0.1_apollo_icon.png" width="80" alt="Apollo" />

### Fixed
- Fixed a crash on app start for the Greek locale caused by a malformed RA value format string.

---

## [2.0.0:Apollo] (v2) - 2026-09-02

<img src="stardroid-v2/assets/release-icons/2.0.0_apollo_icon.png" width="80" alt="Apollo" />

First stable release of the Sky Map v2 rewrite.

### Added
- Human-reviewed and improved French and Italian UI translations.
- Matariki added as a searchable alias for the Pleiades (M45).

### Fixed
- M65/M66 no longer lose their primary catalog label to the shared Leo Triplet alias.
- The horizon leveller keeps running until a fling actually stops, instead of stopping early.
- The warm welcome and terms screens now lay out correctly in landscape.

### Changed
- Catalog text now follows the app's selected language, not just resource strings.

---

## [2.0.0-beta07:Louise] (v2) - 2026-08-31

<img src="stardroid-v2/assets/release-icons/2.0.0-beta07_louise_icon.png" width="80" alt="Louise" />

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Added
- Full translation coverage across all 28 core languages.
- Per-app language support (`android:localeConfig`), letting users pick Sky Map's language
  independently of the device's system language on Android 13+.

---

## [2.0.0-beta06:Louise] (v2) - 2026-08-30

<img src="stardroid-v2/assets/release-icons/2.0.0-beta06_louise_icon.png" width="80" alt="Louise" />

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Changed
- Disabled all optional-feature experiment gates by default (notifications, satellites,
  moon/tonight widgets, camera AR, share-sky) pending further validation.

---

## [2.0.0-beta05:Louise] (v2) - 2026-08-29

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Added
- Spanish and Polish translations, synced through the translation pipeline (#966).
- Portuguese translation (#967).

---

## [2.0.0-beta03:Hannah] (v2) - 2026-08-25

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Added
- French translation — the first localization shipped in the v2 rewrite.

---

## [2.0.0-beta02:Hannah] (v2) - 2026-08-24

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Added
- Optional notifications: meteor shower peak alerts and a one-time evening "tonight's sky"
  digest, configurable in Settings (D77). Ships on by default in this build.
- Lunar eclipse astronomy: geocentric shadow-cone geometry, umbra/penumbra separation, and a
  `nextLunarEclipse` search that also finds an eclipse already in progress (D106).
- Lunar eclipse rendering: copper-red umbra tint and penumbral dimming on the GLES1 map backend,
  recomposited as an eclipse progresses (D106).
- Lunar eclipses now surface in the Moon's info-card, the tonight/digest highlights, the
  countdown widget, and the time-travel picker, with an opt-in reminder notification
  (`CHANNEL_ECLIPSES`) (D106).
- Satellite tracking: TLE parsing, SGP4 propagation, CelesTrak fetch with caching and a circuit
  breaker, pass search/visibility, a map layer, pass alerts, and an object-info pass row
  (D92, D93-D103). Ships off by default in this build pending public rollout.
- Device permissions are now disclosed on the Terms screen, in Help, and on the Play Store
  listing.
- Refreshed Play Store assets and launcher icon (D104).
- A Diagnostics "Graphics" section that can be emailed to the developers (debug builds).
- Design doc proposing a GLES3 renderer port (proposed only, no code).

### Fixed
- A security/robustness audit (`audit-2026-08`) closed several issues, including: bounding and
  freeing bitmaps on the share path, capping the CelesTrak response body read, re-arming pass
  alerts across a reboot, moving `PassAlertReceiver`'s opt-in check off `runBlocking`, and
  guarding `SatellitePassNotifier`'s `notify()` call for lint.
- The renderer perf gate now anchors on the first real frame instead of a fixed sleep, removing
  a source of flaky CI runs.
- Camera-share accuracy fix; the `ko` locale-only regression from the previous release.

### Changed
- The gms build no longer requests the advertising-ID permission, which it didn't use.

---

## [2.0.0-beta01:Hannah] (v2) - 2026-08-16

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Added
- Upgrading from v1 (or from an older v2 build) now shows the What's New dialog, so returning
  and newly-upgraded users see what changed instead of landing straight in the map.
- The Warm Welcome tour is shown again to existing v2 testers upgrading to this release, since
  2.0.0 is a substantial enough update to re-introduce itself.
- A new `upgraded_to_v2_ev` analytics event fires once for devices with v1 history, to track
  the v1-to-v2 migration.

### Fixed
- Camera panning, fling momentum, the horizon leveler and the search zoom now step on the
  display's actual frame clock instead of a fixed 20 Hz pump, fixing a stutter on high
  refresh-rate screens where five out of every six frames were duplicates
  (sky-map-team/stardroid#959).
- The What's New dialog no longer gets silently suppressed for upgraders who also need the
  re-shown Warm Welcome tour.

### Changed
- The Warm Welcome background is a fresh in-app capture instead of the earlier cluttered image.
- The What's New dialog now leads with the support/beta-feedback text ahead of the release
  notes, so a long feature list can't push it below the fold. When both the Warm Welcome tour
  and What's New are pending, What's New always shows first.

---

## [2.0.0-alpha07:Apollo] (v2) - 2026-08-14

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Added
- Planets can be drawn at their true angular size instead of fixed glyphs, selectable from the
  Layers sheet (glyphs remain the default, so the map opens looking as v1 did).
- A high-precision Meeus ephemeris for the Sun and Moon, returned in the J2000 frame the app
  draws in.

### Changed
- The solar-system discs have been re-derived from their original NASA imagery, with each disc's
  limb found by its half-maximum contour rather than a brightness threshold.
- The Moon's terminator is now computed from the real illumination geometry instead of being
  baked into eight fixed bitmaps, so the phase is continuous and correct.
- Image textures are now blended, mipmapped and cached rather than alpha-tested, which removes
  the hard edges and aliasing on planet and deep-sky imagery.

### Fixed
- Eclipse timing, which was wrong because of Sun and Moon position errors
  (sky-map-team/stardroid#957).
- The HUD field-of-view readout jittered between values instead of holding a stable precision.
- Faint planets lost their labels at the magnitude cutoff.
- The label-size hint re-showed on every return to the map.
- Restored a dedicated single-star icon for the Warm Welcome page dots.
- Clarified the wording in the Layers sheet.

---

## [2.0.0-alpha05:Apollo] (v2) - 2026-08-08

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Fixed
- Corrected the initial map zoom level, which had opened roughly four times wider than intended,
  showing far more sky than v1's equivalent view.
- The on-screen map controls (chrome) no longer auto-hide until the user has hidden them once
  themselves, so first-run users can find their way around before the controls disappear.
- Chrome show/hide is now a directional slide toward each control zone's own screen edge, and
  this slide direction is now correctly mirrored for right-to-left languages (Arabic, Persian).

### Added
- The HUD (coordinate readout) can now be toggled on or off from the Layers sheet.

---

## [2.0.0-alpha04:Apollo] (v2) - 2026-08-05

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Changed
- Sky Map has been rebuilt from the ground up with a modern rendering and data pipeline and a
  refreshed UI.

---

## [2.0.0-alpha02:Apollo] (v2) - 2026-07-23

_Pre-release development build of the Sky Map v2 rewrite, not a stable release._

### Changed
- Complete rewrite of Sky Map from the ground up: a modern rendering and data pipeline,
  redesigned location handling, coordinate search, time travel, info cards, and a refreshed
  gallery.

---

## [1.18.1] Eclipse - 2026-08-13

<img src="stardroid-v1/assets/splashscreens/1_18_0_eclipse_icon.png" width="80" alt="Eclipse" />

### Fixed
- Sun and Moon position accuracy: the Moon's low-precision D22 series (~0.3°) is replaced with the full Meeus ch. 47 series (ELP2000-82 truncated), and the Sun's truncated Keplerian elements (~0.37° off, no aberration/nutation) are replaced with its Meeus ch. 25 apparent position (~0.01°). Both now run on Terrestrial Time via a shared `TimeUtils.julianCenturiesTerrestrial` and in double precision throughout. Eclipse maximum timing, previously off by up to ~30 minutes, now matches published times to within a minute ([#958](https://github.com/sky-map-team/stardroid/pull/958), [#957](https://github.com/sky-map-team/stardroid/issues/957))

## [1.18.0] Eclipse - 2026-08-09

<img src="stardroid-v1/assets/splashscreens/1_18_0_eclipse_icon.png" width="80" alt="Eclipse" />

Together, the two `#954` changes below let you preview how much of the Sun will be obscured from
your location during a solar eclipse, including the total eclipse of 12 August 2026.

### Added
- A **Show true-to-life sizes** setting (off by default) that renders the Sun, Moon, and planets at their real computed angular size instead of the fixed, exaggerated-for-visibility constants, so eclipses render to scale. Size is recomputed every frame — decoupled from the per-body position-update throttle — so the setting takes effect immediately and the Moon's size tracks its continuously changing distance ([#954](https://github.com/sky-map-team/stardroid/pull/954))

### Fixed
- The Moon's position used only geocentric coordinates, ignoring the observer's location on Earth (diurnal parallax) and causing errors of up to ~1° — roughly two lunar diameters. Added `Universe`/`Moon.getTopocentricRaDec` and switched the renderer to use it ([#954](https://github.com/sky-map-team/stardroid/pull/954))
- Overlapping sky map labels are now detected and offset, keeping crowded regions readable ([#944](https://github.com/sky-map-team/stardroid/pull/944), [#764](https://github.com/sky-map-team/stardroid/issues/764))
- Deep-sky object icons sporadically failed to render: `ImageObjectManager` only sized its texture arrays in the `fullReload` branch of `reload()`, but layers loading data asynchronously take the partial path ([#952](https://github.com/sky-map-team/stardroid/pull/952))
- Vega's Simplified Chinese label identified it as Alpha Aquilae (`天鹰座 α`) rather than Alpha Lyrae (`天琴座 α`) ([#951](https://github.com/sky-map-team/stardroid/pull/951))

### Changed
- Redrew the stars and constellations sidebar icons, which previously reused the platform favorite and share glyphs and were easy to confuse ([#955](https://github.com/sky-map-team/stardroid/pull/955))
- Removed the dead `show_planetary_images` point-primitive fallback path, which had no UI ever wired to it ([#954](https://github.com/sky-map-team/stardroid/pull/954))

## [1.17.1] Neptune - 2026-07-30

<img src="stardroid-v1/assets/splashscreens/1_17_1_neptune_icon.png" width="80" alt="Neptune" />

### Fixed
- Broken strings in several localizations ([#950](https://github.com/sky-map-team/stardroid/pull/950))

## [1.17.0] Neptune - 2026-07-28

<img src="stardroid-v1/assets/splashscreens/1_17_0_neptune_icon.png" width="80" alt="Neptune" />

### Fixed
- Startup crash when `GPS_PROVIDER` was requested without `ACCESS_FINE_LOCATION` permission ([#948](https://github.com/sky-map-team/stardroid/pull/948))

### Added
- Build flavor label (Gms/F-Droid) on the Diagnostics screen version row ([#949](https://github.com/sky-map-team/stardroid/pull/949))

### Announcement
- Sky Map v2, a complete rewrite, is nearly ready — beta sign-ups are opening soon

## [1.16.2] Caelus - 2026-07-18

<img src="stardroid-v1/assets/splashscreens/1_16_2_caelus_icon.png" width="80" alt="Caelus" />

### Added
- Galician (gl) language translation ([#935](https://github.com/sky-map-team/stardroid/pull/935))

### Fixed
- Place lookup is now disabled when the geocoder backend is unavailable, instead of failing silently ([#942](https://github.com/sky-map-team/stardroid/pull/942), [#943](https://github.com/sky-map-team/stardroid/pull/943))
- Crash (NPE) when GPS is enabled but Google Play Services location is unresolvable ([#941](https://github.com/sky-map-team/stardroid/pull/941))
- Intermittent NPE in `PolyLineObjectManager` by snapshotting layer primitive lists ([#940](https://github.com/sky-map-team/stardroid/pull/940))

## [1.16.1] Caelus - 2026-07-06

<img src="stardroid-v1/assets/splashscreens/1_16_1_caelus_icon.png" width="80" alt="Caelus" />

### Added
- Graduated degree scale on the ecliptic, and increased ecliptic visibility ([#923](https://github.com/sky-map-team/stardroid/pull/923))
- Close button on the info card for classic 3-button navigation users, who previously had no visible way to dismiss it ([#932](https://github.com/sky-map-team/stardroid/pull/932))
- Split-license structure to protect the Sky Map brand from ad-stuffed clones on the Play Store ([#934](https://github.com/sky-map-team/stardroid/pull/934))

### Changed
- Horizon line is now green with a fade-out underneath, instead of yellow ([#924](https://github.com/sky-map-team/stardroid/pull/924))
- Refreshed the overall color scheme ([#925](https://github.com/sky-map-team/stardroid/pull/925))
- Info-card taps are now restricted to the card's central region, with a capped card height ([#922](https://github.com/sky-map-team/stardroid/pull/922))

### Fixed
- Label flickering when the phone points near the zenith or nadir, by freezing the text angle near either pole ([#919](https://github.com/sky-map-team/stardroid/pull/919), [#920](https://github.com/sky-map-team/stardroid/pull/920))
- Oversized/misaligned icons in the overflow menu ([#927](https://github.com/sky-map-team/stardroid/pull/927), [#928](https://github.com/sky-map-team/stardroid/pull/928), [#930](https://github.com/sky-map-team/stardroid/pull/930))
- Deprecated `shouldOverrideUrlLoading` migrated to `WebResourceRequest` in dialog fragments ([#929](https://github.com/sky-map-team/stardroid/pull/929))

## [1.16.0] Caelus - 2026-06-19

<img src="stardroid-v1/assets/splashscreens/1_16_0_caelus_icon.png" width="80" alt="Caelus" />

### Changed
- Adjusted the sky color scheme for better contrast and readability (#925)
- Improved horizon rendering (#924)
- Highlighted the ecliptic and added a graduated degree scale (#923)
- Restricted info-card taps to the central region and capped card height (#922)

### Fixed
- Extended text angle freeze to nadir (phone pointing straight down) to prevent label flickering (#919, #920)

---

## [1.15.5] Saturn - 2026-06-12

<img src="stardroid-v1/assets/splashscreens/1_15_5_saturn_icon.png" width="80" alt="Saturn" />

### Fixed
- Fix welcome screen buttons hidden by system navigation bar on Android 15+ (#916, #918)
- Don't show What's New dialog on fresh installs, only on upgrades (#917)

---

## [1.15.4] Saturn - 2026-06-11

<img src="stardroid-v1/assets/splashscreens/1_15_4_saturn_icon.png" width="80" alt="Saturn" />

### Fixed
- Freeze text angle near zenith to prevent label flickering (#914)

---

## [1.15.3] Saturn - 2026-06-11

<img src="stardroid-v1/assets/splashscreens/1_15_3_saturn_icon.png" width="80" alt="Saturn" />

### Changed
- Renamed compass 'Accuracy' to 'Calibration: Good/OK/Poor' in the UI for clarity (#911)

---

## [1.15.2] Saturn - 2026-06-08

<img src="stardroid-v1/assets/splashscreens/1_15_2_saturn_icon.png" width="80" alt="Saturn" />

### Added
- Search by RA/Dec coordinates as well as by object name (#905)

### Fixed
- Manual location entry now works correctly for locales that use a comma as the decimal separator (#909)

---

## [1.15.1] Saturn - 2026-06-03

<img src="stardroid-v1/assets/splashscreens/1_15_1_saturn_icon.png" width="80" alt="Saturn" />

### Changed
- **Compass/calibration messaging** — clearer language distinguishes hardware sensor issues from
  app problems, reducing confusion for users with compass-less devices
- **Saturn splash screen** — updated release artwork for 1.15.1

### Fixed
- Translation gaps filled for Polish, Chinese (Simplified & Traditional), Welsh, and Japanese

---

## [1.15.0] Saturn - 2026-05-22

<img src="stardroid-v1/assets/splashscreens/1_15_0_saturn_icon.png" width="80" alt="Saturn" />

### Added
- **New user onboarding** — a 3-slide warm welcome flow guides first-time users through sensor
  verification (with haptic feedback) and location setup before entering the star map
  ([#853](https://github.com/sky-map-team/stardroid/pull/853),
  [#857](https://github.com/sky-map-team/stardroid/pull/857),
  [#866](https://github.com/sky-map-team/stardroid/pull/866),
  [#870](https://github.com/sky-map-team/stardroid/pull/870),
  [#871](https://github.com/sky-map-team/stardroid/pull/871),
  [#882](https://github.com/sky-map-team/stardroid/pull/882))
- **Location map** — the location settings screen now shows a map (via MapTiler) so you can
  visually confirm your position
  ([#865](https://github.com/sky-map-team/stardroid/pull/865),
  [#887](https://github.com/sky-map-team/stardroid/pull/887))
- **Search by RA/Dec** — you can now search for a sky position by entering right ascension and
  declination coordinates directly
- **A/B experiment framework** — runtime experiment configuration via Firebase Remote Config
  (gms) and hardcoded defaults (fdroid) enables feature rollouts without app updates
  ([#869](https://github.com/sky-map-team/stardroid/pull/869))

### Changed
- **Location handling rewrite** — state-driven architecture replaces the old ad-hoc approach;
  all location states now have human-readable diagnostic strings, a progress spinner appears
  while the position is resolving, and locale-aware coordinate entry is enforced
  ([#850](https://github.com/sky-map-team/stardroid/pull/850))
- **Search overlay feedback** — the overlay updates to "Found: X" when the target enters the
  centre of the screen
  ([#820](https://github.com/sky-map-team/stardroid/pull/820))

### Fixed
- WebView link taps in Credits, EULA, Help, and What's New dialogs are now guarded with
  try/catch to prevent crashes on external `startActivity` calls
  ([#877](https://github.com/sky-map-team/stardroid/pull/877),
  [#892](https://github.com/sky-map-team/stardroid/pull/892))
- Map colour and loading spinner issues resolved
  ([#889](https://github.com/sky-map-team/stardroid/pull/889),
  [#890](https://github.com/sky-map-team/stardroid/pull/890))
- Haptic feedback during warm welcome no longer fires when system touch feedback is disabled
  ([#888](https://github.com/sky-map-team/stardroid/pull/888))

---

## [1.14.2] Jupiter - 2026-05-05

<img src="stardroid-v1/assets/splashscreens/1_14_2_jupiter_icon.png" width="80" alt="Jupiter" />

### Added
- **Virtual objects** — Jupiter's Galilean moons (Io, Europa, Ganymede, Callisto) and Mars's
  moons (Phobos and Deimos) are now searchable with rich info cards and NASA imagery, without
  appearing as separate points on the star map
  ([#809](https://github.com/sky-map-team/stardroid/pull/809),
  [#813](https://github.com/sky-map-team/stardroid/pull/813),
  [#817](https://github.com/sky-map-team/stardroid/pull/817))
- **Expanded deep sky catalog** — dozens of new objects added including the Double Cluster,
  47 Tucanae, the Exposed Cranium Nebula (PMR 1), Brocchi's Cluster and many more, each with
  descriptions, fun facts, distances and images
  ([#801](https://github.com/sky-map-team/stardroid/pull/801),
  [#805](https://github.com/sky-map-team/stardroid/pull/805),
  [#806](https://github.com/sky-map-team/stardroid/pull/806),
  [#823](https://github.com/sky-map-team/stardroid/pull/823))
- **Smarter search overlay** — the overlay now shows "Found: X" when you've centered your
  phone on the target, replacing the generic pointer prompt
  ([#820](https://github.com/sky-map-team/stardroid/pull/820))

### Fixed
- See-also links in the image gallery now open the correct info card instead of dismissing
  ([#825](https://github.com/sky-map-team/stardroid/pull/825),
  [#830](https://github.com/sky-map-team/stardroid/pull/830))
- Gallery and info cards no longer clip on Android 15+ edge-to-edge displays
  ([#819](https://github.com/sky-map-team/stardroid/pull/819),
  [#822](https://github.com/sky-map-team/stardroid/pull/822))
- Info card "Find" button is now hidden when a card is opened from the star map (already found)
  ([#807](https://github.com/sky-map-team/stardroid/pull/807),
  [#810](https://github.com/sky-map-team/stardroid/pull/810))
- Translation corrections: Thai Draco term, Hindi Crux character, French celestial glossary
  ([#827](https://github.com/sky-map-team/stardroid/pull/827),
  [#829](https://github.com/sky-map-team/stardroid/pull/829),
  [#831](https://github.com/sky-map-team/stardroid/pull/831))

---

## [1.13.4] Mars - 2026-04-16

<img src="stardroid-v1/assets/splashscreens/1_13_4_mars_icon.png" width="80" alt="Mars" />

### Added
- **Sky gradient toggle** — a new Settings option lets you enable or disable the sky gradient
  background ([#795](https://github.com/sky-map-team/stardroid/pull/795))

---

## [1.13.3] Mars - 2026-04-12

<img src="stardroid-v1/assets/splashscreens/1_13_3_mars_icon.png" width="80" alt="Mars" />

### Added
- **Two black holes** — Cygnus X-1 and Sagittarius A* are now in the Sky Map catalog
  ([#771](https://github.com/sky-map-team/stardroid/pull/771))
- **Time travel in overflow menu** — the time travel option now appears directly in the
  overflow menu, making it discoverable without knowing the toolbar icon; icons added to all
  overflow menu items
  ([#770](https://github.com/sky-map-team/stardroid/pull/770))
- **Double-tap to freeze/unfreeze auto-level horizon** — in manual mode, a double-tap now
  toggles horizon leveling on/off without opening Settings; the preference is still available
  for users who want a persistent setting
  ([#788](https://github.com/sky-map-team/stardroid/pull/788))

### Changed
- **Gallery redesigned** — replaced the sideways-scrolling list with a grid layout that
  integrates with info cards for a much improved browsing experience
  ([#778](https://github.com/sky-map-team/stardroid/pull/778),
  [#779](https://github.com/sky-map-team/stardroid/pull/779))
- **"Messier objects" renamed to "Deep sky objects"** — the catalog of nebulae, clusters, and
  galaxies is now labelled more accurately throughout the app
  ([#772](https://github.com/sky-map-team/stardroid/pull/772))
- **EULA shortened** — the in-app EULA is now a friendly summary with a link to the full text;
  translated into core languages
- **Translations** — Brazilian Portuguese help, EULA, and info cards updated
  ([#783](https://github.com/sky-map-team/stardroid/pull/783)); Polish HTML formatting fixed
  ([#781](https://github.com/sky-map-team/stardroid/pull/781)); language-apology strings
  removed for primary languages that are now nearly fully translated

### Fixed
- **Info cards not responding to taps** — fixed a scoping bug that broke tap-to-navigate on
  info cards
- **Night mode not applied to overflow menu** — menu items now correctly use night-mode colours
  ([#780](https://github.com/sky-map-team/stardroid/pull/780))

---

## [1.12.3] Earth - 2026-03-24

<img src="stardroid-v1/assets/splashscreens/1_12_3_earth_icon.png" width="80" alt="Earth" />

### Added
- **Willman 1 (Beth Willman Galaxy)** added to the star catalog — an ultra-faint dwarf satellite
  galaxy of the Milky Way, notable for its extreme dark-matter dominance and tidal disruption
  ([#736](https://github.com/sky-map-team/stardroid/pull/736))
- **Info cards for 24 named stars and 41 constellations** — these objects now display educational
  text cards with discovery notes, mythology, and key facts
  ([#708](https://github.com/sky-map-team/stardroid/pull/708))
- **App-specific language** — users can now set Sky Map's display language independently of their
  device's system language via Settings → Language
  ([#760](https://github.com/sky-map-team/stardroid/pull/760))
- **Auto-level horizon** (manual mode, disabled by default) — after releasing a gesture the view
  can spring back to level; toggle in Settings → Sensor settings
  ([#674](https://github.com/sky-map-team/stardroid/pull/674))
- **Location warning** — a notice is shown on startup when no location has been set, so first-time
  users understand why the sky may not match their view
  ([#675](https://github.com/sky-map-team/stardroid/pull/675))
- **Sensor damping preference labels** now include explanatory hints

### Changed
- **Search autocomplete results are now capitalized** — object names in the suggestion list match
  the casing used in info cards
  ([#763](https://github.com/sky-map-team/stardroid/pull/763),
  fixes [#748](https://github.com/sky-map-team/stardroid/issues/748))
- **Search results returned in alphabetical order** — previously results appeared in an
  indeterminate hash-map order
  ([#750](https://github.com/sky-map-team/stardroid/pull/750))
- **"Location set by fusion" toast removed** — the message was confusing and no longer meaningful
  ([#741](https://github.com/sky-map-team/stardroid/pull/741))
- **Analytics event schema overhauled** — cleaner event taxonomy for better sliceability
  ([#768](https://github.com/sky-map-team/stardroid/pull/768))
- **Updated Play Store / app launcher icon**

### Fixed
- **Willman 1 was absent from search results** after being added to the catalog — binary protobuf
  regenerated to include it
  ([#749](https://github.com/sky-map-team/stardroid/pull/749))
- **Info card tap threshold now scales correctly** with the current zoom level, so objects are
  tappable at any zoom
  ([#707](https://github.com/sky-map-team/stardroid/pull/707),
  fixes [#646](https://github.com/sky-map-team/stardroid/issues/646))
- **Double-encoded `&amp;amp;` entities** in translated string resources corrected
  ([#739](https://github.com/sky-map-team/stardroid/pull/739))

### Translations
- **New languages:** Arabic (ar), Turkish (tr), Simplified Chinese (zh-Hans), Traditional Chinese
  (zh-Hant), Ukrainian (uk), Greek (el), Welsh (cy), Dutch (nl), Italian (it), German (de), Czech
  (cs), Norwegian Bokmål (nb), Malay (ms), Persian (fa), Danish (da), Swedish (sv), Thai (th),
  Hindi (hi), Slovak (sk), Slovenian (sl), Portuguese (pt), Spanish (es)
- **Brought all previously "fully translated" languages back to 100% coverage**
- **Localized credits files added** for translated locales

## [1.12.0] Earth - 2026-03-01

<img src="stardroid-v1/assets/splashscreens/1_12_0_earth_icon.png" width="80" alt="Earth" />

### Added
- **Celestial images in info cards** — all 145 objects (planets, stars, constellations, and Messier
  objects) now display a photograph in their info card; images were compressed to webp to keep the
  app bundle size modest
  (implements [#325](https://github.com/sky-map-team/stardroid/issues/325))
- **T Coronae Borealis** ("the Blaze Star") and the **Eta Carinae Nebula** added to the star catalog
  (addresses [#499](https://github.com/sky-map-team/stardroid/issues/499),
  [#125](https://github.com/sky-map-team/stardroid/issues/125))
- **Image gallery** — swipe through multiple images for an object in the info card viewer
- Inline link to online troubleshooting guide from the in-app Help screen

### Changed
- **Night mode** is now applied consistently across nearly all UI elements: all dialog windows,
  the compass calibration activity, mode buttons, and the What's New screen are now rendered
  with red-on-dark styling — no more blinding white dialogs
  (fixes [#661](https://github.com/sky-map-team/stardroid/issues/661),
  [#643](https://github.com/sky-map-team/stardroid/issues/643),
  [#652](https://github.com/sky-map-team/stardroid/issues/652),
  [#349](https://github.com/sky-map-team/stardroid/issues/349))
- Help text rewritten and reorganized; compass accuracy section expanded

### Fixed
- OK button now appears in the Terms of Service dialog when opened from the menu
- Resolved production crashes and ANRs reported via Play Console: `AssetFileDescriptor` leak and
  UI updates attempted after the activity was destroyed
  ([#667](https://github.com/sky-map-team/stardroid/issues/667))

## [1.11.1] Venus - 2026-02-23

<img src="stardroid-v1/assets/splashscreens/1_11_1_venus_icon.png" width="80" alt="Venus" />

### Added
- **Credits dialog** — new entry in the main menu lists sponsors and contributors, rendered in the
  same WebView as Help with full night-mode support
- **Manual compass offset** — a new setting lets users nudge the compass heading by a fixed number
  of degrees, providing a workaround when a device's magnetometer is consistently biased
  (addresses [#632](https://github.com/sky-map-team/stardroid/issues/632))
- **New Time Travel events** — Perseids, Leonids, Geminids, New Moon, and other notable 2026
  celestial events added to the quick-pick list
  (addresses [#274](https://github.com/sky-map-team/stardroid/issues/274))
- Time Travel events can now automatically set the search target to the event's sky location
- **Dynamic Time Travel button** — shows "Start from Now" when the dialog opens (making it obvious
  you're about to start time travel from the current moment), and switches to "Go!" once a specific
  time or event is selected
- **Info cards in automatic mode** — an optional preference now allows the educational info cards
  to appear in automatic (sensor) mode, not just manual mode
  (addresses [#594](https://github.com/sky-map-team/stardroid/issues/594))
- **Compass accuracy troubleshooting** section added to the help text, explaining hard/soft iron
  distortions, what the figure-8 calibration actually does, and why a calibrated compass can still
  drift
- CONTRIBUTING.md with build instructions, coding style, and submission workflow
- SECURITY.md with vulnerability reporting policy
- CHANGELOG.md following Keep a Changelog format
- stardroid-v1/docs/ARCHITECTURE.md with module structure, rendering pipeline, and Mermaid diagram
- stardroid-v1/docs/design/README.md index for design documents
- GitHub issue templates (bug report and feature request) as YAML forms
- Changelog update instructions in CONTRIBUTING.md and PR template

### Changed
- Menu items reordered to better reflect typical usage frequency; Time Travel icon promoted to the
  action bar so it's always one tap away
- Calibration dialog text rewritten for clearer guidance on when and how to calibrate
- Korean translations restored
- Play Store builds now upload AAB bundles instead of APKs, enabling Play Asset Delivery
  (addresses [#618](https://github.com/sky-map-team/stardroid/issues/618))
- Unnecessary permissions removed from the F-Droid variant; incomplete ISS tracking layer disabled
  pending a full implementation
  (addresses [#602](https://github.com/sky-map-team/stardroid/issues/602),
  [#535](https://github.com/sky-map-team/stardroid/issues/535))
- CI configuration overhauled: Gradle dependency caching added, emulator tests run on a supported
  API level, and flaky retry logic improved
- Migrated design documents from `designdocs/` to `stardroid-v1/docs/design/`
- Enhanced stardroid-v1/tools/README.md with module overview
- Modernized PR template with type-of-change checklist
- Updated CLAUDE.md reference to `stardroid-v1/docs/design/sensors.md`

### Removed
- Old single-file `.github/ISSUE_TEMPLATE.md` (replaced by YAML forms)

### Fixed
- `NullPointerException` crash in `VertexBuffer.addPoint`
- `IllegalStateException` when a dialog was shown after the activity had already saved its state
- `ConcurrentModificationException` in `PolyLineObjectManager` during concurrent rendering updates
- Moon angle calculation now correctly accounts for the Earth's axial tilt, so the lit side of the
  Moon is shown at the right angle
  (fixes [#569](https://github.com/sky-map-team/stardroid/issues/569))
- Several Messier catalog entries were misclassified, causing objects such as open clusters to
  render as featureless points; catalog data and fallback type logic corrected
- Navigation buttons overlapping layer controls on Android 15+ devices using three-button
  navigation, caused by the new mandatory edge-to-edge rendering
  (fixes [#595](https://github.com/sky-map-team/stardroid/issues/595))

## [1.11.0] Venus - 2026-02-04

<img src="stardroid-v1/assets/splashscreens/1_11_0_venus_icon.png" width="80" alt="Venus" />

### Changed
- Info cards now enabled by default for all users
- Info card preference key renamed to fix issue with alpha testers
- Updated dialog framework for improved stability
- Archived store listing experiments

### Fixed
- Crash caused by missing custom base class in activities
- Broken HTML in store listing text
- Flaky connected tests by upgrading dialog framework
- Import cleanup across multiple files
- Test stability improvements

## [1.10.11] Venus - 2026-02-03

<img src="stardroid-v1/assets/splashscreens/1_10_11_venus_icon.png" width="80" alt="Venus" />

### Added
- Educational info cards — tap objects in manual mode for fun facts and scientific data
- Educational card translations: Swedish, Danish, Catalan, Hungarian, Indonesian, Hindi, Thai
- Portuguese translations for additional stars, constellations, and Messier objects
- Polish translation update (@Aga-C)
- Russian translations restored (previously overwritten by Ukrainian)
- French translation via Play Store experiments
- Automatic store description translations for missing languages
- Restored Google Analytics with usage tracking for info cards
- Sensor dataflow design documentation

### Changed
- Location permissions dialog now shows a clear prompt instead of the old toast
- Help page restyled with night mode support
- Non-English locales updated to new help format
- Store description simplified and reformatted
- ObjectInfo made Parcelable to survive configuration changes
- Fastlane configuration for Play Store deployment
- Acknowledgments updated to include open source contributors

### Removed
- Unused `LocationPermissionRationaleFragment` and related strings
- Google copyright notices from newly created files

### Fixed
- Upside-down labels caused by sign error in sensor fallback path
- Greek translation corrections (@VasilisKos)
- HTML issues in translated store descriptions
- Layout issues making it hard to close the search box
- Flaky `SplashScreenActivityTest`

## [1.10.10] Mercury - 2026-01-20

### Added
- New Slovak translation — strings, arrays, help, celestial objects (@MilanSL)
- Updated Portuguese translations (@hugomg)
- Messier object icon rendering with user preference toggle
- Font size preference now takes effect immediately without restart
- Strings for showing Messier images
- CLAUDE.md documentation
- Russian translations restored (overwritten by Ukrainian in earlier commit)

### Changed
- Culled unused languages
- Korean language support removed due to KISA regulatory burden
- Target SDK updated to comply with latest Play Store policy
- Edge-to-edge UI fixes for Android 15 enforcement
- Settings activity flattened to work with new insets handling
- Landing page URL updated to custom domain

### Fixed
- Greek translation corrections (@VasilisKos)
- Permission requests now match the manifest (location dialog silently failed)

## [1.10.9] - 2025-01-27

### Added
- Variable font size support with multiple size options
- Font size preview in preference dialog
- Greek translation updates (@VasilisKos)
- Norwegian translation updates
- Troubleshooting documentation

### Changed
- Improved night mode with options: classic dimming, very dim, or system default
- Location work moved to background thread (most common ANR cause)
- Upgraded just about everything — Gradle files rewritten, dependencies updated
- CI configuration updates for Java 17

### Fixed
- Long label rendering issues
- Location bug causing diagnostics activity crash (NPE)
- Broken badges in README
- Links in help text updated from HTTP to HTTPS

## [1.10.4] - 2024-11-30

### Added
- Telescope/pointer mode — view sky as sighted along phone's edge
- Updated calibration dialog with new video and translatable text
- Norwegian translation updates
- Updated Polish translation (@Aga-C)
- Updated Japanese translation
- Spanish translation updates (@VegaDark)
- Updated Turkish translation
- North American eclipse event with NASA path image
- ISS tracking layer

### Changed
- Sensor code updated from deprecated `SensorListener` to `SensorEventListener`
- Major Kotlin conversion — application module, search, touch, utils packages
- Dependency updates and warning fixes
- Ephemeris code refactored
- Planet calculations and related math refactored
- Layer code simplified
- Sources code refactored
- Play Store mandatory compliance updates

### Fixed
- Search control bar moved out of time travel layout
- Sync issues and NPE crash on start

## [1.10.0] Comet Leonard - 2021-12-21

### Added
- Comet Leonard tracking with visibility dates and search support
- Farsi (Persian) translation
- Buy Me a Coffee button in README
- GitHub Actions CI workflow for unit tests
- Cirrus CI configuration
- Basic instrumentation tests
- F-Droid metadata

### Changed
- Major refactoring and partial conversion to Kotlin
- Removal of significant duplicated code
- Big package restructuring
- Updated Polish translation (@Aga-C)
- Spanish translation updates
- Greek translation updates
- Updated EULA and What's New text

## [1.9.7] - 2020-12-19

### Added
- Persian translations

### Changed
- Norwegian translation updates
- Upgraded Gradle plugin version

### Fixed
- Reverted broken `SensorEventListener` change that caused issues

## [1.9.6] - 2020-12-14

### Added
- Chinese translation (Traditional and Simplified) including Jupiter-Saturn conjunction
- Spanish translation updates
- Great Conjunction added to Time Travel
- Czech/Slovak translation updates
- Play Store listing descriptions

### Changed
- Revamped data file generation pipeline, breaking the circular dependency that made Sky Map hard to build
- Simplified build script
- Optimized resources and asset sizes
- Updated protocol buffer version library
- Upgraded plugins and Gradle wrapper
- Converted tests to Truth and Kotlin
- ISS tracking layer code

### Fixed
- Jupiter/Saturn ordering
- Crash from out-of-sync data files
- Crash from version number stored as long
- Connected test reliability on Travis
- Unescaped apostrophes in EULA

## [1.9.5] - 2020-09-23

### Added
- Welsh language support (thanks Cymrodor)
- Norwegian translation updates (credit: FTNo)
- Declination line labels
- Restored Firebase Analytics

### Changed
- Declination lines now 10 degrees apart instead of 9
- Shortened the End User License Agreement
- Made the calibration dialog less aggressive and self-closing
- Moved time travel dialog controls to the bottom to avoid clashing with the Android UI
- Migrated to AndroidX
- Upgraded to target SDK 30
- Upgraded Gradle configurations and dependencies
- Protobuf loaded from Maven instead of bundled JARs

### Removed
- Temporary data hack for Neowise
- Obsolete translations causing build warnings

## [1.9.4] Neowise - 2020-07-17

### Added
- Comet Neowise location tracking

[Unreleased]: https://github.com/sky-map-team/stardroid/compare/v1.11.0...HEAD
[1.11.0]: https://github.com/sky-map-team/stardroid/compare/v1.10.11...v1.11.0
[1.10.11]: https://github.com/sky-map-team/stardroid/compare/v1.10.10...v1.10.11
[1.10.10]: https://github.com/sky-map-team/stardroid/compare/1.10.9...v1.10.10
[1.10.9]: https://github.com/sky-map-team/stardroid/compare/1.10.4...1.10.9
[1.10.4]: https://github.com/sky-map-team/stardroid/compare/1.10.0-RC3...1.10.4
[1.10.0]: https://github.com/sky-map-team/stardroid/compare/1.9.7-RC1...1.10.0-RC3
[1.9.7]: https://github.com/sky-map-team/stardroid/compare/1.9.6-RC6...1.9.7-RC1
[1.9.6]: https://github.com/sky-map-team/stardroid/compare/1.9.5-RC3b...1.9.6-RC6
[1.9.5]: https://github.com/sky-map-team/stardroid/compare/1.9.4-neowisehack...1.9.5-RC3b
[1.9.4]: https://github.com/sky-map-team/stardroid/releases/tag/1.9.4-neowisehack
