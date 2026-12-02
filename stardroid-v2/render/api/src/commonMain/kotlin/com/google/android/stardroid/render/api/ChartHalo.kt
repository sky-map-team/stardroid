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
 * The chart halo (sky-legibility.md §2.2): a translucent black ring around each star, so lines
 * drawn before it stop short. Golden reference for `chartHalo` in `common.glsl`/`common.metal`.
 */
object ChartHalo {
    const val WIDTH_DP = 1.25f

    /**
     * At the star's full alpha. Over the camera (transparent background) the framebuffer's alpha
     * is blended with the same SRC_ALPHA factor, so the ring ends up at 0.7² = 49% there.
     */
    const val ALPHA = 0.7f

    /** Stars are haloed; fixed points carry [PointVertices.NO_MAGNITUDE], far below this. */
    const val MIN_MAGNITUDE = -1e6f

    fun widthDp(magnitude: Float): Float = if (magnitude > MIN_MAGNITUDE) WIDTH_DP else 0f

    fun spriteSizeDp(
        discSizeDp: Float,
        magnitude: Float,
    ): Float = discSizeDp + 2f * widthDp(magnitude)

    /**
     * One fragment, straight alpha: the disc composited over the ring. [d] is 1 at the sprite's
     * inscribed circle; [discRadius] and the feather [aa] are in the same units.
     */
    fun fragment(
        star: Rgba,
        haloAlpha: Float,
        d: Float,
        discRadius: Float,
        aa: Float,
    ): Rgba {
        val disc = 1f - smoothstep(discRadius - aa, discRadius, d)
        val ring = (1f - smoothstep(1f - aa, 1f, d)) * haloAlpha
        val starAlpha = star.a * disc
        val alpha = starAlpha + ring * (1f - starAlpha)
        if (alpha <= 0f) return Rgba.TRANSPARENT
        val k = starAlpha / alpha
        return Rgba(star.r * k, star.g * k, star.b * k, alpha)
    }

    private fun smoothstep(
        edge0: Float,
        edge1: Float,
        x: Float,
    ): Float = GroundRamp.smoothstep(edge0.toDouble(), edge1.toDouble(), x.toDouble()).toFloat()
}
