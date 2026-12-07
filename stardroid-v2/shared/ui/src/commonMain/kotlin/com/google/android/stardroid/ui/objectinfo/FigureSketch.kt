/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.ui.geometry.Offset
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.Vector3
import kotlin.math.abs
import kotlin.math.max

/**
 * [strokes] (J2000) as drawn in a [boxSize] square, x right and y down, at least [inset] in from
 * every edge: a gnomonic projection about the figure's centre, as the sky map's camera draws it,
 * oriented as seen looking up (north up, east left). Scaled uniformly and centred in the box.
 */
fun sketchFigure(
    strokes: List<List<RaDec>>,
    boxSize: Float,
    inset: Float,
): List<List<Offset>> {
    val vectors = strokes.map { stroke -> stroke.map { it.toGeocentricVector() } }
    val all = vectors.flatten()
    if (all.isEmpty()) return emptyList()
    // Vectors, not RA averages, so a figure across RA 0/360 doesn't wrap.
    val centre = all.reduce(Vector3::plus).normalized()
    if (centre == Vector3.ZERO) return emptyList()
    val pole = if (abs(centre.z) > NEAR_POLE) Vector3(1.0, 0.0, 0.0) else Vector3(0.0, 0.0, 1.0)
    val north = (pole - pole.projectOnto(centre)).normalized()
    val east = north cross centre
    // Constellations span well under 90 degrees, so every vertex is in front of the plane.
    val plane =
        vectors.map { stroke ->
            stroke.map { v ->
                val depth = v dot centre
                Pair(-(v dot east) / depth, -(v dot north) / depth)
            }
        }
    val points = plane.flatten()
    val minX = points.minOf { it.first }
    val maxX = points.maxOf { it.first }
    val minY = points.minOf { it.second }
    val maxY = points.maxOf { it.second }
    val extent = max(maxX - minX, maxY - minY)
    val scale = if (extent > 0.0) (boxSize - 2 * inset) / extent else 0.0
    val offsetX = boxSize / 2 - scale * (minX + maxX) / 2
    val offsetY = boxSize / 2 - scale * (minY + maxY) / 2
    return plane.map { stroke ->
        stroke.map { (x, y) ->
            Offset((offsetX + scale * x).toFloat(), (offsetY + scale * y).toFloat())
        }
    }
}

private const val NEAR_POLE = 0.999
