/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.sensors

import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class CompassLivenessTest {
    private val reading = SensorReading(SensorAccuracy.HIGH, listOf(1f, 2f, 3f))

    @Test
    fun `a phone without a magnetometer is absent whatever its other sensors do`() =
        runTest {
            val sensors = FakeSensorStatusSource(setOf(SensorKind.ACCELEROMETER))
            sensors.emit(SensorKind.ACCELEROMETER, reading)

            assertThat(sensors.compassLiveness()).isEqualTo(CompassLiveness.ABSENT)
        }

    @Test
    fun `a magnetometer that delivers is live`() =
        runTest {
            val sensors = FakeSensorStatusSource()
            sensors.emit(SensorKind.MAGNETOMETER, reading)

            assertThat(sensors.compassLiveness()).isEqualTo(CompassLiveness.LIVE)
        }

    @Test
    fun `a listed magnetometer that sends nothing while the accelerometer runs is silent`() =
        runTest {
            val sensors = FakeSensorStatusSource()
            sensors.emit(SensorKind.ACCELEROMETER, reading)

            assertThat(sensors.compassLiveness()).isEqualTo(CompassLiveness.SILENT)
        }

    @Test
    fun `when nothing delivers the compass is not blamed`() =
        runTest {
            assertThat(
                FakeSensorStatusSource().compassLiveness(),
            ).isEqualTo(CompassLiveness.UNKNOWN)
        }
}
