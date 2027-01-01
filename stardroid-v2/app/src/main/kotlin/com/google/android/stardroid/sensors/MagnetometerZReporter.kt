/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.sensors

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.location.LocationController
import com.google.android.stardroid.location.LocationSource
import com.google.android.stardroid.location.LocationState
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.Vector3
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock

/**
 * Feeds [MagnetometerZCheck] from the sensors and logs its verdict, to find out whether any
 * phones still need the removed "reverse magnetic Z" setting.
 */
class MagnetometerZReporter(
    private val sensorManager: SensorManager?,
    private val locationController: LocationController,
    private val analytics: Analytics,
) {
    private var finished = false

    /** Reports `inconclusive` if [LISTEN_BUDGET_MS] passes without a verdict. */
    suspend fun run() {
        if (finished) return
        val manager = sensorManager ?: return
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val magnetometer = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) ?: return
        // A typed-in location may be on the other side of the world, where the dip has the
        // opposite sign and a healthy phone would look reversed.
        val location =
            locationController.state
                .filterIsInstance<LocationState.Confirmed>()
                .first { it.source == LocationSource.AUTO }
                .location
        val verdict =
            withTimeoutOrNull(LISTEN_BUDGET_MS) {
                verdicts(manager, accelerometer, magnetometer, location).first()
            }
        finished = true
        val result = verdict?.name?.lowercase() ?: "inconclusive"
        analytics.trackEvent(
            AnalyticsEvents.MAGNETOMETER_Z_EVENT,
            mapOf(AnalyticsEvents.MAGNETOMETER_Z_VALUE to result),
        )
    }

    private fun verdicts(
        manager: SensorManager,
        accelerometer: Sensor,
        magnetometer: Sensor,
        location: LatLong,
    ): Flow<MagnetometerZCheck.Verdict> =
        callbackFlow {
            val field =
                GeomagneticField(
                    location.latitudeDeg.toFloat(),
                    location.longitudeDeg.toFloat(),
                    0f,
                    Clock.System.now().toEpochMilliseconds(),
                )
            val check = MagnetometerZCheck()
            var acceleration: Vector3? = null
            var steady = false
            var lastReading = 0L
            val listener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val values =
                            Vector3(
                                event.values[0].toDouble(),
                                event.values[1].toDouble(),
                                event.values[2].toDouble(),
                            )
                        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                            steady = acceleration?.let { isSteady(it, values) } ?: false
                            acceleration = values
                            return
                        }
                        if (event.accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) return
                        // Rotation between the two sensors' samples would skew the dip.
                        val up = acceleration?.takeIf { steady } ?: return
                        // Spaced out so one brief disturbance can't decide the verdict.
                        if (event.timestamp - lastReading < READING_INTERVAL_NANOS) return
                        lastReading = event.timestamp
                        check
                            .add(
                                up,
                                values,
                                field.inclination.toDouble(),
                                field.fieldStrength / NANOTESLA_PER_MICROTESLA,
                            )?.let { trySend(it) }
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor,
                        accuracy: Int,
                    ) = Unit
                }
            manager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
            manager.registerListener(listener, magnetometer, SensorManager.SENSOR_DELAY_NORMAL)
            awaitClose { manager.unregisterListener(listener) }
        }

    /** Whether the phone has turned by less than a few degrees between two samples. */
    private fun isSteady(
        previous: Vector3,
        current: Vector3,
    ): Boolean {
        val dx = current.x - previous.x
        val dy = current.y - previous.y
        val dz = current.z - previous.z
        return dx * dx + dy * dy + dz * dz < MAX_SAMPLE_CHANGE * MAX_SAMPLE_CHANGE
    }

    private companion object {
        const val READING_INTERVAL_NANOS = 1_000_000_000L
        const val NANOTESLA_PER_MICROTESLA = 1000.0

        /** m/s²; about 5° of tilt. */
        const val MAX_SAMPLE_CHANGE = 0.85
        const val LISTEN_BUDGET_MS = 120_000L
    }
}
