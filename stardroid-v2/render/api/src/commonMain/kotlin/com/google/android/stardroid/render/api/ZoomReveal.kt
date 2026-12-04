/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import kotlin.math.log10

/**
 * "Reveal fainter stars when zoomed in" (sky-legibility.md §1.8, W8): below [ONSET_FOV_DEG] the
 * limit rises by up to [MAX_BONUS_MAGNITUDES], full at [FULL_FOV_DEG] and narrower. The bonus
 * depends only on the camera, so backends add it to the scalar limit on the CPU and feed that
 * through the existing limit uniform; there is no shader copy to keep in step.
 *
 * Order: zoom bonus first, giving the frame's limit; [HorizonDimming] then subtracts its
 * per-direction penalty from that. Both are additive, so the order is a convention, but it fixes
 * what "limit" means to labels and shaders alike. With no limit (slider at "show everything")
 * neither term applies.
 */
object ZoomReveal {
    const val MAX_BONUS_MAGNITUDES = 1.5
    const val ONSET_FOV_DEG = 30.0
    const val FULL_FOV_DEG = 3.0

    /**
     * Magnitudes added at [fovDeg]. Linear in log(fov), since pinch zoom is multiplicative, then
     * eased (smoothstep) so it starts and ends gently.
     */
    fun bonus(fovDeg: Double): Double {
        if (fovDeg >= ONSET_FOV_DEG) return 0.0
        val t =
            (log10(ONSET_FOV_DEG / fovDeg.coerceAtLeast(FULL_FOV_DEG)) / DECADES).coerceIn(
                0.0,
                1.0,
            )
        return MAX_BONUS_MAGNITUDES * t * t * (3.0 - 2.0 * t)
    }

    /** [magnitudeLimit] raised by [bonus] when [enabled]; null (no limit) stays null. */
    fun limit(
        magnitudeLimit: Double?,
        enabled: Boolean,
        fovDeg: Double,
    ): Double? {
        if (magnitudeLimit == null || !enabled) return magnitudeLimit
        return magnitudeLimit + bonus(fovDeg)
    }

    private val DECADES = log10(ONSET_FOV_DEG / FULL_FOV_DEG)
}
