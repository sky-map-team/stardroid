/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ic_layer_constellations
import com.google.android.stardroid.ui.resources.ic_layer_deep_sky
import com.google.android.stardroid.ui.resources.ic_layer_meteor_showers
import com.google.android.stardroid.ui.resources.ic_layer_satellites
import com.google.android.stardroid.ui.resources.ic_layer_solar_system
import com.google.android.stardroid.ui.resources.ic_layer_stars
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ObjectKindTest {
    @Test
    fun `each family maps to its layer icon with subtypes included`() {
        val expected =
            mapOf(
                "star" to Res.drawable.ic_layer_stars,
                "star.double" to Res.drawable.ic_layer_stars,
                "planet" to Res.drawable.ic_layer_solar_system,
                "dwarf_planet" to Res.drawable.ic_layer_solar_system,
                "moon" to Res.drawable.ic_layer_solar_system,
                "galaxy" to Res.drawable.ic_layer_deep_sky,
                "galaxy.spiral" to Res.drawable.ic_layer_deep_sky,
                "nebula.planetary" to Res.drawable.ic_layer_deep_sky,
                "cluster.globular" to Res.drawable.ic_layer_deep_sky,
                "star_cloud" to Res.drawable.ic_layer_deep_sky,
                "black_hole" to Res.drawable.ic_layer_deep_sky,
                "constellation" to Res.drawable.ic_layer_constellations,
                "asterism" to Res.drawable.ic_layer_constellations,
                "meteor_shower" to Res.drawable.ic_layer_meteor_showers,
                "satellite" to Res.drawable.ic_layer_satellites,
            )
        for ((code, icon) in expected) {
            assertEquals(icon, kindIcon(TypeCode(code)), code)
        }
    }

    @Test
    fun `a star cloud is not mistaken for a star`() {
        assertEquals(Res.drawable.ic_layer_deep_sky, kindIcon(TypeCode("star_cloud")))
    }

    @Test
    fun `anything else gets the solar system icon`() {
        assertEquals(Res.drawable.ic_layer_solar_system, kindIcon(TypeCode("other")))
        assertEquals(Res.drawable.ic_layer_solar_system, kindIcon(TypeCode("probe")))
    }

    @Test
    fun `label shows when the type name differs from the title`() {
        assertTrue(showKindLabel(info(name = "Jupiter", typeName = "Planet")))
    }

    @Test
    fun `label is hidden without a type name`() {
        assertFalse(showKindLabel(info(name = "Jupiter", typeName = null)))
    }

    @Test
    fun `label is hidden when it equals the title ignoring case`() {
        assertFalse(showKindLabel(info(name = "Moon", typeName = "Moon")))
        assertFalse(showKindLabel(info(name = "MOON", typeName = "Moon")))
    }

    private fun info(
        name: String,
        typeName: String?,
    ) = ObjectInfo(
        id = CelestialObjectId("x"),
        name = name,
        type = TypeCode("planet"),
        typeName = typeName,
        position = null,
        parent = null,
        magnitude = null,
        description = null,
        funFact = null,
        distance = null,
        size = null,
        mass = null,
        spectralClass = null,
        imageRef = null,
        imageCredit = null,
        searchSubtext = null,
    )
}
