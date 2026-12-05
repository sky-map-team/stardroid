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
 * How a star's magnitude and colour index become a drawn size, brightness and tint (D12).
 *
 * Pure and backend-agnostic because every backend needs these, and this object is the **golden
 * reference** for them. `:render:gles3` and `:render:metal` bake [starSizeDp], [starBrightness]
 * and [starTint] into each vertex and evaluate [magnitudeAlpha] in the shader from a
 * uniform; the shaders' copies of [magnitudeAlpha] and the constants are checked against this
 * file by the conformance and constant-parity tests.
 *
 * [sizeDp] and [magnitudeShade] are the older two-size ramp that `:render:gles1` still uses: its
 * point drawer issues one draw call per distinct size, so a continuous ramp does not suit it.
 */
object StellarRamps {
    /** Screen size of an ordinary star, in dp. Near-constant so zoom never makes blobs. */
    const val BASE_SIZE_DP = 3f

    /** Screen size of a star at or brighter than [BRIGHT_MAGNITUDE_THRESHOLD], in dp. */
    const val BRIGHT_SIZE_DP = 5f

    /** Stars at or brighter than this magnitude get [BRIGHT_SIZE_DP]. */
    const val BRIGHT_MAGNITUDE_THRESHOLD = 1.0

    /** Magnitudes past `RenderState.magnitudeLimit` over which a star fades out, not pops. */
    const val FADE_RANGE_MAGNITUDES = 0.5

    /** Alpha floor so a fading star near the magnitude limit never fully disappears mid-fade. */
    const val FAINT_ALPHA_FLOOR = 0.15f

    /** v1 `StarAttributeCalculator.MAX_MAGNITUDE`: the shade ramp's faint end. */
    const val MAX_SHADED_MAGNITUDE = 5.6

    /** [starSizeDp] at magnitude 0. */
    private const val RAMP_SIZE_AT_ZERO_DP = 6.4

    /** How much [starSizeDp] shrinks per magnitude. */
    private const val RAMP_SIZE_DP_PER_MAGNITUDE = 0.78

    /**
     * No point is drawn smaller than this, in physical pixels, however faint. Not yet effective:
     * the point fragment shaders' feathered disc gives an off-centre 1 px sprite no coverage, so
     * floored stars vanish. No catalogue star reaches the floor at phone densities until the
     * [starSizeDp] aid or a deeper catalogue arrives.
     */
    const val MIN_POINT_SIZE_PX = 1f

