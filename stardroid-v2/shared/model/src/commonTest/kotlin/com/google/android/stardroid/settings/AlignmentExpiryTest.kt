/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.google.android.stardroid.settings

import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class AlignmentExpiryTest {
    private var now = 0L
    private val settings = FakeSettings()
    private val expiry = AlignmentExpiry(settings) { now }

    private suspend fun correct() {
        settings.setSensorAzimuthAdjustmentDeg(12.0)
        settings.setSensorAltitudeAdjustmentDeg(-16.0)
    }

    private suspend fun awayFor(duration: Duration) {
        expiry.onBackground()
        now += duration.inWholeMilliseconds
        expiry.onForeground()
    }

    private suspend fun correction() =
        settings.sensorAzimuthAdjustmentDeg.first() to
            settings.sensorAltitudeAdjustmentDeg.first()

    @Test
    fun aColdStartLeavesTheCorrectionAlone() =
        runTest {
            correct()
            now += 60.minutes.inWholeMilliseconds
            expiry.onForeground()
            assertThat(correction()).isEqualTo(12.0 to -16.0)
        }

    @Test
    fun aShortAbsenceKeepsTheCorrection() =
        runTest {
            correct()
            awayFor(10.minutes - 1.seconds)
            assertThat(correction()).isEqualTo(12.0 to -16.0)
        }

    @Test
    fun aNewSessionClearsTheCorrection() =
        runTest {
            correct()
            awayFor(10.minutes)
            assertThat(correction()).isEqualTo(0.0 to 0.0)
        }

    @Test
    fun aLongAbsenceDoesNotCountAgainstALaterShortOne() =
        runTest {
            awayFor(60.minutes)
            correct()
            awayFor(1.minutes)
            expiry.onForeground()
            assertThat(correction()).isEqualTo(12.0 to -16.0)
        }
}
