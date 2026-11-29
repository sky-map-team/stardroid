/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.astronomy

import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** The sun half of the wide moon widget. Every field is null without a location. */
data class SunWidgetModel(
    /** Next sunrise after the model's time, or null in polar night/day (D51). */
    val riseTime: Instant?,
    /** Next sunset after the model's time, or null in polar night/day (D51). */
    val setTime: Instant?,
    /** Length of the current daylight span, or the next one if the Sun is down. */
    val dayLength: Duration?,
    /**
     * [dayLength] minus the previous day's; at night, tomorrow's minus today's. Positive while
     * days are getting longer; null when the previous span can't be found.
     */
    val dayLengthChange: Duration?,
    /** Whether the Sun is above the horizon now; tells polar day from polar night. */
    val sunUp: Boolean?,
)

fun sunWidgetModel(
    time: Instant,
    location: LatLong?,
    ephemeris: Ephemeris = KeplerianEphemeris,
): SunWidgetModel {
    if (location == null) return SunWidgetModel(null, null, null, null, null)

    fun next(
        after: Instant,
        indicator: RiseSetIndicator,
    ) = nextRiseSetTime(SolarSystemBody.SUN, after, location, indicator, ephemeris)

    val rise = next(time, RiseSetIndicator.RISE)
    val set = next(time, RiseSetIndicator.SET)
    // Sun up (the set comes first): the span began at the last sunrise. Near the end of polar
    // day that was over a day ago and the search finds a future one instead: no span then.
    val spanStart =
        if (rise != null && set != null && set < rise) {
            next(time - 1.days, RiseSetIndicator.RISE)?.takeIf { it <= time }
        } else {
            rise
        }
    val dayLength = spanStart?.let { daylight(it, ::next) }
    // Back off a little over a day so the solver lands on the previous sunrise, not this one.
    // Near the polar transitions sunrise can drift by more than that hour, and the search finds
    // this sunrise again; that's no answer, not a zero change.
    val previousStart =
        spanStart?.let { start ->
            next(
                start - 1.days - 1.hours,
                RiseSetIndicator.RISE,
            )?.takeIf { it < start - MIN_DAY_SEPARATION }
        }
    val previousLength = previousStart?.let { daylight(it, ::next) }
    val sunNow = ephemeris.topocentricPosition(SolarSystemBody.SUN, time, location)
    return SunWidgetModel(
        riseTime = rise,
        setTime = set,
        dayLength = dayLength,
        dayLengthChange = previousLength?.let { dayLength?.minus(it) },
        sunUp = altitudeDeg(sunNow, time, location) > horizonAltitudeDeg(SolarSystemBody.SUN),
    )
}

// Two sunrises closer than this are the same sunrise found twice.
private val MIN_DAY_SEPARATION = 12.hours

private fun daylight(
    sunrise: Instant,
    next: (Instant, RiseSetIndicator) -> Instant?,
): Duration? = next(sunrise, RiseSetIndicator.SET)?.let { it - sunrise }
