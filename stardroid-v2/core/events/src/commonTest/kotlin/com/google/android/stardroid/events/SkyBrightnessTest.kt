/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.RiseSetIndicator
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.horizonAltitudeDeg
import com.google.android.stardroid.astronomy.nextRiseSetTime
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours

class SkyBrightnessTest {
    @Test
    fun `thresholds are the Sun horizon then minus 6 then 12 then 18`() {
        val horizon = horizonAltitudeDeg(SolarSystemBody.SUN)
        assertThat(skyBrightnessAt(horizon)).isEqualTo(SkyBrightness.DAY)
        assertThat(skyBrightnessAt(horizon - 0.01)).isEqualTo(SkyBrightness.CIVIL)
        assertThat(skyBrightnessAt(-6.0)).isEqualTo(SkyBrightness.CIVIL)
        assertThat(skyBrightnessAt(-6.01)).isEqualTo(SkyBrightness.NAUTICAL)
        assertThat(skyBrightnessAt(-12.0)).isEqualTo(SkyBrightness.NAUTICAL)
        assertThat(skyBrightnessAt(-12.01)).isEqualTo(SkyBrightness.ASTRONOMICAL)
        assertThat(skyBrightnessAt(-18.0)).isEqualTo(SkyBrightness.ASTRONOMICAL)
        assertThat(skyBrightnessAt(-18.01)).isEqualTo(SkyBrightness.NIGHT)
    }

    @Test
    fun `fine boundaries agree with nightWindow within the bisection tolerance`() {
        val night = nightWindow(utc(2026, 12, 7, 12), LONDON)
        val spans =
            skyBrightnessSpans(
                TimeSpan(night.sunset!! - 3.hours, night.sunrise!! + 3.hours),
                LONDON,
            )

        val end = { level: SkyBrightness -> spans.last { it.level == level }.span.end }
        assertWithin30s(spans.first { it.level != SkyBrightness.DAY }.span.start, night.sunset!!)
        assertWithin30s(
            spans.first {
                it.level == SkyBrightness.ASTRONOMICAL
            }.span.start,
            night.darkStart!!,
        )
        assertWithin30s(
            spans.first { it.level == SkyBrightness.NIGHT }.span.start,
            night.astroStart!!,
        )
        assertWithin30s(end(SkyBrightness.NIGHT), night.astroEnd!!)
        assertWithin30s(end(SkyBrightness.ASTRONOMICAL), night.darkEnd!!)
        assertWithin30s(spans.last { it.level != SkyBrightness.DAY }.span.end, night.sunrise!!)
    }

    @Test
    fun `fine spans tile the window in order`() {
        val window = TimeSpan(utc(2026, 12, 7, 12), utc(2026, 12, 8, 12))
        val spans = skyBrightnessSpans(window, LONDON)

        assertThat(spans.first().span.start).isEqualTo(window.start)
        assertThat(spans.last().span.end).isEqualTo(window.end)
        spans.zipWithNext().forEach { (a, b) ->
            assertThat(a.span.end).isEqualTo(b.span.start)
            assertThat(a.level).isNotEqualTo(b.level)
        }
    }

    @Test
    fun `an empty window gives no spans`() {
        val t = utc(2026, 12, 7, 12)
        assertThat(skyBrightnessSpans(TimeSpan(t, t), LONDON)).isEmpty()
    }

    @Test
    fun `65N midsummer never gets dark`() {
        val summer = TimeSpan(utc(2026, 6, 21, 0), utc(2026, 6, 22, 0))
        val levels = skyBrightnessSpans(summer, ICELAND).map { it.level }.toSet()
        assertThat(levels.contains(SkyBrightness.NIGHT)).isFalse()
        assertThat(levels.contains(SkyBrightness.ASTRONOMICAL)).isFalse()
        assertThat(levels.contains(SkyBrightness.DAY)).isTrue()
    }

    @Test
    fun `70N midwinter has no day`() {
        val winter = TimeSpan(utc(2026, 12, 21, 0), utc(2026, 12, 22, 0))
        val levels = skyBrightnessSpans(winter, ARCTIC).map { it.level }.toSet()
        assertThat(levels.contains(SkyBrightness.DAY)).isFalse()
        assertThat(levels.contains(SkyBrightness.CIVIL)).isTrue()
    }

    @Test
    fun `70N midsummer is one day span`() {
        val summer = TimeSpan(utc(2026, 6, 21, 0), utc(2026, 6, 22, 0))
        assertThat(skyBrightnessSpans(summer, ARCTIC))
            .isEqualTo(listOf(SkyBrightnessSpan(summer, SkyBrightness.DAY)))
    }

