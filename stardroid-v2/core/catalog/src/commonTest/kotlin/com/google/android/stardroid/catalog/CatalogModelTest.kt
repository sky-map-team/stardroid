/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.catalog

import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test
import kotlin.test.assertFailsWith

class CatalogModelTest {
    @Test
    fun `MonthDay rejects days that do not exist in the month`() {
        assertFailsWith<IllegalArgumentException> { MonthDay(2, 30) }
        assertFailsWith<IllegalArgumentException> { MonthDay(4, 31) }
        assertFailsWith<IllegalArgumentException> { MonthDay(1, 32) }
        assertFailsWith<IllegalArgumentException> { MonthDay(13, 1) }
    }

    @Test
    fun `MonthDay accepts month-end boundaries including leap day`() {
        assertThat(MonthDay(2, 29)).isEqualTo(MonthDay.parse("02-29"))
        assertThat(MonthDay(12, 31).day).isEqualTo(31)
        assertThat(MonthDay(4, 30).day).isEqualTo(30)
    }

    @Test
    fun `isA walks up the type hierarchy`() {
        val barred = TypeCode("galaxy.spiral.barred")
        assertThat(barred.isA(TypeCode("galaxy"))).isTrue()
        assertThat(barred.isA(TypeCode("galaxy.spiral"))).isTrue()
        assertThat(barred.isA(barred)).isTrue()
    }

    @Test
    fun `isA rejects non-ancestors and segment-prefix confusions`() {
        assertThat(TypeCode("galaxy.spiral").isA(TypeCode("nebula"))).isFalse()
        // An ancestor must match whole segments: "galaxy" is not "gal".
        assertThat(TypeCode("galaxy.spiral").isA(TypeCode("gal"))).isFalse()
        // A parent is not a kind of its own subtype.
        assertThat(TypeCode("galaxy").isA(TypeCode("galaxy.spiral"))).isFalse()
    }

    @Test
    fun `MonthDay day arithmetic uses a leap year and wraps past Dec 31`() {
        assertThat(MonthDay(1, 1).dayOfYear).isEqualTo(1)
        assertThat(MonthDay(2, 29).dayOfYear).isEqualTo(60)
        assertThat(MonthDay(3, 1).dayOfYear).isEqualTo(61)
        assertThat(MonthDay(12, 31).dayOfYear).isEqualTo(366)
        assertThat(MonthDay(1, 4).daysSince(MonthDay(12, 28))).isEqualTo(7)
        assertThat(MonthDay(12, 28).daysSince(MonthDay(12, 28))).isEqualTo(0)
        assertThat(MonthDay(12, 27).daysSince(MonthDay(12, 28))).isEqualTo(365)
    }

    private val quadrantids =
        MeteorShower(
            id = CelestialObjectId("shower/quadrantids"),
            name = "Quadrantids",
            radiant = RaDec(230.0, 49.0),
            activeFrom = MonthDay(12, 28),
            peak = MonthDay(1, 4),
            activeTo = MonthDay(1, 12),
            peakZhr = 80,
        )

    @Test
    fun `a window that wraps past Dec 31 is active on both sides of the new year`() {
        assertThat(quadrantids.isActiveOn(MonthDay(12, 27))).isFalse()
        assertThat(quadrantids.isActiveOn(MonthDay(12, 28))).isTrue()
        assertThat(quadrantids.isActiveOn(MonthDay(12, 31))).isTrue()
        assertThat(quadrantids.isActiveOn(MonthDay(1, 1))).isTrue()
        assertThat(quadrantids.isActiveOn(MonthDay(1, 12))).isTrue()
        assertThat(quadrantids.isActiveOn(MonthDay(1, 13))).isFalse()
        assertThat(quadrantids.isActiveOn(MonthDay(7, 1))).isFalse()
    }

    @Test
    fun `a window within one year is unchanged`() {
        val perseids =
            quadrantids.copy(
                activeFrom = MonthDay(7, 17),
                peak = MonthDay(8, 13),
                activeTo = MonthDay(8, 24),
            )
        assertThat(perseids.isActiveOn(MonthDay(7, 16))).isFalse()
        assertThat(perseids.isActiveOn(MonthDay(7, 17))).isTrue()
        assertThat(perseids.isActiveOn(MonthDay(8, 24))).isTrue()
        assertThat(perseids.isActiveOn(MonthDay(8, 25))).isFalse()
    }

    @Test
    fun `window ordering accepts wrapping windows and rejects misordered or overlong ones`() {
        val dec28 = MonthDay(12, 28)
        val jan4 = MonthDay(1, 4)
        val jan12 = MonthDay(1, 12)
        assertThat(MeteorShower.isWindowOrdered(dec28, jan4, jan12)).isTrue()
        assertThat(MeteorShower.isWindowOrdered(MonthDay(7, 17), MonthDay(8, 13), MonthDay(8, 24)))
            .isTrue()
        // Peak outside the window, on either side.
        assertThat(MeteorShower.isWindowOrdered(dec28, MonthDay(6, 1), jan12)).isFalse()
        assertThat(MeteorShower.isWindowOrdered(dec28, MonthDay(12, 20), jan12)).isFalse()
        // Peak after the end in a plain window.
        assertThat(MeteorShower.isWindowOrdered(MonthDay(7, 17), MonthDay(8, 30), MonthDay(8, 24)))
            .isFalse()
        // A swapped from/to would wrap almost the whole year: rejected as a likely typo.
        assertThat(MeteorShower.isWindowOrdered(MonthDay(8, 24), MonthDay(9, 1), MonthDay(7, 17)))
            .isFalse()
    }
}
