/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import com.google.android.stardroid.settings.SkyPreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OrionStarDataTest {
    private fun starsAtOrBrighter(limit: Double) =
        ORION_STAR_DATA.indices
            .filter { it % 3 == 2 }
            .count { ORION_STAR_DATA[it] <= limit }

    @Test
    fun everyPresetShowsMoreStarsThanTheOneBefore() {
        val counts = SkyPreset.entries.map { starsAtOrBrighter(it.magnitude) }
        assertTrue(counts.zipWithNext().all { (a, b) -> b > a }, "counts were $counts")
    }

    @Test
    fun presetCountsAreThoseTheThumbnailsWereDesignedWith() {
        assertEquals(
            listOf(12, 27, 69, 126),
            SkyPreset.entries.map { starsAtOrBrighter(it.magnitude) },
        )
    }

    @Test
    fun starsAreBrightestFirstAndInsideTheBox() {
        assertEquals(0, ORION_STAR_DATA.size % 3)
        val magnitudes = ORION_STAR_DATA.indices.filter { it % 3 == 2 }.map { ORION_STAR_DATA[it] }
        assertEquals(magnitudes.sorted(), magnitudes)
        for (i in ORION_STAR_DATA.indices) {
            if (i % 3 != 2) assertTrue(ORION_STAR_DATA[i] in 0f..1f)
        }
    }
}
