/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.Vector3

/**
 * The magnitude-limit fade for things that are not star points: planet and DSO images and icons
 * (sky-legibility.md §1.9, W9b). Computed on the CPU per object per frame and handed to the
 * backend as a plain alpha, so GLES3 and Metal share this one function and need no per-vertex
 * magnitude. Stars keep the shader path; this is the same ramp ([StellarRamps.magnitudeAlpha])
 * with the same horizon dimming ([HorizonDimming.limit]).
 */
object ObjectFade {
    /** 1 for an object with no [magnitude] or when there is no limit. */
    fun alpha(
        magnitude: Double?,
        direction: Vector3,
        magnitudeLimit: Double?,
        zenith: Vector3?,
    ): Float {
        if (magnitude == null) return 1f
        return StellarRamps.magnitudeAlpha(
            magnitude,
            HorizonDimming.limit(magnitudeLimit, direction, zenith),
        )
    }
}
