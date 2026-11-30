/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class MoonWidgetTest {
    @Test
    fun `1x1 and 2x1 footprints use the compact layout`() {
        assertThat(moonWidgetLayoutFor(MoonWidget.COMPACT_SIZE)).isEqualTo(MoonWidgetLayout.COMPACT)
        assertThat(moonWidgetLayoutFor(DpSize(250.dp, 57.dp))).isEqualTo(MoonWidgetLayout.COMPACT)
        assertThat(moonWidgetLayoutFor(DpSize(57.dp, 250.dp))).isEqualTo(MoonWidgetLayout.COMPACT)
    }

    @Test
    fun `2x2 and 3x2 use the full layout`() {
        assertThat(moonWidgetLayoutFor(MoonWidget.FULL_SIZE)).isEqualTo(MoonWidgetLayout.FULL)
        assertThat(moonWidgetLayoutFor(DpSize(200.dp, 250.dp))).isEqualTo(MoonWidgetLayout.FULL)
    }

    @Test
    fun `widened to four cells it adds the sun column`() {
        assertThat(moonWidgetLayoutFor(DpSize(250.dp, 110.dp))).isEqualTo(MoonWidgetLayout.WIDE)
        assertThat(moonWidgetLayoutFor(DpSize(320.dp, 250.dp))).isEqualTo(MoonWidgetLayout.WIDE)
    }

    @Test
    fun `every wide size is a full height at the wide width`() {
        assertThat(MoonWidget.FULL_SIZES.map { it.height })
            .containsAtLeastElementsIn(MoonWidget.WIDE_SIZES.map { it.height })
        MoonWidget.WIDE_SIZES.forEach {
            assertThat(moonWidgetLayoutFor(it)).isEqualTo(MoonWidgetLayout.WIDE)
        }
    }

    @Test
    fun `responsive sizes stay within Android's 16-view limit`() {
        val count = 1 + MoonWidget.FULL_SIZES.size + MoonWidget.WIDE_SIZES.size
        assertThat(count).isAtMost(16)
    }

    @Test
    fun `roomy widget keeps the age line and a full-size disc`() {
        val plan = fullLayoutPlan(heightDp = 190f, fontScale = 1f, timeRows = 2)
        assertThat(plan.showDetail).isTrue()
        assertThat(plan.discDp).isEqualTo(56)
    }

    @Test
    fun `tight widget drops the age line before the rise and set rows`() {
        val plan = fullLayoutPlan(heightDp = 130f, fontScale = 1f, timeRows = 2)
        assertThat(plan.showDetail).isFalse()
        assertThat(plan.discDp).isAtLeast(32)
    }

    @Test
    fun `larger font scale needs more height for the same content`() {
        val normal = fullLayoutPlan(heightDp = 150f, fontScale = 1f, timeRows = 2)
        val large = fullLayoutPlan(heightDp = 150f, fontScale = 1.5f, timeRows = 2)
        assertThat(large.discDp).isAtMost(normal.discDp)
        assertThat(large.showDetail).isFalse()
    }

    @Test
    fun `the age line flips at the exact height where a minimum disc fits`() {
        assertThat(
            fullLayoutPlan(heightDp = 134f, fontScale = 1f, timeRows = 2).showDetail,
        ).isTrue()
        assertThat(
            fullLayoutPlan(heightDp = 133f, fontScale = 1f, timeRows = 2).showDetail,
        ).isFalse()
    }

    @Test
    fun `no time rows leaves more room and no gap`() {
        assertThat(fullLayoutPlan(heightDp = 190f, fontScale = 1f, timeRows = 0).discDp)
            .isEqualTo(56)
        assertThat(
            fullLayoutPlan(heightDp = 110f, fontScale = 1f, timeRows = 1).showDetail,
        ).isFalse()
    }

    @Test
    fun `the plan keeps room for the longer column's rise and set rows`() {
        assertThat(fullLayoutPlan(heightDp = 150f, fontScale = 1f, timeRows = 2).timeRows)
            .isEqualTo(2)
    }

    @Test
    fun `the disc never shrinks below its minimum`() {
        val plan = fullLayoutPlan(heightDp = 110f, fontScale = 2f, timeRows = 2)
        assertThat(plan.discDp).isEqualTo(32)
    }
}
