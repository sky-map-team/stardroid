/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.testing.assertThat
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

class ChartHaloTest {
    private val star = Rgba(0.9f, 0.8f, 0.7f)
    private val aa = 0.02f

    /** The disc's share of the sprite radius for a star of [magnitude]. */
    private fun discRadius(magnitude: Double): Float {
        val disc = StellarRamps.starSizeDp(magnitude)
        return disc / ChartHalo.spriteSizeDp(disc, magnitude.toFloat())
    }

    @Test
    fun theHaloIsTheDesignedWidthAndOpacity() {
        // sky-legibility.md §2.2: a 1–1.5 dp ring at about 70% alpha.
        assertThat(ChartHalo.WIDTH_DP).isEqualTo(1.25f)
        assertThat(ChartHalo.ALPHA).isEqualTo(0.7f)
    }

    @Test
    fun everyStarSizeGrowsByTheSameRing() {
        for (magnitude in listOf(-1.5, 0.0, 2.0, 4.0, 6.0)) {
            val disc = StellarRamps.starSizeDp(magnitude)
            assertThat(ChartHalo.spriteSizeDp(disc, magnitude.toFloat()))
                .isWithin(1e-6f)
                .of(disc + 2.5f)
        }
        // A 1.25 dp ring each side of a 6.4 dp disc: 6.4 / (6.4 + 2 × 1.25) of the sprite radius.
        assertThat(discRadius(0.0)).isWithin(1e-6f).of(6.4f / 8.9f)
    }

    @Test
    fun starsAreHaloedAndFixedPointsAreNot() {
        // The Sun is the brightest magnitude anything carries.
        assertThat(ChartHalo.widthDp(-26.7f)).isEqualTo(1.25f)
        assertThat(ChartHalo.widthDp(6.5f)).isEqualTo(1.25f)
        assertThat(ChartHalo.widthDp(PointVertices.NO_MAGNITUDE)).isEqualTo(0f)
        assertThat(ChartHalo.spriteSizeDp(4f, PointVertices.NO_MAGNITUDE)).isEqualTo(4f)
    }

    @Test
    fun theDiscIsTheStarAndTheRingIsTranslucentBlack() {
        for (magnitude in listOf(0.0, 3.0, 6.0)) {
            val r = discRadius(magnitude)
            assertThat(ChartHalo.fragment(star, ChartHalo.ALPHA, 0f, r, aa)).isEqualTo(star)
            val ring = ChartHalo.fragment(star, ChartHalo.ALPHA, (r + 1f) / 2f, r, aa)
            assertThat(ring).isEqualTo(Rgba(0f, 0f, 0f, 0.7f))
            assertThat(ChartHalo.fragment(star, ChartHalo.ALPHA, 1.01f, r, aa))
                .isEqualTo(Rgba.TRANSPARENT)
        }
    }

    @Test
    fun theDiscEdgeIsTheStarOverTheRing() {
        // Half-way through the disc's feather: half the star over the full ring.
        val r = discRadius(3.0)
        val edge = ChartHalo.fragment(star, ChartHalo.ALPHA, r - aa / 2, r, aa)
        val alpha = 0.5f + 0.7f * 0.5f
        assertThat(edge.a).isWithin(1e-5f).of(alpha)
        assertThat(edge.r).isWithin(1e-5f).of(star.r * 0.5f / alpha)
        assertThat(edge.g).isWithin(1e-5f).of(star.g * 0.5f / alpha)
    }

    @Test
    fun theRingFadesWithTheStar() {
        val r = discRadius(3.0)
        val fading = star.copy(a = 0.4f)
        val ring = ChartHalo.fragment(fading, ChartHalo.ALPHA * fading.a, (r + 1f) / 2f, r, aa)
        assertThat(ring.a).isWithin(1e-6f).of(0.28f)
        assertThat(ChartHalo.fragment(star.copy(a = 0f), 0f, (r + 1f) / 2f, r, aa))
            .isEqualTo(Rgba.TRANSPARENT)
    }

