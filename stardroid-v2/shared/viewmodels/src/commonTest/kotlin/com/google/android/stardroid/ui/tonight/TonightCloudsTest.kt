/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.clouds.CloudForecastRepository
import com.google.android.stardroid.clouds.CloudForecastSource
import com.google.android.stardroid.data.satellites.TextFiles
import com.google.android.stardroid.events.CloudHour
import com.google.android.stardroid.events.CloudOutlook
import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.settings.CloudForecastChoice
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.startup.FakeStartupState
import com.google.android.stardroid.startup.StartupRouter
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class TonightCloudsTest {
    private val start = Instant.parse("2026-12-22T16:30:00Z")
    private val span = TimeSpan(start, start + 10.hours)

    @Test
    fun cells_shareTheTimelinesAxisAndFillTheirHours() {
        val hours =
            listOf(
                // Already clipped to the window's start.
                CloudHour(TimeSpan(start, start + 30.minutes), 0),
                CloudHour(TimeSpan(start + 30.minutes, start + 90.minutes), 100),
            )
        val cells = cloudCells(hours, span, 1000f)

        assertThat(cells.map { it.left }).isEqualTo(listOf(0f, 50f))
        assertThat(cells.map { it.right }).isEqualTo(listOf(50f, 150f))
    }

    @Test
    fun cells_neverLeaveTheCard() {
        val hours = listOf(CloudHour(TimeSpan(start - 1.hours, start + 11.hours), 50))
        val cell = cloudCells(hours, span, 1000f).single()
        assertThat(cell.left).isEqualTo(0f)
        assertThat(cell.right).isEqualTo(1000f)
    }

    @Test
    fun cells_skipHoursWithNoValue() {
        val hours =
            listOf(null, 40).mapIndexed { i, cover ->
                CloudHour(TimeSpan(start + i.hours, start + (i + 1).hours), cover)
            }
        assertThat(cloudCells(hours, span, 1000f).map { it.left }).isEqualTo(listOf(100f))
    }

    @Test
    fun opacity_risesWithCoverAndAClearHourStillShows() {
        val alphas = (0..100).map(::cloudAlpha)
        assertThat(alphas.zipWithNext().all { (a, b) -> a < b }).isTrue()
        assertThat(alphas.first() > 0f).isTrue()
        assertThat(alphas.last() <= 1f).isTrue()
    }

    @Test
    fun sentence_formatsEachOutlooksTimes() {
        val format = { t: Instant -> "+${(t - start).inWholeHours}" }
        val from = start + 2.hours
        val until = start + 5.hours
        val expected =
            mapOf(
                CloudOutlook.ClearAllNight to CloudSentence.ClearAllNight,
                CloudOutlook.CloudyAllNight to CloudSentence.CloudyAllNight,
                CloudOutlook.ClearUntil(until) to CloudSentence.ClearUntil("+5"),
                CloudOutlook.ClearingAfter(from) to CloudSentence.ClearingAfter("+2"),
                CloudOutlook.ClearestBetween(from, until) to
                    CloudSentence.ClearestBetween("+2", "+5"),
                CloudOutlook.MostlyCloudy to CloudSentence.MostlyCloudy,
                CloudOutlook.PartlyCloudy to CloudSentence.PartlyCloudy,
            )
        expected.forEach { (outlook, sentence) ->
            assertThat(cloudSentence(outlook, false, format)).isEqualTo(sentence)
        }

        val afterDark =
            expected +
                mapOf(
                    CloudOutlook.ClearAllNight to CloudSentence.ClearRestOfNight,
                    CloudOutlook.CloudyAllNight to CloudSentence.CloudyRestOfNight,
                )
        afterDark.forEach { (outlook, sentence) ->
            assertThat(cloudSentence(outlook, true, format)).isEqualTo(sentence)
        }
    }

    private fun night(
        kind: NightKind,
        dark: TimeSpan?,
    ) = NightWindow(
        kind,
        span.start,
        span.end,
        sunset = span.start,
        darkStart = dark?.start,
        darkEnd = dark?.end,
        astroStart = null,
        astroEnd = null,
        sunrise = span.end,
    )

    @Test
    fun aForecastCanHelp_fromSunsetUntilNoDarkHourIsLeft() {
        // Dark from 18:00 to 01:20.
        val darkEnd = start + 8.hours + 50.minutes
        val night = night(NightKind.NORMAL, TimeSpan(start + 90.minutes, darkEnd))

        for (now in listOf(start - 3.hours, start, start + 1.hours, start + 5.hours)) {
            assertThat(forecastCanHelp(night, now)).isTrue()
        }
        // 00:59: the hour to 01:00 is the last whose midpoint is dark.
        assertThat(forecastCanHelp(night, start + 8.hours + 29.minutes)).isTrue()
        assertThat(forecastCanHelp(night, start + 8.hours + 30.minutes)).isFalse()
        assertThat(forecastCanHelp(night, darkEnd)).isFalse()
        assertThat(forecastCanHelp(night, span.end - 1.minutes)).isFalse()
    }

    @Test
    fun aForecastCanHelp_allNightWhenItNeverGetsDark() {
        val night = night(NightKind.NO_FULL_DARKNESS, dark = null)
        // To 02:00: the window's end, 02:30, is that hour's midpoint, so it doesn't count.
        assertThat(forecastCanHelp(night, start)).isTrue()
        assertThat(forecastCanHelp(night, start + 9.hours)).isTrue()
        assertThat(forecastCanHelp(night, span.end)).isFalse()
    }

    @Test
    fun aForecastCantHelp_underAMidnightSun() {
        assertThat(forecastCanHelp(night(NightKind.MIDNIGHT_SUN, null), start)).isFalse()
    }

    private class Flags(
        val atLaunch: Boolean = true,
        val now: Boolean = true,
    ) : ExperimentConfig {
        override fun isEnabled(experiment: Experiment) =
            experiment == Experiment.CLOUD_FORECAST && atLaunch

        override fun isEnabledNow(experiment: Experiment) =
            experiment == Experiment.CLOUD_FORECAST && now
    }

    private object NoFiles : TextFiles {
        override fun read(name: String): String? = null

        override fun replace(
            name: String,
            text: String,
        ) = Unit
    }

    private val settings = FakeSettings()

    private fun TestScope.clouds(flags: ExperimentConfig = Flags()) =
        RepositoryTonightClouds(
            CloudForecastRepository(
                CloudForecastSource.None,
                NoFiles,
                flags,
                settings,
                StartupRouter(FakeStartupState(), appVersion = 1),
                backgroundScope,
            ),
            settings,
            flags,
        )

    @Test
    fun theOffer_needsTheFlagAndNoAnswerYet() =
        runTest {
            assertThat(clouds().offered()).isTrue()
            assertThat(clouds(Flags(atLaunch = false)).offered()).isFalse()
            assertThat(clouds(Flags(now = false)).offered()).isFalse()
            assertThat(clouds(ExperimentConfig.Static).offered()).isFalse()
        }

    @Test
    fun eitherAnswer_isSavedAndEndsTheOffer() =
        runTest {
            clouds().agree()
            assertThat(settings.cloudForecast.first()).isEqualTo(CloudForecastChoice.ON)
            assertThat(clouds().offered()).isFalse()

            clouds().decline()
            assertThat(settings.cloudForecast.first()).isEqualTo(CloudForecastChoice.OFF)
            assertThat(clouds().offered()).isFalse()
        }
}
