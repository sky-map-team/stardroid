/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.gallery

import com.google.android.stardroid.testing.assertThat
import kotlin.math.sign
import kotlin.test.Test

class NaturalOrderTest {
    private fun sorted(vararg names: String) = names.sortedWith(NaturalOrder)

    @Test
    fun digitRunsCompareByValue() {
        assertThat(sorted("M101", "M10", "M2", "M1"))
            .containsExactly("M1", "M2", "M10", "M101")
            .inOrder()
    }

    @Test
    fun textStillComparesByCharacter() {
        assertThat(sorted("Saturn", "Mars", "M1", "Jupiter"))
            .containsExactly("Jupiter", "M1", "Mars", "Saturn")
            .inOrder()
    }

    @Test
    fun laterDigitRunsAndPrefixes() {
        assertThat(sorted("NGC 2244", "NGC 869", "NGC", "NGC 884"))
            .containsExactly("NGC", "NGC 869", "NGC 884", "NGC 2244")
            .inOrder()
    }

    @Test
    fun leadingZerosTieBreakByPlainOrder() {
        assertThat(NaturalOrder.compare("M01", "M1")).isLessThan(0)
        assertThat(NaturalOrder.compare("M0", "M00")).isLessThan(0)
        assertThat(sorted("M10", "M01", "M2")).containsExactly("M01", "M2", "M10").inOrder()
    }

    @Test
    fun laterTextOutranksLeadingZeros() {
        assertThat(NaturalOrder.compare("M01x", "M1y")).isLessThan(0)
    }

    @Test
    fun digitRunsLongerThanLongDoNotOverflow() {
        assertThat(NaturalOrder.compare("M99999999999999999999", "M100000000000000000000"))
            .isLessThan(0)
    }

    @Test
    fun equalAndEmptyStrings() {
        assertThat(NaturalOrder.compare("M1", "M1")).isEqualTo(0)
        assertThat(NaturalOrder.compare("", "")).isEqualTo(0)
        assertThat(NaturalOrder.compare("", "A")).isLessThan(0)
    }

    @Test
    fun isAntisymmetric() {
        val pairs = listOf("M1" to "M10", "M01" to "M1", "M0" to "M00", "Mars" to "M2", "" to "M")
        for ((a, b) in pairs) {
            assertThat(NaturalOrder.compare(a, b).sign).isEqualTo(-NaturalOrder.compare(b, a).sign)
        }
    }
}
