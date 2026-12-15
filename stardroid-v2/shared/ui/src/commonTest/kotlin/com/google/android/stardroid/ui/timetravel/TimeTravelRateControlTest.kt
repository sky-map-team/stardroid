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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimeTravelRateControlTest {
    @Test
    fun menuHoldsAllThirteenSpeedsInOrder() {
        val week = TimeTravelClock.SECONDS_PER_WEEK
        assertEquals(13, SPEED_MENU_RATES.size)
        assertEquals(SPEED_MENU_RATES.sortedDescending(), SPEED_MENU_RATES)
        assertEquals(week, SPEED_MENU_RATES.first())
        assertEquals(-week, SPEED_MENU_RATES.last())
        assertEquals(0.0, SPEED_MENU_RATES[6])
    }

    @Test
    fun everyMenuSpeedIsOneTheClockAcceptsAndOnlyZeroReadsStopped() {
        val clock = TimeTravelClock { 0L }
        for (rate in SPEED_MENU_RATES) {
            clock.setRate(rate)
            assertEquals(rate, clock.rateSecondsPerSecond, "clock refused $rate")
            assertEquals(rate == 0.0, rateLabel(rate) == Res.string.time_travel_stopped)
        }
    }

    @Test
    fun readoutSlidesWhenFrozenOrSlow() {
        for (rate in listOf(0.0, 1.0, -1.0, TimeTravelClock.SECONDS_PER_MINUTE)) {
            assertTrue(readoutAnimates(rate), "rate $rate")
        }
    }

    @Test
    fun readoutSwapsAtOnceWhenTheMinuteChangesFasterThanASlide() {
        for (
        rate in
        listOf(
            TimeTravelClock.SECONDS_PER_10_MINUTES,
            -TimeTravelClock.SECONDS_PER_10_MINUTES,
            TimeTravelClock.SECONDS_PER_HOUR,
        )
        ) {
            assertFalse(readoutAnimates(rate), "rate $rate")
        }
    }

    @Test
    fun wholeDaySpeedsStepOncePerSecondSoTheyAnimate() {
        assertTrue(readoutAnimates(TimeTravelClock.SECONDS_PER_DAY))
        assertTrue(readoutAnimates(-TimeTravelClock.SECONDS_PER_WEEK))
    }
}
