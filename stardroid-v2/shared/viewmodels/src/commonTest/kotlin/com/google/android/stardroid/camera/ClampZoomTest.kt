/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.camera

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test

class ClampZoomTest {
    @Test
    fun clampsToTheSessionRange() {
        assertThat(clampZoom(8f, 1f, 5f)).isEqualTo(5f)
        assertThat(clampZoom(0.5f, 1f, 5f)).isEqualTo(1f)
        assertThat(clampZoom(2f, 1f, 5f)).isEqualTo(2f)
    }

    @Test
    fun leavesTheRequestAloneWhileTheRangeIsUnknown() {
        assertThat(clampZoom(3f, null, null)).isEqualTo(3f)
    }
}
