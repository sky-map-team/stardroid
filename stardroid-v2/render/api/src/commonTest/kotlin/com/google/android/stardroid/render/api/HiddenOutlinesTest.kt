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

class HiddenOutlinesTest {
    private val limit = 4.0f

    @Test
    fun noLimitOrAStarWithinItGetsNoRing() {
        assertThat(HiddenOutlines.alpha(5f, null)).isEqualTo(0f)
        assertThat(HiddenOutlines.alpha(3f, limit)).isEqualTo(0f)
        assertThat(HiddenOutlines.alpha(limit, limit)).isEqualTo(0f)
        assertThat(HiddenOutlines.alpha(PointVertices.NO_MAGNITUDE, limit)).isEqualTo(0f)
    }

    @Test
    fun theRingFadesInAsTheDiscFadesOutThenHoldsAtThirtyPercent() {
        val fade = StellarRamps.FADE_RANGE_MAGNITUDES.toFloat()
        assertThat(HiddenOutlines.alpha(limit + fade / 2, limit)).isWithin(1e-6f).of(0.15f)
        assertThat(HiddenOutlines.alpha(limit + fade, limit)).isWithin(1e-6f).of(0.3f)
        assertThat(HiddenOutlines.alpha(limit + fade + 1f, limit)).isWithin(1e-6f).of(0.3f)
    }

    @Test
    fun theBandIsBoundedSoTheFaintestStarsGetNoRing() {
        val fade = StellarRamps.FADE_RANGE_MAGNITUDES.toFloat()
        val edge = limit + fade + HiddenOutlines.BAND_MAGNITUDES
        assertThat(HiddenOutlines.alpha(edge - fade, limit)).isWithin(1e-6f).of(0.3f)
        assertThat(HiddenOutlines.alpha(edge - fade / 2, limit)).isWithin(1e-6f).of(0.15f)
        assertThat(HiddenOutlines.alpha(edge, limit)).isEqualTo(0f)
        assertThat(HiddenOutlines.alpha(edge + 3f, limit)).isEqualTo(0f)
    }

    @Test
    fun theSpriteGrowsToHoldTheRingAndTheStrokeIsOneDp() {
        assertThat(HiddenOutlines.spritePx(2f, 3f)).isEqualTo(21f)
        assertThat(HiddenOutlines.spritePx(40f, 3f)).isEqualTo(40f)
        // 21 px across, a 3 px stroke: the inner edge is at 1 - 3/10.5 of the radius.
        assertThat(HiddenOutlines.innerRadius(21f, 3f)).isWithin(1e-6f).of(1f - 3f / 10.5f)
    }

    @Test
    fun theFragmentIsHollowWithARingAtTheEdge() {
        val ring = Rgba(1f, 1f, 1f, 0.3f)
        val none = Rgba.TRANSPARENT
        val inner = 0.7f
        assertThat(HiddenOutlines.fragment(none, ring, 0f, inner, 0.01f).a).isEqualTo(0f)
        assertThat(HiddenOutlines.fragment(none, ring, 0.5f, inner, 0.01f).a).isEqualTo(0f)
        assertThat(HiddenOutlines.fragment(none, ring, 0.85f, inner, 0.01f).a)
            .isWithin(1e-6f)
            .of(0.3f)
        assertThat(HiddenOutlines.fragment(none, ring, 1.2f, inner, 0.01f).a).isEqualTo(0f)
    }

    @Test
    fun aDiscInsideTheRingShowsThroughItsHollow() {
        val disc = Rgba(0.5f, 0.5f, 0.5f, 1f)
        val ring = Rgba(1f, 1f, 1f, 0.3f)
        val centre = HiddenOutlines.fragment(disc, ring, 0.1f, 0.7f, 0.01f)
        assertThat(centre.a).isEqualTo(1f)
        assertThat(centre.r).isWithin(1e-6f).of(0.5f)
    }

    @Test
    fun aRingPointBuildsToAHollowVertexWithTheSentinelMagnitude() {
        val v =
            PointVertices.build(
                listOf(
                    PointPrimitive(
                        com.google.android.stardroid.math.Vector3.UNIT_X,
                        PointAppearance.Ring(10.0),
                    ),
                ),
            )
        assertThat(v.vertexCount).isEqualTo(1)
        // x y z r g b a size magnitude
        assertThat(v.data[6]).isEqualTo(0f)
        assertThat(v.data[7]).isEqualTo(10f)
        assertThat(v.data[8]).isEqualTo(HiddenOutlines.RING_MAGNITUDE)
    }
}
