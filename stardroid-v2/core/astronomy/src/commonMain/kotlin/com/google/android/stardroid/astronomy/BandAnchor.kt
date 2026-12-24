/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.astronomy

import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.math.GalacticCoordinates
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.math.galacticToEquatorial
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val PROFILE_SIZE = 72
private const val PROFILE_STEP_DEG = 5

/**
 * Where to point for a band across the sky (sky-legibility.md §6.2): the point on its centre
 * line with the most brightness × sin(altitude), sampled every degree. Never below the horizon
 * while some of the line is above it.
 *
 * @param pole the pole of the great circle that is the band's centre line, J2000.
 * @param profile 72 non-negative brightnesses, one per 5° of longitude along the line, or null
 *   for an even band. Longitude is counted around [pole] from the point nearest the galactic
 *   centre, so on the galactic equator it is galactic longitude.
 * @param frame the observer's horizon at the time in question.
 */
fun anchor(
    pole: RaDec,
    profile: DoubleArray?,
    frame: LocalFrame,
): RaDec {
    require(profile == null || profile.size == PROFILE_SIZE) {
        "A band profile has $PROFILE_SIZE values, not ${profile?.size}"
    }
    val axis = pole.toGeocentricVector()
    val galacticCentre = galacticToEquatorial(GalacticCoordinates(0.0, 0.0)).toGeocentricVector()
    val start = (galacticCentre - galacticCentre.projectOnto(axis)).normalized()
    val quarter = axis cross start

    val samples =
        (0 until 360).map { longitude ->
            val angle = longitude * DEGREES_TO_RADIANS
            val direction = start * cos(angle) + quarter * sin(angle)
            val brightness = profile?.get(longitude / PROFILE_STEP_DEG) ?: 1.0
            val sinAltitude = direction dot frame.up
            Sample(direction, brightness * max(sinAltitude, 0.0), sinAltitude)
        }
    // Altitude breaks the tie when nothing that is up has any brightness.
    val best = samples.maxWith(compareBy<Sample> { it.score }.thenBy { it.sinAltitude })
    return RaDec.fromGeocentricVector(best.direction)
}

private class Sample(
    val direction: Vector3,
    val score: Double,
    val sinAltitude: Double,
)
