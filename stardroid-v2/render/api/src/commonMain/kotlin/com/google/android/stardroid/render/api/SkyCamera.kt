/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.Matrix3
import com.google.android.stardroid.math.Vector3
import kotlin.math.abs

/**
 * The per-frame view onto the celestial sphere. The eye sits at the sphere's centre, so there is no
 * position — only orientation and field of view.
 *
 * [fovDeg] is the full field of view across the **shorter** viewport side (the vertical FOV in
 * landscape), so zoom reads the same in portrait and landscape; the longer side's FOV derives
 * from the aspect ([Viewport.aspect]). A [SkyCamera] alone does not determine where a point lands
 * on screen — it lacks the screen; the backend supplies the missing half via its [Viewport] (D21).
 * See [SkyProjection].
 *
 * [groundToSky] carries the observer's ground frame with the camera (#1586), so a backend draws
 * [SceneFrame.GROUND] scenes from the same snapshot as everything else and the horizon can never
 * lag the camera when time jumps. See [GroundFrame].
 */
data class SkyCamera(
    /** Unit vector, celestial coordinates: the direction the camera looks. */
    val lineOfSight: Vector3,
    /** Unit vector, perpendicular to [lineOfSight]: the screen-up direction. */
    val up: Vector3,
    val fovDeg: Double,
    /**
     * Rotation taking ground-frame vectors ([GroundFrame]: x east, y north, z up) to celestial
     * ones, for the same instant as [lineOfSight] and [up]. Null when nobody knows where the
     * observer is (a test scene); [SceneFrame.GROUND] scenes are then not drawn.
     */
    val groundToSky: Matrix3? = null,
) {
    init {
        require(fovDeg > 0.0 && fovDeg < 180.0) { "fovDeg must be in (0, 180), got $fovDeg" }
        require((lineOfSight cross up).length2 >= 1e-12) {
            "lineOfSight and up must not be collinear"
        }
        // A reflection (a north/east/up basis in the wrong order) would mirror the ground scenes,
        // and anything not orthonormal would make skyToGround (a transpose) the wrong inverse.
        require(groundToSky == null || groundToSky.isRotation()) {
            "groundToSky must be a rotation, got $groundToSky"
        }
    }

    /** The observer's zenith in celestial coordinates, or null without a [groundToSky]. */
    val zenith: Vector3?
        get() = groundToSky?.let { Vector3(it.xz, it.yz, it.zz) }

    /** The inverse of [groundToSky]: celestial vectors into the ground frame. */
    val skyToGround: Matrix3?
        get() = groundToSky?.transposed()
}

// Orthonormal rows and a positive determinant. Allocation-free: init runs on every copy().
private fun Matrix3.isRotation(): Boolean =
    near1(xx * xx + xy * xy + xz * xz) &&
        near1(yx * yx + yy * yy + yz * yz) &&
        near1(zx * zx + zy * zy + zz * zz) &&
        abs(xx * yx + xy * yy + xz * yz) < ROTATION_TOL &&
        abs(xx * zx + xy * zy + xz * zz) < ROTATION_TOL &&
        abs(yx * zx + yy * zy + yz * zz) < ROTATION_TOL &&
        determinant > 0.0

private fun near1(v: Double) = abs(v - 1.0) < ROTATION_TOL

private const val ROTATION_TOL = 1e-6
