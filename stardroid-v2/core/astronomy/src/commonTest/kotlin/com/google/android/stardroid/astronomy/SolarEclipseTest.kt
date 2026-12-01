/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.astronomy

import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * Reference values are local circumstances computed with Skyfield 1.55 and JPL DE421 (apparent
 * topocentric Sun and Moon on the WGS84 ellipsoid, the same Sun and Moon radii as the app). The
 * Dallas contacts agree with NASA's published 18:40:43–18:44:35 UTC totality to a second.
 * The model trails that reference by up to about a minute, mostly from the Meeus Sun.
 */
class SolarEclipseTest {
    private val dallas = LatLong(32.7767, -96.7970)
    private val albuquerque = LatLong(35.0844, -106.6504)
    private val london = LatLong(51.5074, -0.1278)
    private val leon = LatLong(42.5987, -5.5671)
    private val madrid = LatLong(40.4168, -3.7038)
    private val reykjavik = LatLong(64.1466, -21.9426)
    private val luxor = LatLong(25.6872, 32.6396)
    private val seville = LatLong(37.3891, -5.9845)
    private val buenosAires = LatLong(-34.6037, -58.3816)
    private val sydney = LatLong(-33.8688, 151.2093)

    @Test
    fun dallas2024_isTotal() {
        val e = eclipse(dallas, utc(2024, 4, 1))
        assertThat(e.type).isEqualTo(SolarEclipseType.TOTAL)
        assertThat(e.nearPathEdge).isFalse()
        assertNear(e.partialBegin, utc(2024, 4, 8, 17, 23, 19))
        assertNear(e.centralBegin!!, utc(2024, 4, 8, 18, 40, 42))
        assertNear(e.centralEnd!!, utc(2024, 4, 8, 18, 44, 36))
        assertNear(e.partialEnd, utc(2024, 4, 8, 20, 2, 41))
        assertThat(e.magnitude).isWithin(MAGNITUDE_TOLERANCE).of(1.0151)
        assertThat(e.obscuration).isWithin(1e-9).of(1.0)
        assertThat(e.sunAltitudeDeg).isWithin(0.5).of(64.6)
    }

    @Test
    fun albuquerque2023_isAnnular() {
        val e = eclipse(albuquerque, utc(2023, 10, 7))
        assertThat(e.type).isEqualTo(SolarEclipseType.ANNULAR)
        assertNear(e.centralBegin!!, utc(2023, 10, 14, 16, 34, 36))
        assertNear(e.centralEnd!!, utc(2023, 10, 14, 16, 39, 23))
        assertThat(e.magnitude).isWithin(MAGNITUDE_TOLERANCE).of(0.9705)
        assertThat(e.obscuration).isLessThan(1.0)
    }

    @Test
    fun partials_haveNoCentralContacts() {
        listOf(
            Triple(london, utc(2026, 8, 5), 0.9251),
            Triple(seville, utc(2027, 7, 26), 0.9789),
            Triple(buenosAires, utc(2027, 1, 30), 0.8809),
        ).forEach { (where, after, magnitude) ->
            val e = eclipse(where, after)
            assertThat(e.type).isEqualTo(SolarEclipseType.PARTIAL)
            assertNull(e.centralBegin)
            assertNull(e.centralEnd)
            assertThat(e.magnitude).isWithin(MAGNITUDE_TOLERANCE).of(magnitude)
        }
    }

    @Test
    fun london2026_contactsMatchReference() {
        val e = eclipse(london, utc(2026, 8, 5))
        assertNear(e.partialBegin, utc(2026, 8, 12, 17, 17, 21))
        assertNear(e.greatestEclipse, utc(2026, 8, 12, 18, 13, 21))
        assertNear(e.partialEnd, utc(2026, 8, 12, 19, 6, 21))
    }

