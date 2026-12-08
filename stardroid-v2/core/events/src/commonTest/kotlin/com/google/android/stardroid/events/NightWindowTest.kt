/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.RiseSetIndicator
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.nextRiseSetTime
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class NightWindowTest {
    @Test
    fun midLatitudeDecember_isANormalNightMatchingTheRiseSetSolver() {
        val now = utc(2026, 12, 7, 12)
        val night = nightWindow(now, LONDON)

        assertThat(night.kind).isEqualTo(NightKind.NORMAL)
        assertWithinTwoMinutes(night.sunset!!, solver(now, LONDON, RiseSetIndicator.SET))
        assertWithinTwoMinutes(
            night.sunrise!!,
            solver(night.sunset!!, LONDON, RiseSetIndicator.RISE),
        )
        assertThat(night.start).isEqualTo(night.sunset)
        assertThat(night.end).isEqualTo(night.sunrise)
        assertThat(night.sunset!!).isLessThan(night.darkStart!!)
        assertThat(night.darkStart!!).isLessThan(night.astroStart!!)
        assertThat(night.astroStart!!).isLessThan(night.astroEnd!!)
        assertThat(night.astroEnd!!).isLessThan(night.darkEnd!!)
        assertThat(night.darkEnd!!).isLessThan(night.sunrise!!)
    }

    @Test
    fun midLatitudeJune_isDarkButNeverAstronomicallyDark() {
        // At 51.5°N in June the Sun dips to about −15°.
        val now = utc(2026, 6, 21, 12)
        val night = nightWindow(now, LONDON)

        assertThat(night.kind).isEqualTo(NightKind.NORMAL)
        assertWithinTwoMinutes(night.sunset!!, solver(now, LONDON, RiseSetIndicator.SET))
        assertWithinTwoMinutes(
            night.sunrise!!,
            solver(night.sunset!!, LONDON, RiseSetIndicator.RISE),
        )
        assertThat(night.darkStart).isNotNull()
        assertThat(night.darkEnd).isNotNull()
        assertThat(night.astroStart).isNull()
        assertThat(night.astroEnd).isNull()
    }

    @Test
    fun sixtyNorthInJune_hasNoFullDarkness() {
        val night = nightWindow(utc(2026, 6, 21, 12), HELSINKI)

        assertThat(night.kind).isEqualTo(NightKind.NO_FULL_DARKNESS)
        assertThat(night.sunset).isNotNull()
        assertThat(night.sunrise).isNotNull()
        assertThat(night.darkStart).isNull()
        assertThat(night.darkEnd).isNull()
    }

    @Test
    fun seventyNorthInJune_isMidnightSun() {
        val now = utc(2026, 6, 21, 12)
        val night = nightWindow(now, ARCTIC)

        assertThat(night.kind).isEqualTo(NightKind.MIDNIGHT_SUN)
        assertThat(night.start).isEqualTo(now)
        assertThat(night.end).isEqualTo(now + 24.hours)
        assertThat(night.sunset).isNull()
        assertThat(night.sunrise).isNull()
        assertThat(night.darkStart).isNull()
        assertThat(night.astroStart).isNull()
    }

    @Test
    fun seventyNorthInDecember_isPolarNightFromNoonToNoon() {
        val now = utc(2026, 12, 21, 18)
        val night = nightWindow(now, ARCTIC)

        assertThat(night.kind).isEqualTo(NightKind.POLAR_NIGHT)
        assertThat(night.sunset).isNull()
        assertThat(night.sunrise).isNull()
        // Local solar noon at 19°E is about 10:44 UTC.
        assertWithinTwoMinutes(night.start, utc(2026, 12, 21, 10, 44), tolerance = 10)
        assertWithinTwoMinutes(night.end, utc(2026, 12, 22, 10, 44), tolerance = 10)
        assertThat(night.start).isLessThan(night.darkStart!!)
        assertThat(night.darkStart!!).isLessThan(night.darkEnd!!)
        assertThat(night.darkEnd!!).isLessThan(night.end)
    }

    @Test
    fun lateEveningAndSmallHours_giveTheSameNight() {
        val evening = nightWindow(utc(2026, 12, 7, 23), LONDON)
        val smallHours = nightWindow(utc(2026, 12, 8, 2), LONDON)

        assertThat(smallHours).isEqualTo(evening)
        assertThat(evening.sunset!!).isLessThan(utc(2026, 12, 7, 23))
    }

    @Test
    fun theMorning_givesTheComingNight() {
        val now = utc(2026, 12, 8, 10)
        val night = nightWindow(now, LONDON)

        assertThat(night.sunset!!).isGreaterThan(now)
        assertThat(night.sunset!!).isLessThan(now + 12.hours)
    }

    @Test
    fun longArcticNight_openedNearItsEnd_isFoundWhole() {
        // At 65°N in December the night lasts about 21 h, so its sunset is well over half a day back.
        val now = utc(2026, 12, 21, 7)
        val night = nightWindow(now, LatLong(65.0, 25.5))

        assertThat(night.kind).isEqualTo(NightKind.NORMAL)
        assertThat(night.sunset!!).isLessThan(now - 12.hours)
        assertThat(night.sunrise!!).isGreaterThan(now)
    }

    private fun solver(
        after: Instant,
        at: LatLong,
        indicator: RiseSetIndicator,
    ): Instant = nextRiseSetTime(SolarSystemBody.SUN, after, at, indicator)!!

    private fun assertWithinTwoMinutes(
        actual: Instant,
        expected: Instant,
        tolerance: Int = 2,
    ) {
        assertThat(abs((actual - expected).inWholeSeconds))
            .isAtMost(tolerance.minutes.inWholeSeconds)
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
        val HELSINKI = LatLong(60.17, 24.94)
        val ARCTIC = LatLong(70.0, 19.0)
    }
}
