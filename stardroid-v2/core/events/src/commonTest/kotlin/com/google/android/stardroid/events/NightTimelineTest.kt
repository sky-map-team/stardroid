/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.RiseSetIndicator
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.nextRiseSetTime
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class NightTimelineTest {
    private val window = nightWindow(Instant.parse("2026-12-07T12:00:00Z"), LONDON)

    @Test
    fun bands_runThroughTwilightToDarkAndBack_atExactlyTheWindowsTimes() {
        val bands = timeline(window).bands

        assertThat(bands.map { it.level }).containsExactly(0, 1, 2, 3, 2, 1, 0).inOrder()
        assertThat(bands.first().span.start).isEqualTo(window.start)
        assertThat(bands.last().span.end).isEqualTo(window.end)
        // The same grid and bisection as nightWindow, so the same instants.
        assertThat(bands[2].span.start).isEqualTo(window.darkStart)
        assertThat(bands[3].span.start).isEqualTo(window.astroStart)
        assertThat(bands[3].span.end).isEqualTo(window.astroEnd)
        assertThat(bands[4].span.end).isEqualTo(window.darkEnd)
        bands.zipWithNext().forEach { (a, b) -> assertThat(a.span.end).isEqualTo(b.span.start) }
    }

    @Test
    fun noFullDarkness_hasOnlyTheTwoLightestBands() {
        val june = nightWindow(Instant.parse("2026-06-21T12:00:00Z"), HELSINKI)

        val levels = timeline(june, location = HELSINKI).bands.map { it.level }

        assertThat(levels.max()).isAtMost(1)
    }

    @Test
    fun moonLane_risesAndSetsWithTheRiseSetSolver() {
        var crossings = 0
        for (night in 0 until 8) {
            val w = nightWindow(Instant.parse("2026-12-07T12:00:00Z") + night.days, LONDON)
            val spans = (timeline(w).moon?.mark as? TimelineMark.Bar)?.spans.orEmpty()
            for (span in spans) {
                if (span.start > w.start) {
                    assertNear(span.start, moonEvent(span.start, RiseSetIndicator.RISE))
                    crossings++
                }
                if (span.end < w.end) {
                    assertNear(span.end, moonEvent(span.end, RiseSetIndicator.SET))
                    crossings++
                }
            }
        }
        assertThat(crossings).isAtLeast(4)
    }

    @Test
    fun moonLane_inAPolarNight_risesSetsAndRisesAgain() {
        // A noon-to-noon polar night at 70°N is longer than the Moon's day is short of 24 h.
        val w = nightWindow(Instant.parse("2026-12-16T18:00:00Z"), ARCTIC)
        val spans = (timeline(w, location = ARCTIC).moon!!.mark as TimelineMark.Bar).spans

        assertThat(w.kind).isEqualTo(NightKind.POLAR_NIGHT)
        assertThat(spans).hasSize(2)
        assertNear(spans[0].start, moonEvent(spans[0].start, RiseSetIndicator.RISE, ARCTIC))
        assertNear(spans[0].end, moonEvent(spans[0].end, RiseSetIndicator.SET, ARCTIC))
        assertNear(spans[1].start, moonEvent(spans[1].start, RiseSetIndicator.RISE, ARCTIC))
        assertThat(spans[1].end).isEqualTo(w.end)
    }

    @Test
    fun moonLane_isTheMoonsIdWithNoStrongPart() {
        // Two nights before the full moon of 24 December, so up for most of the night.
        val moon = timeline(nightWindow(Instant.parse("2026-12-22T12:00:00Z"), LONDON)).moon!!

        assertThat(moon.objectId).isEqualTo("planet/moon")
        assertThat((moon.mark as TimelineMark.Bar).strong).isEmpty()
    }

    @Test
    fun moonLane_isAbsentWhenTheMoonIsDownAllNight() {
        // The night before the new moon of 9 December: it rises after sunrise.
        assertThat(timeline(window).moon).isNull()
    }

    @Test
    fun planetLane_isFaintAbove10AndStrongAbove25() {
        val jupiter = planet(SolarSystemBody.JUPITER)

        val lane = timeline(window, listOf(jupiter)).lanes.single()
        val bar = lane.mark as TimelineMark.Bar

        assertThat(lane.objectId).isEqualTo("id:JUPITER")
        assertThat(bar.spans).isNotEmpty()
        assertThat(bar.strong).isNotEmpty()
        for (span in bar.spans) {
            if (span.start > window.start) assertAltitudeNear(jupiterAt(span.start), 10.0)
            if (span.end < window.end) assertAltitudeNear(jupiterAt(span.end), 10.0)
            assertThat(jupiterAt(midpoint(span))).isGreaterThan(10.0)
        }
        for (span in bar.strong) {
            if (span.start > window.start) assertAltitudeNear(jupiterAt(span.start), 25.0)
            if (span.end < window.end) assertAltitudeNear(jupiterAt(span.end), 25.0)
            assertThat(jupiterAt(midpoint(span))).isAtLeast(25.0)
            assertThat(bar.spans.any { it.start <= span.start && span.end <= it.end }).isTrue()
        }
    }

    @Test
    fun passLane_isAPointAtCulmination() {
        val culmination = window.start + 3.hours

        val lane = timeline(window, listOf(pass(culmination))).lanes.single()

        assertThat(lane.mark).isEqualTo(TimelineMark.Point(culmination))
    }

    @Test
    fun passOutsideTheWindow_getsNoLane() {
        val before = pass(window.start - 1.hours)
        val after = pass(window.end + 1.hours)

        assertThat(timeline(window, listOf(before, after)).lanes).isEmpty()
    }

    @Test
    fun moreThanThreeLanes_keepsTheFirstThreeInRowOrder() {
        val bright = SkyEvent.BrightMoon(0.9, null, quality = 0.25)
        val passes = (1..5).map { pass(window.start + it.hours) }

        val lanes = timeline(window, listOf(bright) + passes).lanes

        assertThat(lanes.map { it.objectId })
            .containsExactlyElementsIn(passes.take(3).map(::idOf))
            .inOrder()
    }

    @Test
    fun showerLane_runsWhileTheRadiantIsUpAndTheSkyDark() {
        val peak =
            SkyEvent.ShowerPeak(
                GEMINIDS,
                Instant.parse("2026-12-14T22:00:00Z"),
                0,
                0.1,
                0.95,
            )
        val w = nightWindow(Instant.parse("2026-12-14T12:00:00Z"), LONDON)

        val bar = timeline(w, listOf(peak)).lanes.single().mark as TimelineMark.Bar

        assertThat(bar.spans).isNotEmpty()
        assertThat(bar.strong).isEqualTo(bar.spans)
        for (span in bar.spans) {
            val radiantAtStart = altitudeDeg(GEMINIDS.radiant, span.start, LONDON)
            val sunAtStart = sunAt(span.start)
            // Each end is where the radiant reaches 20° or the Sun −12°.
            assertThat(abs(radiantAtStart - 20.0) < 0.3 || abs(sunAtStart + 12.0) < 0.3).isTrue()
            val radiantAtEnd = altitudeDeg(GEMINIDS.radiant, span.end, LONDON)
            val sunAtEnd = sunAt(span.end)
            assertThat(abs(radiantAtEnd - 20.0) < 0.3 || abs(sunAtEnd + 12.0) < 0.3).isTrue()
            assertThat(altitudeDeg(GEMINIDS.radiant, midpoint(span), LONDON)).isGreaterThan(20.0)
            assertThat(sunAt(midpoint(span))).isLessThan(-12.0)
        }
    }

    @Test
    fun moonAndEclipseRows_getNoLane_andLanesKeepTheRowsOrder() {
        val phase =
            SkyEvent.MoonPhaseTonight(LunarPhase.FULL, window.start, quality = 0.45)
        val bright = SkyEvent.BrightMoon(0.9, null, quality = 0.25)
        val saturn = planet(SolarSystemBody.SATURN)
        val jupiter = planet(SolarSystemBody.JUPITER)

        val lanes = timeline(window, listOf(phase, saturn, bright, jupiter)).lanes

        assertThat(lanes.map { it.objectId }).containsExactly("id:SATURN", "id:JUPITER").inOrder()
    }

    @Test
    fun pickLane_isSolidOverThePicksWindow_apartFromTheHighlights() {
        val dark = TimeSpan(window.darkStart!!, window.darkEnd!!)
        val pick = TonightPick(candidate("dso/m45"), dark, 70.0, midpoint(dark), null)

        val result = nightTimeline(window, LONDON, emptyList(), ::idOf, pick = pick)

        assertThat(result.lanes).isEmpty()
        assertThat(result.pick)
            .isEqualTo(TimelineLane("dso/m45", TimelineMark.Bar(listOf(dark), listOf(dark))))
    }

    @Test
    fun pickLane_isClampedToTheNight_andAbsentWithoutAPick() {
        val late = TimeSpan(window.end - 1.hours, window.end + 3.hours)
        val pick = TonightPick(candidate("star/vega"), late, 40.0, window.end, null)

        val bar = nightTimeline(window, LONDON, emptyList(), ::idOf, pick = pick).pick!!.mark

        assertThat((bar as TimelineMark.Bar).spans)
            .containsExactly(TimeSpan(late.start, window.end))
        assertThat(timeline(window).pick).isNull()
    }

    @Test
    fun midnightSun_hasNothingToDraw() {
        val sun = nightWindow(Instant.parse("2026-06-21T12:00:00Z"), ARCTIC)

        val result = timeline(sun, listOf(planet(SolarSystemBody.JUPITER)), ARCTIC)

        assertThat(result.bands).isEmpty()
        assertThat(result.moon).isNull()
        assertThat(result.lanes).isEmpty()
    }

    private fun timeline(
        w: NightWindow,
        highlights: List<SkyEvent> = emptyList(),
        location: LatLong = LONDON,
    ) = nightTimeline(w, location, highlights, objectId = ::idOf)

    private fun idOf(event: SkyEvent): String =
        when (event) {
            is SkyEvent.WellPlacedPlanet -> "id:${event.body}"
            is SkyEvent.SatellitePassTonight -> "id:pass@${event.pass.culmination}"
            else -> "id:other"
        }

    private fun pass(culmination: Instant) =
        SkyEvent.SatellitePassTonight(
            SatellitePass(
                satelliteName = "ISS (ZARYA)",
                noradId = 25544,
                start = culmination - 3.minutes,
                culmination = culmination,
                end = culmination + 3.minutes,
                maxAltitudeDeg = 68.0,
                startAzimuthDeg = 315.0,
                endAzimuthDeg = 110.0,
                peakMagnitude = -3.2,
                shadowEntry = null,
            ),
            quality = 0.8,
        )

    private fun planet(body: SolarSystemBody) =
        SkyEvent.WellPlacedPlanet(body, window.start, 40.0, 120.0, quality = 0.66)

    private fun jupiterAt(t: Instant) =
        altitudeDeg(
            KeplerianEphemeris.topocentricPosition(SolarSystemBody.JUPITER, t, LONDON),
            t,
            LONDON,
        )

    private fun sunAt(t: Instant) =
        altitudeDeg(
            KeplerianEphemeris.topocentricPosition(SolarSystemBody.SUN, t, LONDON),
            t,
            LONDON,
        )

    private fun moonEvent(
        near: Instant,
        indicator: RiseSetIndicator,
        at: LatLong = LONDON,
    ): Instant = nextRiseSetTime(SolarSystemBody.MOON, near - 1.hours, at, indicator)!!

    private fun midpoint(span: TimeSpan) = span.start + (span.end - span.start) / 2

    private fun assertNear(
        actual: Instant,
        expected: Instant,
    ) {
        assertThat(abs((actual - expected).inWholeSeconds)).isAtMost(2.minutes.inWholeSeconds)
    }

    private fun assertAltitudeNear(
        actual: Double,
        expected: Double,
    ) {
        assertThat(abs(actual - expected)).isLessThan(0.3)
    }

    private companion object {
        val LONDON = LatLong(51.5, -0.13)
        val HELSINKI = LatLong(60.17, 24.94)
        val ARCTIC = LatLong(70.0, 19.0)
        val GEMINIDS =
            MeteorShower(
                id = CelestialObjectId("shower/geminids"),
                name = "Geminids",
                radiant = RaDec(112.0, 33.0),
                activeFrom = MonthDay(12, 4),
                peak = MonthDay(12, 14),
                activeTo = MonthDay(12, 17),
                peakZhr = 150,
            )
    }
}
