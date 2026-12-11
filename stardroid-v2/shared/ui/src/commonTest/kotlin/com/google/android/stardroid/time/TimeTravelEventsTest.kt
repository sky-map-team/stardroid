/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.time

import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_now
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class TimeTravelEventsTest {
    private fun eventsOfType(type: TimeTravelEventType) =
        TimeTravelEvents.ALL.filter { it.type == type }

    /**
     * Travelling to a shower must land where searching for it lands. Targeting the parent
     * constellation instead puts the map ~11 degrees off the radiant, at the wrong zoom.
     */
    @Test
    fun `shower events aim at the radiant - not the parent constellation`() {
        assertEquals(
            listOf("shower/lyrids", "shower/perseids", "shower/geminids"),
            eventsOfType(TimeTravelEventType.NEXT_SHOWER_PEAK).map { it.searchTarget?.value },
        )
    }

    @Test
    fun `eclipse events aim at the body being eclipsed`() {
        assertEquals(
            listOf("planet/moon"),
            eventsOfType(TimeTravelEventType.NEXT_LUNAR_ECLIPSE).map { it.searchTarget?.value },
        )
        assertEquals(
            listOf("planet/sun"),
            eventsOfType(TimeTravelEventType.NEXT_SOLAR_ECLIPSE).map { it.searchTarget?.value },
        )
    }

    @Test
    fun `only historical events are pinned to a date`() {
        val fixed = eventsOfType(TimeTravelEventType.FIXED)
        assertEquals(4, fixed.size)
        val shipped = Instant.parse("2026-01-01T00:00:00Z")
        assertTrue(fixed.all { it.isPastAt(shipped) })
    }

    @Test
    fun `past fixed events know they are past`() {
        val now = Instant.fromEpochMilliseconds(1_780_000_000_000L)
        val past =
            TimeTravelEvent(
                Res.string.time_travel_now,
                TimeTravelEventType.FIXED,
                Instant.fromEpochMilliseconds(0),
            )
        val future =
            TimeTravelEvent(Res.string.time_travel_now, TimeTravelEventType.FIXED, now + 3650.days)
        assertTrue(past.isPastAt(now))
        assertFalse(future.isPastAt(now))
    }
}
