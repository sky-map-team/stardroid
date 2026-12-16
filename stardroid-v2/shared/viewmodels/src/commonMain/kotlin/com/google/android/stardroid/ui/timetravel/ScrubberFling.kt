/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.time.TimeTravelClock
import kotlin.math.abs
import kotlin.math.sign

/**
 * Fling to play (time-travel.md, "Fling to play"): a release still moving starts the player at a
 * named speed, pinned like a menu pick. Velocity maps to window-crossings per second, so a flick
 * feels the same at every span.
 */
object ScrubberFling {
    /** Below this many track widths a second a release is a drop, not a fling. */
    const val MIN_WIDTHS_PER_SECOND = 0.5

    /** Sky rate per thumb velocity: a fling at v widths/s would cross the window in 1/(v·GAIN) s. */
    const val GAIN = 0.35

    private val FORWARD_SPEEDS =
        doubleArrayOf(
            1.0,
            TimeTravelClock.SECONDS_PER_MINUTE,
            TimeTravelClock.SECONDS_PER_10_MINUTES,
            TimeTravelClock.SECONDS_PER_HOUR,
            TimeTravelClock.SECONDS_PER_DAY,
            TimeTravelClock.SECONDS_PER_WEEK,
        )

    /**
     * The ladder speed for a release at [widthsPerSecond] (positive forward) over a window of
     * [windowSeconds], or null for no fling. Rounds down to the fastest named speed not faster than
     * the fling: the ladder's steps are up to 24x apart, and rounding up overshoots.
     */
    fun rateFor(
        widthsPerSecond: Double,
        windowSeconds: Double,
    ): Double? {
        if (abs(widthsPerSecond) < MIN_WIDTHS_PER_SECOND || windowSeconds <= 0.0) return null
        val wanted = abs(widthsPerSecond) * windowSeconds * GAIN
        val speed = FORWARD_SPEEDS.lastOrNull { it <= wanted } ?: FORWARD_SPEEDS.first()
        return speed * sign(widthsPerSecond)
    }
}
