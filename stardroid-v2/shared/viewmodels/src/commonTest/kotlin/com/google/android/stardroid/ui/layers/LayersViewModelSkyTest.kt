/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.layers

import com.google.android.stardroid.catalog.CatalogObject
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.settings.SkyPreset
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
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
class LayersViewModelSkyTest {
    private val dispatcher = StandardTestDispatcher()
    private val settings = FakeSettings()
    private val skySettings = SkySettings(settings)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        LayersViewModel(
            settings,
            skySettings,
            satellitesEnabled = false,
            milkyWayEnabled = false,
            notificationsEnabled = false,
        )

    @Test
    fun `check my sky says it needs a location without one`() {
        assertThat(viewModel().skyCheckAvailability()).isEqualTo(SkyCheck.Availability.NoLocation)
    }

    @Test
    fun `check my sky offers a well placed asterism for the location and time`() {
        val vm =
            LayersViewModel(
                settings,
                skySettings,
                satellitesEnabled = false,
                milkyWayEnabled = false,
                notificationsEnabled = false,
                skyCheckLocation = { LatLong(50.0, 0.0) },
                skyCheckClock = { Instant.parse("2027-04-15T23:00:00Z") },
            )
        val ready = vm.skyCheckAvailability() as SkyCheck.Availability.Ready
        assertThat(ready.asterism.id).isEqualTo(SkyCheck.AsterismId.LITTLE_DIPPER)
    }

