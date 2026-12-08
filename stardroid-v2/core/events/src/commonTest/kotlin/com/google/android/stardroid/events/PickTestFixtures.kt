/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.meanSiderealTimeDeg
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate

/** 51°N on the Greenwich meridian: every fixture night is here. */
internal val GREENWICH = LatLong(51.0, 0.0)

/** A hand-built January night at [GREENWICH], so the rules are tested without the Sun's maths. */
internal val JAN_NIGHT_DATE = LocalDate(2027, 1, 10)
internal val JAN_NIGHT =
    NightWindow(
        kind = NightKind.NORMAL,
        start = Instant.parse("2027-01-10T16:10:00Z"),
        end = Instant.parse("2027-01-11T08:00:00Z"),
        sunset = Instant.parse("2027-01-10T16:10:00Z"),
        darkStart = Instant.parse("2027-01-10T17:30:00Z"),
        darkEnd = Instant.parse("2027-01-11T06:30:00Z"),
        astroStart = Instant.parse("2027-01-10T18:10:00Z"),
        astroEnd = Instant.parse("2027-01-11T05:50:00Z"),
        sunrise = Instant.parse("2027-01-11T08:00:00Z"),
    )

internal val JAN_DARK_MIDDLE = Instant.parse("2027-01-11T00:00:00Z")

/** The right ascension on the meridian at [GREENWICH] at [time]. */
internal fun raOnMeridianAt(time: Instant) = meanSiderealTimeDeg(time, GREENWICH.longitudeDeg)

/** A position at [GREENWICH] that culminates at [maxAltDeg] (south of the zenith) at [transit]. */
internal fun culminating(
    maxAltDeg: Double = 90.0,
    transit: Instant = JAN_DARK_MIDDLE,
) = RaDec(raOnMeridianAt(transit), maxAltDeg - (90.0 - GREENWICH.latitudeDeg))

internal fun candidate(
    id: String,
    kind: PickKind = PickKind.CLUSTER,
    position: RaDec = culminating(),
    equipment: Equipment = Equipment.BINOCULARS,
    interest: Double = 0.5,
    magnitude: Double? = 4.0,
    needsDarkSky: Boolean = false,
) = FeaturedCandidate(
    id = CelestialObjectId(id),
    name = id,
    position = position,
    kind = kind,
    magnitude = magnitude,
    equipment = equipment,
    interest = interest,
    needsDarkSky = needsDarkSky,
    imageRef = "",
    imageCredit = null,
    observingNote = null,
    description = null,
)

/** The real ephemeris with the Moon held still at [moon] and lit by [illumination]. */
internal class FixedMoon(
    private val moon: RaDec,
    private val illumination: Double,
) : Ephemeris by KeplerianEphemeris {
    override fun geocentricPosition(
        body: SolarSystemBody,
        time: Instant,
    ): RaDec =
        if (body == SolarSystemBody.MOON) {
            moon
        } else {
            KeplerianEphemeris.geocentricPosition(
                body,
                time,
            )
        }

    override fun topocentricPosition(
        body: SolarSystemBody,
        time: Instant,
        observer: LatLong,
    ): RaDec =
        if (body == SolarSystemBody.MOON) {
            moon
        } else {
            KeplerianEphemeris.topocentricPosition(body, time, observer)
        }

    override fun illuminatedFraction(
        body: SolarSystemBody,
        time: Instant,
    ): Double =
        if (body == SolarSystemBody.MOON) {
            illumination
        } else {
            KeplerianEphemeris.illuminatedFraction(body, time)
        }
}

/** A new Moon far below the horizon at 51°N all night. */
internal val NO_MOON = FixedMoon(RaDec(0.0, -85.0), 0.0)

/** A Moon that never sets at 51°N. */
internal fun moonUpAllNight(illumination: Double) = FixedMoon(RaDec(0.0, 85.0), illumination)

/** A Moon [offsetDeg] north of [position]. */
internal fun moonBeside(
    position: RaDec,
    offsetDeg: Double,
    illumination: Double,
) = FixedMoon(RaDec(position.raDeg, position.decDeg + offsetDeg), illumination)

internal fun evaluate(
    candidates: List<FeaturedCandidate>,
    ephemeris: Ephemeris = NO_MOON,
    faintestLimit: Double? = null,
    night: NightWindow = JAN_NIGHT,
    date: LocalDate = JAN_NIGHT_DATE,
    showers: List<MeteorShower> = emptyList(),
    location: LatLong = GREENWICH,
): List<PickOption> =
    PickEvaluator(location, candidates, faintestLimit, showers, ephemeris)
        .evaluate(date, night)
        .options

/** A dozen bright winter and all-year objects, enough to rotate through a fortnight. */
internal val PICK_TEST_POOL: List<FeaturedCandidate> =
    listOf(
        candidate("dso/m45", position = RaDec(56.75, 24.12), interest = 1.0),
        candidate("dso/m44", position = RaDec(130.1, 19.67), interest = 0.8),
        candidate("dso/m35", position = RaDec(92.25, 24.33), interest = 0.65),
        candidate("dso/double_cluster", position = RaDec(34.75, 57.13), interest = 0.9),
        candidate("dso/m42", PickKind.GALAXY_NEBULA, RaDec(83.82, -5.39), interest = 1.0),
        candidate("dso/m31", PickKind.GALAXY_NEBULA, RaDec(10.68, 41.27), interest = 0.95),
        candidate("star/capella", PickKind.STAR, RaDec(79.17, 46.0), magnitude = 0.08),
        candidate("star/betelgeuse", PickKind.STAR, RaDec(88.79, 7.41), magnitude = 0.5),
        candidate("star/polaris", PickKind.STAR, RaDec(37.95, 89.26), magnitude = 2.0),
        candidate(
            "constellation/orion",
            PickKind.CONSTELLATION,
            RaDec(83.0, 5.0),
            magnitude = null,
        ),
        candidate(
            "constellation/ursa_major",
            PickKind.CONSTELLATION,
            RaDec(165.0, 55.0),
            magnitude = null,
        ),
        candidate(
            "constellation/cassiopeia",
            PickKind.CONSTELLATION,
            RaDec(15.0, 60.0),
            magnitude = null,
        ),
    )
