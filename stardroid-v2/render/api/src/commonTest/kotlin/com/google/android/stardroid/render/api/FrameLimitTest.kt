/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.Vector3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FrameLimitTest {
    private val up = Vector3(0.0, 0.0, 2.0)
    private val state = RenderState(magnitudeLimit = 4.5, zoomReveals = true, horizonZenith = up)

    @Test
    fun ofResolvesTheRevealedLimitAndTheUnitZenith() {
        val frame = FrameLimit.of(state, 3.0)
        assertEquals(state.revealedLimit(3.0), frame.limit)
        assertEquals(HorizonDimming.activeZenith(state), frame.zenith)
        assertEquals(1.0, assertNotNull(frame.zenith).length, 1e-12)
    }

    @Test
    fun noLimitMeansNoZenithEither() {
        val frame = FrameLimit.of(RenderState(horizonZenith = up), 60.0)
        assertNull(frame.limit)
        assertNull(frame.zenith)
    }

    @Test
    fun atMatchesHorizonDimming() {
        val frame = FrameLimit.of(state, 60.0)
        val direction = Vector3(1.0, 0.0, 0.05).normalized()
        assertEquals(
            HorizonDimming.limit(frame.limit, direction, frame.zenith),
            frame.at(direction),
        )
    }

    @Test
    fun noneFadesNothing() {
        assertEquals(1f, FrameLimit.NONE.fade(20.0, Vector3.UNIT_X))
        assertNull(FrameLimit.NONE.at(Vector3.UNIT_X))
    }

    @Test
    fun fadeMatchesObjectFade() {
        val frame = FrameLimit.of(state, 60.0)
        val direction = Vector3(1.0, 0.0, 0.2).normalized()
        assertEquals(
            ObjectFade.alpha(4.4, direction, frame.limit, frame.zenith),
            frame.fade(4.4, direction),
        )
    }
}
