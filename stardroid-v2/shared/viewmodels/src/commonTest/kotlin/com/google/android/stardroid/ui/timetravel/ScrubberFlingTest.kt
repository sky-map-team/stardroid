/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.time.TimeTravelClock
import kotlin.test.Test

class ScrubberFlingTest {
    private val sixHours = 6 * TimeTravelClock.SECONDS_PER_HOUR
    private val twoDays = 2 * TimeTravelClock.SECONDS_PER_DAY
    private val twoYears = 730 * TimeTravelClock.SECONDS_PER_DAY

    @Test
    fun `a slow release is not a fling`() {
        assertThat(ScrubberFling.rateFor(0.4, twoDays)).isNull()
        assertThat(ScrubberFling.rateFor(-0.4, twoDays)).isNull()
        assertThat(ScrubberFling.rateFor(0.0, twoDays)).isNull()
    }

    @Test
    fun `the direction follows the fling`() {
        assertThat(ScrubberFling.rateFor(1.0, twoDays)).isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
        assertThat(ScrubberFling.rateFor(-1.0, twoDays))
            .isEqualTo(-TimeTravelClock.SECONDS_PER_HOUR)
    }

    @Test
    fun `a harder fling plays faster - never past the ladder`() {
        assertThat(ScrubberFling.rateFor(0.5, twoDays)).isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
        assertThat(ScrubberFling.rateFor(3.0, twoDays)).isEqualTo(TimeTravelClock.SECONDS_PER_DAY)
        assertThat(ScrubberFling.rateFor(50.0, twoYears))
            .isEqualTo(TimeTravelClock.SECONDS_PER_WEEK)
    }

    @Test
    fun `the same flick scales with the span`() {
        assertThat(ScrubberFling.rateFor(2.0, sixHours)).isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
        assertThat(ScrubberFling.rateFor(2.0, twoDays)).isEqualTo(TimeTravelClock.SECONDS_PER_DAY)
        assertThat(ScrubberFling.rateFor(2.0, twoYears)).isEqualTo(TimeTravelClock.SECONDS_PER_WEEK)
    }

    @Test
    fun `every fling rate is a ladder speed the clock accepts`() {
        val clock = TimeTravelClock { 0L }
        for (v in listOf(-20.0, -2.0, -0.6, 0.6, 2.0, 20.0)) {
            for (span in listOf(60.0, sixHours, twoDays, twoYears)) {
                ScrubberFling.rateFor(v, span)?.let { clock.setRate(it) }
            }
        }
    }
}
