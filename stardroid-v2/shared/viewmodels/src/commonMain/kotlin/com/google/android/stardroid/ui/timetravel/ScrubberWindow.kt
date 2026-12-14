/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.nightWindow
import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** The scrubber's zoom. [halfWidth] is null for [TONIGHT], whose window is the night itself. */
enum class ScrubberSpan(val halfWidth: Duration?) {
    THREE_HOURS(3.hours),
    TONIGHT(null),
    ONE_DAY(1.days),
    ONE_MONTH(30.days),
    ONE_YEAR(365.days),
}

object ScrubberWindow {
    val DEFAULT_SPAN = ScrubberSpan.ONE_DAY

    /** A release in the outer tenth at either end moves the window to the new time. */
    const val RECENTRE_EDGE = 0.1

    /** The window for [span] around [centre]; Tonight is the night containing or after it. */
    fun windowFor(
        centre: Instant,
        span: ScrubberSpan,
        location: LatLong,
        ephemeris: Ephemeris = KeplerianEphemeris,
    ): TimeSpan {
        val half =
            span.halfWidth ?: return nightWindow(centre, location, ephemeris).let {
                TimeSpan(it.start, it.end)
            }
        return TimeSpan(centre - half, centre + half)
    }

    fun clamp(fraction: Double): Double = fraction.coerceIn(0.0, 1.0)

    /** The instant at [fraction] of the way across [window], clamped to its ends. */
    fun timeAt(
        window: TimeSpan,
        fraction: Double,
    ): Instant = window.start + (window.end - window.start) * clamp(fraction)

    /** Where [time] sits across [window]: outside [0, 1] when it is off either end. */
    fun fractionOf(
        window: TimeSpan,
        time: Instant,
    ): Double = (time - window.start) / (window.end - window.start)

    fun shouldRecentre(fraction: Double): Boolean =
        clamp(fraction).let { it < RECENTRE_EDGE || it > 1.0 - RECENTRE_EDGE }

    /** The present's place across [window], or null when it is not inside. */
    fun nowMark(
        window: TimeSpan,
        wallNow: Instant,
    ): Double? = if (wallNow in window) fractionOf(window, wallNow) else null
}
