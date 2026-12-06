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

class SmoothstepTest {
    @Test
    fun risesFromZeroToOneBetweenTheEdges() {
        assertThat(smoothstep(2.0, 4.0, 2.0)).isEqualTo(0.0)
        assertThat(smoothstep(2.0, 4.0, 3.0)).isWithin(1e-12).of(0.5)
        assertThat(smoothstep(2.0, 4.0, 4.0)).isEqualTo(1.0)
        assertThat(smoothstep(2.0, 4.0, 2.5)).isWithin(1e-12).of(0.15625)
    }

    @Test
    fun clampsOutsideTheEdges() {
        assertThat(smoothstep(2.0, 4.0, -10.0)).isEqualTo(0.0)
        assertThat(smoothstep(2.0, 4.0, 10.0)).isEqualTo(1.0)
    }

    @Test
    fun descendingEdgesMirrorTheAscendingCurve() {
        assertThat(smoothstep(4.0, 2.0, 4.0)).isEqualTo(0.0)
        assertThat(smoothstep(4.0, 2.0, 2.0)).isEqualTo(1.0)
        assertThat(smoothstep(4.0, 2.0, 2.5)).isWithin(1e-12).of(1.0 - smoothstep(2.0, 4.0, 2.5))
    }

    @Test
    fun theFloatOverloadNarrowsTheDoubleResult() {
        for (x in listOf(-1f, 0.1f, 0.37f, 0.5f, 0.93f, 2f)) {
            val expected = smoothstep(0.0, 1.0, x.toDouble()).toFloat()
            assertThat(smoothstep(0f, 1f, x)).isEqualTo(expected)
        }
    }
}
