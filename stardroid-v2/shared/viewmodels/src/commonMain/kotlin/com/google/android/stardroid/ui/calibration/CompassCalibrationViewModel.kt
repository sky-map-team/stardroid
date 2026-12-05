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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/**
 * The Compass screen's state (compass-expectations.md C5): the live magnetometer calibration
 * level, and the low-accuracy warnings the map collects while it's visible (v1 ran its
 * `SensorAccuracyMonitor` for the life of the map activity). Kept separate from Diagnostics —
 * the roadmap's device-calibration mode will grow this screen.
 */
class CompassCalibrationViewModel(
    private val sensorStatus: SensorStatusSource,
    settings: Settings,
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

    /**
     * Low-accuracy warnings for the map to show. Cold: monitoring runs only while the map
     * collects, and stops with it.
     */
    val lowAccuracyWarnings: Flow<Unit> =
        SensorAccuracyMonitor(settings, nowMillis)
            .warnings(sensorStatus.readings(SensorKind.MAGNETOMETER))
            .onEach { analytics.trackEvent(AnalyticsEvents.CALIBRATION_TOAST_SHOWN_EVENT) }
}
