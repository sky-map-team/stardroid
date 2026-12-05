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
import kotlin.math.min

/**
 * What the sky limit sees of a deep-sky object (sky-legibility.md §1.9, W9b). Total magnitude
 * flatters a big, diffuse object, whose light is spread over a large patch of sky, so the
 * effective magnitude adds a penalty that grows with its size.
 *
 * `effective = mag + min(CAP, K · log10(max(size_arcmin, 1)))`. Objects of an arcminute or less
 * (point-like) take no penalty. K = 1 is gentle: a 10' object is 1 mag fainter, a 100' one 2,
 * which the cap holds to 1.5. The cap keeps a huge-but-bright object (M31, M45) from vanishing
 * on a slightly hazy night; the penalty is meant to demote, not to delete.
 */
object DeepSkyVisibility {
    const val SIZE_PENALTY_PER_DECADE = 1.0
    const val MAX_SIZE_PENALTY = 1.5

    /** Null when the object has no magnitude (nothing to fade by). A null size adds no penalty. */
    fun effectiveMagnitude(
        magnitude: Double?,
        sizeArcmin: Double?,
    ): Double? {
        if (magnitude == null) return null
        if (sizeArcmin == null) return magnitude
        val penalty = SIZE_PENALTY_PER_DECADE * log10(sizeArcmin.coerceAtLeast(1.0))
        return magnitude + min(MAX_SIZE_PENALTY, penalty)
    }
}
