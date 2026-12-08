/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightTimeline
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.TimelineLane
import com.google.android.stardroid.events.TimelineMark
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours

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
