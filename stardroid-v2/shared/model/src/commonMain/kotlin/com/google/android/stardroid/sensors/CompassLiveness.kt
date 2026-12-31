/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.sensors

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull

/** Whether the magnetometer is delivering events; see [compassLiveness]. */
enum class CompassLiveness {
    /** No magnetometer on the device: nothing is broken, so nothing to say. */
    ABSENT,

    /** The magnetometer delivered an event. */
    LIVE,

    /** Listed, and the accelerometer is alive, yet the magnetometer sent nothing: a hung driver. */
    SILENT,

    /** Neither sensor answered (sensors switched off, an emulator): can't blame the compass. */
    UNKNOWN,
}

/**
 * Listens to the magnetometer and the accelerometer for [timeoutMillis]. The accelerometer is the
 * control: a silent compass only counts as stuck when a sibling sensor proves events can flow.
 */
suspend fun SensorStatusSource.compassLiveness(
    timeoutMillis: Long = SENSOR_SILENT_AFTER_MILLIS,
): CompassLiveness {
    if (!hasSensor(SensorKind.MAGNETOMETER)) return CompassLiveness.ABSENT
    return coroutineScope {
        val compass = async { delivers(SensorKind.MAGNETOMETER, timeoutMillis) }
        val control = async { delivers(SensorKind.ACCELEROMETER, timeoutMillis) }
        if (compass.await()) {
            // No need to wait out the control's timeout, or hold its listener.
            control.cancel()
            CompassLiveness.LIVE
        } else if (control.await()) {
            CompassLiveness.SILENT
        } else {
            CompassLiveness.UNKNOWN
        }
    }
}

private suspend fun SensorStatusSource.delivers(
    kind: SensorKind,
    timeoutMillis: Long,
): Boolean =
    hasSensor(kind) && withTimeoutOrNull(timeoutMillis) {
        readings(kind).firstOrNull()
    } != null

/** Generous for slow sensor hubs; not yet measured on devices. */
const val SENSOR_SILENT_AFTER_MILLIS = 5_000L
