/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.ui.graphics.Color
import com.google.android.stardroid.surfaces.HighlightDot
import com.google.android.stardroid.surfaces.WidgetColors
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.ui.theme.DayColors
import com.google.android.stardroid.ui.theme.NightColors
import kotlin.test.Test

class DotColorTest {
    @Test
    fun byDay_theDotsMatchTheWidgets() {
        assertThat(DayColors.dotColor(HighlightDot.GOLD)).isEqualTo(Color(WidgetColors.STAR_GOLD))
        assertThat(DayColors.dotColor(HighlightDot.BLUE)).isEqualTo(Color(WidgetColors.DOT_BLUE))
        assertThat(DayColors.dotColor(HighlightDot.DIM)).isEqualTo(Color(WidgetColors.DOT_DIM))
    }

    @Test
    fun atNight_everyDotIsRedAndDistinct() {
        val colors = HighlightDot.entries.map { NightColors.dotColor(it) }

        colors.forEach {
            assertThat(it.red > 2 * it.green && it.red > 2 * it.blue).isTrue()
        }
        assertThat(colors.toSet().size).isEqualTo(HighlightDot.entries.size)
    }
}
