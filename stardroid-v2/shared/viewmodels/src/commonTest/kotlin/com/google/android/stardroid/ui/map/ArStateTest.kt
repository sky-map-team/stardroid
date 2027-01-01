/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class ArStateTest {
    @Test
    fun `no zoom leaves the lens field of view alone`() {
        assertThat(zoomedFovDeg(35.3, 1.0)).isWithin(1e-9).of(35.3)
    }

    @Test
    fun `zooming out widens by the tangent rather than the angle`() {
        // A Pixel 9 Pro's wide lens, whose intrinsics give 64.2°; dividing the angle gives 69.5°.
        assertThat(zoomedFovDeg(35.3, 0.508)).isWithin(0.05).of(64.12)
    }
}
