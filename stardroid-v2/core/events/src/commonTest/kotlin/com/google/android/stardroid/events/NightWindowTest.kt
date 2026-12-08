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
        assertWithinMinutes(night.sunset!!, solver(now, LONDON, RiseSetIndicator.SET), 2)
        assertWithinMinutes(
            night.sunrise!!,
            solver(night.sunset!!, LONDON, RiseSetIndicator.RISE),
            2,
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
        assertWithinMinutes(night.sunset!!, solver(now, LONDON, RiseSetIndicator.SET), 2)
        assertWithinMinutes(
            night.sunrise!!,
            solver(night.sunset!!, LONDON, RiseSetIndicator.RISE),
            2,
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
        assertWithinMinutes(night.start, utc(2026, 12, 21, 10, 44), 10)
        assertWithinMinutes(night.end, utc(2026, 12, 22, 10, 44), 10)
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
    fun anOffGridMinute_givesTheSameNightToTheSecond() {
        assertThat(nightWindow(utc(2026, 12, 7, 23, 3), LONDON))
            .isEqualTo(nightWindow(utc(2026, 12, 8, 2), LONDON))
    }

    @Test
    fun justBeforeSunrise_givesTheEndingNight() {
        // London sunrise on 2026-12-08 is about 07:55 UTC.
        val now = utc(2026, 12, 8, 7, 45)
        val night = nightWindow(now, LONDON)

        assertThat(night).isEqualTo(nightWindow(utc(2026, 12, 7, 23), LONDON))
        assertThat(night.sunrise!!).isGreaterThan(now)
    }

    @Test
    fun southernWinter_isANormalNightMatchingTheRiseSetSolver() {
        val now = utc(2026, 6, 21, 3)
        val night = nightWindow(now, SYDNEY)

        assertThat(night.kind).isEqualTo(NightKind.NORMAL)
        assertWithinMinutes(night.sunset!!, solver(now, SYDNEY, RiseSetIndicator.SET), 2)
        assertWithinMinutes(
            night.sunrise!!,
            solver(night.sunset!!, SYDNEY, RiseSetIndicator.RISE),
            2,
        )
        // A June night at 34°S lasts about 14 h.
        assertThat(night.sunrise!! - night.sunset!!).isGreaterThan(13.hours)
        assertThat(night.astroStart).isNotNull()
    }

    @Test
    fun theLastSunsetBeforePolarNight_isAnOpenEndedNight() {
        // At 68°N the Sun last rises on 2026-12-09, from about 10:18 to 10:43 UTC.
        val now = utc(2026, 12, 9, 10, 30)
        val night = nightWindow(now, LatLong(68.0, 20.0))

        assertThat(night.kind).isEqualTo(NightKind.NORMAL)
        assertThat(night.sunset!!).isGreaterThan(now)
        assertThat(night.sunrise).isNull()
        assertThat(night.end).isGreaterThan(now + 29.hours)
        assertThat(night.darkStart!!).isLessThan(night.darkEnd!!)
        assertThat(night.darkEnd!!).isLessThan(night.end)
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
        // At 65°N in December the night lasts about 21 h, so its sunset is well over half a day
        // back.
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

    private fun assertWithinMinutes(
        actual: Instant,
        expected: Instant,
        minutes: Int,
    ) {
        assertThat(abs((actual - expected).inWholeSeconds)).isAtMost(minutes.minutes.inWholeSeconds)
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
        val SYDNEY = LatLong(-33.9, 151.2)
        val ARCTIC = LatLong(70.0, 19.0)
    }
}
