/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.time

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test
import kotlin.test.assertFailsWith

class TimeTravelClockTest {
    private var wallMillis = 1_000_000L
    private val clock = TimeTravelClock { wallMillis }

    @Test
    fun `setting the date freezes simulated time there`() {
        clock.setTimeTravelDate(5_000L)
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(5_000L)
        wallMillis += 10_000L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(5_000L)
        assertThat(clock.rateSecondsPerSecond).isEqualTo(0.0)
    }

    @Test
    fun `one accelerate plays forward at one second per second`() {
        clock.setTimeTravelDate(5_000L)
        clock.accelerate()
        assertThat(clock.rateSecondsPerSecond).isEqualTo(1.0)
        wallMillis += 1_000L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(6_000L)
    }

    @Test
    fun `one decelerate plays backward at one second per second`() {
        clock.setTimeTravelDate(5_000L)
        clock.decelerate()
        assertThat(clock.rateSecondsPerSecond).isEqualTo(-1.0)
        wallMillis += 1_000L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(4_000L)
    }

    @Test
    fun `the ladder clamps at a week per second in both directions`() {
        repeat(20) { clock.accelerate() }
        assertThat(clock.rateSecondsPerSecond).isEqualTo(TimeTravelClock.SECONDS_PER_WEEK)
        repeat(40) { clock.decelerate() }
        assertThat(clock.rateSecondsPerSecond).isEqualTo(-TimeTravelClock.SECONDS_PER_WEEK)
    }

    @Test
    fun `pause returns to frozen from anywhere on the ladder`() {
        repeat(3) { clock.accelerate() }
        clock.pause()
        assertThat(clock.rateSecondsPerSecond).isEqualTo(0.0)
    }

    @Test
    fun `setting a new date pauses playback`() {
        clock.accelerate()
        clock.setTimeTravelDate(5_000L)
        assertThat(clock.rateSecondsPerSecond).isEqualTo(0.0)
    }

    @Test
    fun `day-per-second rates step in whole days`() {
        val dayMillis = 24L * 3600L * 1000L
        clock.setTimeTravelDate(0L)
        while (clock.rateSecondsPerSecond < TimeTravelClock.SECONDS_PER_DAY) clock.accelerate()
        // Half a wall second is half a simulated day: not yet a whole day, so time holds.
        wallMillis += 500L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(0L)
        // The next half second completes the day, which lands in one whole-day jump.
        wallMillis += 500L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(dayMillis)
    }

    @Test
    fun `whole-day stepping keeps the fractional remainder so the rate holds`() {
        val dayMillis = 24L * 3600L * 1000L
        clock.setTimeTravelDate(0L)
        while (clock.rateSecondsPerSecond < TimeTravelClock.SECONDS_PER_DAY) clock.accelerate()
        // At a day/sec, one simulated day is exactly one wall second. Poll every 600 ms so each
        // day is crossed mid-poll with a 0.2-day remainder that must carry over, not be
        // discarded. After k polls the simulated time must be the whole-day floor of 0.6·k days.
        var lastSim = 0L
        for (k in 1..10) {
            wallMillis += 600L
            lastSim = clock.timeInMillisSinceEpoch()
            val expectedDays = 600L * k / 1000L
            assertThat(lastSim).isEqualTo(expectedDays * dayMillis)
        }
        // 6 wall seconds elapsed → 6 whole simulated days, with no accumulated drift.
        assertThat(lastSim).isEqualTo(6L * dayMillis)
    }

    @Test
    fun `the ladder is these thirteen speeds in order`() {
        repeat(20) { clock.decelerate() }
        for (rate in LADDER) {
            assertThat(clock.rateSecondsPerSecond).isEqualTo(rate)
            clock.accelerate()
        }
        assertThat(LADDER).hasSize(13)
    }

    @Test
    fun `each ladder speed sets exactly and plays at that rate`() {
        for (rate in LADDER.filter { kotlin.math.abs(it) < TimeTravelClock.SECONDS_PER_DAY }) {
            clock.setTimeTravelDate(0L)
            clock.setRate(rate)
            assertThat(clock.rateSecondsPerSecond).isEqualTo(rate)
            wallMillis += 1_000L
            assertThat(clock.timeInMillisSinceEpoch()).isEqualTo((rate * 1_000L).toLong())
        }
    }

    @Test
    fun `whole-day ladder speeds step in whole days and keep the remainder`() {
        for (rate in LADDER.filter { kotlin.math.abs(it) >= TimeTravelClock.SECONDS_PER_DAY }) {
            clock.setTimeTravelDate(0L)
            clock.setRate(rate)
            assertThat(clock.rateSecondsPerSecond).isEqualTo(rate)
            // 600 ms polls leave a fraction of a day to carry each time, as on a device.
            for (k in 1..20) {
                wallMillis += 600L
                val expectedDays = (rate * 0.6 * k / TimeTravelClock.SECONDS_PER_DAY).toLong()
                assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(expectedDays * DAY_MILLIS)
            }
        }
    }

    @Test
    fun `a set speed holds however long it plays`() {
        clock.setTimeTravelDate(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_HOUR)
        repeat(1_000) {
            wallMillis += 32L
            clock.timeInMillisSinceEpoch()
        }
        assertThat(clock.rateSecondsPerSecond).isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(32_000L * 3_600L)
    }

    @Test
    fun `stopped is a ladder speed too`() {
        clock.setTimeTravelDate(5_000L)
        clock.setRate(TimeTravelClock.SECONDS_PER_MINUTE)
        clock.setRate(0.0)
        wallMillis += 1_000L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(5_000L)
    }

    @Test
    fun `a rate off the ladder is refused`() {
        assertFailsWith<IllegalArgumentException> { clock.setRate(2.0) }
        assertThat(clock.rateSecondsPerSecond).isEqualTo(0.0)
    }

    @Test
    fun `a speed chosen after a long frozen spell starts from then`() {
        clock.setTimeTravelDate(0L)
        // Nothing reads the clock for an hour, so the anchor is an hour old.
        wallMillis += 3_600_000L
        clock.setRate(TimeTravelClock.SECONDS_PER_HOUR)
        wallMillis += 1_000L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(3_600_000L)
    }

    @Test
    fun `a new speed banks the time played at the old one`() {
        clock.setTimeTravelDate(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_MINUTE)
        wallMillis += 1_000L
        clock.setRate(TimeTravelClock.SECONDS_PER_HOUR)
        wallMillis += 1_000L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(60_000L + 3_600_000L)
    }

    @Test
    fun `picking the same whole-day speed again keeps its remainder`() {
        clock.setTimeTravelDate(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        wallMillis += 600L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        wallMillis += 400L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(DAY_MILLIS)
    }

    @Test
    fun `leaving a whole-day speed starts the next from the time shown`() {
        clock.setTimeTravelDate(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        wallMillis += 600L
        clock.setRate(TimeTravelClock.SECONDS_PER_HOUR)
        wallMillis += 1_000L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(3_600_000L)
    }

    private companion object {
        const val DAY_MILLIS = 24L * 3600L * 1000L

        val LADDER =
            listOf(
                TimeTravelClock.SECONDS_PER_MINUTE,
                TimeTravelClock.SECONDS_PER_10_MINUTES,
                TimeTravelClock.SECONDS_PER_HOUR,
                TimeTravelClock.SECONDS_PER_DAY,
                TimeTravelClock.SECONDS_PER_WEEK,
            ).let { named -> named.map { -it }.reversed() + listOf(-1.0, 0.0, 1.0) + named }
    }
}