    @Test
    fun withoutAHaloTheDiscFillsTheSprite() {
        val fixed = Rgba(0.2f, 0.4f, 1f, 0.5f)
        assertThat(ChartHalo.fragment(fixed, 0f, 0.9f, discRadius = 1f, aa = aa)).isEqualTo(fixed)
        assertThat(ChartHalo.fragment(fixed, 0f, 1.01f, discRadius = 1f, aa = aa))
            .isEqualTo(Rgba.TRANSPARENT)
    }

    @Test
    fun theDiscEdgeBlendsIntoTheRingWithoutAGap() {
        // Up to the ring's outer feather nothing lets a line show through more than the ring does.
        val r = discRadius(5.0)
        var d = 0f
        while (d < 1f - aa) {
            assertThat(ChartHalo.fragment(star, ChartHalo.ALPHA, d, r, aa).a)
                .isAtLeast(ChartHalo.ALPHA - 1e-6f)
            d += 0.005f
        }
    }

    /** A sky with the Sun [altitudeDeg] above the horizon, for a zenith of +Z. */
    private fun sky(altitudeDeg: Double): SkyGradient {
        val alt = altitudeDeg * DEGREES_TO_RADIANS
        return SkyGradient(
            sunDirection = Vector3(cos(alt), 0.0, sin(alt)),
            zenithDirection = Vector3.UNIT_Z,
            ground = Ground(nightColor = Rgba.BLACK, dayColor = Rgba.WHITE),
        )
    }

    @Test
    fun theRingIsFullWheneverNoSkyIsDrawnBehindIt() {
        assertThat(ChartHalo.strength(RenderState())).isEqualTo(1f)
        // With the Sun high: night mode and the camera both skip the dome.
        val noon = sky(60.0)
        assertThat(ChartHalo.strength(RenderState(skyGradient = noon, nightMode = true)))
            .isEqualTo(1f)
        assertThat(
            ChartHalo.strength(RenderState(skyGradient = noon, transparentBackground = true)),
        ).isEqualTo(1f)
    }

    @Test
    fun theRingIsFullOnADarkSkyAndGoneOnALitOne() {
        for (altitude in listOf(-90.0, -30.0, -18.0, -12.0)) {
            assertThat(ChartHalo.strength(RenderState(skyGradient = sky(altitude))))
                .isWithin(1e-6f)
                .of(1f)
        }
        assertThat(ChartHalo.strength(-12.0)).isEqualTo(1f)
        assertThat(ChartHalo.strength(-6.0)).isEqualTo(0f)
        for (altitude in listOf(-6.0, -3.0, 0.0, 45.0, 90.0)) {
            assertThat(ChartHalo.strength(RenderState(skyGradient = sky(altitude))))
                .isWithin(1e-6f)
                .of(0f)
        }
    }

    @Test
    fun theRingFadesSmoothlyThroughTwilight() {
        assertThat(ChartHalo.strength(-9.0)).isWithin(1e-6f).of(0.5f)
        // smoothstep's quarter points.
        assertThat(ChartHalo.strength(-10.5)).isWithin(1e-6f).of(0.84375f)
        assertThat(ChartHalo.strength(-7.5)).isWithin(1e-6f).of(0.15625f)
        assertThat(ChartHalo.strength(RenderState(skyGradient = sky(-9.0))))
            .isWithin(1e-4f)
            .of(0.5f)
    }

    @Test
    fun theRingNeverStrengthensAsTheSunRises() {
        var previous = ChartHalo.strength(-20.0)
        var altitude = -20.0
        while (altitude <= 5.0) {
            val strength = ChartHalo.strength(altitude)
            assertThat(strength).isAtMost(previous)
            // No pop: a hundredth of a degree never moves it by more than a hair.
            assertThat(previous - strength).isAtMost(0.005f)
            previous = strength
            altitude += 0.01
        }
    }

    @Test
    fun theSunsAltitudeComesFromItsDirectionAndTheZenith() {
        assertThat(sky(-9.0).sunAltitudeDeg).isWithin(1e-9).of(-9.0)
        assertThat(sky(37.0).sunAltitudeDeg).isWithin(1e-9).of(37.0)
        // Unnormalized inputs give the same answer.
        val scaled = sky(20.0).let { it.copy(sunDirection = it.sunDirection * 3.0) }
        assertThat(scaled.sunAltitudeDeg).isWithin(1e-9).of(20.0)
    }
}
