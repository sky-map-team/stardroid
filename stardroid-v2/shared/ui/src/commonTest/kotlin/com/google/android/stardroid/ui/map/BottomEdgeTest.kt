/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import kotlin.test.Test
import kotlin.test.assertEquals

class BottomEdgeTest {
    // A 400 × 800 screen; the chip is 200 wide, centred (x 100..300).
    private val screen = EdgeRect(0f, 0f, 400f, 800f)

    private fun offset(vararg owners: EdgeRect) =
        chipBottomOffsetPx(screen, 100f, 300f, owners.toList(), floorPx = 40f, gapPx = 10f)

    @Test
    fun `nothing at the bottom leaves the chip at its resting place`() {
        assertEquals(40f, offset())
    }

    @Test
    fun `the chip sits a gap above a row under it`() {
        // A bottom-right row 56 tall, spanning x 200..392: it overlaps the chip sideways.
        assertEquals(64f + 10f, offset(EdgeRect(200f, 736f, 392f, 792f)))
    }

    @Test
    fun `the highest owner wins`() {
        val shutter = EdgeRect(172f, 660f, 228f, 716f)
        val row = EdgeRect(200f, 736f, 392f, 792f)
        assertEquals(140f + 10f, offset(row, shutter))
    }

    @Test
    fun `an owner beside the chip does not count`() {
        // A landscape-style column at the far right edge, bottom anchored.
        assertEquals(40f, offset(EdgeRect(340f, 500f, 396f, 792f)))
    }

    @Test
    fun `a column centred on the side edge is not the bottom edge`() {
        assertEquals(40f, offset(EdgeRect(150f, 275f, 250f, 525f)))
    }

    @Test
    fun `an empty owner is ignored`() {
        assertEquals(40f, offset(EdgeRect(150f, 700f, 150f, 700f)))
    }

    @Test
    fun `an owner lower than the resting place still lifts nothing`() {
        // 20 above the bottom: clearance 20 + gap 10 is under the 40 floor.
        assertEquals(40f, offset(EdgeRect(100f, 770f, 300f, 790f)))
    }

    // An 800 × 400 landscape screen, whose lowest quarter starts at y 300; the chip spans
    // x 300..500.
    private fun landscapeOffset(vararg owners: EdgeRect) =
        chipBottomOffsetPx(
            EdgeRect(0f, 0f, 800f, 400f),
            300f,
            500f,
            owners.toList(),
            floorPx = 40f,
            gapPx = 10f,
        )

    private val landscapePlayer = EdgeRect(100f, 260f, 700f, 392f)

    @Test
    fun `an owner resting on the pile counts though it ends above the lowest quarter`() {
        val snackbar = EdgeRect(200f, 180f, 600f, 250f)
        assertEquals(220f + 10f, landscapeOffset(landscapePlayer, snackbar))
    }

    @Test
    fun `an owner floating well above the pile does not count`() {
        val floating = EdgeRect(200f, 50f, 600f, 120f)
        assertEquals(140f + 10f, landscapeOffset(landscapePlayer, floating))
    }
}
