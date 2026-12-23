/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.settings

import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.FakeAnalytics
import com.google.android.stardroid.astronomy.ViewDirectionMode
import com.google.android.stardroid.settings.AutoDimness
import com.google.android.stardroid.settings.CloudForecastChoice
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.FontSize
import com.google.android.stardroid.settings.OneEuroEaseOff
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.startup.ExperimentConfig
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val testScope = TestScope(dispatcher)
    private val settings = FakeSettings()
    private val analytics = FakeAnalytics()
    private val viewModel by lazy { SettingsViewModel(settings, analytics) }

    @Test
    fun `the renderer choice is hidden unless the device and the flag both allow it`() {
        // Both conditions are folded into gles3Available by MainActivity; this pins that the
        // ViewModel does not quietly offer the row on its own. Hiding it matters because
        // selecting GLES3 while either gate is shut silently returns GLES1 — a control that
        // appears to do nothing.
        assertThat(
            SettingsViewModel(settings, analytics, gles3Available = false)
                .rendererChoiceAvailable,
        ).isFalse()
        assertThat(
            SettingsViewModel(settings, analytics, gles3Available = true)
                .rendererChoiceAvailable,
        ).isTrue()
    }

    @Test
    fun `the classic sensor controls follow the path that is running`() =
        testScope.runTest {
            settings.disableGyroState.value = true
            val android = SettingsViewModel(settings, analytics)
            runCurrent()
            assertThat(android.classicSensorChoiceAvailable).isTrue()
            assertThat(android.legacyPathActive.value).isTrue()
        }

    @Test
    fun `without a classic sensor path its controls never show`() =
        testScope.runTest {
            // iOS: Core Motion's fused attitude is the only path, whatever the stored setting
            // says, so neither the gyro switch nor the classic-path controls would do anything.
            settings.disableGyroState.value = true
            val ios = SettingsViewModel(settings, analytics, classicSensorsAvailable = false)
            runCurrent()
            assertThat(ios.classicSensorChoiceAvailable).isFalse()
            assertThat(ios.legacyPathActive.value).isFalse()
        }

    @Test
    fun `the analytics opt-out is hidden where nothing is collected`() {
        assertThat(SettingsViewModel(settings, analytics).analyticsChoiceAvailable).isTrue()
        assertThat(
            SettingsViewModel(settings, analytics, analyticsAvailable = false)
                .analyticsChoiceAvailable,
        ).isFalse()
    }

    @Test
    fun `the magnetic-correction switch is hidden where the heading is already true north`() {
        assertThat(
            SettingsViewModel(settings, analytics).magneticCorrectionChoiceAvailable,
        ).isTrue()
        assertThat(
            SettingsViewModel(settings, analytics, magneticCorrectionAvailable = false)
                .magneticCorrectionChoiceAvailable,
        ).isFalse()
    }

    @Test
    fun `the cloud forecast switch shows only when its flag is on`() {
        assertThat(SettingsViewModel(settings, analytics).cloudForecastAvailable).isFalse()
        assertThat(
            SettingsViewModel(settings, analytics, CloudForecastOn).cloudForecastAvailable,
        ).isTrue()
    }

    @Test
    fun `the cloud forecast is off until agreed to and each write is logged`() =
        testScope.runTest {
            runCurrent()
            assertThat(viewModel.state.value.cloudForecast).isFalse()

            viewModel.agreeToCloudForecast()
            runCurrent()
            assertThat(viewModel.state.value.cloudForecast).isTrue()
            assertThat(settings.cloudForecastState.value).isEqualTo(CloudForecastChoice.ON)

            viewModel.declineCloudForecast()
            runCurrent()
            assertThat(viewModel.state.value.cloudForecast).isFalse()
            assertThat(settings.cloudForecastState.value).isEqualTo(CloudForecastChoice.OFF)

            assertThat(analytics.events.map { it.name to it.params })
                .containsExactly(
                    AnalyticsEvents.PREFERENCE_CHANGE_EVENT to
                        mapOf(
                            AnalyticsEvents.PREFERENCE_CHANGE_EVENT_VALUE to "cloud_forecast:true",
                        ),
                    AnalyticsEvents.PREFERENCE_CHANGE_EVENT to
                        mapOf(
                            AnalyticsEvents.PREFERENCE_CHANGE_EVENT_VALUE to "cloud_forecast:false",
                        ),
                )
        }

    @Test
    fun `not now is logged the first time only`() =
        testScope.runTest {
            viewModel.declineCloudForecast()
            runCurrent()
            viewModel.declineCloudForecast()
            runCurrent()

            assertThat(analytics.events.map { it.params })
                .containsExactly(
                    mapOf(AnalyticsEvents.PREFERENCE_CHANGE_EVENT_VALUE to "cloud_forecast:false"),
                )
        }

    private object CloudForecastOn : ExperimentConfig by ExperimentConfig.Static {
        override fun isEnabled(experiment: Experiment): Boolean =
            experiment == Experiment.CLOUD_FORECAST

        override fun isEnabledNow(experiment: Experiment): Boolean = isEnabled(experiment)
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `state starts on the v1 defaults`() =
        testScope.runTest {
            runCurrent()
            val state = viewModel.state.value
            assertThat(state.tapToIdentify).isTrue()
            assertThat(state.tapToIdentifyInAutoMode).isTrue()
            assertThat(state.autoLevelHorizon).isTrue()
            assertThat(state.hapticFeedback).isTrue()
            assertThat(state.sharing).isTrue()
            assertThat(state.fontSize).isEqualTo(FontSize.MEDIUM)
            assertThat(state.autoDimness).isEqualTo(AutoDimness.SYSTEM)
            assertThat(state.disableGyro).isFalse()
            assertThat(state.reverseMagneticZ).isFalse()
            assertThat(state.useMagneticCorrection).isTrue()
            assertThat(state.viewDirectionMode).isEqualTo(ViewDirectionMode.STANDARD)
        }

    @Test
    fun `every setter round-trips through settings into the ui state`() =
        testScope.runTest {
            viewModel.setTapToIdentify(false)
            viewModel.setTapToIdentifyInAutoMode(true)
            viewModel.setAutoLevelHorizon(false)
            viewModel.setHapticFeedback(false)
            viewModel.setSharing(false)
            viewModel.setFontSize(FontSize.LARGE)
            viewModel.setAutoDimness(AutoDimness.CLASSIC)
            viewModel.setDisableGyro(true)
            viewModel.setEaseOff(OneEuroEaseOff.HIGH)
            viewModel.setReverseMagneticZ(true)
            viewModel.setUseMagneticCorrection(false)
            viewModel.setViewDirectionMode(ViewDirectionMode.TELESCOPE)
            runCurrent()

            val state = viewModel.state.value
            assertThat(state.tapToIdentify).isFalse()
            assertThat(state.tapToIdentifyInAutoMode).isTrue()
            assertThat(state.autoLevelHorizon).isFalse()
            assertThat(state.hapticFeedback).isFalse()
            assertThat(settings.hapticFeedbackState.value).isFalse()
            assertThat(state.sharing).isFalse()
            assertThat(settings.sharingEnabledState.value).isFalse()
            assertThat(state.fontSize).isEqualTo(FontSize.LARGE)
            assertThat(state.autoDimness).isEqualTo(AutoDimness.CLASSIC)
            assertThat(state.disableGyro).isTrue()
            assertThat(state.easeOff).isEqualTo(OneEuroEaseOff.HIGH)
            assertThat(state.reverseMagneticZ).isTrue()
            assertThat(state.useMagneticCorrection).isFalse()
            assertThat(state.viewDirectionMode).isEqualTo(ViewDirectionMode.TELESCOPE)
        }

    @Test
    fun `the analytics opt-out round-trips and every write logs a preference change`() =
        testScope.runTest {
            runCurrent()
            assertThat(viewModel.state.value.enableAnalytics).isTrue()

            viewModel.setEnableAnalytics(false)
            viewModel.setDisableGyro(true)
            runCurrent()

            assertThat(viewModel.state.value.enableAnalytics).isFalse()
            assertThat(settings.enableAnalyticsState.value).isFalse()
            assertThat(
                analytics.events.map {
                    it.params[AnalyticsEvents.PREFERENCE_CHANGE_EVENT_VALUE]
                },
            ).containsExactly("enable_analytics:false", "disable_gyro:true")
                .inOrder()
            assertThat(analytics.eventNames().toSet())
                .containsExactly(AnalyticsEvents.PREFERENCE_CHANGE_EVENT)
        }
}
