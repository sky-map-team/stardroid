/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.time.TimeTravelState
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SharedSkyTimeLabelTest {
    private val time = Instant.fromEpochMilliseconds(0)

    private fun label(state: TimeTravelState) =
        sharedSkyTimeLabel(state, time, "Sky shown for %1\$s") { "<$it>" }

    @Test
    fun noLabelInRealTime() {
        assertNull(label(TimeTravelState.REAL_TIME))
    }

    @Test
    fun namesTheSimulatedTimeWhileTravelling() {
        val expected = "Sky shown for <$time>"
        assertEquals(expected, label(TimeTravelState.TRAVELLING))
        assertEquals(expected, label(TimeTravelState.TRANSITIONING))
    }
}
