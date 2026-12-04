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

class FirstMagnitudeGlowTest {
    private val star = Rgba(0.9f, 0.8f, 0.7f)
    private val aa = 0.02f

    @Test
    fun theGlowIsTheDesignedSizeAndOpacity() {
        // sky-legibility.md §2.3: 2.5× the diameter at 25% alpha, tuned on a phone.
        assertThat(FirstMagnitudeGlow.DIAMETER_RATIO).isEqualTo(2.5f)
        assertThat(FirstMagnitudeGlow.ALPHA).isEqualTo(0.25f)
    }

    @Test
    fun onlyFirstMagnitudeStarsGlow() {
        // Sirius, Antares and Regulus glow; Adhara (1.50) and fixed points do not.
        assertThat(FirstMagnitudeGlow.applies(-1.43f)).isTrue()
        assertThat(FirstMagnitudeGlow.applies(1.06f)).isTrue()
        assertThat(FirstMagnitudeGlow.applies(1.36f)).isTrue()
        assertThat(FirstMagnitudeGlow.applies(1.5f)).isFalse()
        assertThat(FirstMagnitudeGlow.applies(PointVertices.NO_MAGNITUDE)).isFalse()
    }

    @Test
    fun theSwitchTurnsItOnAndNightModeAlwaysOff() {
        assertThat(FirstMagnitudeGlow.strength(RenderState())).isEqualTo(0f)
        assertThat(FirstMagnitudeGlow.strength(RenderState(firstMagnitudeGlow = true)))
            .isEqualTo(1f)
        val night = RenderState(firstMagnitudeGlow = true, nightMode = true)
        assertThat(FirstMagnitudeGlow.strength(night)).isEqualTo(0f)
    }

    @Test
    fun theGlowFollowsTheMagnitudeFadeAndTheSwitch() {
        assertThat(FirstMagnitudeGlow.alpha(0f, 1f, 1f)).isEqualTo(FirstMagnitudeGlow.ALPHA)
        assertThat(FirstMagnitudeGlow.alpha(0f, 0.5f, 1f))
            .isWithin(1e-6f)
            .of(FirstMagnitudeGlow.ALPHA / 2)
        assertThat(FirstMagnitudeGlow.alpha(0f, 1f, 0f)).isEqualTo(0f)
        assertThat(FirstMagnitudeGlow.alpha(2f, 1f, 1f)).isEqualTo(0f)
    }

    @Test
    fun aGlowingSpriteIsTwoAndAHalfDiscsAcross() {
        val disc = StellarRamps.starSizeDp(0.0) * 3f
        val ring = disc + 2f * ChartHalo.WIDTH_DP * 3f
        assertThat(FirstMagnitudeGlow.spritePx(disc, ring, 0.12f)).isWithin(1e-4f).of(2.5f * disc)
        assertThat(FirstMagnitudeGlow.spritePx(disc, ring, 0f)).isEqualTo(ring)
        // A disc too small for the glow to clear its ring keeps the ring's size.
        assertThat(FirstMagnitudeGlow.spritePx(1f, 4f, 0.12f)).isEqualTo(4f)
    }

    @Test
    fun withNoGlowTheFragmentIsTheChartHalo() {
        val discRadius = 0.7f
        var d = 0f
        while (d <= 1.1f) {
            val halo = ChartHalo.fragment(star, 0.7f, d, discRadius, aa)
            val sprite = FirstMagnitudeGlow.fragment(star, 0.7f, 0f, d, discRadius, 1f, aa)
            assertThat(sprite).isEqualTo(halo)
            d += 0.01f
        }
    }

    @Test
    fun theGlowPeaksAtTheDiscEdgeAndFadesToTheSpriteEdge() {
        val discRadius = 0.4f
        assertThat(FirstMagnitudeGlow.profile(0.12f, discRadius, discRadius)).isEqualTo(0.12f)
        assertThat(FirstMagnitudeGlow.profile(0.12f, 1f, discRadius)).isEqualTo(0f)
        assertThat(FirstMagnitudeGlow.profile(0.12f, 0f, discRadius)).isEqualTo(0f)
        var last = 0.12f
        var d = discRadius
        while (d <= 1f) {
            val alpha = FirstMagnitudeGlow.profile(0.12f, d, discRadius)
            assertThat(alpha).isAtMost(last)
            last = alpha
            d += 0.02f
        }
    }

    @Test
    fun outsideTheRingTheGlowIsTheStarsColour() {
        val discRadius = 0.4f
        val ringRadius = 0.55f
        val d = 0.7f
        val pixel = FirstMagnitudeGlow.fragment(star, 0.7f, 0.12f, d, discRadius, ringRadius, aa)
        assertThat(pixel.r).isWithin(1e-5f).of(star.r)
        assertThat(pixel.g).isWithin(1e-5f).of(star.g)
        assertThat(pixel.b).isWithin(1e-5f).of(star.b)
        assertThat(pixel.a).isWithin(1e-6f).of(FirstMagnitudeGlow.profile(0.12f, d, discRadius))
    }

    @Test
    fun theDiscStillCoversTheGlow() {
        val pixel = FirstMagnitudeGlow.fragment(star, 0.7f, 0.12f, 0.1f, 0.4f, 0.55f, aa)
        assertThat(pixel).isEqualTo(star)
    }

    @Test
    fun aGlowOnlyPointIsClearAtItsCentre() {
        // PointAppearance.Glow bakes alpha 0, so there is no disc and no ring.
        val glowOnly = star.copy(a = 0f)
        val centre = FirstMagnitudeGlow.fragment(glowOnly, 0f, 0.12f, 0f, 0.4f, 0.55f, aa)
        assertThat(centre).isEqualTo(Rgba.TRANSPARENT)
        val edge = FirstMagnitudeGlow.fragment(glowOnly, 0f, 0.12f, 0.4f, 0.4f, 0.55f, aa)
        assertThat(edge.a).isWithin(1e-6f).of(0.12f)
        assertThat(edge.r).isWithin(1e-5f).of(star.r)
    }
}
