/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.MeeusEphemeris
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.test.Test

class MajorShowerPeakTest {
    private fun next(
        showers: List<MeteorShower>,
        location: LatLong,
        zone: TimeZone,
    ) = nextMajorShowerPeak(AFTER_GEMINIDS, showers, location, zone, MeeusEphemeris)

    @Test
    fun `a minor shower is passed over for a later major one`() {
        val (shower, peak) = next(listOf(URSIDS, QUADRANTIDS), LONDON, LONDON_ZONE)!!
        assertThat(shower).isEqualTo(QUADRANTIDS)
        assertThat(peak).isEqualTo(Instant.parse("2027-01-03T22:00:00Z"))
    }

    @Test
    fun `a major shower whose radiant stays low here is passed over`() {
        // The Quadrantids' radiant, at +49 degrees, gets no higher than 7 degrees over Sydney.
        val (shower, peak) = next(listOf(QUADRANTIDS, ETA_AQUARIIDS), SYDNEY, SYDNEY_ZONE)!!
        assertThat(shower).isEqualTo(ETA_AQUARIIDS)
        assertThat(peak).isEqualTo(Instant.parse("2027-05-05T12:00:00Z"))
    }

    @Test
    fun `none when no major shower can be seen`() {
        assertThat(next(listOf(QUADRANTIDS, URSIDS), SYDNEY, SYDNEY_ZONE)).isNull()
    }

    private companion object {
        val AFTER_GEMINIDS: Instant = Instant.parse("2026-12-15T12:00:00Z")
        val LONDON = LatLong(51.51, -0.13)
        val LONDON_ZONE = TimeZone.of("Europe/London")
        val SYDNEY = LatLong(-33.87, 151.21)
        val SYDNEY_ZONE = TimeZone.of("Australia/Sydney")

        fun shower(
            id: String,
            radiant: RaDec,
            peak: MonthDay,
            zhr: Int,
        ) = MeteorShower(
            id = CelestialObjectId("shower/$id"),
            name = id,
            radiant = radiant,
            activeFrom = peak,
            peak = peak,
            activeTo = peak,
            peakZhr = zhr,
        )

        val QUADRANTIDS = shower("quadrantids", RaDec(230.0, 49.0), MonthDay(1, 4), 120)
        val URSIDS = shower("ursids", RaDec(217.0, 76.0), MonthDay(12, 22), 10)
        val ETA_AQUARIIDS = shower("aquariids", RaDec(338.0, -1.0), MonthDay(5, 6), 50)
    }
}
