/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.astronomy

import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Reference times from timeanddate.com for London; tolerances as in [RiseSetTest]. */
class SunWidgetModelTest {
    @Test
    fun midsummerNight_givesTomorrowsLongDay() {
        // 2024-06-20 23:00 UTC, Sun down: next sunrise 03:43 UTC, sunset 20:21 UTC, 16h38m.
        val model = sunWidgetModel(utc(2024, 6, 20, 23), LONDON)
        assertNear(model.riseTime, utc(2024, 6, 21, 3, 43))
        assertNear(model.setTime, utc(2024, 6, 21, 20, 21))
        assertNear(model.dayLength, 16.hours + 38.minutes)
        assertThat(model.sunUp).isFalse()
    }

    @Test
    fun sunUp_measuresTheDayInProgress() {
        // 2024-12-21 12:00 UTC, Sun up: sunrise was 08:04, sunset 15:53, so 7h49m.
        val model = sunWidgetModel(utc(2024, 12, 21, 12), LONDON)
        assertThat(model.setTime!! < model.riseTime!!).isTrue()
        assertNear(model.setTime, utc(2024, 12, 21, 15, 53))
        assertNear(model.dayLength, 7.hours + 49.minutes)
    }

    @Test
    fun dayLengthChange_followsTheSeason() {
        // London gains about 3m50s a day at the March equinox and loses as much in September.
        val spring = sunWidgetModel(utc(2024, 3, 20, 12), LONDON).dayLengthChange!!
        val autumn = sunWidgetModel(utc(2024, 9, 22, 12), LONDON).dayLengthChange!!
        assertNear(spring, 3.minutes + 50.seconds, within = 1.minutes)
        assertNear(autumn, -(3.minutes + 50.seconds), within = 1.minutes)
    }

    @Test
    fun dayLengthChange_staysPlausibleNearPolarNight() {
        // Tromsø a week before its last sunrise of the year: days shrink fast, but by minutes.
        val change = sunWidgetModel(utc(2024, 11, 19, 12), LatLong(69.65, 18.96)).dayLengthChange!!
        assertThat(change.isNegative()).isTrue()
        assertThat(change.absoluteValue < 1.hours).isTrue()
    }

    @Test
    fun polarTransitions_neverGiveImplausibleSpans() {
        // Tromsø across the start and end of midnight sun and polar night, every 3 hours.
        val tromso = LatLong(69.65, 18.96)
        val windows =
            listOf(utc(2024, 5, 14), utc(2024, 7, 18), utc(2024, 11, 21), utc(2025, 1, 10))
        for (start in windows) {
            val models = (0 until 14 * 8).map { sunWidgetModel(start + (it * 3).hours, tromso) }
            models.forEach { model ->
                model.dayLength?.let { assertThat(it.isPositive() && it <= 24.hours).isTrue() }
                model.dayLengthChange?.let { assertThat(it.absoluteValue < 1.hours).isTrue() }
            }
            // The guards must not blank out the ordinary days on either side of the transition.
            assertThat(models.any { it.dayLength != null }).isTrue()
        }
    }

    @Test
    fun endOfMidnightSun_hasASunsetButNoSpan() {
        // The Sun has been up for weeks, so there's no last sunrise to measure from, yet the
        // first sunset is near: the widget must not call this "up all day".
        val tromso = LatLong(69.65, 18.96)
        val models = (0 until 10 * 24).map { sunWidgetModel(utc(2024, 7, 18) + it.hours, tromso) }
        assertThat(
            models.any { it.dayLength == null && it.sunUp == true && it.setTime != null },
        ).isTrue()
    }

    @Test
    fun polarNight_hasNoDayLength() {
        // Longyearbyen in December: the Sun never rises.
        val model = sunWidgetModel(utc(2024, 12, 21, 12), LatLong(78.22, 15.65))
        assertThat(model.riseTime).isNull()
        assertThat(model.dayLength).isNull()
        assertThat(model.dayLengthChange).isNull()
        assertThat(model.sunUp).isFalse()
    }

    @Test
    fun midnightSun_isUp() {
        val model = sunWidgetModel(utc(2024, 6, 21, 0), LatLong(78.22, 15.65))
        assertThat(model.dayLength).isNull()
        assertThat(model.sunUp).isTrue()
    }

    @Test
    fun noLocation_isEmpty() {
        assertThat(sunWidgetModel(utc(2024, 6, 21, 12), null))
            .isEqualTo(SunWidgetModel(null, null, null, null, null))
    }

    private fun assertNear(
        actual: Instant?,
        expected: Instant,
    ) {
        assertThat(actual).isNotNull()
        assertThat((actual!! - expected).absoluteValue <= TOLERANCE).isTrue()
    }

    private fun assertNear(
        actual: Duration?,
        expected: Duration,
        within: Duration = TOLERANCE,
    ) {
        assertThat(actual).isNotNull()
        assertThat((actual!! - expected).absoluteValue <= within).isTrue()
    }

    private companion object {
        val LONDON = LatLong(51.51, -0.13)
        val TOLERANCE = 3.minutes
    }
}
