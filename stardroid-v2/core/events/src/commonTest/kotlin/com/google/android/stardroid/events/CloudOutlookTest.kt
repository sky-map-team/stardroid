/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.testing.assertWithMessage
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private const val CLEAR = 0
private const val PARTLY = 50
private const val CLOUDY = 100

class CloudOutlookTest {
    private val dusk = Instant.parse("2026-12-22T22:00:00Z")

    @Test
    fun allClear() {
        assertThat(outlookFor(CLEAR, CLEAR, CLEAR, CLEAR)).isEqualTo(CloudOutlook.ClearAllNight)
        assertThat(outlookFor(CLEAR)).isEqualTo(CloudOutlook.ClearAllNight)
    }

    @Test
    fun allCloudy() {
        assertThat(
            outlookFor(CLOUDY, CLOUDY, CLOUDY, CLOUDY),
        ).isEqualTo(CloudOutlook.CloudyAllNight)
        assertThat(outlookFor(CLOUDY)).isEqualTo(CloudOutlook.CloudyAllNight)
    }

    @Test
    fun clearRunAtTheStart() {
        assertThat(
            outlookFor(CLEAR, CLEAR, CLOUDY, CLOUDY, CLOUDY),
        ).isEqualTo(CloudOutlook.ClearUntil(hour(2)))
    }

    @Test
    fun clearRunAtTheEnd() {
        assertThat(
            outlookFor(CLOUDY, CLOUDY, CLOUDY, CLEAR, CLEAR),
        ).isEqualTo(CloudOutlook.ClearingAfter(hour(3)))
    }

    @Test
    fun clearRunInTheMiddle_crossingMidnight() {
        assertThat(outlookFor(CLOUDY, CLEAR, CLEAR, CLOUDY, CLOUDY))
            .isEqualTo(
                CloudOutlook.ClearestBetween(
                    Instant.parse("2026-12-22T23:00:00Z"),
                    Instant.parse("2026-12-23T01:00:00Z"),
                ),
            )
    }

    @Test
    fun aRunOfOneHour_isNotNamed() {
        assertThat(outlookFor(CLEAR, PARTLY, PARTLY, PARTLY)).isEqualTo(CloudOutlook.PartlyCloudy)
        assertThat(outlookFor(PARTLY, PARTLY, PARTLY, CLEAR)).isEqualTo(CloudOutlook.PartlyCloudy)
        assertThat(outlookFor(PARTLY, CLEAR, PARTLY, PARTLY)).isEqualTo(CloudOutlook.PartlyCloudy)
        assertThat(outlookFor(CLEAR, CLOUDY, CLOUDY, CLOUDY)).isEqualTo(CloudOutlook.MostlyCloudy)
        assertThat(outlookFor(CLOUDY, CLOUDY, CLEAR, CLOUDY)).isEqualTo(CloudOutlook.MostlyCloudy)
    }

    @Test
    fun theLongestRunWins_andTheEarliestOfEquals() {
        assertThat(outlookFor(CLEAR, CLEAR, CLOUDY, CLEAR, CLEAR, CLEAR, CLOUDY))
            .isEqualTo(CloudOutlook.ClearestBetween(hour(3), hour(6)))
        assertThat(outlookFor(CLOUDY, CLEAR, CLEAR, CLOUDY, CLEAR, CLEAR))
            .isEqualTo(CloudOutlook.ClearestBetween(hour(1), hour(3)))
        assertThat(
            outlookFor(CLEAR, CLEAR, CLOUDY, CLEAR, CLEAR),
        ).isEqualTo(CloudOutlook.ClearUntil(hour(2)))
    }

    @Test
    fun halfOrMoreCloudy_isMostlyCloudy() {
        assertThat(outlookFor(CLOUDY, PARTLY, CLOUDY, PARTLY)).isEqualTo(CloudOutlook.MostlyCloudy)
        assertThat(
            outlookFor(CLOUDY, PARTLY, CLOUDY, PARTLY, PARTLY),
        ).isEqualTo(CloudOutlook.PartlyCloudy)
        assertThat(outlookFor(PARTLY, PARTLY)).isEqualTo(CloudOutlook.PartlyCloudy)
    }

