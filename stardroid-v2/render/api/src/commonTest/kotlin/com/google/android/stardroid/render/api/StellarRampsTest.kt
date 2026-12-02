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

class StellarRampsTest {
    // The table in sky-legibility.md §2.1: magnitude to (diameter dp, brightness).
    private val table =
        listOf(
            -1.5 to (7.5f to 1.0f),
            0.0 to (6.4f to 1.0f),
            1.0 to (5.6f to 0.95f),
            2.0 to (4.8f to 0.88f),
            3.0 to (4.0f to 0.78f),
            4.0 to (3.2f to 0.66f),
            5.0 to (2.4f to 0.54f),
            6.0 to (1.7f to 0.45f),
        )

    @Test
    fun sizeFollowsTheDesignTable() {
        // The formula is the reference; the table only roughly follows it (2.5 vs 2.4 dp at mag 5).
        for ((magnitude, row) in table) {
            assertThat(StellarRamps.starSizeDp(magnitude)).isWithin(0.15f).of(row.first)
        }
    }

    @Test
    fun brightnessMatchesTheDesignTableAtEveryRow() {
        for ((magnitude, row) in table) {
            assertThat(StellarRamps.starBrightness(magnitude)).isWithin(1e-6f).of(row.second)
        }
    }

    @Test
    fun brightnessInterpolatesBetweenRowsAndHoldsPastTheEnds() {
        assertThat(StellarRamps.starBrightness(2.5)).isWithin(1e-6f).of(0.83f)
        assertThat(StellarRamps.starBrightness(-4.0)).isEqualTo(1f)
        assertThat(StellarRamps.starBrightness(9.0)).isWithin(1e-6f).of(0.45f)
    }

    @Test
    fun bothRampsAreContinuousAndNeverBrightenAsStarsFade() {
        var lastSize = Float.MAX_VALUE
        var lastBrightness = Float.MAX_VALUE
        var m = -2.0
        while (m <= 8.0) {
            val size = StellarRamps.starSizeDp(m)
            val brightness = StellarRamps.starBrightness(m)
            assertThat(size).isAtMost(lastSize)
            assertThat(brightness).isAtMost(lastBrightness)
            if (lastSize != Float.MAX_VALUE) {
                // Steps of 0.01 mag never jump: no thresholds left in either ramp.
                assertThat(lastSize - size).isAtMost(0.01f)
                assertThat(lastBrightness - brightness).isAtMost(0.002f)
            }
            lastSize = size
            lastBrightness = brightness
            m += 0.01
        }
    }

    @Test
    fun anAidDrawsAStarAsIfItWereThatMuchBrighter() {
        assertThat(StellarRamps.starSizeDp(3.0, aid = 3.0)).isEqualTo(StellarRamps.starSizeDp(0.0))
        assertThat(StellarRamps.starBrightness(9.0, aid = 3.0))
            .isEqualTo(StellarRamps.starBrightness(6.0))
    }

    @Test
    fun sizeNeverGoesNegative() {
        assertThat(StellarRamps.starSizeDp(20.0)).isEqualTo(0f)
    }

    @Test
    fun pointSizeIsDensityScaledAndFlooredAtOnePixel() {
        assertThat(StellarRamps.pointSizePx(StellarRamps.starSizeDp(2.0), 3f))
            .isWithin(1e-5f)
            .of(StellarRamps.starSizeDp(2.0) * 3f)
        assertThat(StellarRamps.pointSizePx(0.2f, 2f)).isEqualTo(1f)
        assertThat(StellarRamps.pointSizePx(StellarRamps.starSizeDp(20.0), 3f)).isEqualTo(1f)
    }

    // Catalogue values from stars.csv.
    private val betelgeuse = StellarRamps.starTint(colorIndex = 1.85, magnitude = 0.45)
    private val rigel = StellarRamps.starTint(colorIndex = -0.03, magnitude = 0.18)

    @Test
    fun betelgeuseIsOrange() {
        assertThat(betelgeuse.r).isEqualTo(1f)
        assertThat(betelgeuse.g).isLessThan(0.97f)
        assertThat(betelgeuse.b).isLessThan(0.7f)
    }

    @Test
    fun rigelIsBlueWhite() {
        assertThat(rigel.b).isEqualTo(1f)
        assertThat(rigel.r).isLessThan(rigel.b)
        assertThat(rigel.r).isGreaterThan(0.85f)
    }

    @Test
    fun faintStarsAreWhiteWhateverTheirColour() {
        for (bv in listOf(-0.4, 0.6, 2.0)) {
            assertThat(StellarRamps.starTint(bv, StellarRamps.TINT_FAINT_MAGNITUDE))
                .isEqualTo(Rgba.WHITE)
            assertThat(StellarRamps.starTint(bv, 6.0)).isEqualTo(Rgba.WHITE)
        }
    }

    @Test
    fun aMissingIndexIsWhite() {
        assertThat(StellarRamps.starTint(null, 0.0)).isEqualTo(Rgba.WHITE)
    }

    @Test
    fun saturationFallsWithBrightness() {
        var lastBlue = 0f
        var m = 0.0
        while (m <= 5.0) {
            val blue = StellarRamps.starTint(2.0, m).b
            assertThat(blue).isAtLeast(lastBlue)
            lastBlue = blue
            m += 0.25
        }
        assertThat(StellarRamps.starTint(2.0, 1.0)).isEqualTo(StellarRamps.starTint(2.0, -1.0))
    }

    @Test
    fun tintsKeepNearlyTheLuminanceOfWhite() {
        // Night mode draws this luminance in red, so it bounds how much a tint dims a star there
        // (sky-legibility.md §3: "up to ~10%").
        var bv = -0.4
        while (bv <= 2.0) {
            for (m in listOf(-1.5, 0.0, 1.0, 2.5, 4.0)) {
                val luminance = StellarRamps.luminance(StellarRamps.starTint(bv, m))
                assertThat(luminance).isAtLeast(0.9f)
                assertThat(luminance).isAtMost(1.0001f)
            }
            bv += 0.05
        }
        assertThat(StellarRamps.luminance(betelgeuse)).isLessThan(0.95f)
    }
}
