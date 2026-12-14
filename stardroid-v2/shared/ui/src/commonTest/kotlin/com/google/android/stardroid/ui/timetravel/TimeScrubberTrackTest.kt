/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import kotlin.test.Test
import kotlin.test.assertEquals

class TimeScrubberTrackTest {
    @Test
    fun mapsTheUsableWidthToZeroThroughOne() {
        assertEquals(0.0, trackFraction(10f, 120f, 10f))
        assertEquals(0.5, trackFraction(60f, 120f, 10f))
        assertEquals(1.0, trackFraction(110f, 120f, 10f))
    }

    @Test
    fun clampsPastEitherEnd() {
        assertEquals(0.0, trackFraction(-50f, 120f, 10f))
        assertEquals(0.0, trackFraction(3f, 120f, 10f))
        assertEquals(1.0, trackFraction(500f, 120f, 10f))
    }

    @Test
    fun aTrackNarrowerThanItsInsetsReadsAsZero() {
        assertEquals(0.0, trackFraction(5f, 20f, 10f))
        assertEquals(0.0, trackFraction(5f, 0f, 10f))
    }
}
