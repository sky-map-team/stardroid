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
import com.google.android.stardroid.ui.resources.time_travel_10minute_speed
import com.google.android.stardroid.ui.resources.time_travel_10minute_speed_back
import com.google.android.stardroid.ui.resources.time_travel_day_speed
import com.google.android.stardroid.ui.resources.time_travel_day_speed_back
import com.google.android.stardroid.ui.resources.time_travel_hour_speed
import com.google.android.stardroid.ui.resources.time_travel_hour_speed_back
import com.google.android.stardroid.ui.resources.time_travel_minute_speed
import com.google.android.stardroid.ui.resources.time_travel_minute_speed_back
import com.google.android.stardroid.ui.resources.time_travel_pause
import com.google.android.stardroid.ui.resources.time_travel_play
import com.google.android.stardroid.ui.resources.time_travel_play_back
import com.google.android.stardroid.ui.resources.time_travel_second_speed
import com.google.android.stardroid.ui.resources.time_travel_second_speed_back
import com.google.android.stardroid.ui.resources.time_travel_stopped
import com.google.android.stardroid.ui.resources.time_travel_week_speed
import com.google.android.stardroid.ui.resources.time_travel_week_speed_back
import kotlin.test.Test
import kotlin.test.assertEquals

class RateLabelTest {
    @Test
    fun pausedPlayPointsInTheRememberedDirectionAndSweepingShowsPause() {
        assertEquals(
            Res.string.time_travel_play_back,
            playPauseGlyph(sweeping = false, playRate = -1.0),
        )
        assertEquals(Res.string.time_travel_play, playPauseGlyph(sweeping = false, playRate = 1.0))
        for (rate in listOf(-1.0, 1.0)) {
            assertEquals(
                Res.string.time_travel_pause,
                playPauseGlyph(sweeping = true, playRate = rate),
            )
        }
    }

    @Test
    fun everyLadderSpeedSetOnTheClockGetsItsOwnLabel() {
        val expected =
            listOf(
                -TimeTravelClock.SECONDS_PER_WEEK to Res.string.time_travel_week_speed_back,
                -TimeTravelClock.SECONDS_PER_DAY to Res.string.time_travel_day_speed_back,
                -TimeTravelClock.SECONDS_PER_HOUR to Res.string.time_travel_hour_speed_back,
                -TimeTravelClock.SECONDS_PER_10_MINUTES to
                    Res.string.time_travel_10minute_speed_back,
                -TimeTravelClock.SECONDS_PER_MINUTE to Res.string.time_travel_minute_speed_back,
                -1.0 to Res.string.time_travel_second_speed_back,
                0.0 to Res.string.time_travel_stopped,
                1.0 to Res.string.time_travel_second_speed,
                TimeTravelClock.SECONDS_PER_MINUTE to Res.string.time_travel_minute_speed,
                TimeTravelClock.SECONDS_PER_10_MINUTES to Res.string.time_travel_10minute_speed,
                TimeTravelClock.SECONDS_PER_HOUR to Res.string.time_travel_hour_speed,
                TimeTravelClock.SECONDS_PER_DAY to Res.string.time_travel_day_speed,
                TimeTravelClock.SECONDS_PER_WEEK to Res.string.time_travel_week_speed,
            )
        val clock = TimeTravelClock { 0L }
        for ((rate, label) in expected) {
            clock.setRate(rate)
            assertEquals(label, rateLabel(clock.rateSecondsPerSecond), "label for $rate s/s")
        }
    }
}
