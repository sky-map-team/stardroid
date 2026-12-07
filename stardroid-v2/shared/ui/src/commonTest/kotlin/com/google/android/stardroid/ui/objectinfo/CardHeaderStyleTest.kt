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
    fun `a chart gets the band when charts are inset`() {
        assertEquals(
            CardHeaderStyle.BAND,
            headerStyle(info("constellations/iau_orion.webp"), chartsInset = true),
        )
    }

    @Test
    fun `a chart gets the photo header when charts are not inset`() {
        assertEquals(
            CardHeaderStyle.PHOTO,
            headerStyle(info("constellations/iau_orion.webp"), chartsInset = false),
        )
    }

    @Test
    fun `the chart flag leaves photos and imageless cards alone`() {
        assertEquals(
            CardHeaderStyle.PHOTO,
            headerStyle(info("planets/hubble_jupiter.webp"), chartsInset = true),
        )
        assertEquals(
            CardHeaderStyle.PHOTO,
            headerStyle(info("planets/hubble_jupiter.webp"), chartsInset = false),
        )
        assertEquals(CardHeaderStyle.BAND, headerStyle(info(null), chartsInset = true))
        assertEquals(CardHeaderStyle.BAND, headerStyle(info(null), chartsInset = false))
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