    // The table in sky-legibility.md §2.1. Linear between knots, flat beyond both ends.
    private val BRIGHTNESS_KNOT_MAGNITUDES = doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0)
    private val BRIGHTNESS_KNOTS = doubleArrayOf(1.0, 0.95, 0.88, 0.78, 0.66, 0.54, 0.45)

    /**
     * The drawn diameter in dp of a star of [magnitude] (sky-legibility.md §2.1). Absolute, not
     * relative to any limit, so a given star keeps its size whatever the sky. [aid] is the
     * optical aid's gain in magnitudes (0 for eyes): the star is drawn as if [aid] magnitudes
     * brighter. Never negative; the shaders apply the pixel floor, as [pointSizePx] does.
     */
    fun starSizeDp(
        magnitude: Double,
        aid: Double = 0.0,
    ): Float {
        val m = magnitude - aid
        return (RAMP_SIZE_AT_ZERO_DP - RAMP_SIZE_DP_PER_MAGNITUDE * m).coerceAtLeast(0.0).toFloat()
    }

    /** The 0..1 brightness a star of [magnitude] is drawn at; [aid] as in [starSizeDp]. */
    fun starBrightness(
        magnitude: Double,
        aid: Double = 0.0,
    ): Float {
        val m = magnitude - aid
        val knots = BRIGHTNESS_KNOT_MAGNITUDES
        if (m <= knots.first()) return BRIGHTNESS_KNOTS.first().toFloat()
        if (m >= knots.last()) return BRIGHTNESS_KNOTS.last().toFloat()
        val i = knots.indexOfLast { it <= m }
        val t = (m - knots[i]) / (knots[i + 1] - knots[i])
        return (BRIGHTNESS_KNOTS[i] + (BRIGHTNESS_KNOTS[i + 1] - BRIGHTNESS_KNOTS[i]) * t).toFloat()
    }

    /** A point's drawn size in physical pixels; the shaders' `gl_PointSize`/`point_size`. */
    fun pointSizePx(
        sizeDp: Float,
        density: Float,
    ): Float = maxOf(sizeDp * density, MIN_POINT_SIZE_PX)

    /** GLES1's two-size ramp: the drawn diameter in dp for a star of [magnitude]. */
    fun sizeDp(magnitude: Double): Float =
        if (magnitude <= BRIGHT_MAGNITUDE_THRESHOLD) BRIGHT_SIZE_DP else BASE_SIZE_DP

    /**
     * v1 `StarAttributeCalculator.getColor`'s brightness ramp: full at magnitude ≤ 0, falling
     * linearly by `mag / (5.6 + 3)`. v1's data cap made anything fainter than 5.6 vanish; v2
     * catalogs may carry fainter stars, so the shade clamps at the cap's value (~0.35) instead.
     */
    fun magnitudeShade(magnitude: Double): Float {
        val m = magnitude.coerceIn(0.0, MAX_SHADED_MAGNITUDE)
        return (1.0 - m / (MAX_SHADED_MAGNITUDE + 3.0)).toFloat()
    }

    /** 1.0 within the limit, fading to [FAINT_ALPHA_FLOOR]..0 over [FADE_RANGE_MAGNITUDES]. */
    fun magnitudeAlpha(
        magnitude: Double,
        magnitudeLimit: Double?,
    ): Float {
        if (magnitudeLimit == null) return 1f
        val overshoot = magnitude - magnitudeLimit
        if (overshoot <= 0.0) return 1f
        if (overshoot >= FADE_RANGE_MAGNITUDES) return 0f
        val t = (1.0 - overshoot / FADE_RANGE_MAGNITUDES).toFloat()
        return FAINT_ALPHA_FLOOR + (1f - FAINT_ALPHA_FLOOR) * t
    }

    /** At or fainter than this magnitude a star's tint is plain white. */
    const val TINT_FAINT_MAGNITUDE = 4.5

    /** At or brighter than this magnitude a star carries its full B−V tint. */
    const val TINT_FULL_MAGNITUDE = 1.0

    /**
     * The colour a star of [magnitude] is tinted by its B−V [colorIndex] (sky-legibility.md §3),
     * multiplied into [starBrightness]. A missing index is white.
     *
     * Saturation follows brightness: full at [TINT_FULL_MAGNITUDE], none at
     * [TINT_FAINT_MAGNITUDE], because the eye sees no colour in faint stars. A tint is never
     * brighter than white (Rec. 601 luminance, the weights night mode uses), and is never scaled
     * up to match it: brightening clips the strong channel and washes the colour out.
     */
    fun starTint(
        colorIndex: Double?,
        magnitude: Double,
    ): Rgba {
        if (colorIndex == null) return Rgba.WHITE
        val saturation = smoothstep(TINT_FAINT_MAGNITUDE, TINT_FULL_MAGNITUDE, magnitude)
        if (saturation == 0f) return Rgba.WHITE
        val tint = lerp(Rgba.WHITE, colorForIndex(colorIndex), saturation)
        val scale = minOf(1f, 1f / luminance(tint))
        return Rgba(tint.r * scale, tint.g * scale, tint.b * scale)
    }

    /** A star's baked colour: [starTint] scaled by [starBrightness], opaque. */
    fun starColor(
        colorIndex: Double?,
        magnitude: Double,
    ): Rgba {
        val shade = starBrightness(magnitude)
        val tint = starTint(colorIndex, magnitude)
        return Rgba(tint.r * shade, tint.g * shade, tint.b * shade)
    }

    /** Rec. 601 luma: the shaders' `applyNightMode` weights. */
    fun luminance(color: Rgba): Float = 0.299f * color.r + 0.587f * color.g + 0.114f * color.b

    /**
     * The fully saturated B−V ramp, blue → white → orange-red, before [starTint] fades and
     * normalises it. B−V outside roughly [-0.4, 2.0] is astrophysically rare, so the ramp clamps
     * there.
     */
    fun colorForIndex(colorIndex: Double): Rgba {
        val t = ((colorIndex + 0.4) / 2.4).coerceIn(0.0, 1.0)
        return if (t < 0.5) {
            lerp(BLUE_END, Rgba.WHITE, (t / 0.5).toFloat())
        } else {
            lerp(Rgba.WHITE, RED_END, ((t - 0.5) / 0.5).toFloat())
        }
    }

    /** The blue-hot end of the B−V ramp. */
    val BLUE_END = Rgba(0.64f, 0.78f, 1f)

    /** The red-cool end of the B−V ramp. */
    val RED_END = Rgba(1f, 0.6f, 0.26f)

    // 0 at edge0, 1 at edge1, smooth between; edge0 > edge1 is allowed (GLSL's smoothstep).
    private fun smoothstep(
        edge0: Double,
        edge1: Double,
        x: Double,
    ): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
        return (t * t * (3 - 2 * t)).toFloat()
    }

    private fun lerp(
        a: Rgba,
        b: Rgba,
        t: Float,
    ): Rgba =
        Rgba(
            r = a.r + (b.r - a.r) * t,
            g = a.g + (b.g - a.g) * t,
            b = a.b + (b.b - a.b) * t,
            a = a.a + (b.a - a.a) * t,
        )
}
