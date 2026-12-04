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
 * The first-magnitude glow (sky-legibility.md §2.3): a faint soft halo around the 23 brightest
 * stars and the bright planets. Golden reference for `firstMagnitudeGlow*` and `pointSprite` in
 * `common.glsl`/`common.metal`.
 *
 * Sizes are in sprite units, 1 at the sprite's inscribed circle, as in [ChartHalo.fragment].
 *
 * A planet's glow ([PointAppearance.Glow]) sits under its image and is sized from magnitude, so
 * an exaggerated planet disc hides it; it shows only near true size. Intended (§2.3).
 */
object FirstMagnitudeGlow {
    /** Strictly brighter than this glows: the traditional first magnitude, 23 stars. */
    const val MAX_MAGNITUDE = 1.5f

    /** The glow's diameter over the star disc's. */
    const val DIAMETER_RATIO = 2.5f

    /** Peak alpha, at the disc's edge. */
    const val ALPHA = 0.25f

    /** Fixed points carry [PointVertices.NO_MAGNITUDE], so they never glow. */
    fun applies(magnitude: Float): Boolean =
        magnitude > ChartHalo.MIN_MAGNITUDE && magnitude < MAX_MAGNITUDE

    /** 1 or 0: the user's switch, and never in night mode (§8.3). */
    fun strength(state: RenderState): Float =
        if (state.firstMagnitudeGlow && !state.nightMode) 1f else 0f

    /** The glow's peak alpha for a point whose magnitude fade is [magnitudeAlpha]. */
    fun alpha(
        magnitude: Float,
        magnitudeAlpha: Float,
        strength: Float,
    ): Float = if (applies(magnitude)) ALPHA * magnitudeAlpha * strength else 0f

    /** The sprite's diameter in px: the haloed disc, grown to the glow when there is one. */
    fun spritePx(
        discPx: Float,
        ringPx: Float,
        glowAlpha: Float,
    ): Float = if (glowAlpha > 0f) maxOf(ringPx, DIAMETER_RATIO * discPx) else ringPx

    /**
     * The glow's alpha at [d]: zero at the centre, rising to [glowAlpha] at the disc's edge
     * [discRadius] and falling to zero at the sprite's. Clear at the centre so a glow-only point
     * ([PointAppearance.Glow]) does not veil the planet drawn under it.
     */
    fun profile(
        glowAlpha: Float,
        d: Float,
        discRadius: Float,
    ): Float = glowAlpha * smoothstep(0f, discRadius, d) * (1f - smoothstep(discRadius, 1f, d))

    /**
     * One point-sprite fragment, straight alpha: the chart-halo disc and ring over the glow.
     * [discRadius] and [ringRadius] are the disc's and the ring's outer radii; without a glow
     * the ring fills the sprite, so [ringRadius] is 1 and this is exactly [ChartHalo.fragment].
     */
    fun fragment(
        star: Rgba,
        haloAlpha: Float,
        glowAlpha: Float,
        d: Float,
        discRadius: Float,
        ringRadius: Float,
        aa: Float,
    ): Rgba {
        val top =
            ChartHalo.fragment(
                star,
                haloAlpha,
                d / ringRadius,
                discRadius / ringRadius,
                aa / ringRadius,
            )
        val glow = profile(glowAlpha, d, discRadius)
        val alpha = top.a + glow * (1f - top.a)
        if (alpha <= 0f) return Rgba.TRANSPARENT
        val g = glow * (1f - top.a) / alpha
        val t = top.a / alpha
        return Rgba(
            top.r * t + star.r * g,
            top.g * t + star.g * g,
            top.b * t + star.b * g,
            alpha,
        )
    }

    private fun smoothstep(
        edge0: Float,
        edge1: Float,
        x: Float,
    ): Float = GroundRamp.smoothstep(edge0.toDouble(), edge1.toDouble(), x.toDouble()).toFloat()
}
