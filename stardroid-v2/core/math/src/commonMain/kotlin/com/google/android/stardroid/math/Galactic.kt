/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.math

import kotlin.math.cos
import kotlin.math.sin

/**
 * A direction in galactic coordinates, in degrees: longitude [lDeg] from the galactic centre,
 * latitude [bDeg] from the galactic equator. Conversions return [lDeg] in [0, 360).
 */
data class GalacticCoordinates(val lDeg: Double, val bDeg: Double)

// The IAU 1958 system expressed in J2000: the north galactic pole, and the galactic longitude of
// the north celestial pole.
private val NORTH_GALACTIC_POLE = RaDec(192.85948, 27.12825)
private const val NCP_LONGITUDE_DEG = 122.93192

/** Takes a geocentric equatorial (J2000) vector to the galactic frame: x the centre, z the pole. */
private val GALACTIC_FROM_EQUATORIAL: Matrix3 =
    run {
        val pole = NORTH_GALACTIC_POLE.toGeocentricVector()
        val towardNcp = (Vector3.UNIT_Z - Vector3.UNIT_Z.projectOnto(pole)).normalized()
        val ahead = pole cross towardNcp
        val ncpL = NCP_LONGITUDE_DEG * DEGREES_TO_RADIANS
        Matrix3.fromVectors(
            towardNcp * cos(ncpL) - ahead * sin(ncpL),
            towardNcp * sin(ncpL) + ahead * cos(ncpL),
            pole,
            columnVectors = false,
        )
    }

private val EQUATORIAL_FROM_GALACTIC: Matrix3 = GALACTIC_FROM_EQUATORIAL.transposed()

/** Rotates a geocentric equatorial (J2000) vector into the galactic frame. */
fun equatorialToGalactic(equatorial: Vector3): Vector3 = GALACTIC_FROM_EQUATORIAL * equatorial

/** Rotates a galactic-frame vector into geocentric equatorial (J2000) coordinates. */
fun galacticToEquatorial(galactic: Vector3): Vector3 = EQUATORIAL_FROM_GALACTIC * galactic

fun equatorialToGalactic(equatorial: RaDec): GalacticCoordinates {
    // Galactic l/b are the same spherical angles as ra/dec, in the rotated frame.
    val (l, b) =
        RaDec.fromGeocentricVector(equatorialToGalactic(equatorial.toGeocentricVector()))
    return GalacticCoordinates(l, b)
}

fun galacticToEquatorial(galactic: GalacticCoordinates): RaDec =
    RaDec.fromGeocentricVector(
        galacticToEquatorial(RaDec(galactic.lDeg, galactic.bDeg).toGeocentricVector()),
    )