    @Test
    fun `an 80N midwinter day is all astronomical twilight or night`() {
        // The Sun peaks near -13 degrees, just below nautical twilight.
        val window = TimeSpan(utc(2026, 12, 21, 0), utc(2026, 12, 22, 0))
        val fractions =
            dailySkyBrightness(
                window,
                LatLong(80.0, 0.0),
                TimeZone.UTC,
            ).single().fractions
        val dark =
            fractions.getValue(SkyBrightness.ASTRONOMICAL) + fractions.getValue(SkyBrightness.NIGHT)
        assertThat(dark).isEqualTo(1.0)
    }

    @Test
    fun `a daily entry per local day with fractions summing to 1`() {
        val zone = TimeZone.of("Europe/London")
        val days =
            dailySkyBrightness(TimeSpan(utc(2026, 3, 27, 12), utc(2026, 4, 2, 12)), LONDON, zone)

        // 27 Mar to 2 Apr, which crosses the clock change on the 29th.
        assertThat(
            days.map {
                it.date
            },
        ).isEqualTo((0 until 7).map { LocalDate(2026, 3, 27).plus(it, DateTimeUnit.DAY) })
        days.forEach { assertThat(it.fractions.values.sum()).isWithin(1e-9).of(1.0) }
    }

    @Test
    fun `a day ending at local midnight does not add the next day`() {
        val zone = TimeZone.UTC
        val start = LocalDate(2026, 6, 1).atStartOfDayIn(zone)
        val days = dailySkyBrightness(TimeSpan(start, start + 48.hours), LONDON, zone)
        assertThat(days.size).isEqualTo(2)
    }

    @Test
    fun `a window starting mid-day still covers each whole day`() {
        val zone = TimeZone.UTC
        val day = TimeSpan(utc(2026, 12, 7, 0), utc(2026, 12, 8, 0))
        val midDay = TimeSpan(utc(2026, 12, 7, 12), utc(2026, 12, 8, 12))
        val star = { _: Instant -> RaDec(90.0, 20.0) }

        val brightness = dailySkyBrightness(midDay, LONDON, zone)
        assertThat(brightness.size).isEqualTo(2)
        assertThat(brightness.first()).isEqualTo(dailySkyBrightness(day, LONDON, zone).single())
        val dark = dailyDarkHoursUp(midDay, LONDON, zone, 0.0, position = star)
        assertThat(dark.size).isEqualTo(2)
        assertThat(dark.first())
            .isEqualTo(dailyDarkHoursUp(day, LONDON, zone, 0.0, position = star).single())
    }

    @Test
    fun `summer days are longer than winter days at mid latitudes`() {
        val zone = TimeZone.UTC
        val day = { y: Int, m: Int, d: Int ->
            val start = utc(y, m, d, 0)
            dailySkyBrightness(TimeSpan(start, start + 24.hours), LONDON, zone).single()
                .fractions.getValue(SkyBrightness.DAY)
        }
        assertThat(day(2026, 6, 21)).isGreaterThan(day(2026, 12, 21) + 0.2)
    }

    @Test
    fun `a year of days costs about 17k Sun evaluations`() {
        var calls = 0
        val counting =
            object : Ephemeris by KeplerianEphemeris {
                override fun topocentricPosition(
                    body: SolarSystemBody,
                    time: Instant,
                    observer: LatLong,
                ): RaDec {
                    calls++
                    return KeplerianEphemeris.topocentricPosition(body, time, observer)
                }
            }
        val zone = TimeZone.UTC
        val start = LocalDate(2026, 1, 1).atStartOfDayIn(zone)
        val days =
            dailySkyBrightness(TimeSpan(start, start + (365 * 24).hours), LONDON, zone, counting)

        assertThat(days.size).isEqualTo(365)
        assertThat(calls).isEqualTo(365 * 48)
    }

    @Test
    fun `an object up across midnight is one span`() {
        // Dec 7 at London: RA 6h Dec +20 rises in the evening and sets the next morning.
        val star = RaDec(90.0, 20.0)
        val window = TimeSpan(utc(2026, 12, 7, 12), utc(2026, 12, 8, 12))
        val spans = objectUpSpans(window, LONDON, 0.0) { star }

        val up = spans.single()
        val rise = nextRiseSetTime({ star }, window.start, LONDON, RiseSetIndicator.RISE)!!
        val set = nextRiseSetTime({ star }, window.start, LONDON, RiseSetIndicator.SET)!!
        assertWithin30s(up.start, rise)
        assertWithin30s(up.end, set)
        assertThat(up.start).isLessThan(utc(2026, 12, 7, 23, 59))
        assertThat(up.end).isGreaterThan(utc(2026, 12, 8, 0, 1))
    }

    @Test
    fun `an object up for the whole window is one span equal to it`() {
        val window = TimeSpan(utc(2026, 12, 7, 22), utc(2026, 12, 8, 4))
        assertThat(objectUpSpans(window, LONDON, 0.0) { RaDec(90.0, 20.0) })
            .isEqualTo(listOf(window))
    }

