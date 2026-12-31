/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.calibration

import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.FakeAnalytics
import com.google.android.stardroid.sensors.FakeSensorStatusSource
import com.google.android.stardroid.sensors.SENSOR_SILENT_AFTER_MILLIS
import com.google.android.stardroid.sensors.SensorAccuracy
import com.google.android.stardroid.sensors.SensorAccuracyMonitor
import com.google.android.stardroid.sensors.SensorKind
import com.google.android.stardroid.sensors.SensorReading
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CompassCalibrationViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val testScope = TestScope(dispatcher)
    private val settings = FakeSettings()
    private val sensors = FakeSensorStatusSource()
    private val analytics = FakeAnalytics()
    private var nowMillis = 1_000_000L
    private val viewModel by lazy {
        CompassCalibrationViewModel(sensors, settings, nowMillis = { nowMillis }, analytics)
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
    fun `accuracy follows the magnetometer readings while collected`() =
        testScope.runTest {
            val collector = launch { viewModel.accuracy.collect {} }
            runCurrent()
            assertThat(viewModel.accuracy.value).isNull()

            sensors.emit(
                SensorKind.MAGNETOMETER,
                SensorReading(SensorAccuracy.MEDIUM, listOf(1f, 2f, 3f)),
            )
            runCurrent()
            assertThat(viewModel.accuracy.value).isEqualTo(SensorAccuracy.MEDIUM)
            collector.cancel()
        }

    private suspend fun reportAccuracy(accuracy: SensorAccuracy) {
        sensors.emit(SensorKind.MAGNETOMETER, SensorReading(accuracy, emptyList()))
    }

    /** Low accuracy again, after the monitor's own throttle has run out. */
    private suspend fun TestScope.lowAgainLater() {
        reportAccuracy(SensorAccuracy.HIGH)
        runCurrent()
        nowMillis += SensorAccuracyMonitor.MIN_INTERVAL_BETWEEN_WARNINGS_MILLIS
        reportAccuracy(SensorAccuracy.LOW)
        runCurrent()
    }

    private fun TestScope.monitor() = launch { viewModel.monitorLowAccuracy() }

    private fun eventNames() = analytics.events.map { it.name }

    @Test
    fun `low accuracy raises the reminder and logs it`() =
        testScope.runTest {
            val monitor = monitor()
            runCurrent()
            assertThat(viewModel.reminder.value).isNull()

            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()

            assertThat(viewModel.reminder.value).isEqualTo(CompassReminder.STANDARD)
            assertThat(eventNames()).containsExactly(AnalyticsEvents.COMPASS_SNACKBAR_SHOWN_EVENT)
            monitor.cancel()
        }

    @Test
    fun `recovery to high closes the reminder without snoozing or counting it`() =
        testScope.runTest {
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()

            reportAccuracy(SensorAccuracy.HIGH)
            runCurrent()
            assertThat(viewModel.reminder.value).isNull()
            assertThat(settings.compassReminderDismissalsState.value).isEqualTo(0)

            lowAgainLater()
            assertThat(viewModel.reminder.value).isEqualTo(CompassReminder.STANDARD)
            monitor.cancel()
        }

    @Test
    fun `a pending reminder is cleared when reminders are turned off elsewhere`() =
        testScope.runTest {
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()
            monitor.cancel()

            // The Diagnostics switch, while the reminder waited behind the covered map.
            settings.setCompassRemindersStopped(true)
            runCurrent()

            assertThat(viewModel.reminder.value).isNull()
        }

    @Test
    fun `a high reading after the monitor restarts clears a waiting reminder`() =
        testScope.runTest {
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()
            monitor.cancel()

            val restarted = monitor()
            reportAccuracy(SensorAccuracy.HIGH)
            runCurrent()

            assertThat(viewModel.reminder.value).isNull()
            assertThat(settings.compassReminderDismissalsState.value).isEqualTo(0)
            restarted.cancel()
        }

    @Test
    fun `medium accuracy leaves a showing reminder up`() =
        testScope.runTest {
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()

            reportAccuracy(SensorAccuracy.MEDIUM)
            runCurrent()

            assertThat(viewModel.reminder.value).isEqualTo(CompassReminder.STANDARD)
            monitor.cancel()
        }

    @Test
    fun `dismissing counts and logs the count and snoozes for the session`() =
        testScope.runTest {
            settings.compassReminderDismissalsState.value = 1
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()

            viewModel.dismissReminder()
            runCurrent()

            assertThat(viewModel.reminder.value).isNull()
            assertThat(settings.compassReminderDismissalsState.value).isEqualTo(2)
            val dismissed = analytics.events.last()
            assertThat(dismissed.name).isEqualTo(AnalyticsEvents.COMPASS_SNACKBAR_DISMISSED_EVENT)
            assertThat(dismissed.params[AnalyticsEvents.COMPASS_SNACKBAR_DISMISS_COUNT])
                .isEqualTo(2)

            lowAgainLater()
            assertThat(viewModel.reminder.value).isNull()
            monitor.cancel()
        }

    @Test
    fun `a new session after a dismissal reminds again`() =
        testScope.runTest {
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()
            viewModel.dismissReminder()
            runCurrent()
            monitor.cancel()

            val nextSession =
                CompassCalibrationViewModel(sensors, settings, nowMillis = { nowMillis })
            val nextMonitor = launch { nextSession.monitorLowAccuracy() }
            lowAgainLater()

            assertThat(nextSession.reminder.value).isEqualTo(CompassReminder.STANDARD)
            nextMonitor.cancel()
        }

    @Test
    fun `after three dismissals the reminder offers to stop`() =
        testScope.runTest {
            settings.compassReminderDismissalsState.value =
                CompassCalibrationViewModel.OFFER_STOP_AFTER_DISMISSALS - 1
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()
            assertThat(viewModel.reminder.value).isEqualTo(CompassReminder.STANDARD)
            viewModel.dismissReminder()
            runCurrent()
            monitor.cancel()

            val nextSession =
                CompassCalibrationViewModel(sensors, settings, nowMillis = { nowMillis })
            val nextMonitor = launch { nextSession.monitorLowAccuracy() }
            lowAgainLater()

            assertThat(nextSession.reminder.value).isEqualTo(CompassReminder.OFFER_STOP)
            nextMonitor.cancel()
        }

    @Test
    fun `stop reminders turns them off and logs it`() =
        testScope.runTest {
            settings.compassReminderDismissalsState.value = 3
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()

            viewModel.stopReminders()
            runCurrent()

            assertThat(viewModel.reminder.value).isNull()
            assertThat(settings.compassRemindersStoppedState.value).isTrue()
            assertThat(eventNames()).contains(AnalyticsEvents.COMPASS_REMINDERS_STOPPED_EVENT)
            monitor.cancel()
        }

    @Test
    fun `no reminder once reminders are stopped`() =
        testScope.runTest {
            settings.compassRemindersStoppedState.value = true
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()

            assertThat(viewModel.reminder.value).isNull()
            assertThat(analytics.events).isEmpty()
            monitor.cancel()
        }

    @Test
    fun `show me snoozes for the session but is not a dismissal`() =
        testScope.runTest {
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()

            viewModel.showMeChosen()
            runCurrent()
            assertThat(viewModel.reminder.value).isNull()
            assertThat(settings.compassReminderDismissalsState.value).isEqualTo(0)

            lowAgainLater()
            assertThat(viewModel.reminder.value).isNull()
            monitor.cancel()
        }

    @Test
    fun `a timed-out reminder neither snoozes nor counts`() =
        testScope.runTest {
            val monitor = monitor()
            reportAccuracy(SensorAccuracy.LOW)
            runCurrent()

            viewModel.reminderTimedOut()
            runCurrent()
            assertThat(viewModel.reminder.value).isNull()
            assertThat(settings.compassReminderDismissalsState.value).isEqualTo(0)

            lowAgainLater()
            assertThat(viewModel.reminder.value).isEqualTo(CompassReminder.STANDARD)
            monitor.cancel()
        }

    @Test
    fun `magnetometer presence is reported`() {
        assertThat(viewModel.hasMagnetometer).isTrue()
        val without =
            CompassCalibrationViewModel(
                FakeSensorStatusSource(present = emptySet()),
                settings,
                nowMillis = { 0L },
            )
        assertThat(without.hasMagnetometer).isFalse()
    }

    private suspend fun accelerometerRuns() =
        sensors.emit(
            SensorKind.ACCELEROMETER,
            SensorReading(SensorAccuracy.HIGH, listOf(0f, 9.8f, 0f)),
        )

    private fun TestScope.runPastSilenceTimeout() {
        advanceTimeBy(SENSOR_SILENT_AFTER_MILLIS + 1)
        runCurrent()
    }

    @Test
    fun `a silent compass raises the not-responding notice once and counts it`() =
        testScope.runTest {
            accelerometerRuns()
            val monitor = monitor()
            runPastSilenceTimeout()

            assertThat(viewModel.reminder.value).isEqualTo(CompassReminder.NOT_RESPONDING)
            assertThat(settings.silentCompassNoticesState.value).isEqualTo(1)

            viewModel.dismissReminder()
            runCurrent()
            // Closing it is not a low-accuracy dismissal, and the session isn't nagged again.
            assertThat(settings.compassReminderDismissalsState.value).isEqualTo(0)
            monitor.cancel()
            val again = monitor()
            runPastSilenceTimeout()
            assertThat(viewModel.reminder.value).isNull()
            again.cancel()
        }

    @Test
    fun `a phone without a compass is never told about one`() =
        testScope.runTest {
            val noCompass = FakeSensorStatusSource(setOf(SensorKind.ACCELEROMETER))
            noCompass.emit(
                SensorKind.ACCELEROMETER,
                SensorReading(SensorAccuracy.HIGH, listOf(0f, 9.8f, 0f)),
            )
            val model = CompassCalibrationViewModel(noCompass, settings, nowMillis = { nowMillis })
            val monitor = launch { model.monitorLowAccuracy() }
            runPastSilenceTimeout()

            assertThat(model.reminder.value).isNull()
            assertThat(settings.silentCompassNoticesState.value).isEqualTo(0)
            monitor.cancel()
        }

    @Test
    fun `when no sensor answers the compass is not blamed`() =
        testScope.runTest {
            val monitor = monitor()
            runPastSilenceTimeout()

            assertThat(viewModel.reminder.value).isNull()
            monitor.cancel()
        }

    @Test
    fun `a compass that stays silent is announced at most twice`() =
        testScope.runTest {
            settings.silentCompassNoticesState.value =
                CompassCalibrationViewModel.MAX_SILENT_NOTICES
            accelerometerRuns()
            val monitor = monitor()
            runPastSilenceTimeout()

            assertThat(viewModel.reminder.value).isNull()
            monitor.cancel()
        }

    @Test
    fun `stopped accuracy reminders do not silence the not-responding notice`() =
        testScope.runTest {
            settings.setCompassRemindersStopped(true)
            accelerometerRuns()
            val monitor = monitor()
            runPastSilenceTimeout()

            assertThat(viewModel.reminder.value).isEqualTo(CompassReminder.NOT_RESPONDING)
            monitor.cancel()
        }

    @Test
    fun `a compass that works again resets the notice count`() =
        testScope.runTest {
            settings.silentCompassNoticesState.value =
                CompassCalibrationViewModel.MAX_SILENT_NOTICES
            reportAccuracy(SensorAccuracy.HIGH)
            val monitor = monitor()
            runPastSilenceTimeout()

            assertThat(settings.silentCompassNoticesState.value).isEqualTo(0)
            monitor.cancel()
        }

    @Test
    fun `a compass that recovers and fails again is announced again`() =
        testScope.runTest {
            settings.silentCompassNoticesState.value =
                CompassCalibrationViewModel.MAX_SILENT_NOTICES
            reportAccuracy(SensorAccuracy.HIGH)
            val monitor = monitor()
            runPastSilenceTimeout()
            monitor.cancel()

            val silent = FakeSensorStatusSource()
            silent.emit(
                SensorKind.ACCELEROMETER,
                SensorReading(SensorAccuracy.HIGH, listOf(0f, 9.8f, 0f)),
            )
            val later = CompassCalibrationViewModel(silent, settings, nowMillis = { nowMillis })
            val laterMonitor = launch { later.monitorLowAccuracy() }
            runPastSilenceTimeout()

            assertThat(later.reminder.value).isEqualTo(CompassReminder.NOT_RESPONDING)
            laterMonitor.cancel()
        }

    @Test
    fun `the not-responding notice clears when the compass starts delivering`() =
        testScope.runTest {
            accelerometerRuns()
            val monitor = monitor()
            runPastSilenceTimeout()
            assertThat(viewModel.reminder.value).isEqualTo(CompassReminder.NOT_RESPONDING)

            reportAccuracy(SensorAccuracy.MEDIUM)
            runCurrent()

            assertThat(viewModel.reminder.value).isNull()
            monitor.cancel()
        }

    @Test
    fun `the remote flag switches the not-responding notice off`() =
        testScope.runTest {
            accelerometerRuns()
            val flagged =
                CompassCalibrationViewModel(
                    sensors,
                    settings,
                    nowMillis = { nowMillis },
                    silentCompassNoticeEnabled = { false },
                )
            val monitor = launch { flagged.monitorLowAccuracy() }
            runPastSilenceTimeout()

            assertThat(flagged.reminder.value).isNull()
            assertThat(settings.silentCompassNoticesState.value).isEqualTo(0)
            monitor.cancel()
        }
}
