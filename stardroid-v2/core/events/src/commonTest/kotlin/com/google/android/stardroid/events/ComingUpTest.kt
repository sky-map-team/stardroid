/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.nextLunarEclipse
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class ComingUpTest {
    @Test
    fun `events come soonest first and stop at the limit`() {
        val list = comingUp(utc(2024, 3, 20, 18), DENVER, listOf(PERSEIDS), UTC)

        assertThat(list.size).isEqualTo(3)
        assertThat(list.map { it.time }).isEqualTo(list.map { it.time }.sorted())
    }

    @Test
    fun `a major shower within 45 days is listed with its dark-sky flag`() {
        // The peak date is the night's end, so the night starts the evening of 11 Aug.
        val list = comingUp(utc(2024, 7, 20, 18), null, listOf(PERSEIDS), UTC)

        val peak = list.filterIsInstance<ComingUp.ShowerPeak>().single()
        assertThat(peak.shower.id).isEqualTo(PERSEIDS.id)
        assertThat(peak.time).isEqualTo(utc(2024, 8, 11, 22))
    }

    @Test
    fun `a peak night under way after midnight is not listed as coming up`() {
        val geminids = PERSEIDS.copy(peak = MonthDay(12, 14))

        val list = comingUp(utc(2026, 12, 14, 2), null, listOf(geminids), UTC)

        assertThat(list.filterIsInstance<ComingUp.ShowerPeak>()).isEmpty()
    }

    @Test
    fun `a shower of ZHR 20 or more qualifies and one below does not`() {
        val borderline = PERSEIDS.copy(id = CelestialObjectId("shower/b"), peakZhr = 20)
        val minor = PERSEIDS.copy(id = CelestialObjectId("shower/m"), peakZhr = 19)

        val list = comingUp(utc(2024, 7, 20, 18), null, listOf(borderline, minor), UTC)

        val ids = list.filterIsInstance<ComingUp.ShowerPeak>().map { it.shower.id.value }
        assertThat(ids).isEqualTo(listOf("shower/b"))
    }

    @Test
    fun `a shower more than 45 days out is left to a later night`() {
        val list = comingUp(utc(2024, 6, 20, 18), null, listOf(PERSEIDS), UTC)

        assertThat(list.filterIsInstance<ComingUp.ShowerPeak>()).isEmpty()
    }

    @Test
    fun `the next new and full Moon are both listed`() {
        val list = comingUp(utc(2024, 3, 20, 18), null, emptyList(), UTC, limit = 5)

        val phases = list.filterIsInstance<ComingUp.MoonPhase>().map { it.phase }
        assertThat(phases.toSet()).isEqualTo(setOf(LunarPhase.NEW, LunarPhase.FULL))
    }

    @Test
    fun `eclipses seen from the location within 180 days are listed`() {
        // 2024-03-25's penumbral lunar eclipse and 2024-04-08's solar eclipse, from Denver.
        val list = comingUp(utc(2024, 3, 20, 18), DENVER, emptyList(), UTC, limit = 6)

        assertThat(list.filterIsInstance<ComingUp.LunarEclipse>()).hasSize(1)
        assertThat(list.filterIsInstance<ComingUp.SolarEclipse>()).hasSize(1)
    }

    @Test
    fun `an eclipse beyond 180 days is not listed`() {
        // From Denver the next solar eclipse after 2024-04-08 is years away.
        val list = comingUp(utc(2024, 4, 10, 18), DENVER, emptyList(), UTC, limit = 10)

        assertThat(list.filterIsInstance<ComingUp.SolarEclipse>()).isEmpty()
        list.filterIsInstance<ComingUp.LunarEclipse>().forEach {
            assertThat(
                it.time,
            ).isLessThan(utc(2024, 4, 10, 18) + COMING_UP_ECLIPSE_HORIZON_DAYS.days)
        }
    }

    @Test
    fun `without a location there are no eclipses`() {
        val list = comingUp(utc(2024, 3, 20, 18), null, emptyList(), UTC, limit = 10)

        assertThat(list.filterIsInstance<ComingUp.LunarEclipse>()).isEmpty()
        assertThat(list.filterIsInstance<ComingUp.SolarEclipse>()).isEmpty()
        assertThat(list.filterIsInstance<ComingUp.MoonPhase>()).hasSize(2)
    }

    @Test
    fun `a shower peaking tonight is left out`() {
        val list = comingUp(utc(2024, 8, 12, 18), null, listOf(PERSEIDS), UTC, limit = 10)

        assertThat(list.filterIsInstance<ComingUp.ShowerPeak>()).isEmpty()
    }

    @Test
    fun `a Moon phase within 24 hours is left out`() {
        // The full moon is 2024-03-25 about 07:00 UTC, 13 hours after the evening of the 24th.
        val list = comingUp(utc(2024, 3, 24, 18), null, emptyList(), UTC, limit = 10)

        assertThat(list.filterIsInstance<ComingUp.MoonPhase>().map { it.phase })
            .isEqualTo(listOf(LunarPhase.NEW))
    }

    @Test
    fun `an event already shown as a highlight is not listed twice`() {
        val now = utc(2024, 8, 10, 18)
        val sky = tonightSky(now, LONDON, listOf(PERSEIDS), UTC, limit = 20)
        val shown = sky.highlights
        assertThat(shown.filterIsInstance<SkyEvent.ShowerPeak>()).hasSize(1)

        val without = comingUp(now, LONDON, listOf(PERSEIDS), UTC, limit = 10)
        val with = comingUp(now, LONDON, listOf(PERSEIDS), UTC, limit = 10, shown = shown)

        assertThat(without.filterIsInstance<ComingUp.ShowerPeak>()).hasSize(1)
        assertThat(with.filterIsInstance<ComingUp.ShowerPeak>()).isEmpty()
    }

    @Test
    fun `an eclipse already in progress after local midnight is not listed`() {
        // The 2025-03-14 total eclipse peaks at 06:58 UTC: 23:58 on the 13th in Phoenix (UTC-7).
        val before = comingUp(utc(2025, 3, 12, 18), DENVER, emptyList(), PHOENIX, limit = 10)
        val greatest = before.filterIsInstance<ComingUp.LunarEclipse>().single().time
        val now = greatest + 1.hours
        // The solver's start point shifts the instant by milliseconds.
        val stillAhead = nextLunarEclipse(now)!!.greatestEclipse
        assertThat((stillAhead - greatest).absoluteValue).isLessThan(1.minutes)

        val after = comingUp(now, DENVER, emptyList(), PHOENIX, limit = 10)

        assertThat(after.filterIsInstance<ComingUp.LunarEclipse>()).isEmpty()
        after.forEach { assertThat(it.time).isGreaterThan(now) }
    }

    @Test
    fun `a lunar eclipse with the Moon down is skipped for the next visible one`() {
        // 2025-03-14's eclipse is at midday in Dhaka; 2025-09-07's is after midnight, 179 days on.
        val now = utc(2025, 3, 12)
        val list = comingUp(now, DHAKA, emptyList(), UTC, limit = 10)

        val eclipse = list.filterIsInstance<ComingUp.LunarEclipse>().single()
        assertThat(eclipse.time).isGreaterThan(utc(2025, 9, 7))
        assertThat(eclipse.time).isLessThan(utc(2025, 9, 8))
    }

    @Test
    fun `the same instant is tonight in Auckland but tomorrow in UTC`() {
        // 2024-08-10 20:00 UTC is already the morning of the 11th in New Zealand, the Perseids'
        // peak night starting that evening.
        val now = utc(2024, 8, 10, 20)

        val inUtc = comingUp(now, null, listOf(PERSEIDS), UTC, limit = 10)
        val inAuckland = comingUp(now, null, listOf(PERSEIDS), AUCKLAND, limit = 10)

        assertThat(inUtc.filterIsInstance<ComingUp.ShowerPeak>()).hasSize(1)
        assertThat(inAuckland.filterIsInstance<ComingUp.ShowerPeak>()).isEmpty()
    }

    @Test
    fun `a lunar eclipse shown as a highlight is not listed twice`() {
        val now = utc(2024, 3, 20, 18)
        val eclipse =
            comingUp(now, DENVER, emptyList(), UTC, limit = 10)
                .filterIsInstance<ComingUp.LunarEclipse>()
                .single()
                .circumstances

        val list =
            comingUp(
                now,
                DENVER,
                emptyList(),
                UTC,
                limit = 10,
                shown = listOf(SkyEvent.LunarEclipseUpcoming(eclipse, 0.5)),
            )

        assertThat(list.filterIsInstance<ComingUp.LunarEclipse>()).isEmpty()
    }

    private companion object {
        val UTC = TimeZone.UTC
        val LONDON = LatLong(51.51, -0.13)
        val DENVER = LatLong(39.74, -104.99)
        val DHAKA = LatLong(23.81, 90.41)
        val PHOENIX = TimeZone.of("America/Phoenix")
        val AUCKLAND = TimeZone.of("Pacific/Auckland")
        val PERSEIDS =
            MeteorShower(
                id = CelestialObjectId("shower/perseids"),
                name = "Perseids",
                radiant = RaDec(46.2, 57.4),
                activeFrom = MonthDay(7, 17),
                peak = MonthDay(8, 12),
                activeTo = MonthDay(8, 24),
                peakZhr = 100,
            )

        fun utc(
            year: Int,
            month: Int,
            day: Int,
            hour: Int = 0,
        ) = LocalDateTime(year, month, day, hour, 0, 0).toInstant(TimeZone.UTC)
    }
}
