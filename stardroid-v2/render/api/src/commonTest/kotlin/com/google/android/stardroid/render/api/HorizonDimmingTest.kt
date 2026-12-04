/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.testing.assertThat
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

class HorizonDimmingTest {
    private val zenith = Vector3(0.0, 0.0, 1.0)

    private fun at(altitudeDeg: Double): Vector3 {
        val alt = altitudeDeg * DEGREES_TO_RADIANS
        return Vector3(cos(alt), 0.0, sin(alt))
    }

    @Test
    fun theHorizonCostsAboutOneAndAHalfMagnitudesAndTheUpperSkyNothing() {
        assertThat(HorizonDimming.penalty(0.0)).isWithin(1e-12).of(1.5)
        assertThat(HorizonDimming.penalty(15.0)).isWithin(1e-12).of(0.0)
        assertThat(HorizonDimming.penalty(45.0)).isWithin(1e-12).of(0.0)
        assertThat(HorizonDimming.penalty(90.0)).isWithin(1e-12).of(0.0)
    }

    @Test
    fun thePenaltyGrowsTowardTheHorizonAndHoldsBelowIt() {
        assertThat(HorizonDimming.penalty(7.5)).isWithin(1e-12).of(1.5 * 0.25)
        var previous = 0.0
        for (alt in 15 downTo 0) {
            val p = HorizonDimming.penalty(alt.toDouble())
            assertThat(p).isAtLeast(previous)
            previous = p
        }
        assertThat(HorizonDimming.penalty(-10.0)).isWithin(1e-12).of(1.5)
    }

    @Test
    fun theDirectionFormMatchesTheAltitudeForm() {
        for (alt in listOf(-5.0, 0.0, 3.0, 10.0, 14.9, 30.0)) {
            assertThat(HorizonDimming.penalty(at(alt), zenith))
                .isWithin(1e-9)
                .of(HorizonDimming.penalty(alt))
        }
        // Positions need not be unit vectors.
        assertThat(HorizonDimming.penalty(at(5.0) * 3.0, zenith))
            .isWithin(1e-9)
            .of(HorizonDimming.penalty(5.0))
    }

    @Test
    fun theLimitDropsOnlyWithBothALimitAndAZenith() {
        val low = at(0.0)
        assertThat(HorizonDimming.limit(4.5, low, zenith)!!).isWithin(1e-9).of(3.0)
        assertThat(HorizonDimming.limit(4.5, at(60.0), zenith)!!).isWithin(1e-9).of(4.5)
        assertThat(HorizonDimming.limit(4.5, low, null)).isEqualTo(4.5)
        assertThat(HorizonDimming.limit(null, low, zenith)).isNull()
    }

    @Test
    fun itIsInactiveWhileTheSliderShowsEverything() {
        assertThat(HorizonDimming.activeZenith(RenderState(horizonZenith = zenith))).isNull()
        assertThat(HorizonDimming.activeZenith(RenderState(magnitudeLimit = 4.0))).isNull()
        assertThat(
            HorizonDimming.activeZenith(RenderState(magnitudeLimit = 4.0, horizonZenith = zenith)),
        ).isEqualTo(zenith)
    }

    @Test
    fun theActiveZenithIsUnitLength() {
        val active =
            HorizonDimming.activeZenith(
                RenderState(magnitudeLimit = 4.0, horizonZenith = zenith * 2.0),
            )!!
        assertThat(active.length).isWithin(1e-12).of(1.0)
    }
}
