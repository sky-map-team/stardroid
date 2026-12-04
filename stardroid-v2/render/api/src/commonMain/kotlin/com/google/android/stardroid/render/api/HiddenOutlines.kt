/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import kotlin.math.max
import kotlin.math.min

/**
 * "Show hidden objects as faint outlines" (sky-legibility.md §1.7, §1.9, W9): a star past the
 * magnitude limit is drawn as a hollow ring at [ALPHA], like a chart's "fainter than" key.
 * Golden reference for `hiddenOutline*` in `common.glsl`/`common.metal`.
 *
 * Bounded, not the whole catalogue: a star gets a ring only within [BAND_MAGNITUDES] past the
 * disc's fade ([StellarRamps.FADE_RANGE_MAGNITUDES] past the limit). The ring fades in as the disc
 * fades out and fades away over one fade range at the band's far edge; fainter stars get none.
 * The GPU clips the rest to the view.
 */
object HiddenOutlines {
    const val ALPHA = 0.3f

    /** How far past the disc's fade the rings reach. */
    const val BAND_MAGNITUDES = 1.5f

    /** Ring diameter and stroke width, dp. A star's own disc is 2 dp or less out here. */
    const val SIZE_DP = 7f
    const val STROKE_DP = 1f

    /**
     * The magnitude [PointAppearance.Ring] points carry. Far below [PointVertices.NO_MAGNITUDE],
     * so the shader tells a fixed ring from a fixed dot.
     */
    const val RING_MAGNITUDE = -2e9f

    /** Alpha of the ring for a star of [magnitude] under [limit] (null: no limit, no rings). */
    fun alpha(
        magnitude: Float,
        limit: Float?,
    ): Float {
        if (limit == null) return 0f
        val fade = StellarRamps.FADE_RANGE_MAGNITUDES.toFloat()
        val overshoot = magnitude - limit
        val rampIn = (overshoot / fade).coerceIn(0f, 1f)
        val rampOut = ((fade + BAND_MAGNITUDES - overshoot) / fade).coerceIn(0f, 1f)
        return ALPHA * min(rampIn, rampOut)
    }

    /** Sprite diameter in px: the ring needs room a faint star's own sprite lacks. */
    fun spritePx(
        pointPx: Float,
        density: Float,
    ): Float = max(pointPx, SIZE_DP * density)

    /** Inner radius of the stroke, in the sprite's [0, 1] radial units. */
    fun innerRadius(
        spritePx: Float,
        density: Float,
    ): Float = 1f - 2f * STROKE_DP * density / spritePx

    /**
     * One fragment, straight alpha: the hollow ring ([ring]'s colour and alpha) over [base].
     * [d] is 1 at the sprite's inscribed circle; [aa] is the feather in the same units.
     */
    fun fragment(
        base: Rgba,
        ring: Rgba,
        d: Float,
        innerRadius: Float,
        aa: Float,
    ): Rgba {
        val coverage =
            (1f - smoothstep(1f - aa, 1f, d)) * smoothstep(innerRadius - aa, innerRadius, d)
        val ringAlpha = ring.a * coverage
        val alpha = ringAlpha + base.a * (1f - ringAlpha)
        if (alpha <= 0f) return Rgba.TRANSPARENT
        val k = ringAlpha / alpha
        val baseK = base.a * (1f - ringAlpha) / alpha
        return Rgba(
            ring.r * k + base.r * baseK,
            ring.g * k + base.g * baseK,
            ring.b * k + base.b * baseK,
            alpha,
        )
    }

    private fun smoothstep(
        edge0: Float,
        edge1: Float,
        x: Float,
    ): Float = GroundRamp.smoothstep(edge0.toDouble(), edge1.toDouble(), x.toDouble()).toFloat()
}
