/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class SearchMatchTest {
    private fun bold(
        text: String,
        query: String,
    ) = SearchMatch.ranges(text, query).map { text.substring(it) }

    @Test
    fun `the typed start of a word is bold`() {
        assertThat(bold("Orion Nebula", "ori")).containsExactly("Ori")
        assertThat(bold("α Orionis", "ori")).containsExactly("Ori")
    }

    @Test
    fun `every word of the query is matched - in any order`() {
        assertThat(bold("Andromeda Galaxy", "gal andr")).containsExactly("Andr", "Gal").inOrder()
    }

    @Test
    fun `the middle of a word is not a match - as in the catalog`() {
        assertThat(bold("Betelgeuse", "geuse")).isEmpty()
    }

    @Test
    fun `case and accents are ignored`() {
        assertThat(bold("Alpha Centauri", "CEN")).containsExactly("Cen")
        assertThat(bold("Achernar", "ach")).containsExactly("Ach")
        assertThat(bold("Mirfak", "mírf")).containsExactly("Mirf")
        assertThat(bold("Mírzam", "mirz")).containsExactly("Mírz")
    }

    @Test
    fun `designations match on their digits`() {
        assertThat(bold("M31", "m3")).containsExactly("M3")
        assertThat(bold("NGC 7000", "ngc 70")).containsExactly("NGC", "70").inOrder()
    }

    @Test
    fun `the longest matching token wins within a word`() {
        assertThat(bold("Sirius", "s siri")).containsExactly("Siri")
    }

    @Test
    fun `a query of separators bolds nothing`() {
        assertThat(bold("Orion", " - ")).isEmpty()
        assertThat(bold("Orion", "")).isEmpty()
    }
}
