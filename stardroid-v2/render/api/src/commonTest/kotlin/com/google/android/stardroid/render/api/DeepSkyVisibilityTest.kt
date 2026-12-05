/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class DeepSkyVisibilityTest {
    @Test
    fun withoutAMagnitudeThereIsNothingToFadeBy() {
        assertThat(DeepSkyVisibility.effectiveMagnitude(null, 30.0)).isNull()
    }

    @Test
    fun unknownOrPointLikeSizesAddNothing() {
        assertThat(DeepSkyVisibility.effectiveMagnitude(8.0, null)).isEqualTo(8.0)
        assertThat(DeepSkyVisibility.effectiveMagnitude(8.0, 1.0)).isEqualTo(8.0)
        assertThat(DeepSkyVisibility.effectiveMagnitude(8.0, 0.2)).isEqualTo(8.0)
    }

    @Test
    fun thePenaltyGrowsWithSizeThenHitsTheCap() {
        assertThat(DeepSkyVisibility.effectiveMagnitude(8.0, 10.0)!!).isWithin(1e-9).of(9.0)
        assertThat(DeepSkyVisibility.effectiveMagnitude(8.0, 20.0)!!).isWithin(1e-9).of(9.301029996)
        // M31 at 190': log10 is 2.28, held to the cap.
        assertThat(DeepSkyVisibility.effectiveMagnitude(3.4, 190.0)!!).isWithin(1e-9).of(4.9)
    }
}
