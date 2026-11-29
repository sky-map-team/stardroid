# Solar Eclipses

**Status: IMPLEMENTED** (D150). Local circumstances, the tonight list and widget row, the Sun's
info-card row, and opt-in alerts on Android and iOS. Map rendering is unchanged: the true-scale
Sun and Moon discs (D86, D18 ordering) already draw an eclipse.

Follows [lunar-eclipse.md](lunar-eclipse.md) (D106) wherever the two can share a shape, and
differs where the geometry does: a lunar eclipse is the same for everyone who can see the Moon, a
solar eclipse is not.

## D150: per-observer circumstances, no Besselian elements

`core/astronomy/SolarEclipse.kt` finds the eclipse at one location by searching the topocentric
Sun–Moon separation from `MeeusEphemeris`: least separation for greatest eclipse, then C1–C4 where
it crosses the sum and difference of the two radii. That needs three things the Meeus ephemeris
didn't have, all added here:

- the observer on the ellipsoid (Meeus ch. 11) rather than a sphere, which moved a mid-latitude
  observer ~20 km and the path edge with it;
- the topocentric Moon distance, which differs from the geocentric one by up to 1.7%, enough to
  turn a total eclipse annular;
- solar parallax (~8.8″, a third of the edge margin below), applied to the topocentric Sun the
  same way as the Moon's. With it, Madrid (partial) and Reykjavik (total) in 2026 come out on the
  right side of the path, as they do in DE421.

Besselian elements would be more accurate but are a per-eclipse table to ship and update. The
search costs a few hundred ephemeris calls per eclipse and needs no data.

**Accuracy.** Against Skyfield and JPL DE421 for 2023–2028 eclipses, contacts are within about a
minute and magnitudes within 0.005. Most of the error is the Meeus "low accuracy" Sun (up to ~23″
off); the Moon contributes up to ~11″. Their relative error reached ~21″, about 40 km on the
ground, so an observer within 25″ of the C2/C3 boundary is flagged `nearPathEdge`. The app then
says "edge of totality" and describes the eclipse as a partial, rather than promise totality to
someone who may not get it and might take their glasses off. A VSOP87 Sun would roughly halve
the band.

Alert times use the device time zone, which matches the saved location except for a traveller
whose location is stale.

The eclipse shown is the part with the Sun up (`visibleBegin`..`visibleEnd`); its type, magnitude
and obscuration are for the deepest moment in that window, so a total eclipse that ends at
sunrise reads as the partial the observer actually sees.

## Visibility rule

Shown and alerted when the Sun is up for part of it and at least
`SOLAR_ECLIPSE_MIN_OBSCURATION` (10%) of the Sun's area is covered. Not limited to the path:
a deep partial is worth going outside for. Ranked above every other tonight highlight, a total
above a total lunar eclipse.

## Surfaces

- **Tonight list / widget / digest:** `SkyEvent.SolarEclipseUpcoming`, within the same 3-day
  horizon as lunar eclipses. Needs a location; `tonightSky` checks only the one new moon that
  can fall in the window, since it runs for every widget entry.
- **Sun info card:** the next eclipse seen from here, with the time it is deepest, totality or
  ring times (or % covered), and a safety line.
- **Alerts:** behind the existing eclipse opt-in, which now covers both kinds. Two per eclipse:
  19:00 local the evening before (time to find glasses) and 30 minutes before it is visible.
  Planned by `SolarEclipseAlertPlanner`, separate from the lunar planner, with a key per eclipse
  date and kind. Android records posted keys and arms one KEEP job per kind, so the repeat bug
  #1347 B2 describes for the lunar alert can't happen here; iOS plans ahead and drops alerts
  already due, as it does for lunar ones. Android posts on its own "Solar eclipses" channel.
