/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.test.Test

class SkyCheckTest {
    private val northern = LatLong(50.0, 0.0)
    private val southern = LatLong(-35.0, 150.0)

    // Local midnight in early January at longitude 0: Orion and the Pleiades are high.
    private val winterNight = Instant.parse("2027-01-05T00:00:00Z")

    // Early evening in late spring: the Little Dipper is high in the north, Orion is gone.
    private val springNight = Instant.parse("2027-05-15T21:00:00Z")

    @Test
    fun `groups run from bright to faint and map to rising limits`() {
        val limits = (0 until SkyCheck.groupCount).map { SkyCheck.limitForGroup(it)!! }
        assertThat(limits).isEqualTo(limits.sorted())
        assertThat(limits.distinct().size).isEqualTo(SkyCheck.groupCount)
        for (limit in limits) {
            assertThat(limit >= SkySettings.MIN_FAINTEST_STAR).isTrue()
            assertThat(limit < SkySettings.MAX_FAINTEST_STAR).isTrue()
        }
    }

    @Test
    fun `every limit is already in the slider's own steps`() {
        for (group in 0 until SkyCheck.groupCount) {
            val limit = SkyCheck.limitForGroup(group)
            assertThat(SkySettings.normalize(limit)).isEqualTo(limit)
        }
        assertThat(SkySettings.normalize(SkyCheck.NOTHING_LIMIT)).isEqualTo(SkyCheck.NOTHING_LIMIT)
    }

    @Test
    fun `a group's limit is at least as faint as every star in it`() {
        for (asterism in SkyCheck.ASTERISMS) {
            for (star in asterism.stars) {
                val group = star.group ?: continue
                assertThat(SkyCheck.limitForGroup(group)!! >= star.magnitude).isTrue()
            }
        }
    }

    @Test
    fun `bright stars are anchors and belong to no group`() {
        assertThat(SkyCheck.groupOf(0.5)).isNull()
        assertThat(SkyCheck.groupOf(1.5)).isNull()
        assertThat(SkyCheck.groupOf(2.0)).isEqualTo(0)
        assertThat(SkyCheck.groupOf(2.9)).isEqualTo(1)
        assertThat(SkyCheck.groupOf(4.35)).isEqualTo(2)
        assertThat(SkyCheck.groupOf(5.05)).isEqualTo(3)
        assertThat(SkyCheck.groupOf(6.0)).isNull()
    }

    @Test
    fun `each asterism offers at least three groups and every star fits the chart`() {
        for (asterism in SkyCheck.ASTERISMS) {
            assertThat(asterism.groups.size >= 3).isTrue()
            for ((a, b) in asterism.lines) {
                assertThat(a in asterism.stars.indices && b in asterism.stars.indices).isTrue()
            }
        }
    }

    @Test
    fun `picks the highest asterism on a winter night in the north`() {
        val picked = SkyCheck.pick(northern, winterNight)!!
        val altitude = altitudeDeg(picked.center, winterNight, northern)
        assertThat(altitude >= SkyCheck.MIN_ALTITUDE_DEG).isTrue()
        for (other in SkyCheck.ASTERISMS) {
            assertThat(altitudeDeg(other.center, winterNight, northern) <= altitude).isTrue()
        }
    }

    @Test
    fun `picks the Little Dipper in the north when Orion is down`() {
        assertThat(SkyCheck.pick(northern, springNight)?.id)
            .isEqualTo(SkyCheck.AsterismId.LITTLE_DIPPER)
    }

    @Test
    fun `never picks an asterism below the horizon from the south`() {
        val picked = SkyCheck.pick(southern, springNight)
        if (picked != null) {
            assertThat(
                altitudeDeg(picked.center, springNight, southern) >= SkyCheck.MIN_ALTITUDE_DEG,
            ).isTrue()
        }
        // The Little Dipper never gets up that far south.
        assertThat(picked?.id == SkyCheck.AsterismId.LITTLE_DIPPER).isFalse()
    }

    @Test
    fun `picks nothing at a place and time where none is well placed`() {
        val polarSouth = LatLong(-80.0, 0.0)
        for (asterism in SkyCheck.ASTERISMS) {
            val up = altitudeDeg(asterism.center, springNight, polarSouth)
            if (SkyCheck.pick(polarSouth, springNight) == null) {
                assertThat(up < SkyCheck.MIN_ALTITUDE_DEG).isTrue()
            }
        }
    }
}
