/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.LunarEclipseType
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.SolarEclipseType
import com.google.android.stardroid.astronomy.SolarSystemBody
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

/**
 * The events engine over the real low-precision ephemeris. Assertions are structural (which
 * events, in what order) rather than numeric where the ephemeris tolerance would make values
 * fragile; reference dates from published almanacs (timeanddate.com).
 */
class TonightSkyTest {
    @Test
    fun showerPeakNight_isTheTopHighlight() {
        // Perseids peak Aug 12: the night of 11/12 Aug, which starts the evening of the 11th.
        val sky = tonightSky(utc(2024, 8, 11, 18), LONDON, listOf(PERSEIDS), UTC)
        val peak = sky.highlights.filterIsInstance<SkyEvent.ShowerPeak>().single()
        assertThat(peak.daysUntilPeak).isEqualTo(0)
        assertThat(peak.shower.id).isEqualTo(PERSEIDS.id)
        assertThat(sky.highlights.first()).isEqualTo(peak)
    }

    @Test
    fun showerPeakDate_namesTheNightThatEndsOnIt() {
        val geminids = PERSEIDS.copy(peak = MonthDay(12, 14))

        val eveningBefore = tonightSky(utc(2026, 12, 13, 18), LONDON, listOf(geminids), UTC)
        val smallHours = tonightSky(utc(2026, 12, 14, 2), LONDON, listOf(geminids), UTC)
        val nextEvening = tonightSky(utc(2026, 12, 14, 18), LONDON, listOf(geminids), UTC)

        assertThat(eveningBefore.showerPeakTonight).isNotNull()
        assertThat(smallHours.showerPeakTonight).isNotNull()
        assertThat(nextEvening.showerPeakTonight).isNull()
    }

    @Test
    fun peakNightUnderWay_countsDownFromNow_notFromThePast() {
        val geminids = PERSEIDS.copy(peak = MonthDay(12, 14))
        val now = utc(2026, 12, 14, 2)

        val sky = tonightSky(now, LONDON, listOf(geminids), UTC)

        assertThat((sky.countdown as CountdownTarget.ToShowerPeak).time).isEqualTo(now)
    }

    @Test
    fun peakOnJan1_startsTheEveningOfDec31() {
        val quadrantids = PERSEIDS.copy(peak = MonthDay(1, 1))

        val sky = tonightSky(utc(2026, 12, 31, 18), LONDON, listOf(quadrantids), UTC)

        assertThat(sky.showerPeakTonight).isNotNull()
    }

    @Test
    fun approachingShower_isCountdownOnly_beyondThreeDays() {
        val sky = tonightSky(utc(2024, 8, 1, 18), LONDON, listOf(PERSEIDS), UTC)
        assertThat(sky.highlights.filterIsInstance<SkyEvent.ShowerPeak>()).isEmpty()
        val countdown = sky.countdown as CountdownTarget.ToShowerPeak
        assertThat(countdown.shower.id).isEqualTo(PERSEIDS.id)
    }

    @Test
    fun countdown_withoutShowers_fallsToNextMoonExtreme() {
        // 2024-01-25 17:54 UTC full moon: from Jan 20 the full moon is the nearest extreme.
        val sky = tonightSky(utc(2024, 1, 20, 18), LONDON, emptyList(), UTC)
        val countdown = sky.countdown as CountdownTarget.ToMoonPhase
        assertThat(countdown.phase).isEqualTo(LunarPhase.FULL)
    }

    @Test
    fun minorShower_neverMakesTheCountdown() {
        val minor = PERSEIDS.copy(id = CelestialObjectId("shower/minor"), peakZhr = 5)
        val sky = tonightSky(utc(2024, 8, 1, 18), LONDON, listOf(minor), UTC)
        assertThat(sky.countdown).isInstanceOf(CountdownTarget.ToMoonPhase::class)
    }

    @Test
    fun brightMoon_neverTheLoneHighlight() {
        // 2024-01-25 is a full moon: bright-moon caveat applies, but with no shower and
        // (possibly) no well-placed planet it must not stand alone as a fake "highlight".
        val sky = tonightSky(utc(2024, 1, 25, 18), LONDON, emptyList(), UTC)
        val brightMoonOnly = sky.highlights.all { it is SkyEvent.BrightMoon }
        if (brightMoonOnly) assertThat(sky.highlights).isEmpty()
    }

