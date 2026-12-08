/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.events.SkyEvent
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class UpcomingDatesTest {
    private val today = LocalDate(2026, 12, 7)

    @Test
    fun `the same day is today`() {
        assertEquals(RelativeDay.Today, relativeDay(today, today))
    }

    @Test
    fun `the next day is tomorrow`() {
        assertEquals(RelativeDay.Tomorrow, relativeDay(today, LocalDate(2026, 12, 8)))
    }

    @Test
    fun `two days on counts the days`() {
        assertEquals(RelativeDay.InDays(2), relativeDay(today, LocalDate(2026, 12, 9)))
    }

    @Test
    fun `days count across a month and a year end`() {
        assertEquals(RelativeDay.InDays(75), relativeDay(today, LocalDate(2027, 2, 20)))
    }

    @Test
    fun `a day already past counts as today`() {
        assertEquals(RelativeDay.Today, relativeDay(today, LocalDate(2026, 12, 6)))
    }

    @Test
    fun `the first row always has a badge`() {
        assertTrue(showBadge(0, listOf(today)))
    }

    @Test
    fun `a second row on the same day has no badge`() {
        assertFalse(showBadge(1, listOf(today, today)))
    }

    @Test
    fun `a row on a new day has a badge`() {
        val dates = listOf(today, today, LocalDate(2026, 12, 8))
        assertTrue(showBadge(2, dates))
    }

    @Test
    fun `a moon phase is dated when it happens`() {
        val full = now + 3.days
        assertEquals(full, badgeTime(SkyEvent.MoonPhaseTonight(LunarPhase.FULL, full, 0.0), now))
    }

    @Test
    fun `a planet well placed after midnight is still dated today`() {
        val event =
            SkyEvent.WellPlacedPlanet(
                SolarSystemBody.JUPITER,
                now + 8.hours,
                40.0,
                90.0,
                0.0,
            )
        assertEquals(now, badgeTime(event, now))
    }

    @Test
    fun `a satellite pass is dated when it starts`() {
        val start = now + 2.hours
        val pass =
            SatellitePass("ISS", 25544, start, start, start, 64.0, 250.0, 100.0, -3.4, null)
        assertEquals(start, badgeTime(SkyEvent.SatellitePassTonight(pass, 1.0), now))
    }

    @Test
    fun `an event with no card row gets no badge`() {
        assertNull(badgeTime(SkyEvent.BrightMoon(0.9, null, 0.0), now))
    }

    @Test
    fun `badge rows are in date order and skip events with no row`() {
        val later = SkyEvent.MoonPhaseTonight(LunarPhase.FULL, now + 9.days, 0.0)
        val sooner = SkyEvent.MoonPhaseTonight(LunarPhase.NEW, now + 2.days, 0.0)
        val noRow = SkyEvent.BrightMoon(0.9, null, 0.0)
        assertEquals(
            listOf(sooner, later),
            datedEvents(listOf(later, noRow, sooner), now).map { it.first },
        )
    }

    private companion object {
        val now = Instant.parse("2026-12-07T20:00:00Z")
    }
}
