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
import kotlin.test.Test

class ObjectFadeTest {
    private val up = Vector3.UNIT_Z

    @Test
    fun anObjectWithinTheLimitOrWithoutOneIsOpaque() {
        assertThat(ObjectFade.alpha(5.0, up, 6.0, null)).isEqualTo(1f)
        assertThat(ObjectFade.alpha(5.0, up, null, null)).isEqualTo(1f)
        assertThat(ObjectFade.alpha(null, up, 2.0, null)).isEqualTo(1f)
    }

    @Test
    fun itFadesOverTheStarsSoftEdgeAndVanishesPastIt() {
        val limit = 4.0
        for (overshoot in listOf(0.1, 0.25, 0.4)) {
            assertThat(ObjectFade.alpha(limit + overshoot, up, limit, null))
                .isEqualTo(StellarRamps.magnitudeAlpha(limit + overshoot, limit))
        }
        assertThat(ObjectFade.alpha(limit + StellarRamps.FADE_RANGE_MAGNITUDES, up, limit, null))
            .isEqualTo(0f)
    }

    @Test
    fun theHorizonLowersTheLimitForTheObject() {
        val onHorizon = Vector3.UNIT_X
        // Magnitude 5 passes a limit of 6 overhead but not at the horizon, where it is 4.5.
        assertThat(ObjectFade.alpha(5.0, up, 6.0, up)).isEqualTo(1f)
        assertThat(ObjectFade.alpha(5.0, onHorizon, 6.0, up)).isEqualTo(0f)
    }
}