    @Test
    fun thresholds_areClearBelow30AndCloudyAbove70() {
        assertThat(outlookFor(29, 29)).isEqualTo(CloudOutlook.ClearAllNight)
        assertThat(outlookFor(30, 30)).isEqualTo(CloudOutlook.PartlyCloudy)
        assertThat(outlookFor(70, 70)).isEqualTo(CloudOutlook.PartlyCloudy)
        assertThat(outlookFor(71, 71)).isEqualTo(CloudOutlook.CloudyAllNight)
    }

    @Test
    fun onlyHoursWhoseMidpointIsDark_count() {
        val forecast = forecast(dusk - 1.hours, CLOUDY, CLEAR, CLEAR, CLOUDY)

        // Dark just misses both cloudy hours' midpoints (its end is exclusive), then takes them in.
        val brief = window(dusk - 29.minutes, dusk + 2.hours + 30.minutes)
        assertThat(
            cloudNight(forecast, brief, brief.start).outlook,
        ).isEqualTo(CloudOutlook.ClearAllNight)
        val long = window(dusk - 30.minutes, dusk + 2.hours + 31.minutes)
        assertThat(cloudNight(forecast, long, long.start).outlook)
            .isEqualTo(CloudOutlook.ClearestBetween(dusk, dusk + 2.hours))
    }

    @Test
    fun aDarkSpanHoldingNoMidpoint_hasNoOutlook() {
        val window = window(dusk + 40.minutes, dusk + 80.minutes)

        assertThat(cloudNight(forecast(dusk, CLEAR, CLEAR), window, window.start).outlook).isNull()
    }

    @Test
    fun withoutADarkSpan_theWholeWindowCounts() {
        val whole = window(null, null, start = dusk, end = dusk + 3.hours)
        val halfKnown = window(dusk + 1.hours, null, start = dusk, end = dusk + 3.hours)

        for (window in listOf(whole, halfKnown)) {
            assertThat(
                cloudNight(forecast(dusk, CLOUDY, CLEAR, CLEAR), window, window.start).outlook,
            )
                .isEqualTo(CloudOutlook.ClearingAfter(hour(1)))
        }
    }

    @Test
    fun theLane_coversTheWholeWindow_clippedToIt() {
        val window =
            window(
                dusk,
                dusk + 1.hours,
                start = dusk - 90.minutes,
                end = dusk + 2.hours + 15.minutes,
            )

        val hours = cloudNight(forecast(dusk - 2.hours, 1, 2, 3, 4, 5), window, window.start).hours

        assertThat(hours)
            .containsExactly(
                CloudHour(TimeSpan(dusk - 90.minutes, dusk - 1.hours), 1),
                CloudHour(TimeSpan(dusk - 1.hours, dusk), 2),
                CloudHour(TimeSpan(dusk, dusk + 1.hours), 3),
                CloudHour(TimeSpan(dusk + 1.hours, dusk + 2.hours), 4),
                CloudHour(TimeSpan(dusk + 2.hours, dusk + 2.hours + 15.minutes), 5),
            ).inOrder()
    }

    @Test
    fun aMissingDarkHour_meansNoOutlook_butItsCellIsMarked() {
        val night =
            cloudNight(forecast(dusk, CLEAR, null, CLEAR), window(dusk, dusk + 3.hours), dusk)

        assertThat(night.outlook).isNull()
        assertThat(night.hours.map { it.cover }).containsExactly(CLEAR, null, CLEAR).inOrder()
    }

    @Test
    fun aForecastStartingLateOrEndingEarly_hasNoOutlook() {
        val window = window(dusk, dusk + 3.hours)

        val late = cloudNight(forecast(dusk + 1.hours, CLEAR, CLEAR), window, dusk)
        val early = cloudNight(forecast(dusk, CLEAR, CLEAR), window, dusk)

        assertThat(late.outlook).isNull()
        assertThat(late.hours.map { it.cover }).containsExactly(null, CLEAR, CLEAR).inOrder()
        assertThat(early.outlook).isNull()
        assertThat(early.hours.map { it.cover }).containsExactly(CLEAR, CLEAR, null).inOrder()
    }

