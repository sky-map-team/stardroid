/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.math.Vector3
import kotlin.math.asin

/**
 * "Dim toward the horizon" (sky-legibility.md §1.1, W7): extinction and skyglow lower the limit
 * by up to [MAX_PENALTY_MAGNITUDES] in the last [ONSET_ALTITUDE_DEG] above the horizon. Golden
 * reference for `horizonPenalty` in `common.glsl`/`common.metal`; labels use [limit] directly.
 */
object HorizonDimming {
    const val MAX_PENALTY_MAGNITUDES = 1.5
    const val ONSET_ALTITUDE_DEG = 15.0

    /**
     * Magnitudes taken off the limit at [altitudeDeg]. Quadratic, so it starts gently at the onset
     * and steepens toward the horizon as airmass does. Below the horizon it stays at the maximum.
     */
    fun penalty(altitudeDeg: Double): Double {
        val t = (1.0 - altitudeDeg / ONSET_ALTITUDE_DEG).coerceIn(0.0, 1.0)
        return MAX_PENALTY_MAGNITUDES * t * t
    }

    /** [zenith] must be a unit vector ([activeZenith] gives one); [direction] need not be. */
    fun penalty(
        direction: Vector3,
        zenith: Vector3,
    ): Double {
        val sinAltitude = (direction.normalized() dot zenith).coerceIn(-1.0, 1.0)
        return penalty(asin(sinAltitude) * RADIANS_TO_DEGREES)
    }

    /**
     * The unit zenith to dim toward, or null when the term is off: no zenith, or no limit to
     * lower. Normalized here so [penalty] can take a plain dot product, as the shaders do.
     */
    fun activeZenith(state: RenderState): Vector3? =
        state.horizonZenith?.takeIf { state.magnitudeLimit != null }?.normalized()

    /** The limit in [direction]: [magnitudeLimit] lowered by the horizon term when [zenith] is set. */
    fun limit(
        magnitudeLimit: Double?,
        direction: Vector3,
        zenith: Vector3?,
    ): Double? {
        if (magnitudeLimit == null || zenith == null) return magnitudeLimit
        return magnitudeLimit - penalty(direction, zenith)
    }
}
