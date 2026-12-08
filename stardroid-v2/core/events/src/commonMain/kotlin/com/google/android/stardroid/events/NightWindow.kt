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
import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.NAUTICAL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.horizonAltitudeDeg
import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

enum class NightKind { NORMAL, NO_FULL_DARKNESS, MIDNIGHT_SUN, POLAR_NIGHT }

/** Tonight's night for the Tonight sheet (D151 §4.2). Not the widget's next-sunset reading. */
data class NightWindow(
    val kind: NightKind,
    /** Start and end of the span the timeline draws. */
    val start: Instant,
    val end: Instant,
    val sunset: Instant?,
    /** Sun 12° below the horizon (nautical), evening and morning. Null when it never gets there. */
    val darkStart: Instant?,
    val darkEnd: Instant?,
    /** Sun 18° below (astronomical). Null when it never gets there. */
    val astroStart: Instant?,
    val astroEnd: Instant?,
    val sunrise: Instant?,
)

private val SAMPLE_STEP = 5.minutes

// 30 h back rather than less: at 65°N in December a night lasts over 20 h, and opened near its
// end it must still be found whole.
private val LOOK_BACK = 30.hours
private val LOOK_AHEAD = 30.hours
private val REFINE_TO = 30.seconds

/**
 * The night that contains [now], or the coming one when [now] is in daylight, sampled every five
 * minutes and refined to the minute by bisection — sturdier at polar latitudes than the rise/set
 * solver.
 */
fun nightWindow(
    now: Instant,
    location: LatLong,
    ephemeris: Ephemeris = KeplerianEphemeris,
): NightWindow {
    val altitude = { t: Instant ->
        altitudeDeg(ephemeris.topocentricPosition(SolarSystemBody.SUN, t, location), t, location)
    }
    val first = now - LOOK_BACK
    val count = ((LOOK_BACK + LOOK_AHEAD) / SAMPLE_STEP).toInt() + 1
    val times = List(count) { first + SAMPLE_STEP * it }
    val samples = Samples(times, times.map(altitude), altitude)
    val nowIndex = (LOOK_BACK / SAMPLE_STEP).toInt()
    val horizon = horizonAltitudeDeg(SolarSystemBody.SUN)

    val nights = samples.runsBelow(horizon, 0, count - 1)
    val night =
        nights.firstOrNull { nowIndex in it } ?: nights.firstOrNull { it.first > nowIndex }
    // No sunset ahead within a day: not tonight's. A night reaching either end of the sampled span
    // has no sunset or sunrise to find: the Sun stays down.
    if (night == null || times[night.first] - now > 24.hours) return midnightSun(now)
    if (night.first == 0 || night.last == count - 1) return polarNight(samples, nowIndex)

    val sunset = samples.crossing(night.first - 1, night.first, horizon)
    val sunrise = samples.crossing(night.last, night.last + 1, horizon)
    val dark = samples.span(NAUTICAL_TWILIGHT_SUN_ALT_DEG, night.first, night.last, sunset, sunrise)
    val astro =
        samples.span(ASTRONOMICAL_TWILIGHT_SUN_ALT_DEG, night.first, night.last, sunset, sunrise)
    return NightWindow(
        kind = if (dark == null) NightKind.NO_FULL_DARKNESS else NightKind.NORMAL,
        start = sunset,
        end = sunrise,
        sunset = sunset,
        darkStart = dark?.first,
        darkEnd = dark?.second,
        astroStart = astro?.first,
        astroEnd = astro?.second,
        sunrise = sunrise,
    )
}

private fun midnightSun(now: Instant) =
    NightWindow(NightKind.MIDNIGHT_SUN, now, now + 24.hours, null, null, null, null, null, null)

/** From the local solar noon before now to the next one, the Sun never rising. */
private fun polarNight(
    samples: Samples,
    nowIndex: Int,
): NightWindow {
    val perDay = (24.hours / SAMPLE_STEP).toInt()
    val noonBefore = samples.highest(nowIndex - perDay, nowIndex)
    val noonAfter = samples.highest(nowIndex + 1, nowIndex + perDay)
    val start = samples.times[noonBefore]
    val end = samples.times[noonAfter]
    val dark = samples.span(NAUTICAL_TWILIGHT_SUN_ALT_DEG, noonBefore, noonAfter, start, end)
    val astro = samples.span(ASTRONOMICAL_TWILIGHT_SUN_ALT_DEG, noonBefore, noonAfter, start, end)
    return NightWindow(
        kind = NightKind.POLAR_NIGHT,
        start = start,
        end = end,
        sunset = null,
        darkStart = dark?.first,
        darkEnd = dark?.second,
        astroStart = astro?.first,
        astroEnd = astro?.second,
        sunrise = null,
    )
}

private class Samples(
    val times: List<Instant>,
    val altitudes: List<Double>,
    val altitude: (Instant) -> Double,
) {
    /** Runs of consecutive samples below [threshold], within [from]..[to]. */
    fun runsBelow(
        threshold: Double,
        from: Int,
        to: Int,
    ): List<IntRange> {
        val runs = mutableListOf<IntRange>()
        var runStart = -1
        for (i in from..to) {
            val below = altitudes[i] < threshold
            if (below && runStart < 0) runStart = i
            if (!below && runStart >= 0) {
                runs += runStart until i
                runStart = -1
            }
        }
        if (runStart >= 0) runs += runStart..to
        return runs
    }

    /**
     * When the Sun is below [threshold] within samples [from]..[to], as refined instants. An end
     * that reaches the range is clamped to [rangeStart]/[rangeEnd].
     */
    fun span(
        threshold: Double,
        from: Int,
        to: Int,
        rangeStart: Instant,
        rangeEnd: Instant,
    ): Pair<Instant, Instant>? {
        val runs = runsBelow(threshold, from, to)
        if (runs.isEmpty()) return null
        val first = runs.first().first
        val last = runs.last().last
        val start = if (first == from) rangeStart else crossing(first - 1, first, threshold)
        val end = if (last == to) rangeEnd else crossing(last, last + 1, threshold)
        return start to end
    }

    /** The instant between samples [a] and [b] (on opposite sides of [threshold]) it is crossed. */
    fun crossing(
        a: Int,
        b: Int,
        threshold: Double,
    ): Instant {
        var lo = times[a]
        var hi = times[b]
        val loBelow = altitudes[a] < threshold
        while (hi - lo > REFINE_TO) {
            val mid = lo + (hi - lo) / 2
            if ((altitude(mid) < threshold) == loBelow) lo = mid else hi = mid
        }
        val mid = lo + (hi - lo) / 2
        return Instant.fromEpochSeconds(mid.epochSeconds)
    }

    /** Index of the highest sample in [from]..[to], clamped to the sampled span. */
    fun highest(
        from: Int,
        to: Int,
    ): Int = (from.coerceAtLeast(0)..to.coerceAtMost(times.lastIndex)).maxBy { altitudes[it] }
}
