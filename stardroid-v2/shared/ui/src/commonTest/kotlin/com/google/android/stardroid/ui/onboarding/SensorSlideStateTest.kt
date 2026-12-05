/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals

class SensorSlideStateTest {
    @Test
    fun allSensorsPresentIsReady() {
        assertEquals(SensorSlideState.Ready, sensorSlideState(true, true, true))
    }

    @Test
    fun missingGyroscopeAloneStillTracksButFlagsIt() {
        assertEquals(SensorSlideState.NoGyroscope, sensorSlideState(true, true, false))
    }

    @Test
    fun missingCompassOrAccelerometerCannotTrack() {
        for (gyro in listOf(true, false)) {
            assertEquals(SensorSlideState.CannotTrack, sensorSlideState(false, true, gyro))
            assertEquals(SensorSlideState.CannotTrack, sensorSlideState(true, false, gyro))
            assertEquals(SensorSlideState.CannotTrack, sensorSlideState(false, false, gyro))
        }
    }
}
