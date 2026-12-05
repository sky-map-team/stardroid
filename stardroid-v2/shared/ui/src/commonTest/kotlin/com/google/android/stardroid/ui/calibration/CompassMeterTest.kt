/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.calibration

import com.google.android.stardroid.sensors.SensorAccuracy
import kotlin.test.Test
import kotlin.test.assertEquals

class CompassMeterTest {
    @Test
    fun `the meter climbs one step per calibration level`() {
        assertEquals(
            listOf(1, 2, 3, 4),
            listOf(
                SensorAccuracy.UNRELIABLE,
                SensorAccuracy.LOW,
                SensorAccuracy.MEDIUM,
                SensorAccuracy.HIGH,
            ).map(::meterSteps),
        )
    }

    @Test
    fun `no reading fills nothing`() {
        assertEquals(0, meterSteps(null))
        assertEquals(0, meterSteps(SensorAccuracy.NO_CONTACT))
    }

    @Test
    fun `the instruction follows the level`() {
        assertEquals(CompassInstruction.NO_NEED, instructionFor(SensorAccuracy.HIGH))
        assertEquals(CompassInstruction.NEARLY, instructionFor(SensorAccuracy.MEDIUM))
        assertEquals(CompassInstruction.WAVE, instructionFor(SensorAccuracy.LOW))
        assertEquals(CompassInstruction.WAVE, instructionFor(SensorAccuracy.UNRELIABLE))
        assertEquals(CompassInstruction.WAVE, instructionFor(SensorAccuracy.NO_CONTACT))
        assertEquals(CompassInstruction.WAVE, instructionFor(null))
    }
}