    @Test
    fun centralEclipses_wellInsideThePath() {
        assertThat(eclipse(leon, utc(2026, 8, 5)).type).isEqualTo(SolarEclipseType.TOTAL)
        val luxor2027 = eclipse(luxor, utc(2027, 7, 26))
        assertThat(luxor2027.type).isEqualTo(SolarEclipseType.TOTAL)
        assertNear(luxor2027.centralBegin!!, utc(2027, 8, 2, 10, 2, 7))
        assertNear(luxor2027.centralEnd!!, utc(2027, 8, 2, 10, 8, 30))
        val sydney2028 = eclipse(sydney, utc(2028, 7, 15))
        assertThat(sydney2028.type).isEqualTo(SolarEclipseType.TOTAL)
        assertNear(sydney2028.centralBegin!!, utc(2028, 7, 22, 3, 59, 37))
    }

    // Madrid sits just outside the 2026 path (magnitude 0.999) and Reykjavik just inside (1.002):
    // too close to call, so both must say so instead of promising either way.
    @Test
    fun pathEdges_areFlagged() {
        assertTrue(eclipse(madrid, utc(2026, 8, 5)).nearPathEdge)
        assertTrue(eclipse(reykjavik, utc(2026, 8, 5)).nearPathEdge)
        assertThat(eclipse(london, utc(2026, 8, 5)).nearPathEdge).isFalse()
    }

    @Test
    fun sunsetClipsTheVisibleEclipse() {
        val e = eclipse(madrid, utc(2026, 8, 5))
        assertThat(e.visibleBegin).isEqualTo(e.partialBegin)
        assertTrue(e.visibleEnd < e.partialEnd, "the Sun sets in Madrid before C4")
    }

    @Test
    fun anEclipseInTheNightIsNotSeen() {
        val newMoon = nextLunarPhaseEvent(LunarPhase.NEW, utc(2024, 4, 1), MeeusEphemeris)
        assertNull(solarEclipseNear(newMoon, sydney))
        assertNotNull(solarEclipseNear(newMoon, dallas))
    }

    @Test
    fun minObscuration_skipsShallowEclipses() {
        // Dallas saw a deep partial of the October 2023 annular eclipse, then 2024's totality.
        val partial = eclipse(dallas, utc(2023, 10, 1))
        assertNear(partial.greatestEclipse, utc(2023, 10, 14, 16, 52, 51))
        assertThat(partial.magnitude).isWithin(MAGNITUDE_TOLERANCE).of(0.8625)
        val deep = eclipse(dallas, utc(2023, 10, 1), minObscuration = partial.obscuration + 0.01)
        assertThat(deep.type).isEqualTo(SolarEclipseType.TOTAL)
    }

    @Test
    fun anEclipseUnderWayIsStillFound() {
        val e = eclipse(dallas, utc(2024, 4, 8, 19, 30))
        assertNear(e.partialEnd, utc(2024, 4, 8, 20, 2, 41))
    }

    @Test
    fun discObscuration_limits() {
        assertThat(discObscuration(1.0, 1.0, 2.5)).isEqualTo(0.0)
        assertThat(discObscuration(1.0, 1.1, 0.05)).isEqualTo(1.0)
        assertThat(discObscuration(1.0, 0.9, 0.0)).isWithin(1e-12).of(0.81)
        // Equal discs offset by one radius overlap by 2π/3 − √3/2 of π.
        assertThat(discObscuration(1.0, 1.0, 1.0)).isWithin(1e-9).of(0.3910022189)
    }

    private fun eclipse(
        where: LatLong,
        after: Instant,
        minObscuration: Double = 0.0,
    ): SolarEclipseCircumstances = assertNotNull(nextSolarEclipse(after, where, minObscuration))

    private fun assertNear(
        actual: Instant,
        expected: Instant,
    ) = assertTrue(
        abs((actual - expected).inWholeSeconds) <= TIME_TOLERANCE.inWholeSeconds,
        "$actual is more than $TIME_TOLERANCE from $expected",
    )

    private companion object {
        val TIME_TOLERANCE = 90.seconds
        const val MAGNITUDE_TOLERANCE = 0.006
    }
}