    @Test
    fun wellPlacedPlanet_reportedWithDirectionAndAltitude() {
        // Jupiter around its 2023-11-03 opposition: high and bright all evening in London.
        val sky = tonightSky(utc(2023, 11, 10, 17), LONDON, emptyList(), UTC)
        val jupiter =
            sky.highlights
                .filterIsInstance<SkyEvent.WellPlacedPlanet>()
                .single { it.body == SolarSystemBody.JUPITER }
        assertThat(jupiter.bestAltitudeDeg).isGreaterThan(25.0)
        assertThat(jupiter.azimuthDeg).isAtLeast(0.0)
        assertThat(jupiter.azimuthDeg).isAtMost(360.0)
        assertThat(jupiter.from).isGreaterThan(utc(2023, 11, 10, 16))
    }

    @Test
    fun nullLocation_stillCountsDown_butHasNoLocalTimes() {
        val sky = tonightSky(utc(2024, 8, 1, 18), null, listOf(PERSEIDS), UTC)
        assertThat(sky.sunset).isNull()
        assertThat(sky.darknessStart).isNull()
        assertThat(sky.highlights.filterIsInstance<SkyEvent.WellPlacedPlanet>()).isEmpty()
        assertThat(sky.countdown).isInstanceOf(CountdownTarget.ToShowerPeak::class)
    }

    @Test
    fun showerPeakNight_isWorthAnnouncing_andExposesThePeak() {
        val sky = tonightSky(utc(2024, 8, 11, 18), LONDON, listOf(PERSEIDS), UTC)
        assertThat(sky.worthAnnouncing).isTrue()
        assertThat(sky.showerPeakTonight?.shower?.id).isEqualTo(PERSEIDS.id)
    }

    @Test
    fun brightMoonAlone_isNotWorthAnnouncing() {
        val sky = tonightSky(utc(2024, 1, 25, 18), LONDON, emptyList(), UTC)
        if (sky.highlights.all { it.quality < TonightSky.ANNOUNCE_THRESHOLD }) {
            assertThat(sky.worthAnnouncing).isFalse()
        }
        assertThat(sky.showerPeakTonight).isNull()
    }

    @Test
    fun totalLunarEclipse_isTheTopHighlight_whereMoonIsUp() {
        // The 2025-03-14 total lunar eclipse, greatest eclipse ~06:59 UTC — near local midnight
        // in Denver, so the Moon is up and the eclipse should surface as tonight's top highlight.
        val sky = tonightSky(utc(2025, 3, 13, 22), DENVER, emptyList(), UTC)
        val eclipse = sky.highlights.filterIsInstance<SkyEvent.LunarEclipseUpcoming>().single()
        assertThat(eclipse.circumstances.type).isEqualTo(LunarEclipseType.TOTAL)
        assertThat(sky.highlights.first()).isEqualTo(eclipse)
        assertThat(sky.worthAnnouncing).isTrue()
    }

    @Test
    fun totalLunarEclipse_notHighlighted_whereMoonIsDown() {
        // Same eclipse, but near local noon in Dhaka: the Moon (opposite the full-moon Sun) is
        // below the horizon throughout, so it must not be reported as visible there.
        val sky = tonightSky(utc(2025, 3, 13, 22), DHAKA, emptyList(), UTC)
        assertThat(sky.highlights.filterIsInstance<SkyEvent.LunarEclipseUpcoming>()).isEmpty()
    }

    @Test
    fun lunarEclipse_notHighlighted_beyondThreeDayHorizon() {
        val sky = tonightSky(utc(2025, 2, 20, 18), DENVER, emptyList(), UTC)
        assertThat(sky.highlights.filterIsInstance<SkyEvent.LunarEclipseUpcoming>()).isEmpty()
    }

    @Test
    fun lunarEclipse_surfacesEvenWithoutALocation() {
        val sky = tonightSky(utc(2025, 3, 13, 22), null, emptyList(), UTC)
        assertThat(sky.highlights.filterIsInstance<SkyEvent.LunarEclipseUpcoming>()).hasSize(1)
    }

