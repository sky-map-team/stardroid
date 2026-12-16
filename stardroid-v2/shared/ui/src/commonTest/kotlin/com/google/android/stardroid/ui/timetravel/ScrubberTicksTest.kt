/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.events.SkyBrightness
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.time.TimeTravelEventType
import com.google.android.stardroid.time.TimeTravelEvents
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScrubberTicksTest {
    @Test
    fun `a tap on a tick is a hit and one beyond the tolerance is not`() {
        val xs = listOf(100f, 200f)
        assertEquals(0, tickAt(100f, xs, 12f))
        assertEquals(0, tickAt(112f, xs, 12f))
        assertEquals(1, tickAt(188f, xs, 12f))
        assertNull(tickAt(113f, xs, 12f))
        assertNull(tickAt(150f, xs, 12f))
    }

    @Test
    fun `the nearest tick wins when two reach the tap`() {
        val xs = listOf(100f, 110f, 118f)
        assertEquals(1, tickAt(108f, xs, 12f))
        assertEquals(2, tickAt(116f, xs, 12f))
    }

    @Test
    fun `a press midway between crowded ticks seeks`() {
        val xs = listOf(100f, 108f, 116f)
        assertEquals(1, tickAt(108f, xs, 12f))
        assertEquals(0, tickAt(101f, xs, 12f))
        assertNull(tickAt(104f, xs, 12f))
        assertNull(tickAt(112f, xs, 12f))
        assertNull(tickAt(121f, xs, 12f))
        assertNull(tickAt(106f, listOf(100f, 112f, 140f), 5f))
    }

    @Test
    fun `sparse ticks keep the full tolerance`() {
        val xs = listOf(100f, 300f)
        assertEquals(0, tickAt(112f, xs, 12f))
        assertEquals(1, tickAt(288f, xs, 12f))
        assertNull(tickAt(113f, xs, 12f))
    }

    @Test
    fun `a lone tick and ticks at the track ends keep the full tolerance`() {
        assertEquals(0, tickAt(0f, listOf(4f), 12f))
        assertEquals(0, tickAt(8f, listOf(0f, 500f), 12f))
        assertEquals(1, tickAt(495f, listOf(0f, 500f), 12f))
    }

    @Test
    fun `an exact tie goes to the earlier tick`() {
        assertEquals(0, tickAt(100f, listOf(100f, 100f), 12f))
    }

    @Test
    fun `ticks at the same x keep their reach`() {
        assertEquals(0, tickAt(105f, listOf(100f, 100f), 12f))
        assertEquals(0, tickAt(110f, listOf(100f, 100f, 200f), 12f))
        assertNull(tickAt(113f, listOf(100f, 100f, 200f), 12f))
    }

    @Test
    fun `no ticks is no hit`() {
        assertNull(tickAt(50f, emptyList(), 12f))
    }

    @Test
    fun `fractionToX undoes trackFraction`() {
        val x = fractionToX(0.25, 120f, 10f)
        assertEquals(0.25, trackFraction(x, 120f, 10f), 1e-6)
        assertEquals(10f, fractionToX(0.0, 120f, 10f))
        assertEquals(110f, fractionToX(1.0, 120f, 10f))
    }

    @Test
    fun `the shades brighten from night to day and stay distinct`() {
        val shades = twilightShades(darkColorScheme(secondary = Color(0xFF7EC8E3)))
        val order =
            listOf(
                SkyBrightness.NIGHT,
                SkyBrightness.ASTRONOMICAL,
                SkyBrightness.NAUTICAL,
                SkyBrightness.CIVIL,
                SkyBrightness.DAY,
            )
        val lum = order.map { assertNotNull(shades[it]).luminance() }
        assertEquals(lum.sorted(), lum)
        assertEquals(5, lum.toSet().size)
    }

    @Test
    fun `shades under a red night scheme stay red`() {
        val night =
            darkColorScheme(
                primary = Color(0xFFC03030),
                secondary = Color(0xFF904040),
                surfaceContainerHighest = Color(0xFF2D0000),
            )
        twilightShades(night).values.forEach {
            assertTrue(it.red >= it.green - 0.02f && it.red >= it.blue - 0.02f, "$it")
        }
    }

    @Test
    fun `a strip for another object is not drawn`() {
        val w = TimeSpan(Instant.fromEpochSeconds(0), Instant.fromEpochSeconds(100))
        val mars = CelestialObjectId("planet/mars")
        val up = listOf(w)
        val state =
            ScrubberOverlayState.EMPTY.copy(window = w, objectUp = up, objectId = mars)
        assertEquals(up, state.forTrack(w, mars)?.objectUp)
        assertEquals(emptyList(), state.forTrack(w, CelestialObjectId("planet/venus"))?.objectUp)
        assertEquals(emptyList(), state.forTrack(w, null)?.objectUp)
    }

    @Test
    fun `overlay state for another window draws nothing`() {
        val a = TimeSpan(Instant.fromEpochSeconds(0), Instant.fromEpochSeconds(100))
        val b = TimeSpan(Instant.fromEpochSeconds(50), Instant.fromEpochSeconds(150))
        val state = ScrubberOverlayState.EMPTY.copy(window = a)
        assertEquals(state, state.forTrack(a, null))
        assertNull(state.forTrack(b, null))
        assertNull(ScrubberOverlayState.EMPTY.forTrack(a, null))
    }

    @Test
    fun `the app wiring passes no presets while event ticks are off`() {
        val source = scrubberOverlaySource({ null }, emptyFlow(), { _, _ -> })
        assertEquals(emptyList(), source.presets)
    }

    @Test
    fun `a tick maps back to its picker entry`() {
        val sunset =
            ScrubberTick(TimeTravelEventType.NEXT_SUNSET, Instant.fromEpochSeconds(5), null)
        assertNotNull(eventFor(sunset))
        val apollo = TimeTravelEvents.ALL.first { it.type == TimeTravelEventType.FIXED }
        val tick = ScrubberTick(TimeTravelEventType.FIXED, apollo.timestamp!!, apollo.searchTarget)
        assertEquals(apollo, eventFor(tick))
        val stray = ScrubberTick(TimeTravelEventType.FIXED, Instant.fromEpochSeconds(1), null)
        assertNull(eventFor(stray))
    }
}
