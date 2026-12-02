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

    /** At and below this solar altitude (nautical dusk) the sky is dark: the full ring. */
    const val DARK_SKY_SUN_ALTITUDE_DEG = -12.0

    /** At and above this one the sky is lit and a black ring would read as a dark rim: none. */
    const val LIT_SKY_SUN_ALTITUDE_DEG = -6.0

    /**
     * How much of the ring to draw, 0 to 1: it multiplies the ring's alpha and nothing else. Full
     * wherever no sky dome is drawn behind the stars — Sky coloring off, night mode, and over the
     * camera, which is where the dark ring helps most — and otherwise fading out through twilight
     * as the dome brightens.
     */
    fun strength(state: RenderState): Float {
        val gradient = state.skyGradient
        if (gradient == null || state.nightMode || state.transparentBackground) return 1f
        return strength(gradient.sunAltitudeDeg)
    }

    fun strength(sunAltitudeDeg: Double): Float =
        GroundRamp
            .smoothstep(LIT_SKY_SUN_ALTITUDE_DEG, DARK_SKY_SUN_ALTITUDE_DEG, sunAltitudeDeg)
            .toFloat()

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
