/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.google.android.stardroid.ui.search

import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ic_layer_constellations
import com.google.android.stardroid.ui.resources.ic_layer_deep_sky
import kotlin.test.Test

class SearchRowIconTest {
    private fun asterism(
        id: String,
        layerKind: LayerKind?,
    ) = SearchHit(
        id = CelestialObjectId(id),
        name = id,
        subtext = null,
        position = null,
        searchFovDeg = null,
        type = TypeCode("asterism"),
        layerKind = layerKind,
    )

    @Test
    fun `an asterism the deep-sky layer draws has the deep-sky icon`() {
        assertThat(asterism("dso/m73", LayerKind.DEEP_SKY).icon())
            .isEqualTo(Res.drawable.ic_layer_deep_sky)
    }

    @Test
    fun `a figure asterism keeps the constellation icon`() {
        assertThat(asterism("asterism/summer_triangle", null).icon())
            .isEqualTo(Res.drawable.ic_layer_constellations)
    }
}
