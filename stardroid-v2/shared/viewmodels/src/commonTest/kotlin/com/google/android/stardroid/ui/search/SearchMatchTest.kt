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
    fun `an in-word match bolds the part inside the word`() {
        assertThat(bold("Betelgeuse", "geuse")).containsExactly("geuse")
        assertThat(bold("Bételgeuse", "etel")).containsExactly("étel")
    }

    @Test
    fun `a query run together bolds the words it spans - leaving the gaps plain`() {
        assertThat(bold("NGC 224", "ngc22")).containsExactly("NGC", "22").inOrder()
        assertThat(bold("TON 618", "ton618")).containsExactly("TON", "618").inOrder()
        assertThat(bold("Crab Nebula", "abneb")).containsExactly("ab", "Neb").inOrder()
    }

    @Test
    fun `word starts win over an in-word match`() {
        // "on" + "ne" also sits inside the run-together name, but word starts come first.
        assertThat(bold("Orion Nebula", "ori neb")).containsExactly("Ori", "Neb").inOrder()
        assertThat(bold("Eta Carinae", "car")).containsExactly("Car")
    }

    @Test
    fun `a name the query does not match still bolds the words it starts`() {
        // A did-you-mean row: "betelguese" matches neither way.
        assertThat(bold("Betelgeuse", "betelguese")).isEmpty()
        assertThat(bold("Big Dipper", "big diper")).containsExactly("Big")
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
