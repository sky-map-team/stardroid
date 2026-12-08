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

class ComingUpTest {
    @Test
    fun `events come soonest first and stop at the limit`() {
        val list = comingUp(utc(2024, 3, 20, 18), DENVER, listOf(PERSEIDS), UTC)

        assertThat(list.size).isEqualTo(3)
        assertThat(list.map { it.time }).isEqualTo(list.map { it.time }.sorted())
    }

    @Test
    fun `a major shower within 45 days is listed with its dark-sky flag`() {
        // 2024-08-12's moon was about 50% lit, 2025-08-12's about 85%; the dark flag follows.
        val list = comingUp(utc(2024, 7, 20, 18), null, listOf(PERSEIDS), UTC)

        val peak = list.filterIsInstance<ComingUp.ShowerPeak>().single()
        assertThat(peak.shower.id).isEqualTo(PERSEIDS.id)
        assertThat(peak.time).isEqualTo(utc(2024, 8, 12, 22))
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

    private companion object {
        val UTC = TimeZone.UTC
        val LONDON = LatLong(51.51, -0.13)
        val DENVER = LatLong(39.74, -104.99)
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
