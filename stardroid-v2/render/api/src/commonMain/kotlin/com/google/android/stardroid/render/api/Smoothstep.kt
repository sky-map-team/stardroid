/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

/**
 * GLSL's `smoothstep`. Unlike GLSL it accepts `edge0 > edge1` (descending, as
 * [GroundRamp.coverage] uses), because the division flips the sense before clamping.
 */
internal fun smoothstep(
    edge0: Double,
    edge1: Double,
    x: Double,
): Double {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)
}

/** [smoothstep] for Float inputs, evaluated in Double and narrowed once. */
internal fun smoothstep(
    edge0: Float,
    edge1: Float,
    x: Float,
): Float = smoothstep(edge0.toDouble(), edge1.toDouble(), x.toDouble()).toFloat()
