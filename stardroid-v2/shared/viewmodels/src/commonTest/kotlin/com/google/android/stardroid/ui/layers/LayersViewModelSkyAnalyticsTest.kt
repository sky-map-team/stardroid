/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.layers

import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.FakeAnalytics
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.settings.SkyPreset
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LayersViewModelSkyAnalyticsTest {
    private val dispatcher = StandardTestDispatcher()
    private val settings = FakeSettings()
    private val skySettings = SkySettings(settings)
    private val analytics = FakeAnalytics()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        location: LatLong? = null,
        time: String = NIGHT,
    ) = LayersViewModel(
        settings,
        skySettings,
        analytics,
        satellitesEnabled = false,
        milkyWayEnabled = false,
        notificationsEnabled = false,
        skyCheckLocation = { location },
        skyCheckClock = { Instant.parse(time) },
    )

    private fun events(name: String) = analytics.events.filter { it.name == name }.map { it.params }

    private fun limitEvents() = events(AnalyticsEvents.FAINTEST_LIMIT_EVENT)

    private fun checkEvents() = events(AnalyticsEvents.CHECK_MY_SKY_EVENT)

    @Test
    fun `a drag logs nothing until it is committed then once rounded to half a magnitude`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            vm.previewFaintestStar(3.0)
            vm.previewFaintestStar(3.3)
            runCurrent()
            assertThat(limitEvents()).isEmpty()

            vm.setFaintestStar(3.3)
            runCurrent()
            assertThat(limitEvents().single())
                .containsExactly(
                    AnalyticsEvents.FAINTEST_LIMIT_MAG,
                    "3.5",
                    AnalyticsEvents.FAINTEST_LIMIT_SOURCE,
                    "slider",
                )
        }

    @Test
    fun `the slider's far end is logged as all`() =
        runTest(dispatcher.scheduler) {
            viewModel().setFaintestStar(null)
            runCurrent()
            assertThat(limitEvents().single())
                .containsEntry(
                    AnalyticsEvents.FAINTEST_LIMIT_MAG,
                    AnalyticsEvents.FAINTEST_LIMIT_ALL,
                )
        }

    @Test
    fun `a preset logs its name and limit with the preset source`() =
        runTest(dispatcher.scheduler) {
            viewModel().selectPreset(SkyPreset.SUBURB)
            advanceUntilIdle()
            assertThat(limitEvents().single())
                .containsExactly(
                    AnalyticsEvents.FAINTEST_LIMIT_MAG,
                    "4.5",
                    AnalyticsEvents.FAINTEST_LIMIT_SOURCE,
                    "preset",
                    AnalyticsEvents.FAINTEST_LIMIT_PRESET,
                    "suburb",
                )
        }

    @Test
    fun `the dark preset rounds to 6 5 rather than reading as no limit`() =
        runTest(dispatcher.scheduler) {
            viewModel().selectPreset(SkyPreset.DARK)
            advanceUntilIdle()
            assertThat(
                limitEvents().single(),
            ).containsEntry(AnalyticsEvents.FAINTEST_LIMIT_MAG, "6.5")
        }

    @Test
    fun `no limit event fires when only the state is observed`() =
        runTest(dispatcher.scheduler) {
            viewModel()
            runCurrent()
            assertThat(analytics.events).isEmpty()
        }

    @Test
    fun `an unavailable check says why once per sheet open`() {
        val vm = viewModel()
        vm.reportSkyCheckShown(vm.skyCheckAvailability())
        assertThat(checkEvents().single())
            .containsExactly(
                AnalyticsEvents.CHECK_MY_SKY_STEP,
                "unavailable",
                AnalyticsEvents.CHECK_MY_SKY_REASON,
                "no_location",
            )

        val day = viewModel(LatLong(50.0, 0.0), DAY)
        analytics.events.clear()
        day.reportSkyCheckShown(day.skyCheckAvailability())
        assertThat(checkEvents().single())
            .containsEntry(AnalyticsEvents.CHECK_MY_SKY_REASON, "not_dark")
    }

    @Test
    fun `a ready check logs nothing when shown`() {
        val vm = viewModel(LatLong(50.0, 0.0))
        vm.reportSkyCheckShown(vm.skyCheckAvailability())
        assertThat(checkEvents()).isEmpty()
    }

    @Test
    fun `opening then answering logs opened and completed with the group and limit`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel(LatLong(50.0, 0.0))
            val ready = vm.openSkyCheck()!!
            vm.completeSkyCheck(ready.asterism, group = 2)
            advanceUntilIdle()

            assertThat(checkEvents())
                .containsExactly(
                    mapOf(
                        AnalyticsEvents.CHECK_MY_SKY_STEP to "opened",
                        AnalyticsEvents.CHECK_MY_SKY_ASTERISM to "little_dipper",
                    ),
                    mapOf(
                        AnalyticsEvents.CHECK_MY_SKY_STEP to "completed",
                        AnalyticsEvents.CHECK_MY_SKY_ASTERISM to "little_dipper",
                        AnalyticsEvents.CHECK_MY_SKY_GROUP to "C",
                    ),
                ).inOrder()
            assertThat(limitEvents().single())
                .containsExactly(
                    AnalyticsEvents.FAINTEST_LIMIT_MAG,
                    "4.5",
                    AnalyticsEvents.FAINTEST_LIMIT_SOURCE,
                    "check_my_sky",
                )
            assertThat(settings.faintestStarState.value).isEqualTo(4.5)
        }

    @Test
    fun `I can't see any logs none visible and still sets the floor limit`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel(LatLong(50.0, 0.0))
            vm.completeSkyCheck(vm.openSkyCheck()!!.asterism, group = null)
            advanceUntilIdle()

            assertThat(checkEvents().last())
                .containsEntry(AnalyticsEvents.CHECK_MY_SKY_STEP, "none_visible")
            assertThat(limitEvents().single())
                .containsEntry(AnalyticsEvents.FAINTEST_LIMIT_MAG, "1.5")
            assertThat(settings.faintestStarState.value).isEqualTo(SkyCheck.NOTHING_LIMIT)
        }

    @Test
    fun `cancelling logs cancelled and changes no limit`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel(LatLong(50.0, 0.0))
            vm.cancelSkyCheck(vm.openSkyCheck()!!.asterism)
            advanceUntilIdle()

            assertThat(checkEvents().last())
                .containsEntry(AnalyticsEvents.CHECK_MY_SKY_STEP, "cancelled")
            assertThat(limitEvents()).isEmpty()
        }

    @Test
    fun `pressing an unavailable check opens nothing`() {
        assertThat(viewModel().openSkyCheck()).isNull()
        assertThat(checkEvents()).isEmpty()
    }

    @Test
    fun `opening the magnitude info logs one parameterless event per tap`() {
        val vm = viewModel()
        vm.magnitudeInfoOpened()
        assertThat(events(AnalyticsEvents.MAGNITUDE_INFO_OPENED_EVENT).single()).isEmpty()
        vm.magnitudeInfoOpened()
        assertThat(events(AnalyticsEvents.MAGNITUDE_INFO_OPENED_EVENT)).hasSize(2)
    }

    @Test
    fun `the other sky switches reuse the layer toggle event`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            vm.setStarColors(false)
            vm.setFirstMagnitudeGlow(false)
            vm.setHudEnabled(false)
            vm.setZoomReveals(true)
            vm.setDimTowardHorizon(false)
            runCurrent()

            assertThat(
                events(AnalyticsEvents.LAYER_TOGGLED_EVENT).map {
                    it[AnalyticsEvents.LAYER_TOGGLED_NAME]
                },
            )
                .containsExactly(
                    "star_colors",
                    "bright_star_glow",
                    "hud",
                    "zoom_reveals",
                    "dim_toward_horizon",
                )
                .inOrder()
        }

    @Test
    fun `no sky event carries a location or free text`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel(LatLong(50.0, 0.0))
            vm.reportSkyCheckShown(vm.skyCheckAvailability())
            vm.completeSkyCheck(vm.openSkyCheck()!!.asterism, group = 0)
            vm.selectPreset(SkyPreset.CITY)
            advanceUntilIdle()
            val allowed =
                setOf(
                    AnalyticsEvents.FAINTEST_LIMIT_MAG,
                    AnalyticsEvents.FAINTEST_LIMIT_SOURCE,
                    AnalyticsEvents.FAINTEST_LIMIT_PRESET,
                    AnalyticsEvents.CHECK_MY_SKY_STEP,
                    AnalyticsEvents.CHECK_MY_SKY_ASTERISM,
                    AnalyticsEvents.CHECK_MY_SKY_GROUP,
                    AnalyticsEvents.CHECK_MY_SKY_REASON,
                )
            for (event in analytics.events) {
                assertThat(allowed.containsAll(event.params.keys)).isTrue()
                assertThat(event.params.values.all { it.toString().length <= 100 }).isTrue()
            }
        }

    private companion object {
        const val NIGHT = "2027-04-15T23:00:00Z"
        const val DAY = "2027-04-15T12:00:00Z"
    }
}