    @Test
    fun highlights_cappedAtThree_bestFirst() {
        val sky = tonightSky(utc(2024, 8, 12, 18), LONDON, listOf(PERSEIDS), UTC)
        assertThat(sky.highlights.size).isAtMost(3)
        assertThat(sky.highlights).isEqualTo(sky.highlights.sortedByDescending { it.quality })
    }

    @Test
    fun upcomingShower_reportsTheNextPeakBeyondTheHighlightHorizon() {
        val events =
            upcomingEvents(EventTarget.Shower(PERSEIDS), utc(2024, 6, 1, 18), LONDON, UTC)
        val peak = events.single() as SkyEvent.ShowerPeak
        assertThat(peak.shower).isEqualTo(PERSEIDS)
        assertThat(peak.daysUntilPeak).isGreaterThan(3)
    }

    @Test
    fun upcomingShower_needsNoLocation() {
        assertThat(
            upcomingEvents(EventTarget.Shower(PERSEIDS), utc(2024, 6, 1, 18), null, UTC).size,
        )
            .isEqualTo(1)
    }

    @Test
    fun upcomingBody_matchesTheSameEventTonightSkyReports() {
        val at = utc(2023, 11, 10, 17)
        val fromSky =
            tonightSky(at, LONDON, emptyList(), UTC)
                .highlights
                .filterIsInstance<SkyEvent.WellPlacedPlanet>()
                .single { it.body == SolarSystemBody.JUPITER }
        val upcoming =
            upcomingEvents(EventTarget.Body(SolarSystemBody.JUPITER), at, LONDON, UTC)
        assertThat(upcoming).isEqualTo(listOf(fromSky))
    }

    @Test
    fun upcomingBody_withoutALocationHasNothingToSay() {
        val events =
            upcomingEvents(EventTarget.Body(SolarSystemBody.JUPITER), utc(2023, 11, 10, 17), null)
        assertThat(events).isEqualTo(emptyList<SkyEvent>())
    }

    @Test
    fun upcomingBody_forAnObjectThatIsNotAPlanetIsEmpty() {
        val events =
            upcomingEvents(
                EventTarget.Body(SolarSystemBody.MOON),
                utc(2023, 11, 10, 17),
                LONDON,
                UTC,
            )
        assertThat(events).isEqualTo(emptyList<SkyEvent>())
    }

    // London saw 42% of the Sun covered at 11:03 UTC on 29 March 2025 (Skyfield + DE421).
    @Test
    fun upcomingSun_isTheNextSolarEclipseSeenFromHere() {
        val events =
            upcomingEvents(
                EventTarget.Body(SolarSystemBody.SUN),
                utc(2023, 11, 10, 17),
                LONDON,
                UTC,
            )
        val eclipse = events.filterIsInstance<SkyEvent.SolarEclipseUpcoming>().single()
        assertThat(eclipse.circumstances.type).isEqualTo(SolarEclipseType.PARTIAL)
        assertThat(eclipse.circumstances.magnitude).isWithin(0.006).of(0.4165)
        val offBy = eclipse.circumstances.greatestEclipse - utc(2025, 3, 29, 11, 3, 26)
        assertThat(offBy.absoluteValue.inWholeSeconds).isLessThan(90L)
    }

    @Test
    fun aSolarEclipseSeenFromHereIsTheTopHighlight() {
        val sky = tonightSky(utc(2026, 8, 11, 12), LONDON, emptyList(), UTC)
        val eclipse = sky.highlights.first()
        assertThat(eclipse).isInstanceOf(SkyEvent.SolarEclipseUpcoming::class)
    }

    @Test
    fun aSolarEclipseOnTheFarSideOfTheWorldIsNotAHighlight() {
        val sydney = LatLong(-33.8688, 151.2093)
        val sky = tonightSky(utc(2026, 8, 11, 12), sydney, emptyList(), UTC)
        assertThat(sky.highlights.filterIsInstance<SkyEvent.SolarEclipseUpcoming>()).isEmpty()
    }

    private companion object {
        val UTC = TimeZone.UTC
        val LONDON = LatLong(51.51, -0.13)
        val DENVER = LatLong(39.74, -104.99)
        val DHAKA = LatLong(23.81, 90.41)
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
            minute: Int = 0,
            second: Int = 0,
        ) = LocalDateTime(year, month, day, hour, minute, second).toInstant(TimeZone.UTC)
    }
}