    @Test
    fun aMissingHourInDaylight_doesNotMatter() {
        val window = window(dusk + 1.hours, dusk + 3.hours, start = dusk, end = dusk + 3.hours)

        assertThat(cloudNight(forecast(dusk, null, CLEAR, CLEAR), window, window.start).outlook)
            .isEqualTo(CloudOutlook.ClearAllNight)
    }

    @Test
    fun midnightSun_showsNothing() {
        val june = utc(2026, 6, 21, 12)
        val window = nightWindow(june, LatLong(78.22, 15.65))
        assertThat(window.kind).isEqualTo(NightKind.MIDNIGHT_SUN)

        val night = cloudNight(forecast(june, *IntArray(48).toTypedArray()), window, june)

        assertThat(night).isEqualTo(CloudNight(emptyList(), null, false))
    }

    @Test
    fun polarNight_spansNoonToNoon() {
        val window = nightWindow(utc(2026, 12, 21, 23), LatLong(78.22, 15.65))
        assertThat(window.kind).isEqualTo(NightKind.POLAR_NIGHT)

        val night = cloudNight(clearFrom(utc(2026, 12, 20, 0), 72), window, window.start)

        assertThat(night.outlook).isEqualTo(CloudOutlook.ClearAllNight)
        assertThat(night.hours.first().span.start).isEqualTo(window.start)
        assertThat(night.hours.last().span.end).isEqualTo(window.end)
    }

    @Test
    fun theNightTheClocksGoBack_hasOneCellPerElapsedHour() {
        // Europe/London, 25 October 2026: 01:00-02:00 happens twice.
        val zone = TimeZone.of("Europe/London")
        val start = LocalDateTime(2026, 10, 24, 23, 0).toInstant(zone)
        val end = LocalDateTime(2026, 10, 25, 3, 0).toInstant(zone)

        val night =
            cloudNight(
                forecast(start, CLOUDY, CLEAR, CLEAR, CLEAR, CLOUDY),
                window(start, end),
                start,
            )

        assertThat(night.hours).hasSize(5)
        val outlook = night.outlook as CloudOutlook.ClearestBetween
        assertThat(outlook).isEqualTo(
            CloudOutlook.ClearestBetween(start + 1.hours, start + 4.hours),
        )
        assertThat(outlook.from.toLocalDateTime(zone).hour).isEqualTo(0)
        assertThat(outlook.until.toLocalDateTime(zone).hour).isEqualTo(2)
    }

    @Test
    fun inAHalfHourZone_timesFallOnTheHalfHour() {
        val zone = TimeZone.of("Asia/Kolkata")
        val window = nightWindow(utc(2026, 12, 22, 12), LatLong(28.61, 77.21))
        val first = utc(2026, 12, 21, 0)
        // Clear from 19:00 UTC, in the middle of the night.
        val cover = List(72) { if (first + it.hours >= utc(2026, 12, 22, 19)) CLEAR else CLOUDY }

        val night = cloudNight(forecast(first, *cover.toTypedArray()), window, window.start)

        val after = (night.outlook as CloudOutlook.ClearingAfter).after
        assertThat(after).isEqualTo(utc(2026, 12, 22, 19))
        assertWithMessage("local minute").that(after.toLocalDateTime(zone).minute).isEqualTo(30)
    }

    @Test
    fun beforeDark_theWholeNightCounts() {
        val night = lateNight(dusk - 3.hours)

        assertThat(night.outlook).isEqualTo(CloudOutlook.ClearUntil(hour(2)))
        assertThat(night.darkHasBegun).isFalse()
        assertThat(lateNight(dusk).darkHasBegun).isTrue()
    }

    @Test
    fun exactlyOnAnHour_theHourJustEndedNoLongerCounts() {
        val night = lateNight(hour(2))

        assertThat(night.outlook).isEqualTo(CloudOutlook.ClearingAfter(hour(3)))
        assertThat(night.darkHasBegun).isTrue()
        assertThat(night.hours.map { it.cover })
            .containsExactly(CLEAR, CLEAR, CLOUDY, CLEAR, CLEAR)
            .inOrder()
        // Counting the cloudy hour that just ended would give ClearingAfter.
        assertThat(lateNight(hour(3)).outlook).isEqualTo(CloudOutlook.ClearAllNight)
    }

