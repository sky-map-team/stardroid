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
 * The chart halo (sky-legibility.md §2.2): every star is ringed in the background colour, so a
 * constellation line drawn earlier stops short of it, as on a printed atlas.
 *
 * The point sprite grows by [WIDTH_DP] on each side and the fragment shader paints the disc over
 * a translucent black ring. Black is the clear colour; over the camera it is the same dark ring,
 * and night mode leaves it black. Only catalogued points (stars) get one: fixed points such as
 * satellite trails carry [PointVertices.NO_MAGNITUDE], below [MIN_MAGNITUDE].
 *
 * Golden reference for `chartHalo` in `common.glsl` and `common.metal`.
 */
object ChartHalo {
    const val WIDTH_DP = 1.25f

    /** At the star's full alpha; the ring fades with the star past the magnitude limit. */
    const val ALPHA = 0.7f

    /** Points with a magnitude above this are haloed; [PointVertices.NO_MAGNITUDE] is not. */
    const val MIN_MAGNITUDE = -1e6f

    /** The halo width in dp for a point of [magnitude] (as written to the vertex buffer). */
    fun widthDp(magnitude: Float): Float = if (magnitude > MIN_MAGNITUDE) WIDTH_DP else 0f

    /** The point sprite's diameter in dp: the disc plus a halo on each side. */
    fun spriteSizeDp(
        discSizeDp: Float,
        magnitude: Float,
    ): Float = discSizeDp + 2f * widthDp(magnitude)

    /**
     * The colour of one fragment of a haloed point, straight (not premultiplied) alpha.
     *
     * [d] is the distance from the sprite centre, 1 at the sprite's inscribed circle; the disc
     * ends at [discRadius] in the same units. [aa] is the anti-aliasing feather, also in those
     * units. [haloAlpha] is 0 for a point with no halo.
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
        // The disc over the ring, composited here so the point stays one draw call.
        val alpha = starAlpha + ring * (1f - starAlpha)
        if (alpha <= 0f) return Rgba.TRANSPARENT
        val k = starAlpha / alpha
        return Rgba(star.r * k, star.g * k, star.b * k, alpha)
    }

    private fun smoothstep(
        edge0: Float,
        edge1: Float,
        x: Float,
    ): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
