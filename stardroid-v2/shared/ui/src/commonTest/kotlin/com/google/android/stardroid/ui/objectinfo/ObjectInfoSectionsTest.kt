/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ObjectInfoSectionsTest {
    @Test
    fun `table label drops a trailing colon`() {
        assertEquals("Distance", tableLabel("Distance:"))
    }

    @Test
    fun `table label drops a trailing fullwidth colon`() {
        assertEquals("距离", tableLabel("距离："))
    }

    @Test
    fun `table label drops a colon followed by space`() {
        assertEquals("Entfernung", tableLabel("Entfernung: "))
    }

    @Test
    fun `table label keeps inner colons and strips only one`() {
        assertEquals("a: b", tableLabel("a: b:"))
        assertEquals("Mass", tableLabel("Mass"))
    }

    @Test
    fun `terminator is straight at a quarter and round at new and full`() {
        assertEquals(0f, terminatorHalfWidth(0.5f))
        assertEquals(1f, terminatorHalfWidth(0f))
        assertEquals(1f, terminatorHalfWidth(1f))
        assertTrue(abs(terminatorHalfWidth(0.07f) - 0.86f) < 0.001f)
    }

    @Test
    fun `other names drop a punctuation-free repeat and keep the first spelling`() {
        val names = listOf("Orion's Belt", "Orions Belt", "Three Marys")
        assertEquals(
            listOf("Orion's Belt", "Three Marys"),
            distinctOtherNames("Orion", names),
        )
    }

    @Test
    fun `other names drop the card's own name and case variants`() {
        assertEquals(
            listOf("M 42"),
            distinctOtherNames("Orion Nebula", listOf("ORION nebula", "M 42")),
        )
    }

    @Test
    fun `other names keep non Latin names apart`() {
        assertEquals(listOf("猎户座", "オリオン"), distinctOtherNames("Orion", listOf("猎户座", "オリオン")))
    }

    @Test
    fun `other names keep symbol-only names`() {
        assertEquals(listOf("☿", "—"), distinctOtherNames("Mercury", listOf("☿", "—")))
    }

    @Test
    fun `other names that differ only in vowel signs stay apart`() {
        assertEquals(listOf("कला", "काल"), distinctOtherNames("Orion", listOf("कला", "काल")))
    }
}
