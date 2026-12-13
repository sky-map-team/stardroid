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
import kotlin.test.Test

class SearchBrowseTest {
    private fun hit(
        id: String,
        type: String,
        layerKind: LayerKind?,
    ) = SearchHit(
        id = CelestialObjectId(id),
        name = id,
        subtext = null,
        position = null,
        searchFovDeg = null,
        type = TypeCode(type),
        layerKind = layerKind,
    )

    private val m73 = hit("dso/m73", "asterism", LayerKind.DEEP_SKY)
    private val coathanger = hit("dso/coathanger", "asterism", LayerKind.DEEP_SKY)
    private val summerTriangle = hit("asterism/summer_triangle", "asterism", null)
    private val orion = hit("constellation/orion", "constellation", LayerKind.CONSTELLATIONS)

    @Test
    fun `asterisms drawn as deep-sky objects stay under Deep sky`() {
        for (asterism in listOf(m73, coathanger)) {
            assertThat(SearchBrowse.contains(BrowseCategory.CONSTELLATIONS, asterism)).isFalse()
            assertThat(SearchBrowse.contains(BrowseCategory.DEEP_SKY, asterism)).isTrue()
        }
    }

    @Test
    fun `an asterism no layer draws is under Constellations`() {
        assertThat(SearchBrowse.contains(BrowseCategory.CONSTELLATIONS, summerTriangle)).isTrue()
        assertThat(SearchBrowse.contains(BrowseCategory.DEEP_SKY, summerTriangle)).isFalse()
        assertThat(SearchBrowse.contains(BrowseCategory.CONSTELLATIONS, orion)).isTrue()
    }
}
