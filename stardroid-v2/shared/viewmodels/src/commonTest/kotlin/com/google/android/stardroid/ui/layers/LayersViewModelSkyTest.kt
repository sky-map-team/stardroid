/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.layers

import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
            notificationsEnabled = false,
        )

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
