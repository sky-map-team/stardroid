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
import kotlin.math.floor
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
    fun `day-per-second rates show the nearest whole day`() {
        clock.setTimeTravelDate(0L)
        while (clock.rateSecondsPerSecond < TimeTravelClock.SECONDS_PER_DAY) clock.accelerate()
        // 0.4 of a wall second is 0.4 of a simulated day: nearer today than tomorrow.
        wallMillis += 400L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(0L)
        // Past the half day, tomorrow is nearer.
        wallMillis += 200L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(DAY_MILLIS)
    }

    @Test
    fun `whole-day playback keeps the exact time running between the days shown`() {
        clock.setTimeTravelDate(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        wallMillis += 300L
        val reading = clock.read()
        assertThat(reading.shownMillis).isEqualTo(0L)
        assertThat(reading.exactMillis).isEqualTo(3 * DAY_MILLIS / 10)
    }

    @Test
    fun `whole-day playback keeps the time of day it started at`() {
        val fivePm = 17L * 3600L * 1000L
        clock.setTimeTravelDate(fivePm)
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        wallMillis += 2_300L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(fivePm + 2 * DAY_MILLIS)
    }

    @Test
    fun `whole-day playback keeps its rate however it is polled`() {
        clock.setTimeTravelDate(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        // At a day/sec, one simulated day is exactly one wall second. Poll every 600 ms, so the
        // days are crossed mid-poll; after k polls the time shown is the nearest day to 0.6·k.
        for (k in 1..10) {
            wallMillis += 600L
            val reading = clock.read()
            assertThat(reading.exactMillis).isEqualTo(6 * k * DAY_MILLIS / 10)
            assertThat(reading.shownMillis).isEqualTo(floor(0.6 * k + 0.5).toLong() * DAY_MILLIS)
        }
    }

    @Test
    fun `backward whole-day playback shows the nearest whole day too`() {
        clock.setTimeTravelDate(10 * DAY_MILLIS)
        clock.setRate(-TimeTravelClock.SECONDS_PER_DAY)
        wallMillis += 400L
        assertThat(clock.read()).isEqualTo(ClockReading(10 * DAY_MILLIS, 96 * DAY_MILLIS / 10))
        wallMillis += 200L
        assertThat(clock.read()).isEqualTo(ClockReading(9 * DAY_MILLIS, 94 * DAY_MILLIS / 10))
    }

    @Test
    fun `pausing whole-day playback stays on the day shown`() {
        clock.setTimeTravelDate(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        wallMillis += 1_400L
        clock.pause()
        wallMillis += 5_000L
        val reading = clock.read()
        assertThat(reading.shownMillis).isEqualTo(DAY_MILLIS)
        assertThat(reading.exactMillis).isEqualTo(DAY_MILLIS)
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
    fun `whole-day ladder speeds show the nearest whole day at their rate`() {
        for (rate in LADDER.filter { kotlin.math.abs(it) >= TimeTravelClock.SECONDS_PER_DAY }) {
            clock.setTimeTravelDate(0L)
            clock.setRate(rate)
            assertThat(clock.rateSecondsPerSecond).isEqualTo(rate)
            // 600 ms polls land between whole days, as on a device.
            for (k in 1..20) {
                wallMillis += 600L
                val days = rate * 0.6 * k / TimeTravelClock.SECONDS_PER_DAY
                assertThat(clock.timeInMillisSinceEpoch())
                    .isEqualTo(floor(days + 0.5).toLong() * DAY_MILLIS)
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
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        wallMillis += 600L
        // Snapping to the day shown at the re-pick would have made this 1.6 days.
        assertThat(clock.read().exactMillis).isEqualTo(12 * DAY_MILLIS / 10)
    }

    @Test
    fun `leaving a whole-day speed starts the next from the time shown`() {
        clock.setTimeTravelDate(0L)
        clock.setRate(TimeTravelClock.SECONDS_PER_DAY)
        // 0.6 of a day shows as tomorrow, and the next speed starts there.
        wallMillis += 600L
        clock.setRate(TimeTravelClock.SECONDS_PER_HOUR)
        wallMillis += 1_000L
        assertThat(clock.timeInMillisSinceEpoch()).isEqualTo(DAY_MILLIS + 3_600_000L)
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
