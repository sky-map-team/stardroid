/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class ScrubberWindowTest {
    private fun window(
        span: ScrubberSpan,
        centre: Instant = CENTRE,
        location: LatLong = LONDON,
    ) = ScrubberWindow.windowFor(centre, span, location)

    @Test
    fun `fixed spans are centred on the time`() {
        assertThat(window(ScrubberSpan.THREE_HOURS))
            .isEqualTo(TimeSpan(CENTRE - 3.hours, CENTRE + 3.hours))
        assertThat(window(ScrubberSpan.ONE_DAY))
            .isEqualTo(TimeSpan(CENTRE - 1.days, CENTRE + 1.days))
        assertThat(window(ScrubberSpan.ONE_MONTH))
            .isEqualTo(TimeSpan(CENTRE - 30.days, CENTRE + 30.days))
        assertThat(window(ScrubberSpan.ONE_YEAR))
            .isEqualTo(TimeSpan(CENTRE - 365.days, CENTRE + 365.days))
    }

    @Test
    fun `tonight is sunset to sunrise of the night after an afternoon time`() {
        val w = window(ScrubberSpan.TONIGHT)
        assertThat(w.start).isAtLeast(CENTRE + 4.hours)
        assertThat(w.start).isAtMost(CENTRE + 7.hours)
        assertThat(w.end - w.start).isAtLeast(12.hours)
        assertThat(w.end - w.start).isAtMost(15.hours)
    }

    @Test
    fun `tonight contains a time in the small hours`() {
        val small = CENTRE + 15.hours
        val w = window(ScrubberSpan.TONIGHT, small)
        assertThat(small in w).isTrue()
        assertThat(w.start).isAtMost(small - 8.hours)
    }

    @Test
    fun `tonight is a day centred on the time in the midnight sun`() {
        val w = window(ScrubberSpan.TONIGHT, MIDSUMMER, TROMSO)
        assertThat(w).isEqualTo(TimeSpan(MIDSUMMER - 12.hours, MIDSUMMER + 12.hours))
    }

    @Test
    fun `tonight spans a day in the polar night`() {
        val w = window(ScrubberSpan.TONIGHT, MIDWINTER, TROMSO)
        assertThat(MIDWINTER in w).isTrue()
        assertThat(w.end - w.start).isAtLeast(23.hours)
        assertThat(w.end - w.start).isAtMost(25.hours)
    }

    @Test
    fun `adjacent nights step a day each way`() {
        val w = window(ScrubberSpan.TONIGHT)
        val next = ScrubberWindow.adjacentNight(w, true, LONDON)
        val prev = ScrubberWindow.adjacentNight(w, false, LONDON)
        assertThat(next.start - w.start).isAtLeast(24.hours - 10.minutes)
        assertThat(next.start - w.start).isAtMost(24.hours + 10.minutes)
        assertThat(w.start - prev.start).isAtLeast(24.hours - 10.minutes)
        assertThat(w.start - prev.start).isAtMost(24.hours + 10.minutes)
    }

    @Test
    fun `the midnight sun steps a full day each way`() {
        val w = window(ScrubberSpan.TONIGHT, MIDSUMMER, TROMSO)
        assertThat(ScrubberWindow.adjacentNight(w, true, TROMSO))
            .isEqualTo(TimeSpan(w.end, w.end + 24.hours))
        assertThat(ScrubberWindow.adjacentNight(w, false, TROMSO))
            .isEqualTo(TimeSpan(w.start - 24.hours, w.start))
    }

    @Test
    fun `the polar night steps to the neighbouring window`() {
        val w = window(ScrubberSpan.TONIGHT, MIDWINTER, TROMSO)
        val next = ScrubberWindow.adjacentNight(w, true, TROMSO)
        val prev = ScrubberWindow.adjacentNight(w, false, TROMSO)
        assertThat((next.start - w.end).absoluteValue).isAtMost(1.minutes)
        assertThat((w.start - prev.end).absoluteValue).isAtMost(1.minutes)
    }

    // 2026-11-27 is the last sunset before the polar night; 2027-01-15 is the first sunrise after.
    @Test
    fun `stepping through Tromso lands on the adjacent night at the polar-night edges`() {
        for (day in listOf(
            "2026-11-22",
            "2026-11-27",
            "2027-01-12",
        )) assertSteps(day, forward = true)
        for (day in listOf("2026-11-30", "2027-01-24")) assertSteps(day, forward = false)
    }

    @Test
    fun `stepping through the midnight sun leaves no gap or overlap`() {
        assertSteps("2026-06-10", forward = true)
        assertSteps("2026-06-10", forward = false)
    }

    // Each step lands next to the window it left, with no night between: the gap is at most a
    // day, and a polar or midnight-sun window starts as the last one ends.
    private fun assertSteps(
        day: String,
        forward: Boolean,
    ) {
        var w = window(ScrubberSpan.TONIGHT, Instant.parse("${day}T12:00:00Z"), TROMSO)
        repeat(10) {
            val next = ScrubberWindow.adjacentNight(w, forward, TROMSO)
            assertThat(next.end).isGreaterThan(next.start)
            if (forward) {
                assertThat(next.start).isAtLeast(w.end)
                assertThat(next.end).isGreaterThan(w.end)
                assertThat(next.start - w.end).isAtMost(24.hours)
            } else {
                assertThat(next.start).isLessThan(w.start)
                assertThat(next.end).isLessThan(w.end)
                assertThat(w.start - next.end).isAtMost(24.hours)
                assertThat(next.end).isAtMost(w.start)
            }
            w = next
        }
    }

    @Test
    fun `tonight just after sunrise is the coming night - not the one that ended`() {
        val ended = window(ScrubberSpan.TONIGHT)
        for (minutes in listOf(0, 1, 2, 4)) {
            val w = window(ScrubberSpan.TONIGHT, ended.end + minutes.minutes)
            assertThat(w.start).isAtLeast(ended.end)
        }
    }

    @Test
    fun `NaN clamps to the start`() {
        assertThat(ScrubberWindow.clamp(Double.NaN)).isEqualTo(0.0)
    }

    @Test
    fun `fraction maps linearly to time and back`() {
        val w = window(ScrubberSpan.ONE_DAY)
        assertThat(ScrubberWindow.timeAt(w, 0.0)).isEqualTo(w.start)
        assertThat(ScrubberWindow.timeAt(w, 0.5)).isEqualTo(CENTRE)
        assertThat(ScrubberWindow.timeAt(w, 1.0)).isEqualTo(w.end)
        assertThat(ScrubberWindow.fractionOf(w, CENTRE + 12.hours)).isEqualTo(0.75)
    }

    @Test
    fun `time at a fraction clamps to the window`() {
        val w = window(ScrubberSpan.ONE_DAY)
        assertThat(ScrubberWindow.timeAt(w, -0.4)).isEqualTo(w.start)
        assertThat(ScrubberWindow.timeAt(w, 1.7)).isEqualTo(w.end)
        assertThat(ScrubberWindow.clamp(-1.0)).isEqualTo(0.0)
        assertThat(ScrubberWindow.clamp(2.0)).isEqualTo(1.0)
    }

    @Test
    fun `recentre applies strictly outside the middle 80 percent`() {
        assertThat(ScrubberWindow.shouldRecentre(0.0)).isTrue()
        assertThat(ScrubberWindow.shouldRecentre(0.0999)).isTrue()
        assertThat(ScrubberWindow.shouldRecentre(0.1)).isFalse()
        assertThat(ScrubberWindow.shouldRecentre(0.5)).isFalse()
        assertThat(ScrubberWindow.shouldRecentre(0.9)).isFalse()
        assertThat(ScrubberWindow.shouldRecentre(0.9001)).isTrue()
        assertThat(ScrubberWindow.shouldRecentre(1.0)).isTrue()
        assertThat(ScrubberWindow.shouldRecentre(1.4)).isTrue()
        assertThat(ScrubberWindow.shouldRecentre(Double.NaN)).isFalse()
    }

    @Test
    fun `now mark shows only while the present is inside the window`() {
        val w = window(ScrubberSpan.ONE_DAY)
        assertThat(ScrubberWindow.nowMark(w, CENTRE)).isEqualTo(0.5)
        assertThat(ScrubberWindow.nowMark(w, w.start)).isEqualTo(0.0)
        assertThat(ScrubberWindow.nowMark(w, w.end)).isEqualTo(1.0)
        assertThat(ScrubberWindow.nowMark(w, w.end + 1.hours)).isNull()
        assertThat(ScrubberWindow.nowMark(w, w.start - 1.hours)).isNull()
    }

    private companion object {
        // 2026-02-15T12:00:00Z (London afternoon, winter).
        val CENTRE = Instant.fromEpochMilliseconds(1_771_156_800_000L)
        val MIDSUMMER = Instant.fromEpochMilliseconds(1_781_956_800_000L)

        // 2026-12-21T12:00:00Z.
        val MIDWINTER = Instant.fromEpochMilliseconds(1_797_854_400_000L)
        val LONDON = LatLong(51.51, -0.13)
        val TROMSO = LatLong(69.65, 18.96)
    }
}