    @Test
    fun `a check my sky answer lands on the limit and selects a preset only when it equals one`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            val asterism = SkyCheck.ASTERISMS.first()
            runCurrent()
            vm.completeSkyCheck(asterism, group = 2)
            advanceUntilIdle()
            assertThat(vm.faintestStar.value).isEqualTo(4.5)
            assertThat(vm.selectedPreset.value).isEqualTo(SkyPreset.SUBURB)
            vm.completeSkyCheck(asterism, group = null)
            advanceUntilIdle()
            assertThat(settings.faintestStarState.value).isEqualTo(SkyCheck.NOTHING_LIMIT)
            assertThat(vm.selectedPreset.value).isNull()
        }

    @Test
    fun `faintest star defaults to no limit`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            runCurrent()
            assertThat(vm.faintestStar.value).isNull()
        }

    @Test
    fun `a drag previews without persisting - release persists`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            runCurrent()
            vm.previewFaintestStar(3.0)
            runCurrent()
            assertThat(vm.faintestStar.value).isEqualTo(3.0)
            assertThat(settings.faintestStarState.value).isNull()

            vm.setFaintestStar(3.0)
            runCurrent()
            assertThat(vm.faintestStar.value).isEqualTo(3.0)
            assertThat(settings.faintestStarState.value).isEqualTo(3.0)
        }

    @Test
    fun `a preset eases the limit there and is selected until the slider moves`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            runCurrent()
            assertThat(vm.selectedPreset.value).isNull()
            vm.selectPreset(SkyPreset.SUBURB)
            advanceUntilIdle()
            assertThat(vm.faintestStar.value).isEqualTo(4.5)
            assertThat(settings.faintestStarState.value).isEqualTo(4.5)
            assertThat(vm.selectedPreset.value).isEqualTo(SkyPreset.SUBURB)
            vm.previewFaintestStar(4.0)
            runCurrent()
            assertThat(vm.selectedPreset.value).isNull()
        }

    @Test
    fun `the bright star glow switch defaults on and persists`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            runCurrent()
            assertThat(vm.firstMagnitudeGlow.value).isTrue()
            vm.setFirstMagnitudeGlow(false)
            runCurrent()
            assertThat(settings.firstMagnitudeGlowState.value).isFalse()
            assertThat(vm.firstMagnitudeGlow.value).isFalse()
        }

    @Test
    fun `the far end of the slider means no limit`() =
        runTest(dispatcher.scheduler) {
            settings.faintestStarState.value = 4.0
            val vm = viewModel()
            runCurrent()
            assertThat(vm.faintestStar.value).isEqualTo(4.0)
            vm.setFaintestStar(SkySettings.MAX_FAINTEST_STAR)
            runCurrent()
            assertThat(vm.faintestStar.value).isNull()
            assertThat(settings.faintestStarState.value).isNull()
        }

    @Test
    fun `a second view model sees the same live value`() =
        runTest(dispatcher.scheduler) {
            val sheet = viewModel()
            val other = viewModel()
            runCurrent()
            sheet.previewFaintestStar(2.5)
            runCurrent()
            assertThat(other.faintestStar.value).isEqualTo(2.5)
        }

    // Thirty circumpolar stars from mag 1.0 to 3.9, all above the horizon at 45°N.
    private val circumpolar =
        List(30) { i ->
            CatalogObject(
                id = CelestialObjectId("star-$i"),
                layerKind = LayerKind.STARS,
                type = TypeCode("star"),
                position = RaDec(i * 10.0, 89.0),
                magnitude = 1.0 + i / 10.0,
                colorIndex = null,
                name = "",
                nameIsPrimary = false,
                searchFovDeg = null,
            )
        }

    private fun viewModelCounting(catalogue: suspend () -> List<CatalogObject>) =
        LayersViewModel(
            settings,
            skySettings,
            satellitesEnabled = false,
            milkyWayEnabled = false,
            notificationsEnabled = false,
            visibleStars =
                VisibleStarCounter(
                    catalogue,
                    flowOf(LatLong(45.0, 0.0)),
                    flowOf(Instant.fromEpochMilliseconds(1_800_000_000_000L)),
                    StandardTestDispatcher(dispatcher.scheduler),
                ),
        )

    @Test
    fun `the star count follows the live limit and is rounded for display`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModelCounting { circumpolar }
            backgroundScope.launch { vm.visibleStarCount.collect {} }
            runCurrent()
            assertThat(vm.visibleStarCount.value).isEqualTo(30)
            // A preview to mag 2.0 keeps 11 stars, shown as 10.
            vm.previewFaintestStar(2.0)
            runCurrent()
            assertThat(vm.visibleStarCount.value).isEqualTo(10)
            // Mag 1.0 keeps one star, which reads as "fewer than 10" (0).
            vm.previewFaintestStar(1.0)
            runCurrent()
            assertThat(vm.visibleStarCount.value).isEqualTo(0)
        }

    @Test
    fun `an empty catalogue reads as fewer than ten`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModelCounting { emptyList() }
            backgroundScope.launch { vm.visibleStarCount.collect {} }
            runCurrent()
            assertThat(vm.visibleStarCount.value).isEqualTo(0)
        }

    @Test
    fun `a catalogue that fails to load leaves the count unknown`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModelCounting { error("no catalogue") }
            backgroundScope.launch { vm.visibleStarCount.collect {} }
            runCurrent()
            assertThat(vm.visibleStarCount.value).isNull()
        }

    @Test
    fun `the star count is unknown without a counter`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            runCurrent()
            assertThat(vm.visibleStarCount.value).isNull()
        }

    @Test
    fun `dim toward the horizon is on by default and the switch persists`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            runCurrent()
            assertThat(vm.dimTowardHorizon.value).isTrue()
            vm.setDimTowardHorizon(false)
            runCurrent()
            assertThat(vm.dimTowardHorizon.value).isFalse()
            assertThat(settings.dimTowardHorizonState.value).isFalse()
        }

    @Test
    fun `zoom reveals is off by default and the switch persists`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            runCurrent()
            assertThat(vm.zoomReveals.value).isFalse()
            vm.setZoomReveals(true)
            runCurrent()
            assertThat(vm.zoomReveals.value).isTrue()
            assertThat(settings.zoomRevealsState.value).isTrue()
        }

    @Test
    fun `star colors default on and the switch persists`() =
        runTest(dispatcher.scheduler) {
            val vm = viewModel()
            runCurrent()
            assertThat(vm.starColors.value).isTrue()
            vm.setStarColors(false)
            runCurrent()
            assertThat(settings.starColorsState.value).isFalse()
            assertThat(vm.starColors.value).isFalse()
        }
}