    @Test
    fun `a higher horizon gives a shorter span starting at that altitude`() {
        val star = RaDec(90.0, 20.0)
        val window = TimeSpan(utc(2026, 12, 7, 12), utc(2026, 12, 8, 12))
        val horizon = objectUpSpans(window, LONDON, 0.0) { star }.single()
        val high = objectUpSpans(window, LONDON, 20.0) { star }.single()

        assertThat(high.start).isGreaterThan(horizon.start)
        assertThat(high.end).isLessThan(horizon.end)
        assertThat(altitudeDeg(star, high.start, LONDON)).isWithin(0.2).of(20.0)
        assertThat(altitudeDeg(star, high.end, LONDON)).isWithin(0.2).of(20.0)
    }

    @Test
    fun `a circumpolar star gives one full span and a never-up star none`() {
        val window = TimeSpan(utc(2026, 12, 7, 12), utc(2026, 12, 9, 12))
        assertThat(objectUpSpans(window, LONDON, 0.0) { RaDec(37.95, 89.26) })
            .isEqualTo(listOf(window))
        assertThat(objectUpSpans(window, LONDON, 0.0) { RaDec(0.0, -80.0) }).isEmpty()
    }

    @Test
    fun `the Moon's span runs from its rise to its set using the Moon horizon`() {
        val moon = SolarSystemBody.MOON
        val rise = nextRiseSetTime(moon, utc(2026, 12, 7, 0), LONDON, RiseSetIndicator.RISE)!!
        val set = nextRiseSetTime(moon, rise, LONDON, RiseSetIndicator.SET)!!
        val window = TimeSpan(rise - 2.hours, set + 2.hours)
        val moonPosition = { t: Instant ->
            KeplerianEphemeris.topocentricPosition(moon, t, LONDON)
        }

        val up = objectUpSpans(window, LONDON, horizonAltitudeDeg(moon), moonPosition).single()
        assertWithin30s(up.start, rise)
        assertWithin30s(up.end, set)
    }

    @Test
    fun `dark hours up counts only the hours the Sun is below nautical twilight`() {
        val zone = TimeZone.UTC
        val day = utc(2026, 12, 7, 0)
        val window = TimeSpan(day, day + 24.hours)
        val always = dailyDarkHoursUp(window, LONDON, zone, 0.0) { RaDec(37.95, 89.26) }.single()
        val nightHours =
            dailySkyBrightness(window, LONDON, zone).single().fractions.let {
                (it.getValue(SkyBrightness.ASTRONOMICAL) + it.getValue(SkyBrightness.NIGHT)) * 24
            }
        assertThat(always.hours).isWithin(1e-9).of(nightHours)
        assertThat(always.hours).isGreaterThan(10.0)

        val never = dailyDarkHoursUp(window, LONDON, zone, 0.0) { RaDec(0.0, -80.0) }.single()
        assertThat(never.hours).isEqualTo(0.0)
    }

    @Test
    fun `dark hours up scales with the real length of a DST day`() {
        val zone = TimeZone.of("Europe/London")
        val days = listOf(LocalDate(2026, 3, 29) to 23.0, LocalDate(2026, 10, 25) to 25.0)
        for ((date, dayHours) in days) {
            val window =
                TimeSpan(
                    date.atStartOfDayIn(zone),
                    date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone),
                )
            val always =
                dailyDarkHoursUp(
                    window,
                    LONDON,
                    zone,
                    0.0,
                ) { RaDec(37.95, 89.26) }.single()
            val fractions = dailySkyBrightness(window, LONDON, zone).single().fractions
            val dark =
                fractions.getValue(SkyBrightness.ASTRONOMICAL) +
                    fractions.getValue(SkyBrightness.NIGHT)
            assertThat(always.hours).isWithin(1e-9).of(dark * dayHours)
        }
    }

    @Test
    fun `dark hours up is zero in a 65N summer with no darkness`() {
        val start = utc(2026, 6, 21, 0)
        val hours =
            dailyDarkHoursUp(TimeSpan(start, start + 24.hours), ICELAND, TimeZone.UTC, 0.0) {
                RaDec(37.95, 89.26)
            }.single()
        assertThat(hours.hours).isEqualTo(0.0)
    }

    private fun assertWithin30s(
        actual: Instant,
        expected: Instant,
    ) {
        assertThat(abs((actual - expected).inWholeSeconds)).isAtMost(30L)
    }

    private fun utc(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int = 0,
    ): Instant = LocalDateTime(year, month, day, hour, minute).toInstant(TimeZone.UTC)

    private companion object {
        val LONDON = LatLong(51.5, -0.13)
        val ICELAND = LatLong(65.0, -18.0)
        val ARCTIC = LatLong(70.0, 19.0)
    }
}
