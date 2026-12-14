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
import kotlin.time.Duration.Companion.nanoseconds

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

/** [span] cut into runs of one [SkyBrightness], boundaries within 30 s (see `runs`). */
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
    return localDays(span, zone).map { day ->
        val counts = day.samples.groupingBy { skyBrightnessAt(sun(it)) }.eachCount()
        DayBrightness(
            day.date,
            SkyBrightness.entries.associateWith { (counts[it] ?: 0).toDouble() / day.samples.size },
        )
    }
}

/**
 * When the object ([position]: its RA/Dec at a time) is above [horizonDeg] within [span]. A
 * circumpolar object gives one span equal to [span]; one that never rises gives none. Use 0 for
 * stars and `horizonAltitudeDeg` for the Sun and Moon. Sampling as in [skyBrightnessSpans].
 */
fun objectUpSpans(
    span: TimeSpan,
    location: LatLong,
    horizonDeg: Double,
    position: (Instant) -> RaDec,
): List<TimeSpan> = spansWhere(span) { altitudeDeg(position(it), it, location) > horizonDeg }

/**
 * For each local day [span] touches, the hours the object is above [horizonDeg] while the Sun is
 * below nautical twilight: what the ±1mo and ±1y strips show. Same 30-minute sampling as
 * [dailySkyBrightness], so hours are to the nearest half hour: a pass under 30 minutes can read
 * as zero. [position] is only called for dark samples, so it need not be cheap.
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
    return localDays(span, zone).map { day ->
        val up =
            day.samples.count {
                sun(it) < NAUTICAL_TWILIGHT_SUN_ALT_DEG &&
                    altitudeDeg(position(it), it, location) > horizonDeg
            }
        val dayHours = (day.end - day.start).inWholeSeconds / 3600.0
        DayDarkHoursUp(day.date, dayHours * up / day.samples.size)
    }
}

private fun sunAltitude(
    location: LatLong,
    ephemeris: Ephemeris,
): (Instant) -> Double =
    { t ->
        altitudeDeg(ephemeris.topocentricPosition(SolarSystemBody.SUN, t, location), t, location)
    }

private class LocalDay(
    val date: LocalDate,
    val start: Instant,
    val end: Instant,
    val samples: List<Instant>,
)

/** Each local day [span] touches, sampled at the middle of each [DAY_STEP] from local midnight. */
private fun localDays(
    span: TimeSpan,
    zone: TimeZone,
): List<LocalDay> {
    if (span.end <= span.start) return emptyList()
    val last = (span.end - 1.nanoseconds).toLocalDateTime(zone).date
    return generateSequence(span.start.toLocalDateTime(zone).date) {
        it.plus(1, DateTimeUnit.DAY).takeIf { next -> next <= last }
    }.map { date ->
        val start = date.atStartOfDayIn(zone)
        val end = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
        val samples =
            generateSequence(
                start + DAY_STEP / 2,
            ) { it + DAY_STEP }.takeWhile { it < end }
        LocalDay(date, start, end, samples.toList())
    }.toList()
}
