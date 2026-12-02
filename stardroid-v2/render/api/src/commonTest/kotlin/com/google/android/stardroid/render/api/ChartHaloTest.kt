/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class ChartHaloTest {
    private val star = Rgba(0.9f, 0.8f, 0.7f)

    // A 3 dp star with its halo: the disc ends at 3 / 5.5 of the sprite radius.
    private val discRadius = 3f / ChartHalo.spriteSizeDp(3f, magnitude = 4f)
    private val aa = 0.02f

    private fun at(
        d: Float,
        color: Rgba = star,
        haloAlpha: Float = ChartHalo.ALPHA,
    ) = ChartHalo.fragment(color, haloAlpha, d, discRadius, aa)

    @Test
    fun theHaloIsWithinTheDesignedWidthAndOpacity() {
        // sky-legibility.md §2.2: a 1–1.5 dp ring at about 70% alpha.
        assertThat(ChartHalo.WIDTH_DP).isAtLeast(1f)
        assertThat(ChartHalo.WIDTH_DP).isAtMost(1.5f)
        assertThat(ChartHalo.ALPHA).isWithin(0.05f).of(0.7f)
    }

    @Test
    fun starsAreHaloedAndFixedPointsAreNot() {
        assertThat(ChartHalo.spriteSizeDp(3f, magnitude = 5f)).isWithin(1e-6f).of(5.5f)
        // The Sun is the brightest magnitude anything carries.
        assertThat(ChartHalo.widthDp(-26.7f)).isEqualTo(ChartHalo.WIDTH_DP)
        assertThat(ChartHalo.widthDp(PointVertices.NO_MAGNITUDE)).isEqualTo(0f)
        assertThat(ChartHalo.spriteSizeDp(4f, PointVertices.NO_MAGNITUDE)).isEqualTo(4f)
    }

    @Test
    fun theDiscIsTheStarAndTheRingIsTranslucentBlack() {
        assertThat(at(0f)).isEqualTo(star)
        val ring = at((discRadius + 1f) / 2f)
        assertThat(ring.r).isEqualTo(0f)
        assertThat(ring.g).isEqualTo(0f)
        assertThat(ring.b).isEqualTo(0f)
        assertThat(ring.a).isWithin(1e-6f).of(ChartHalo.ALPHA)
        assertThat(at(1.01f).a).isEqualTo(0f)
    }

    @Test
    fun theRingFadesWithTheStar() {
        // A star fading past the magnitude limit must not leave its halo behind.
        val fading = star.copy(a = 0.4f)
        val ring = at((discRadius + 1f) / 2f, fading, ChartHalo.ALPHA * fading.a)
        assertThat(ring.a).isWithin(1e-6f).of(ChartHalo.ALPHA * 0.4f)
        assertThat(at(0.5f, star.copy(a = 0f), 0f).a).isEqualTo(0f)
    }

    @Test
    fun withoutAHaloTheDiscFillsTheSprite() {
        // A fixed point: the whole sprite is disc, and nothing outside it is darkened.
        val fixed = Rgba(0.2f, 0.4f, 1f, 0.5f)
        val inside = ChartHalo.fragment(fixed, 0f, 0.5f, discRadius = 1f, aa = aa)
        assertThat(inside).isEqualTo(fixed)
        assertThat(ChartHalo.fragment(fixed, 0f, 1.01f, discRadius = 1f, aa = aa).a).isEqualTo(0f)
    }

    @Test
    fun theDiscEdgeBlendsIntoTheRingWithoutAGap() {
        // At every distance up to the ring's outer edge something covers the pixel at least as
        // much as the ring alone, so no line can show through between the disc and the halo.
        var d = 0f
        while (d < 1f - aa) {
            assertThat(at(d).a).isAtLeast(ChartHalo.ALPHA - 1e-6f)
            d += 0.005f
        }
    }
}
