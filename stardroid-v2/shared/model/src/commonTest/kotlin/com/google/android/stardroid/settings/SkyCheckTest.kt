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
import kotlin.time.Duration.Companion.seconds

class SkyCheckTest {
    private val northern = LatLong(50.0, 0.0)
    private val southern = LatLong(-35.0, 150.0)

    // Local midnight in early January at longitude 0: Orion and the Pleiades are high.
    private val winterNight = Instant.parse("2027-01-05T00:00:00Z")

    // Mid-April, 23:00: dark, Orion has set and the Little Dipper is high in the north.
    private val springNight = Instant.parse("2027-04-15T23:00:00Z")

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

    private fun ready(
        location: LatLong,
        time: Instant,
    ) = (SkyCheck.availability(location, time) as? SkyCheck.Availability.Ready)?.asterism

    @Test
    fun `picks the highest asterism on a winter night in the north`() {
        val picked = ready(northern, winterNight)!!
        val altitude = altitudeDeg(picked.center, winterNight, northern)
        assertThat(altitude >= SkyCheck.MIN_ALTITUDE_DEG).isTrue()
        for (other in SkyCheck.ASTERISMS) {
            assertThat(altitudeDeg(other.center, winterNight, northern) <= altitude).isTrue()
        }
    }

    @Test
    fun `picks the Little Dipper in the north when Orion is down`() {
        assertThat(ready(northern, springNight)?.id).isEqualTo(SkyCheck.AsterismId.LITTLE_DIPPER)
    }

    @Test
    fun `picks Scorpius on a winter evening in Australia`() {
        // Sydney, 20:00 local (10:00 UTC) in mid-July: dark, and Scorpius is nearly overhead.
        val sydney = LatLong(-33.9, 151.2)
        val time = Instant.parse("2027-07-15T10:00:00Z")
        assertThat(ready(sydney, time)?.id).isEqualTo(SkyCheck.AsterismId.SCORPIUS)
    }

    @Test
    fun `Orion is upside down from the south and upright from the north`() {
        assertThat(SkyCheck.northIsDown(SkyCheck.ORION, southern)).isTrue()
        assertThat(SkyCheck.northIsDown(SkyCheck.ORION, northern)).isFalse()
    }

    @Test
    fun `turns on the asterism's declination against the latitude`() {
        // Pleiades, dec +24: upright from 50 N, but north of the zenith from 20 N.
        assertThat(SkyCheck.northIsDown(SkyCheck.PLEIADES, northern)).isFalse()
        assertThat(SkyCheck.northIsDown(SkyCheck.PLEIADES, LatLong(20.0, 0.0))).isTrue()
        // Scorpius, dec -32, is north of the zenith from Sydney.
        assertThat(SkyCheck.northIsDown(SkyCheck.SCORPIUS, LatLong(-33.9, 151.2))).isTrue()
    }

    @Test
    fun `an asterism exactly at the zenith stays north up`() {
        val atZenith = SkyCheck.ORION.center.decDeg
        assertThat(SkyCheck.northIsDown(SkyCheck.ORION, LatLong(atZenith, 0.0))).isFalse()
    }

    @Test
    fun `availability carries the orientation`() {
        val sydney = LatLong(-33.9, 151.2)
        val time = Instant.parse("2027-07-15T10:00:00Z")
        val ready = SkyCheck.availability(sydney, time) as SkyCheck.Availability.Ready
        assertThat(ready.northDown).isTrue()
        val north = SkyCheck.availability(northern, winterNight) as SkyCheck.Availability.Ready
        assertThat(north.northDown).isFalse()
    }

    @Test
    fun `never offers the Little Dipper from the south`() {
        val sydney = LatLong(-33.9, 151.2)
        for (hour in 0 until 24) {
            val time = Instant.parse("2027-05-15T00:00:00Z") + (hour * 3600).seconds
            assertThat(ready(sydney, time)?.id == SkyCheck.AsterismId.LITTLE_DIPPER).isFalse()
        }
    }

    @Test
    fun `says it is not dark in the middle of the day`() {
        assertThat(SkyCheck.availability(northern, Instant.parse("2027-01-05T12:00:00Z")))
            .isEqualTo(SkyCheck.Availability.NotDark)
        val sydney = LatLong(-33.9, 151.2)
        assertThat(SkyCheck.availability(sydney, Instant.parse("2027-07-15T02:00:00Z")))
            .isEqualTo(SkyCheck.Availability.NotDark)
    }

    @Test
    fun `says it is not dark in twilight`() {
        // London a little after sunset in January: the Sun is only a few degrees down.
        val london = LatLong(51.5, 0.0)
        assertThat(SkyCheck.availability(london, Instant.parse("2027-01-05T17:00:00Z")))
            .isEqualTo(SkyCheck.Availability.NotDark)
    }

    @Test
    fun `says nothing is up when it is dark but no asterism is high enough`() {
        // On the equator at the March equinox some dark hour has none of the four 30 degrees up.
        val equator = LatLong(0.0, 0.0)
        val results =
            (0 until 24).map {
                SkyCheck.availability(
                    equator,
                    Instant.parse("2027-03-21T00:00:00Z") + (it * 3600).seconds,
                )
            }
        assertThat(results.any { it == SkyCheck.Availability.NothingUp }).isTrue()
    }
}
