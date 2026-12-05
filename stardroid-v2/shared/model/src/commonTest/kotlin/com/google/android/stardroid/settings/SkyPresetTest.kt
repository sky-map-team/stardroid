/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class SkyPresetTest {
    @Test
    fun valuesRunFromCityToDark() {
        assertThat(
            SkyPreset.entries.map { it.magnitude },
        ).containsExactly(3.5, 4.5, 5.5, 6.4).inOrder()
    }

    @Test
    fun everyPresetIsARealLimitNotNoLimit() {
        for (preset in SkyPreset.entries) {
            assertThat(SkySettings.normalize(preset.magnitude)).isEqualTo(preset.magnitude)
        }
    }

    @Test
    fun matchingFindsThePresetForItsOwnValue() {
        for (preset in SkyPreset.entries) {
            assertThat(SkyPreset.matching(preset.magnitude)).isEqualTo(preset)
        }
    }

    @Test
    fun noPresetIsSelectedWithoutALimitOrAfterAManualValue() {
        assertThat(SkyPreset.matching(null)).isNull()
        assertThat(SkyPreset.matching(SkySettings.MAX_FAINTEST_STAR)).isNull()
        assertThat(SkyPreset.matching(4.7)).isNull()
    }

    @Test
    fun matchingToleratesDriftBelowTheSliderResolution() {
        assertThat(SkyPreset.matching(4.5004)).isEqualTo(SkyPreset.SUBURB)
    }

    @Test
    fun transitionHitsBothEndsAndNeverOvershoots() {
        assertThat(SkyPreset.transition(6.5, 3.5, 0.0)).isEqualTo(6.5)
        assertThat(SkyPreset.transition(6.5, 3.5, 1.0)).isEqualTo(3.5)
        assertThat(SkyPreset.transition(6.5, 3.5, 1.7)).isEqualTo(3.5)
        var last = 6.5
        for (i in 1..20) {
            val v = SkyPreset.transition(6.5, 3.5, i / 20.0)
            assertThat(v <= last).isTrue()
            assertThat(v >= 3.5).isTrue()
            last = v
        }
    }
}
