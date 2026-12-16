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
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimeTravelReadoutTest {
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
    fun aDayPerSecondStepsOnceASecondSoItAnimates() {
        assertTrue(readoutAnimates(TimeTravelClock.SECONDS_PER_DAY))
        assertTrue(readoutAnimates(-TimeTravelClock.SECONDS_PER_DAY))
    }

    @Test
    fun aWeekPerSecondStepsEvery143MsSoItSwaps() {
        assertFalse(readoutAnimates(TimeTravelClock.SECONDS_PER_WEEK))
        assertFalse(readoutAnimates(-TimeTravelClock.SECONDS_PER_WEEK))
    }
}
