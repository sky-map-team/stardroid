/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.calibration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.sensors.SensorAccuracy
import com.google.android.stardroid.sensors.SensorAccuracyMonitor
import com.google.android.stardroid.sensors.SensorKind
import com.google.android.stardroid.sensors.SensorStatusSource
import com.google.android.stardroid.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which low-accuracy snackbar the map shows (compass-expectations.md C3, C4). */
enum class CompassReminder {
    /** "Your phone's compass may be off", with Show me and a close button. */
    STANDARD,

    /** After repeated dismissals: "keeps reporting low accuracy", with Stop reminders. */
    OFFER_STOP,
}

/**
 * The Compass screen's state (compass-expectations.md C5) and the map's low-accuracy reminder
 * (C3, C4). Kept separate from Diagnostics — the roadmap's device-calibration mode will grow
 * this screen. The snooze lasts as long as the instance: the activity on Android, the app on iOS.
 */
class CompassCalibrationViewModel(
    private val sensorStatus: SensorStatusSource,
    private val settings: Settings,
    nowMillis: () -> Long,
    private val analytics: Analytics = NoOpAnalytics,
) : ViewModel() {
    val hasMagnetometer: Boolean = sensorStatus.hasSensor(SensorKind.MAGNETOMETER)

    /** Null until the first reading arrives; active only while the screen collects. */
    val accuracy: StateFlow<SensorAccuracy?> =
        sensorStatus
            .readings(SensorKind.MAGNETOMETER)
            .map { it.accuracy }
            // A short timeout survives config-change recomposition without unregistering and
            // immediately re-registering the magnetometer listener.
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val monitor = SensorAccuracyMonitor(settings, nowMillis)
    private val currentReminder = MutableStateFlow<CompassReminder?>(null)
    private var snoozed = false

    /** The snackbar the map should show; null for none. */
    val reminder: StateFlow<CompassReminder?> = currentReminder.asStateFlow()

    init {
        // Reminders turned off in Diagnostics while one waited behind it mustn't come back.
        viewModelScope.launch {
            settings.compassRemindersStopped.filter { it }.collect { currentReminder.value = null }
        }
    }

    /**
     * Watches the magnetometer until cancelled: raises [reminder] when the monitor warns, and
     * withdraws it if the compass recovers to High first. The map runs this while it is bare
     * and started.
     */
    suspend fun monitorLowAccuracy() {
        val readings =
            sensorStatus.readings(SensorKind.MAGNETOMETER).onEach {
                if (it.accuracy == SensorAccuracy.HIGH) currentReminder.value = null
            }
        monitor.warnings(readings).collect { raiseReminder() }
    }

    private suspend fun raiseReminder() {
        if (snoozed || currentReminder.value != null) return
        if (settings.compassRemindersStopped.first()) return
        val dismissals = settings.compassReminderDismissals.first()
        currentReminder.value =
            if (dismissals >= OFFER_STOP_AFTER_DISMISSALS) {
                CompassReminder.OFFER_STOP
            } else {
                CompassReminder.STANDARD
            }
        analytics.trackEvent(AnalyticsEvents.COMPASS_SNACKBAR_SHOWN_EVENT)
    }

    /** Close or swipe: snoozes the reminder for the session and counts toward [OFFER_STOP]. */
    fun dismissReminder() {
        if (currentReminder.value == null) return
        currentReminder.value = null
        snoozed = true
        viewModelScope.launch {
            val count = settings.compassReminderDismissals.first() + 1
            settings.setCompassReminderDismissals(count)
            analytics.trackEvent(
                AnalyticsEvents.COMPASS_SNACKBAR_DISMISSED_EVENT,
                mapOf(AnalyticsEvents.COMPASS_SNACKBAR_DISMISS_COUNT to count),
            )
        }
    }

    /** Show me: the caller opens the Compass screen. Snoozes, but isn't a dismissal. */
    fun showMeChosen() {
        currentReminder.value = null
        snoozed = true
    }

    /** Stop reminders: turns them off until the Diagnostics switch turns them back on. */
    fun stopReminders() {
        currentReminder.value = null
        viewModelScope.launch {
            settings.setCompassRemindersStopped(true)
            analytics.trackEvent(AnalyticsEvents.COMPASS_REMINDERS_STOPPED_EVENT)
        }
    }

    /** The snackbar ran out its time unanswered: gone, but neither snoozed nor counted. */
    fun reminderTimedOut() {
        currentReminder.value = null
    }

    companion object {
        /** C4: dismissals before the reminder offers to stop itself. */
        const val OFFER_STOP_AFTER_DISMISSALS = 3
    }
}
