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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardHeaderStyleTest {
    @Test
    fun `a photo gets the photo header`() {
        assertEquals(CardHeaderStyle.PHOTO, headerStyle(info("planets/hubble_jupiter.webp")))
    }

    @Test
    fun `no image gets the band`() {
        assertEquals(CardHeaderStyle.BAND, headerStyle(info(null)))
    }

    @Test
    fun `a constellation chart gets the band`() {
        assertEquals(CardHeaderStyle.BAND, headerStyle(info("constellations/iau_orion.webp")))
    }

    @Test
    fun `photos get the photo header and imageless cards the band`() {
        assertEquals(CardHeaderStyle.PHOTO, headerStyle(info("planets/hubble_jupiter.webp")))
        assertEquals(CardHeaderStyle.BAND, headerStyle(info(null)))
    }

    @Test
    fun `only images under constellations are charts`() {
        assertTrue(isChart("constellations/iau_orion.webp"))
        assertFalse(isChart("deep_sky_objects/hubble_m1.jpg"))
        assertFalse(isChart("planets/constellations.webp"))
    }

    private fun info(imageRef: String?) =
        ObjectInfo(
            id = CelestialObjectId("x"),
            name = "X",
            type = TypeCode("planet"),
            position = null,
            parent = null,
            magnitude = null,
            description = null,
            funFact = null,
            distance = null,
            size = null,
            mass = null,
            spectralClass = null,
            imageRef = imageRef,
            imageCredit = null,
            searchSubtext = null,
        )
}
