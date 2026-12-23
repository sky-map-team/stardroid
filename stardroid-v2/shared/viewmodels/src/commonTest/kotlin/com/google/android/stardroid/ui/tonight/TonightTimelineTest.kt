/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightTimeline
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.SkyBand
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.TimelineLane
import com.google.android.stardroid.events.TimelineMark
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.surfaces.targetObjectId
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.text.TextId
import com.google.android.stardroid.text.TextSource
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class TonightTimelineTest {
    private val span = TimeSpan(at(16), at(16) + 16.hours)

    @Test
    fun timelineX_mapsTheSpanOntoTheWidth() {
        assertThat(timelineX(span.start, span, 320f)).isEqualTo(0f)
        assertThat(timelineX(span.end, span, 320f)).isEqualTo(320f)
        assertThat(timelineX(span.start + 8.hours, span, 320f)).isEqualTo(160f)
        assertThat(timelineX(span.start + 4.hours, span, 320f)).isEqualTo(80f)
    }

    @Test
    fun timelineX_clampsOutsideTheSpan() {
        assertThat(timelineX(span.start - 1.hours, span, 320f)).isEqualTo(0f)
        assertThat(timelineX(span.end + 1.hours, span, 320f)).isEqualTo(320f)
    }

    @Test
    fun timelineX_ofAnEmptySpan_isTheLeftEdge() {
        assertThat(timelineX(at(16), TimeSpan(at(16), at(16)), 320f)).isEqualTo(0f)
    }

    @Test
    fun description_saysWhenItIsDarkAndWhenTheMoonRises() {
        val timeline = timeline(moon = listOf(TimeSpan(at(21), span.end)))

        assertThat(describe(timeline)).isEqualTo("Dark from 18 to 06. Moon up from 21.")
    }

    @Test
    fun description_moonSetting_upAllNight_andBetween() {
        assertThat(describe(timeline(moon = listOf(TimeSpan(span.start, at(23))))))
            .isEqualTo("Dark from 18 to 06. Moon up until 23.")
        assertThat(describe(timeline(moon = listOf(span))))
            .isEqualTo("Dark from 18 to 06. Moon up all night.")
        assertThat(describe(timeline(moon = listOf(TimeSpan(at(19), at(23))))))
            .isEqualTo("Dark from 18 to 06. Moon up from 19 to 23.")
    }

    @Test
    fun description_withoutDarknessOrMoon() {
        val light = timeline(moon = listOf(span), astro = null)
        assertThat(describe(light)).isEqualTo("Moon up all night.")

        assertThat(describe(timeline(moon = null, astro = null))).isNull()
    }

    @Test
    fun description_polarNightDarkNoonToNoon_givesNoDarkTimes() {
        val polar = timeline(moon = null, astro = span)

        assertThat(describe(polar)).isNull()
    }

    @Test
    fun hourTicks_areEveryEvenLocalHourInsideTheSpan() {
        val ticks = hourTicks(TimeSpan(at(17) + 30.minutes, at(23)), TimeZone.UTC) { "h$it" }

        assertThat(ticks.map { it.label }).isEqualTo(listOf("h18", "h20", "h22"))
        assertThat(ticks.first().at).isEqualTo(at(18))
    }

    @Test
    fun hourTicks_includeTheEdgesWhenTheyFallOnAnEvenHour() {
        val ticks = hourTicks(TimeSpan(at(18), at(22)), TimeZone.UTC) { "$it" }

        assertThat(ticks.map { it.label }).isEqualTo(listOf("18", "20", "22"))
    }

    @Test
    fun hourTicks_followTheLocalZone() {
        // UTC+1: 17:00 UTC is 18:00 local, an even hour.
        val ticks = hourTicks(TimeSpan(at(16), at(20)), TimeZone.of("Etc/GMT-1")) { "$it" }

        assertThat(ticks.map { it.label }).isEqualTo(listOf("18", "20"))
        assertThat(ticks.first().at).isEqualTo(at(17))
    }

    @Test
    fun hourTicks_inAHalfHourZoneLandOnLocalHours() {
        val ticks = hourTicks(TimeSpan(at(10), at(16)), TimeZone.of("Asia/Kolkata")) { "$it" }

        // 5:30 ahead: 16:00 local is 10:30 UTC.
        assertThat(ticks.first().at).isEqualTo(at(10) + 30.minutes)
        assertThat(ticks.map { it.label }).isEqualTo(listOf("16", "18", "20"))
    }

    @Test
    fun moonLabel_risesSetsOrStaysUp() {
        val t = ::hourOf
        assertThat(moonLabel(timeline(moon = listOf(TimeSpan(at(21), span.end))), t))
            .isEqualTo(MoonLabel.Rises(50, "21"))
        assertThat(moonLabel(timeline(moon = listOf(TimeSpan(span.start, at(23)))), t))
            .isEqualTo(MoonLabel.Sets(50, "23"))
        assertThat(moonLabel(timeline(moon = listOf(span)), t))
            .isEqualTo(MoonLabel.UpAllNight(50))
        assertThat(moonLabel(timeline(moon = null), t)).isNull()
    }

    @Test
    fun moonLabel_settingExactlyAtTheWindowEnd_staysUp() {
        val up = TimeSpan(at(21), span.end)
        assertThat(moonLabel(timeline(moon = listOf(TimeSpan(span.start, span.end))), ::hourOf))
            .isEqualTo(MoonLabel.UpAllNight(50))
        assertThat(moonLabel(timeline(moon = listOf(up)), ::hourOf))
            .isEqualTo(MoonLabel.Rises(50, "21"))
    }

    @Test
    fun moonLabel_roundsThePercentToTheNearest() {
        val lit = timeline(moon = listOf(span)).copy(moonIllumination = 0.786)

        assertThat(moonLabel(lit, ::hourOf)).isEqualTo(MoonLabel.UpAllNight(79))
        assertThat(moonLabel(lit.copy(moonIllumination = 0.994), ::hourOf))
            .isEqualTo(MoonLabel.UpAllNight(99))
    }

    @Test
    fun hourTicks_acrossTheAutumnChange_haveEachHourOnce() {
        val ny = TimeZone.of("America/New_York")
        val start = LocalDateTime(2026, 11, 1, 0, 0).toInstant(ny)
        val ticks = hourTicks(TimeSpan(start, start + 9.hours), ny) { "$it" }

        assertThat(ticks.map { it.label }).isEqualTo(listOf("0", "2", "4", "6", "8"))
        val london = TimeZone.of("Europe/London")
        val l = LocalDateTime(2026, 10, 25, 0, 0).toInstant(london)
        val lt = hourTicks(TimeSpan(l, l + 9.hours), london) { "$it" }
        assertThat(lt.map { it.label }).isEqualTo(listOf("0", "2", "4", "6", "8"))
    }

    @Test
    fun hourTicks_whenTheAutumnChangeRepeatsAnEvenHour_tickItOnce() {
        // Central Europe goes back from 03:00 to 02:00, so 02:00 happens twice.
        val berlin = TimeZone.of("Europe/Berlin")
        val start = LocalDateTime(2026, 10, 25, 0, 0).toInstant(berlin)
        val ticks = hourTicks(TimeSpan(start, start + 9.hours), berlin) { "$it" }

        assertThat(ticks.map { it.label }).isEqualTo(listOf("0", "2", "4", "6", "8"))
    }

    @Test
    fun hourTicks_acrossTheSpringChange_skipTheMissingHour() {
        val ny = TimeZone.of("America/New_York")
        val start = LocalDateTime(2026, 3, 8, 0, 0).toInstant(ny)
        val ticks = hourTicks(TimeSpan(start, start + 7.hours), ny) { "$it" }

        assertThat(ticks.map { it.label }).isEqualTo(listOf("0", "4", "6", "8"))
    }

    @Test
    fun laneLabels_aLaneWithNoMatchingEventHasAnEmptyLabel() {
        val lane = TimelineLane("planet/mars", TimelineMark.Bar(listOf(span), emptyList()))
        val text = NotificationText(TextSource { id, _ -> "$id" }) { "t" }

        val labels =
            laneLabels(
                timeline(moon = null).copy(lanes = listOf(lane)),
                emptyList(),
                text,
                ::hourOf,
            )

        assertThat(labels).isEqualTo(listOf(LaneLabel("", 0.0)))
    }

    @Test
    fun moonAlpha_growsWithTheLitFraction() {
        assertThat(abs(moonAlpha(0.0) - 0.3f) < 1e-6f).isTrue()
        assertThat(abs(moonAlpha(1.0) - 0.9f) < 1e-6f).isTrue()
        assertThat(moonAlpha(5.0)).isEqualTo(moonAlpha(1.0))
    }

    @Test
    fun darkLabelCentre_isTheMiddleOfTheLongestDarkBand() {
        val bands =
            listOf(
                SkyBand(TimeSpan(at(16), at(18)), 0),
                SkyBand(TimeSpan(at(18), at(20)), 3),
                SkyBand(TimeSpan(at(20), at(21)), 2),
                SkyBand(TimeSpan(at(21), at(27)), 3),
            )

        assertThat(darkLabelCentre(timeline(moon = null).copy(bands = bands))).isEqualTo(at(24))
        assertThat(darkLabelCentre(timeline(moon = null))).isNull()
    }

    @Test
    fun labelStartX_keepsTheLabelInsideTheWidth() {
        assertThat(labelStartX(10f, 40f, 300f)).isEqualTo(10f)
        assertThat(labelStartX(290f, 40f, 300f)).isEqualTo(260f)
        assertThat(labelStartX(-5f, 40f, 300f)).isEqualTo(0f)
        assertThat(labelStartX(5f, 400f, 300f)).isEqualTo(0f)
    }

    @Test
    fun hourLabelStarts_centreEveryLabelThatFits() {
        assertThat(hourLabelStarts(listOf(50f, 150f, 250f), listOf(40f, 30f, 40f), 300f, 4f))
            .isEqualTo(listOf(30f, 135f, 230f))
    }

    @Test
    fun hourLabelStarts_keepAnEdgeLabelWithRoom() {
        assertThat(hourLabelStarts(listOf(5f, 150f, 298f), listOf(40f, 40f, 40f), 300f, 4f))
            .isEqualTo(listOf(0f, 130f, 260f))
    }

    @Test
    fun hourLabelStarts_leaveOutAnEdgeLabelThatWouldTouchItsNeighbour() {
        // Pushed in from either edge, the outer labels end 2 px from the next one.
        assertThat(
            hourLabelStarts(listOf(2f, 62f, 238f, 298f), listOf(40f, 40f, 40f, 40f), 300f, 4f),
        ).isEqualTo(listOf(null, 42f, 218f, null))
    }

    @Test
    fun hourLabelStarts_thinOutLabelsTooWideForTheirSpacing() {
        assertThat(
            hourLabelStarts(listOf(40f, 90f, 140f, 190f), listOf(60f, 60f, 60f, 60f), 300f, 4f),
        ).isEqualTo(listOf(10f, null, 110f, null))
    }

    @Test
    fun hourLabelStarts_keepLabelsExactlyTheGapApart() {
        assertThat(hourLabelStarts(listOf(50f, 94f), listOf(40f, 40f), 300f, 4f))
            .isEqualTo(listOf(30f, 74f))
        assertThat(hourLabelStarts(listOf(50f, 93f), listOf(40f, 40f), 300f, 4f))
            .isEqualTo(listOf(30f, null))
    }

    @Test
    fun hourLabelStarts_keepALoneLabelWiderThanTheChart() {
        assertThat(hourLabelStarts(listOf(150f), listOf(400f), 300f, 4f)).isEqualTo(listOf(0f))
    }

    @Test
    fun hourLabelStarts_whenBothEdgeLabelsCollide_keepTheFirst() {
        assertThat(hourLabelStarts(listOf(5f, 55f), listOf(40f, 40f), 60f, 4f))
            .isEqualTo(listOf(0f, null))
    }

    @Test
    fun hourLabelStarts_withNoTicks_areEmpty() {
        assertThat(hourLabelStarts(emptyList(), emptyList(), 300f, 4f))
            .isEqualTo(emptyList<Float?>())
    }

    @Test
    fun laneLabels_nameTheHighlightAndTimeASatellitePass() {
        val jupiter = SkyEvent.WellPlacedPlanet(SolarSystemBody.JUPITER, at(19), 60.0, 90.0, 0.7)
        val pass =
            SkyEvent.SatellitePassTonight(
                SatellitePass(
                    satelliteName = "ISS",
                    noradId = 25544,
                    start = at(19),
                    culmination = at(20),
                    end = at(21),
                    maxAltitudeDeg = 50.0,
                    startAzimuthDeg = 270.0,
                    endAzimuthDeg = 90.0,
                    peakMagnitude = -3.0,
                    shadowEntry = null,
                ),
                0.3,
            )
        val lanes =
            listOf(
                TimelineLane(jupiter.targetObjectId, TimelineMark.Bar(listOf(span), emptyList())),
                TimelineLane(pass.targetObjectId, TimelineMark.Point(at(20))),
            )
        val text = NotificationText(TextSource { id, _ -> "$id" }) { "t" }

        val labels =
            laneLabels(
                timeline(moon = null).copy(lanes = lanes),
                listOf(jupiter, pass),
                text,
                ::hourOf,
            )

        assertThat(labels.map { it.quality }).isEqualTo(listOf(0.7, 0.3))
        assertThat(labels[0].text).isEqualTo("${TextId.BODY_JUPITER}")
        assertThat(labels[1].text.endsWith(" 20")).isTrue()
    }

    private fun describe(timeline: NightTimeline) =
        timelineDescription(timeline, ::hourOf, SENTENCES)

    private fun timeline(
        moon: List<TimeSpan>?,
        astro: TimeSpan? = TimeSpan(at(18), at(18) + 12.hours),
    ): NightTimeline {
        val window =
            NightWindow(
                kind = NightKind.NORMAL,
                start = span.start,
                end = span.end,
                sunset = span.start,
                darkStart = astro?.start,
                darkEnd = astro?.end,
                astroStart = astro?.start,
                astroEnd = astro?.end,
                sunrise = span.end,
            )
        return NightTimeline(
            window = window,
            bands = emptyList(),
            moon = moon?.let { TimelineLane("planet/moon", TimelineMark.Bar(it, emptyList())) },
            moonIllumination = 0.5,
            lanes = emptyList(),
        )
    }

    private fun hourOf(t: Instant): String =
        ((t.epochSeconds / 3600) % 24).toString().padStart(2, '0')

    private companion object {
        fun at(hourUtc: Int): Instant = Instant.parse("2026-12-07T00:00:00Z") + hourUtc.hours

        val SENTENCES =
            TimelineSentences(
                dark = { from, to -> "Dark from $from to $to." },
                moonUpAllNight = "Moon up all night.",
                moonUpFrom = { "Moon up from $it." },
                moonUpUntil = { "Moon up until $it." },
                moonUpBetween = { from, to -> "Moon up from $from to $to." },
            )
    }
}
