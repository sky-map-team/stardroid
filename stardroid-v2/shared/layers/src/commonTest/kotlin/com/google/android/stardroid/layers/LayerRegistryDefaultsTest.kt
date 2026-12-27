/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class LayerRegistryDefaultsTest {
    @Test
    fun satellitesStartOffBecauseTurningThemOnIsTheConsentToFetch() {
        assertThat(LayerRegistry.defaultEnabled(SatelliteLayer.LAYER_ID)).isFalse()
    }

    @Test
    fun theAltAzGridStillStartsOff() {
        assertThat(LayerRegistry.defaultEnabled(AltAzGridLayer.LAYER_ID)).isFalse()
    }

    @Test
    fun theMilkyWayStartsOnAndSitsAfterDeepSky() {
        assertThat(LayerRegistry.defaultEnabled(MilkyWayLayer.LAYER_ID)).isTrue()
        val ids = LayerRegistry.TOGGLEABLE_IDS
        assertThat(ids.indexOf(MilkyWayLayer.LAYER_ID))
            .isEqualTo(ids.indexOf(CatalogLayers.DEEP_SKY_LAYER_ID) + 1)
    }

    @Test
    fun theMilkyWayRowFollowsItsExperiment() {
        fun ids(milkyWayEnabled: Boolean) =
            LayerRegistry.toggleableIds(
                satellitesEnabled = true,
                milkyWayEnabled = milkyWayEnabled,
            )
        assertThat(ids(true)).contains(MilkyWayLayer.LAYER_ID)
        assertThat(ids(false)).doesNotContain(MilkyWayLayer.LAYER_ID)
    }

    @Test
    fun theMilkyWayOffersALabelsSwitch() {
        assertThat(LayerRegistry.PARAMETERS)
            .contains(MilkyWayLayer.LAYER_ID to LayerParameter.LABELS_PARAMETER)
    }

    @Test
    fun otherLayersStartOn() {
        assertThat(LayerRegistry.defaultEnabled(CatalogLayers.STARS_LAYER_ID)).isTrue()
    }
}