    @Test
    fun midHour_theHourInProgressCounts() {
        // The hour in progress counts, even past its midpoint.
        assertThat(lateNight(hour(1) + 45.minutes).outlook)
            .isEqualTo(CloudOutlook.ClearingAfter(hour(3)))
        assertThat(lateNight(hour(2) + 45.minutes).outlook)
            .isEqualTo(CloudOutlook.ClearingAfter(hour(3)))
        assertThat(lateNight(hour(3) + 45.minutes).outlook).isEqualTo(CloudOutlook.ClearAllNight)
    }

    @Test
    fun inTheLastDarkHour_onlyItCounts() {
        val night = lateNight(hour(4) + 30.minutes)

        assertThat(night.outlook).isEqualTo(CloudOutlook.ClearAllNight)
        assertThat(night.darkHasBegun).isTrue()
    }

    @Test
    fun afterDarkEnds_thereIsNoOutlook_butTheLaneStays() {
        for (now in listOf(hour(5), hour(9))) {
            val night = lateNight(now)

            assertThat(night.outlook).isNull()
            assertThat(night.hours).hasSize(5)
        }
        // The hour in progress has a dark midpoint, but the dark is over.
        val window = window(dusk, dusk + 45.minutes, end = dusk + 2.hours)
        val night = cloudNight(forecast(dusk, CLEAR, CLEAR), window, dusk + 50.minutes)
        assertThat(night.outlook).isNull()
    }

    @Test
    fun aMissingHourAlreadyOver_doesNotMatter() {
        val night =
            cloudNight(forecast(dusk, null, CLEAR, CLEAR), window(dusk, hour(3)), hour(1))

        assertThat(night.outlook).isEqualTo(CloudOutlook.ClearAllNight)
    }

    @Test
    fun theNightTheClocksGoForward_hasOneCellPerElapsedHour() {
        // Europe/London, 29 March 2026: 01:00-02:00 is skipped.
        val zone = TimeZone.of("Europe/London")
        val start = LocalDateTime(2026, 3, 28, 23, 0).toInstant(zone)
        val end = LocalDateTime(2026, 3, 29, 4, 0).toInstant(zone)

        val night =
            cloudNight(
                forecast(start, CLOUDY, CLEAR, CLEAR, CLOUDY),
                window(start, end),
                start,
            )

        assertThat(night.hours).hasSize(4)
        val outlook = night.outlook as CloudOutlook.ClearestBetween
        assertThat(outlook)
            .isEqualTo(CloudOutlook.ClearestBetween(start + 1.hours, start + 3.hours))
        assertThat(outlook.from.toLocalDateTime(zone).hour).isEqualTo(0)
        assertThat(outlook.until.toLocalDateTime(zone).hour).isEqualTo(3)
    }

    private fun lateNight(now: Instant): CloudNight =
        cloudNight(
            forecast(dusk, CLEAR, CLEAR, CLOUDY, CLEAR, CLEAR),
            window(dusk, dusk + 5.hours),
            now,
        )

    private fun hour(n: Int): Instant = dusk + n.hours

    private fun utc(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
    ) = LocalDateTime(year, month, day, hour, 0).toInstant(TimeZone.UTC)

    private fun outlookFor(vararg cover: Int): CloudOutlook? =
        cloudNight(
            forecast(dusk, *cover.toTypedArray()),
            window(dusk, dusk + cover.size.hours),
            dusk,
        ).outlook

    private fun clearFrom(
        start: Instant,
        hours: Int,
    ) = forecast(start, *IntArray(hours).toTypedArray())

    private fun forecast(
        start: Instant,
        vararg cover: Int?,
    ) = CloudForecast(start, cover.toList(), start, CloudCredit("By", null))

    private fun window(
        darkStart: Instant?,
        darkEnd: Instant?,
        start: Instant = darkStart!!,
        end: Instant = darkEnd!!,
    ) = NightWindow(
        kind = if (darkStart == null) NightKind.NO_FULL_DARKNESS else NightKind.NORMAL,
        start = start,
        end = end,
        sunset = start,
        darkStart = darkStart,
        darkEnd = darkEnd,
        astroStart = null,
        astroEnd = null,
        sunrise = end,
    )
}
