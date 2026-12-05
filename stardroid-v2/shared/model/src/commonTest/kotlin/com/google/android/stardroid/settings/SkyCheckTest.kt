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
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

class SkyCheckTest {
    private val northern = LatLong(50.0, 0.0)
    private val subtropical = LatLong(30.0, 0.0)
    private val southern = LatLong(-35.0, 150.0)

    // Local midnight in early January at longitude 0: Orion and the Pleiades are high.
    private val winterNight = Instant.parse("2027-01-05T00:00:00Z")

    // Mid-April, 23:00: dark, Orion has set and the Little Dipper is high in the north.
    private val springNight = Instant.parse("2027-04-15T23:00:00Z")

    @Test
    fun `groups run from bright to faint and map to rising limits`() {
        val limits = (0 until SkyCheck.groupCount).map { SkyCheck.limitForGroup(it) }
        assertThat(limits).isEqualTo(limits.sorted())
        assertThat(limits.distinct().size).isEqualTo(SkyCheck.groupCount)
        for (limit in limits) {
            assertThat(limit >= SkySettings.MIN_FAINTEST_STAR).isTrue()
            assertThat(limit < SkySettings.MAX_FAINTEST_STAR).isTrue()
        }
    }

    @Test
    fun `groups are lettered from A as the analytics report them`() {
        assertThat((0 until SkyCheck.groupCount).map { SkyCheck.groupLetter(it) })
            .isEqualTo(listOf("A", "B", "C", "D"))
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
                assertThat(SkyCheck.limitForGroup(group) >= star.magnitude).isTrue()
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
    fun `prefers Orion to the Pleiades when both are up`() {
        val time = winterNight
        assertThat(
            altitudeDeg(SkyCheck.PLEIADES.center, time, northern) >= SkyCheck.MIN_ALTITUDE_DEG,
        )
            .isTrue()
        assertThat(ready(northern, time)?.id).isEqualTo(SkyCheck.AsterismId.ORION)
    }

    @Test
    fun `falls back to the Pleiades when Orion and the better-known groups are down`() {
        // Sweep the year at 30N; wherever the Pleiades are chosen, the others must be below the gate.
        var pleiadesPicks = 0
        for (day in 0 until 365 step 5) {
            for (hour in 0 until 24) {
                val time = Instant.parse("2027-01-01T00:00:00Z") + (day * 24 + hour).hours
                if (ready(subtropical, time)?.id != SkyCheck.AsterismId.PLEIADES) continue
                pleiadesPicks++
                for (other in SkyCheck.ASTERISMS.filter { it !== SkyCheck.PLEIADES }) {
                    assertThat(
                        altitudeDeg(other.center, time, subtropical) < SkyCheck.MIN_ALTITUDE_DEG,
                    )
                        .isTrue()
                }
            }
        }
        assertThat(pleiadesPicks > 0).isTrue()
    }

    @Test
    fun `never picks something below the altitude gate`() {
        for (hour in 0 until 24) {
            val time = Instant.parse("2027-01-05T00:00:00Z") + (hour * 3600).seconds
            val picked = ready(northern, time) ?: continue
            assertThat(altitudeDeg(picked.center, time, northern) >= SkyCheck.MIN_ALTITUDE_DEG)
                .isTrue()
        }
    }

    @Test
    fun `ready carries the direction of the chosen asterism`() {
        val ready =
            SkyCheck.availability(northern, winterNight) as SkyCheck.Availability.Ready
        val altitude = altitudeDeg(ready.asterism.center, winterNight, northern)
        assertThat(ready.direction.height).isEqualTo(SkyCheck.heightOf(altitude))
        // About 30 degrees west of south at 50N, which falls in the south-west sector.
        assertThat(ready.direction.compass).isEqualTo(SkyCheck.Compass.SOUTH_WEST)
    }

    @Test
    fun `compass words cover the eight sectors and wrap at north`() {
        assertThat(SkyCheck.compassOf(0.0)).isEqualTo(SkyCheck.Compass.NORTH)
        assertThat(SkyCheck.compassOf(22.4)).isEqualTo(SkyCheck.Compass.NORTH)
        assertThat(SkyCheck.compassOf(22.5)).isEqualTo(SkyCheck.Compass.NORTH_EAST)
        assertThat(SkyCheck.compassOf(90.0)).isEqualTo(SkyCheck.Compass.EAST)
        assertThat(SkyCheck.compassOf(135.0)).isEqualTo(SkyCheck.Compass.SOUTH_EAST)
        assertThat(SkyCheck.compassOf(180.0)).isEqualTo(SkyCheck.Compass.SOUTH)
        assertThat(SkyCheck.compassOf(225.0)).isEqualTo(SkyCheck.Compass.SOUTH_WEST)
        assertThat(SkyCheck.compassOf(270.0)).isEqualTo(SkyCheck.Compass.WEST)
        assertThat(SkyCheck.compassOf(315.0)).isEqualTo(SkyCheck.Compass.NORTH_WEST)
        assertThat(SkyCheck.compassOf(337.4)).isEqualTo(SkyCheck.Compass.NORTH_WEST)
        assertThat(SkyCheck.compassOf(337.5)).isEqualTo(SkyCheck.Compass.NORTH)
        assertThat(SkyCheck.compassOf(359.9)).isEqualTo(SkyCheck.Compass.NORTH)
        assertThat(SkyCheck.compassOf(360.0)).isEqualTo(SkyCheck.Compass.NORTH)
        assertThat(SkyCheck.compassOf(-10.0)).isEqualTo(SkyCheck.Compass.NORTH)
    }

    @Test
    fun `height words run from low to overhead`() {
        assertThat(SkyCheck.heightOf(30.0)).isEqualTo(SkyCheck.Height.LOW)
        assertThat(SkyCheck.heightOf(39.9)).isEqualTo(SkyCheck.Height.LOW)
        assertThat(SkyCheck.heightOf(45.0)).isEqualTo(SkyCheck.Height.HALFWAY)
        assertThat(SkyCheck.heightOf(60.0)).isEqualTo(SkyCheck.Height.HIGH)
        assertThat(SkyCheck.heightOf(74.9)).isEqualTo(SkyCheck.Height.HIGH)
        assertThat(SkyCheck.heightOf(75.0)).isEqualTo(SkyCheck.Height.OVERHEAD)
        assertThat(SkyCheck.heightOf(90.0)).isEqualTo(SkyCheck.Height.OVERHEAD)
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
    fun `the chart turns when the asterism is in the north half of the sky`() {
        val north =
            setOf(SkyCheck.Compass.NORTH, SkyCheck.Compass.NORTH_EAST, SkyCheck.Compass.NORTH_WEST)
        for (compass in SkyCheck.Compass.entries) {
            assertThat(SkyCheck.northIsDown(compass)).isEqualTo(compass in north)
        }
    }

    @Test
    fun `availability carries the orientation`() {
        val sydney = LatLong(-33.9, 151.2)
        val time = Instant.parse("2027-07-15T10:00:00Z")
        val ready = SkyCheck.availability(sydney, time) as SkyCheck.Availability.Ready
        assertThat(ready.northDown).isEqualTo(SkyCheck.northIsDown(ready.direction.compass))
        val north = SkyCheck.availability(northern, winterNight) as SkyCheck.Availability.Ready
        // Orion is south-west from 50 N, so the chart stays north up.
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
