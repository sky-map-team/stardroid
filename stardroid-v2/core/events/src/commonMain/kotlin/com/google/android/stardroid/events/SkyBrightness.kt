/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.ASTRONOMICAL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.CIVIL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.NAUTICAL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.horizonAltitudeDeg
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** How bright the sky is, by the Sun's altitude. Ordered brightest to darkest. */
enum class SkyBrightness { DAY, CIVIL, NAUTICAL, ASTRONOMICAL, NIGHT }

/** A stretch of [level] sky; spans from [skyBrightnessSpans] tile the window they came from. */
data class SkyBrightnessSpan(
    val span: TimeSpan,
    val level: SkyBrightness,
)

/** One local [date]: the fraction of its time at each level, always summing to 1. */
data class DayBrightness(
    val date: LocalDate,
    val fractions: Map<SkyBrightness, Double>,
)

/** One local [date]: hours the object was up with the Sun below nautical twilight. */
data class DayDarkHoursUp(
    val date: LocalDate,
    val hours: Double,
)

private val SUN_HORIZON_DEG = horizonAltitudeDeg(SolarSystemBody.SUN)

// 30-minute samples: ~17k Sun evaluations for a year, the budget for the ±1y strip.
private val DAY_STEP = 30.minutes

/** The level at Sun altitude [sunAltitudeDeg]; the DAY edge is sunrise/sunset, not 0°. */
fun skyBrightnessAt(sunAltitudeDeg: Double): SkyBrightness =
    when {
        sunAltitudeDeg >= SUN_HORIZON_DEG -> SkyBrightness.DAY
        sunAltitudeDeg >= CIVIL_TWILIGHT_SUN_ALT_DEG -> SkyBrightness.CIVIL
        sunAltitudeDeg >= NAUTICAL_TWILIGHT_SUN_ALT_DEG -> SkyBrightness.NAUTICAL
        sunAltitudeDeg >= ASTRONOMICAL_TWILIGHT_SUN_ALT_DEG -> SkyBrightness.ASTRONOMICAL
        else -> SkyBrightness.NIGHT
    }

/**
 * [span] cut into runs of one [SkyBrightness], boundaries within 30 s. For short windows; a run
 * under five minutes can be missed (see `runs`).
 */
fun skyBrightnessSpans(
    span: TimeSpan,
    location: LatLong,
    ephemeris: Ephemeris = KeplerianEphemeris,
): List<SkyBrightnessSpan> {
    val sun = sunAltitude(location, ephemeris)
    return runs(span) { skyBrightnessAt(sun(it)) }.map { (s, level) -> SkyBrightnessSpan(s, level) }
}

/**
 * One entry per local day of [zone] that [span] touches, each over the whole day, from 30-minute
 * Sun samples. For long windows, where the 5-minute path is too dear.
 */
fun dailySkyBrightness(
    span: TimeSpan,
    location: LatLong,
    zone: TimeZone,
    ephemeris: Ephemeris = KeplerianEphemeris,
): List<DayBrightness> {
    val sun = sunAltitude(location, ephemeris)
    return localDays(span, zone).map { (date, samples) ->
        val counts = samples.groupingBy { skyBrightnessAt(sun(it)) }.eachCount()
        DayBrightness(
            date,
            SkyBrightness.entries.associateWith { (counts[it] ?: 0).toDouble() / samples.size },
        )
    }
}

/**
 * When the object is above [horizonDeg] within [span], sampled every 5 minutes with edges refined
 * to 30 s; a run under five minutes can be missed. [position]
 * gives its RA/Dec at a time. A circumpolar object gives one span equal to [span]; one that never
 * rises gives an empty list. Use 0 for stars and `horizonAltitudeDeg` for the Sun and Moon.
 */
fun objectUpSpans(
    span: TimeSpan,
    location: LatLong,
    horizonDeg: Double,
    position: (Instant) -> RaDec,
): List<TimeSpan> =
    runs(span) { altitudeDeg(position(it), it, location) >= horizonDeg }
        .filter { it.second }
        .map { it.first }

/**
 * For each local day [span] touches, the hours the object is above [horizonDeg] while the Sun is
 * below nautical twilight: what the ±1mo and ±1y strips show. Same 30-minute sampling as
 * [dailySkyBrightness], so hours are to the nearest half hour: a pass under 30 minutes can read
 * as zero. The object is only evaluated once the Sun is down.
 */
fun dailyDarkHoursUp(
    span: TimeSpan,
    location: LatLong,
    zone: TimeZone,
    horizonDeg: Double,
    ephemeris: Ephemeris = KeplerianEphemeris,
    position: (Instant) -> RaDec,
): List<DayDarkHoursUp> {
    val sun = sunAltitude(location, ephemeris)
    return localDays(span, zone).map { (date, samples) ->
        val up =
            samples.count {
                skyBrightnessAt(sun(it)) >= SkyBrightness.ASTRONOMICAL &&
                    altitudeDeg(position(it), it, location) >= horizonDeg
            }
        val dayHours = (dayEnd(date, zone) - date.atStartOfDayIn(zone)).inWholeSeconds / 3600.0
        DayDarkHoursUp(date, dayHours * up / samples.size)
    }
}

private fun sunAltitude(
    location: LatLong,
    ephemeris: Ephemeris,
): (Instant) -> Double =
    { t ->
        altitudeDeg(ephemeris.topocentricPosition(SolarSystemBody.SUN, t, location), t, location)
    }

private fun dayEnd(
    date: LocalDate,
    zone: TimeZone,
): Instant = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)

/** Each local day [span] touches with its sample instants, every [DAY_STEP] from local midnight. */
private fun localDays(
    span: TimeSpan,
    zone: TimeZone,
): List<Pair<LocalDate, List<Instant>>> {
    if (span.end <= span.start) return emptyList()
    val last = (span.end - 1.seconds).toLocalDateTime(zone).date
    return generateSequence(span.start.toLocalDateTime(zone).date) {
        it.plus(1, DateTimeUnit.DAY).takeIf { next -> next <= last }
    }.map { date ->
        val start = date.atStartOfDayIn(zone)
        val end = dayEnd(date, zone)
        date to generateSequence(start) { it + DAY_STEP }.takeWhile { it < end }.toList()
    }.filter { it.second.isNotEmpty() }.toList()
}
