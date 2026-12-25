/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.math

import com.google.android.stardroid.testing.assertThat
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

class GalacticTest {
    @Test
    fun knownObjects() {
        // Catalogue positions (J2000) and their published galactic coordinates.
        // Sgr A* sits just off the origin of the system.
        assertGalactic(RaDec(266.41683, -29.00781), l = 359.94, b = -0.05)
        // Sadr, in the Cygnus X region.
        assertGalactic(RaDec(305.557, 40.257), l = 78.15, b = 1.87)
        // Acrux.
        assertGalactic(RaDec(186.650, -63.099), l = 300.13, b = -0.36)
    }

    @Test
    fun northGalacticPoleIsAtLatitude90() {
        val galactic = equatorialToGalactic(RaDec(192.85948, 27.12825))

        assertThat(galactic.bDeg).isWithin(1e-9).of(90.0)
    }

    @Test
    fun northCelestialPoleHasThePublishedLongitude() {
        val galactic = equatorialToGalactic(RaDec(0.0, 90.0))

        assertThat(galactic.lDeg).isWithin(1e-9).of(122.93192)
        assertThat(galactic.bDeg).isWithin(1e-9).of(27.12825)
    }

    @Test
    fun galacticCentreConvertsBackToSagittarius() {
        val equatorial = galacticToEquatorial(GalacticCoordinates(0.0, 0.0))

        assertThat(equatorial.raDeg).isWithin(0.01).of(266.405)
        assertThat(equatorial.decDeg).isWithin(0.01).of(-28.936)
    }

    @Test
    fun roundTripsAcrossTheSphere() {
        for (ra in 0 until 360 step 15) {
            for (dec in -90..90 step 15) {
                val start = RaDec(ra.toDouble(), dec.toDouble())

                val back = galacticToEquatorial(equatorialToGalactic(start))

                // Compared as vectors: ra is meaningless at the poles and wraps at 360.
                assertClose(
                    back.toGeocentricVector(),
                    start.toGeocentricVector(),
                    1e-9 * DEGREES_TO_RADIANS,
                )
            }
        }
    }

    @Test
    fun vectorRotationKeepsLength() {
        val v = Vector3(3.0 * cos(1.0), 3.0 * sin(1.0), 4.0)

        val galactic = equatorialToGalactic(v)

        assertThat(galactic.length).isWithin(1e-9).of(5.0)
        assertClose(galacticToEquatorial(galactic), v)
    }

    private fun assertGalactic(
        equatorial: RaDec,
        l: Double,
        b: Double,
    ) {
        val galactic = equatorialToGalactic(equatorial)

        assertThat(galactic.lDeg).isWithin(0.01).of(l)
        assertThat(galactic.bDeg).isWithin(0.01).of(b)
    }
}
