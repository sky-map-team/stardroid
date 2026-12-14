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
    fun `tonight is dusk to dawn of the night after an afternoon time`() {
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
        assertThat(small in w).isEqualTo(true)
        assertThat(w.start).isAtMost(small - 8.hours)
    }

    @Test
    fun `tonight is a day from now in the midnight sun`() {
        val w = window(ScrubberSpan.TONIGHT, MIDSUMMER, TROMSO)
        assertThat(w).isEqualTo(TimeSpan(MIDSUMMER, MIDSUMMER + 24.hours))
    }

    @Test
    fun `tonight spans a day in the polar night`() {
        val w = window(ScrubberSpan.TONIGHT, MIDWINTER, TROMSO)
        assertThat(MIDWINTER in w).isEqualTo(true)
        assertThat(w.end - w.start).isAtLeast(23.hours)
        assertThat(w.end - w.start).isAtMost(25.hours)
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
        assertThat(ScrubberWindow.shouldRecentre(0.0)).isEqualTo(true)
        assertThat(ScrubberWindow.shouldRecentre(0.0999)).isEqualTo(true)
        assertThat(ScrubberWindow.shouldRecentre(0.1)).isEqualTo(false)
        assertThat(ScrubberWindow.shouldRecentre(0.5)).isEqualTo(false)
        assertThat(ScrubberWindow.shouldRecentre(0.9)).isEqualTo(false)
        assertThat(ScrubberWindow.shouldRecentre(0.9001)).isEqualTo(true)
        assertThat(ScrubberWindow.shouldRecentre(1.0)).isEqualTo(true)
        assertThat(ScrubberWindow.shouldRecentre(1.4)).isEqualTo(true)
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
