/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.ui.geometry.Offset
import com.google.android.stardroid.math.RaDec
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FigureSketchTest {
    @Test
    fun `east plots left of west`() {
        val (east, west) = sketch(listOf(listOf(RaDec(40.0, 5.0), RaDec(30.0, 5.0)))).single()
        assertTrue(east.x < west.x)
    }

    @Test
    fun `north plots above south`() {
        val (north, south) =
            sketch(listOf(listOf(RaDec(80.0, 10.0), RaDec(80.0, -5.0)))).single()
        assertTrue(north.y < south.y)
    }

    @Test
    fun `the figure fills the box inside the inset`() {
        val points = sketch(ORION_ISH).flatten()
        for (point in points) {
            assertTrue(point.x in INSET - EPS..BOX - INSET + EPS, "x ${point.x}")
            assertTrue(point.y in INSET - EPS..BOX - INSET + EPS, "y ${point.y}")
        }
        // Taller than wide: the height fills the box and the width is centred.
        assertEquals(BOX - 2 * INSET, points.maxOf { it.y } - points.minOf { it.y }, EPS)
        assertTrue(points.maxOf { it.x } - points.minOf { it.x } < BOX - 2 * INSET)
        assertEquals(BOX / 2, (points.maxOf { it.x } + points.minOf { it.x }) / 2, EPS)
    }

    @Test
    fun `a figure across RA 0 does not wrap`() {
        // Pegasus's Great Square: Scheat and Markab west of RA 0, Alpheratz and Algenib east.
        val square =
            listOf(
                listOf(
                    RaDec(346.2, 15.2),
                    RaDec(345.9, 28.1),
                    RaDec(2.1, 29.1),
                    RaDec(3.3, 15.2),
                    RaDec(346.2, 15.2),
                ),
            )
        val points = sketch(square).flatten()
        val width = points.maxOf { it.x } - points.minOf { it.x }
        val height = points.maxOf { it.y } - points.minOf { it.y }
        // Roughly square on the sky, so roughly square on the card.
        assertTrue(abs(width - height) < 0.2f * height, "width $width height $height")
        val (markab, _, alpheratz) = points
        assertTrue(alpheratz.x < markab.x)
    }

    @Test
    fun `a single point sits in the middle`() {
        val point = sketch(listOf(listOf(RaDec(10.0, 20.0)))).single().single()
        assertEquals(Offset(BOX / 2, BOX / 2), point)
    }

    @Test
    fun `no strokes draw nothing`() {
        assertTrue(sketch(emptyList()).isEmpty())
    }

    private fun sketch(strokes: List<List<RaDec>>) = sketchFigure(strokes, BOX, INSET)

    private companion object {
        const val BOX = 112f
        const val INSET = 4f
        const val EPS = 0.01f

        // Orion's shoulders, belt and feet: about 10 degrees wide and 17 tall.
        val ORION_ISH =
            listOf(
                listOf(RaDec(88.8, 7.4), RaDec(84.1, -1.2), RaDec(78.6, -8.2)),
                listOf(RaDec(81.3, 6.3), RaDec(83.0, -0.3), RaDec(86.9, -9.7)),
            )
    }
}
