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
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_stopped
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class RateLabelTest {
    @Test
    fun everyLadderSpeedSetOnTheClockHasItsOwnLabel() {
        val clock = TimeTravelClock { 0L }
        val named =
            listOf(
                TimeTravelClock.SECONDS_PER_MINUTE,
                TimeTravelClock.SECONDS_PER_10_MINUTES,
                TimeTravelClock.SECONDS_PER_HOUR,
                TimeTravelClock.SECONDS_PER_DAY,
                TimeTravelClock.SECONDS_PER_WEEK,
            )
        val moving = named + named.map { -it } + listOf(1.0, -1.0)
        val labels =
            moving.map { rate ->
                clock.setRate(rate)
                rateLabel(clock.rateSecondsPerSecond).also {
                    assertNotEquals(Res.string.time_travel_stopped, it, "no label for $rate")
                }
            }
        assertEquals(moving.size, labels.toSet().size)

        clock.setRate(0.0)
        assertEquals(Res.string.time_travel_stopped, rateLabel(clock.rateSecondsPerSecond))
    }
}
