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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test

class AlignmentExpiryTest {
    private val path =
        FileSystem.SYSTEM_TEMPORARY_DIRECTORY
            .resolve("settings-test-${Random.nextLong()}.preferences_pb")
            .toString()

    @AfterTest
    fun deleteFile() {
        FileSystem.SYSTEM.delete(path.toPath(), mustExist = false)
    }

    private var now = 0L

    private suspend fun awayFor(minutes: Int): Pair<Double, Double> {
        val settings = DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
        val expiry = AlignmentExpiry(settings) { now }
        settings.setSensorAzimuthAdjustmentDeg(12.0)
        settings.setSensorAltitudeAdjustmentDeg(-16.0)
        expiry.onBackground()
        now += minutes * 60_000L
        expiry.onForeground()
        return settings.sensorAzimuthAdjustmentDeg.first() to
            settings.sensorAltitudeAdjustmentDeg.first()
    }

    @Test
    fun aShortAbsenceKeepsTheCorrection() =
        runTest {
            assertThat(awayFor(minutes = 9)).isEqualTo(12.0 to -16.0)
        }

    @Test
    fun aNewSessionClearsTheCorrection() =
        runTest {
            assertThat(awayFor(minutes = 10)).isEqualTo(0.0 to 0.0)
        }
}
