/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.testing.assertThat
import kotlin.math.sqrt
import kotlin.test.Test

class ZoomRevealTest {
    @Test
    fun nothingAtOrAboveThirtyDegrees() {
        assertThat(ZoomReveal.bonus(30.0)).isEqualTo(0.0)
        assertThat(ZoomReveal.bonus(45.0)).isEqualTo(0.0)
        assertThat(ZoomReveal.bonus(120.0)).isEqualTo(0.0)
    }

    @Test
    fun theFullBonusAtThreeDegreesAndNarrower() {
        assertThat(ZoomReveal.bonus(3.0)).isWithin(1e-12).of(1.5)
        assertThat(ZoomReveal.bonus(0.03)).isWithin(1e-12).of(1.5)
    }

    @Test
    fun rampsSmoothlyAndMonotonicallyBetween() {
        // Halfway in log fov (about 9.5 deg) is halfway up the eased curve.
        assertThat(ZoomReveal.bonus(sqrt(30.0 * 3.0))).isWithin(1e-9).of(0.75)
        var previous = 0.0
        var fov = 30.0
        while (fov >= 3.0) {
            val b = ZoomReveal.bonus(fov)
            assertThat(b).isAtLeast(previous)
            assertThat(b - previous).isAtMost(0.1)
            previous = b
            fov -= 0.25
        }
    }

    @Test
    fun theLimitRisesOnlyWithBothALimitAndTheSwitch() {
        assertThat(ZoomReveal.limit(4.0, true, 3.0)!!).isWithin(1e-12).of(5.5)
        assertThat(ZoomReveal.limit(4.0, true, 45.0)!!).isWithin(1e-12).of(4.0)
        assertThat(ZoomReveal.limit(4.0, false, 3.0)).isEqualTo(4.0)
        assertThat(ZoomReveal.limit(null, true, 3.0)).isNull()
    }

    @Test
    fun composesWithTheHorizonPenaltyAdditively() {
        val zenith = Vector3.UNIT_Z
        val horizon = Vector3.UNIT_X
        val zoomed = ZoomReveal.limit(4.0, true, 3.0)
        assertThat(HorizonDimming.limit(zoomed, horizon, zenith)!!).isWithin(1e-9).of(4.0)
        assertThat(HorizonDimming.limit(zoomed, zenith, zenith)!!).isWithin(1e-9).of(5.5)
    }

    @Test
    fun renderStateRaisesItsLimitOnlyWhenTheSwitchIsOn() {
        val on = RenderState(magnitudeLimit = 4.0, zoomReveals = true)
        assertThat(on.revealedLimit(3.0)).isEqualTo(5.5)
        assertThat(on.revealedLimit(45.0)).isEqualTo(4.0)
        assertThat(RenderState(magnitudeLimit = 4.0).revealedLimit(3.0)).isEqualTo(4.0)
        assertThat(RenderState(zoomReveals = true).revealedLimit(3.0)).isNull()
    }
}
