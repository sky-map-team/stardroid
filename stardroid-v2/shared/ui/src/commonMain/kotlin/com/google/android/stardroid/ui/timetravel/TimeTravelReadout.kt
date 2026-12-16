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

/** One step of the readout's slide, brisk enough that rates a slide can keep up with look smooth. */
internal const val DATE_TICK_MS = 120

/**
 * Whether the date readout may slide on a change. The readout shows minutes, so at a fast rate
 * it changes faster than a slide lasts and overlapping slides leave two dates on screen; it then
 * swaps instantly. At a day/sec and beyond the clock steps in whole days, so the readout changes
 * once a day of simulated time: every second at a day/sec, every ~143 ms at a week/sec. A frozen
 * clock changes only on a jump.
 */
internal fun readoutAnimates(rateSecondsPerSecond: Double): Boolean {
    val rate = abs(rateSecondsPerSecond)
    if (rate == 0.0) return true
    val stepSeconds =
        if (rate >= TimeTravelClock.SECONDS_PER_DAY) {
            TimeTravelClock.SECONDS_PER_DAY
        } else {
            READOUT_RESOLUTION_SECONDS
        }
    return stepSeconds / rate * 1000 >= MIN_SLIDE_GAP_MS
}

// The readout's finest unit: change it with the date formatter if that ever shows seconds.
private const val READOUT_RESOLUTION_SECONDS = 60.0

/** Twice a slide's length, so one has finished before the next starts. */
private const val MIN_SLIDE_GAP_MS = 2.0 * DATE_TICK_MS
