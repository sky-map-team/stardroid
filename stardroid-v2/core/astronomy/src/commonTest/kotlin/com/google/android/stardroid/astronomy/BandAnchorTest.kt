/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.astronomy

import com.google.android.stardroid.math.GalacticCoordinates
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.equatorialToGalactic
import com.google.android.stardroid.math.galacticToEquatorial
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.hours

class BandAnchorTest {
    private val galacticPole = RaDec(192.85948, 27.12825)

    // Cygnus (RA ~308°) is near the meridian in August and near lower culmination in February.
    private val cygnusUp = Instant.parse("2026-08-15T23:00:00Z")
    private val cygnusDown = Instant.parse("2026-02-14T23:00:00Z")
    private val north = LatLong(35.0, 0.0)
    private val south = LatLong(-35.0, 0.0)

    /** Even, apart from a bright patch in the 80°–85° bin. */
    private val cygnusProfile = DoubleArray(72) { if (it == 16) 5.0 else 1.0 }

    @Test
    fun evenBandAnchorsAtItsHighestPoint() {
        for (latitude in listOf(-89.0, -60.0, -35.0, 0.0, 35.0, 60.0, 89.0)) {
            for (hour in 0 until 24) {
                val frame = SkyModel.localFrame(cygnusUp + hour.hours, LatLong(latitude, 0.0))

                val anchor = anchor(galacticPole, null, frame)

                assertOnGalacticEquator(anchor)
                assertHighestPoint(anchor, frame)
            }
        }
    }

    @Test
    fun brightPatchWinsWhenWellUp() {
        val frame = SkyModel.localFrame(cygnusUp, north)

        val anchor = anchor(galacticPole, cygnusProfile, frame)

        assertInPatch(anchor)
    }

    @Test
    fun brightPatchBelowTheHorizonLeavesTheHighestPoint() {
        for (location in listOf(north, south)) {
            val frame = SkyModel.localFrame(cygnusDown, location)

            val anchor = anchor(galacticPole, cygnusProfile, frame)

            assertHighestPoint(anchor, frame)
        }
    }

    @Test
    fun brightPatchLowInTheSouthernSkyStillBeatsAHigherFaintStretch() {
        val frame = SkyModel.localFrame(cygnusUp - 1.hours, south)

        val anchor = anchor(galacticPole, cygnusProfile, frame)

        assertInPatch(anchor)
    }

    @Test
    fun staysAboveTheHorizonWhenEverythingUpIsDark() {
        val frame = SkyModel.localFrame(cygnusDown, north)
        val onlyCygnus = DoubleArray(72) { if (it == 16) 1.0 else 0.0 }

        val anchor = anchor(galacticPole, onlyCygnus, frame)

        assertHighestPoint(anchor, frame)
    }

    @Test
    fun bandLyingOnTheHorizonStillGivesAPointOnIt() {
        // The galactic pole at the zenith or nadir puts the whole equator on the horizon.
        for (sign in listOf(1.0, -1.0)) {
            val lst = if (sign > 0) galacticPole.raDeg else galacticPole.raDeg - 180.0
            val location =
                LatLong(sign * galacticPole.decDeg, lst - meanSiderealTimeDeg(cygnusUp, 0.0))
            val frame = SkyModel.localFrame(cygnusUp, location)

            val anchor = anchor(galacticPole, cygnusProfile, frame)

            assertOnGalacticEquator(anchor)
            assertThat(altitudeOf(anchor, frame)).isWithin(1e-6).of(0.0)
        }
    }

    @Test
    fun lastProfileValueCoversTheStretchBeforeTheGalacticCentre() {
        val frame = SkyModel.localFrame(cygnusUp - 1.hours, south)
        val profile = DoubleArray(72) { if (it == 71) 5.0 else 1.0 }

        val anchor = anchor(galacticPole, profile, frame)

        assertThat(equatorialToGalactic(anchor).lDeg).isIn(354.999..360.0)
    }

    @Test
    fun followsAnyGreatCircle() {
        val frame = SkyModel.localFrame(cygnusUp, north)
        val eclipticPole = RaDec(270.0, 66.561)

        val anchor = anchor(eclipticPole, null, frame)

        val offCircle = anchor.toGeocentricVector() dot eclipticPole.toGeocentricVector()
        assertThat(offCircle).isWithin(1e-9).of(0.0)
    }

    @Test
    fun rejectsAProfileOfTheWrongLength() {
        val frame = SkyModel.localFrame(cygnusUp, north)

        assertFailsWith<IllegalArgumentException> {
            anchor(galacticPole, DoubleArray(71), frame)
        }
    }

    @Test
    fun rejectsNegativeOrNonFiniteBrightness() {
        val frame = SkyModel.localFrame(cygnusUp, north)

        for (bad in listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val profile = DoubleArray(72) { if (it == 0) bad else 1.0 }

            assertFailsWith<IllegalArgumentException> { anchor(galacticPole, profile, frame) }
        }
    }

    @Test
    fun rejectsAPoleAtTheGalacticCentreOrAnticentre() {
        val frame = SkyModel.localFrame(cygnusUp, north)

        for (longitude in listOf(0.0, 180.0)) {
            val pole = galacticToEquatorial(GalacticCoordinates(longitude, 0.0))

            assertFailsWith<IllegalArgumentException> { anchor(pole, null, frame) }
        }
    }

    // The bin's edges, with room for the rounding of converting back to galactic longitude.
    private fun assertInPatch(position: RaDec) {
        assertThat(equatorialToGalactic(position).lDeg).isIn(79.999..85.001)
    }

    private fun assertOnGalacticEquator(position: RaDec) {
        assertThat(abs(equatorialToGalactic(position).bDeg)).isLessThan(1e-6)
    }

    private fun altitudeOf(
        position: RaDec,
        frame: LocalFrame,
    ) = frame.azAlt(position.toGeocentricVector()).altitudeDeg

    /** The circle tops out at 90° minus its tilt; 1° sampling lands within 0.5° of that. */
    private fun assertHighestPoint(
        position: RaDec,
        frame: LocalFrame,
    ) {
        val poleUp = galacticPole.toGeocentricVector() dot frame.up
        val highest = asin(sqrt(1.0 - poleUp * poleUp)) * RADIANS_TO_DEGREES
        assertThat(altitudeOf(position, frame)).isWithin(0.5).of(highest)
    }
}
