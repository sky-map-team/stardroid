/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.google.android.stardroid.startup.DataStoreStartupState
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test

/**
 * Settings and startup state round-trip through a real DataStore file, on every platform. On iOS,
 * this is the store the app opens; Android opens the same store through its own factory.
 */
class DataStoreSettingsTest {
    private val path =
        FileSystem.SYSTEM_TEMPORARY_DIRECTORY
            .resolve("settings-test-${Random.nextLong()}.preferences_pb")
            .toString()

    @AfterTest
    fun deleteFile() {
        FileSystem.SYSTEM.delete(path.toPath(), mustExist = false)
    }

    @Test
    fun valuesWrittenAreReadBackAndOutliveTheStore() =
        runTest {
            val firstJob = SupervisorJob()
            val settings =
                DataStoreSettings(
                    settingsDataStore(path, CoroutineScope(Dispatchers.IO + firstJob)),
                )
            assertThat(settings.nightMode.first()).isFalse()

            settings.setNightMode(true)
            settings.setFontSize(FontSize.LARGE)
            assertThat(settings.nightMode.first()).isTrue()
            assertThat(settings.fontSize.first()).isEqualTo(FontSize.LARGE)

            // A fresh store on the same file, once the first is gone, sees what was written.
            firstJob.cancelAndJoin()
            val reopened =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(reopened.nightMode.first()).isTrue()
            assertThat(reopened.fontSize.first()).isEqualTo(FontSize.LARGE)
        }

    @Test
    fun theAlignmentCorrectionIsNotPersisted() =
        runTest {
            val firstJob = SupervisorJob()
            val settings =
                DataStoreSettings(
                    settingsDataStore(path, CoroutineScope(Dispatchers.IO + firstJob)),
                )
            settings.setSensorAzimuthAdjustmentDeg(12.0)
            settings.setSensorAltitudeAdjustmentDeg(-16.0)
            assertThat(settings.sensorAltitudeAdjustmentDeg.first()).isEqualTo(-16.0)

            firstJob.cancelAndJoin()
            val reopened =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(reopened.sensorAzimuthAdjustmentDeg.first()).isEqualTo(0.0)
            assertThat(reopened.sensorAltitudeAdjustmentDeg.first()).isEqualTo(0.0)
        }

    @Test
    fun faintestStarRoundTripsAndClearsBackToNoLimit() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.faintestStarMagnitude.first()).isNull()
            settings.setFaintestStarMagnitude(4.5)
            assertThat(settings.faintestStarMagnitude.first()).isEqualTo(4.5)
            settings.setFaintestStarMagnitude(null)
            assertThat(settings.faintestStarMagnitude.first()).isNull()
        }

    @Test
    fun dimTowardHorizonDefaultsOnAndRoundTrips() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.dimTowardHorizon.first()).isTrue()
            settings.setDimTowardHorizon(false)
            assertThat(settings.dimTowardHorizon.first()).isFalse()
        }

    @Test
    fun zoomRevealsDefaultsOffAndRoundTrips() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.zoomReveals.first()).isFalse()
            settings.setZoomReveals(true)
            assertThat(settings.zoomReveals.first()).isTrue()
        }

    @Test
    fun starColorsDefaultOnAndRoundTrip() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.starColors.first()).isTrue()
            settings.setStarColors(false)
            assertThat(settings.starColors.first()).isFalse()
        }

    @Test
    fun firstMagnitudeGlowDefaultsOnAndRoundTrips() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.firstMagnitudeGlow.first()).isTrue()
            settings.setFirstMagnitudeGlow(false)
            assertThat(settings.firstMagnitudeGlow.first()).isFalse()
        }

    @Test
    fun cloudForecastIsNotAskedUntilAnswered() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.cloudForecast.first()).isEqualTo(CloudForecastChoice.NOT_ASKED)
            settings.agreeToCloudForecast()
            assertThat(settings.cloudForecast.first()).isEqualTo(CloudForecastChoice.ON)
            settings.declineCloudForecast()
            assertThat(settings.cloudForecast.first()).isEqualTo(CloudForecastChoice.OFF)
        }

    @Test
    fun startupStateSharesTheFile() =
        runTest {
            val store = settingsDataStore(path, CoroutineScope(Dispatchers.IO))
            val startup = DataStoreStartupState(store)
            val settings = DataStoreSettings(store)

            startup.setEulaAcceptedVersion(3)
            settings.setNightMode(true)

            assertThat(startup.eulaAcceptedVersion.first()).isEqualTo(3)
            assertThat(settings.nightMode.first()).isTrue()
        }

    @Test
    fun lastForegroundIsUnsetUntilRecorded() =
        runTest {
            val startup =
                DataStoreStartupState(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(startup.lastForegroundAt.first()).isNull()

            val at = Instant.fromEpochMilliseconds(1_794_000_000_000)
            startup.setLastForegroundAt(at)
            assertThat(startup.lastForegroundAt.first()).isEqualTo(at)
        }

    @Test
    fun rendererBackendDefaultsToTheInjectedDefaultUntilChosen() =
        runTest {
            val settings =
                DataStoreSettings(
                    settingsDataStore(path, CoroutineScope(Dispatchers.IO)),
                    rendererBackendDefault = { RendererBackend.GLES3 },
                )
            assertThat(settings.rendererBackend.first()).isEqualTo(RendererBackend.GLES3)

            settings.setRendererBackend(RendererBackend.GLES1)
            assertThat(settings.rendererBackend.first()).isEqualTo(RendererBackend.GLES1)
        }

    @Test
    fun storedRendererBackendIsReadBackWithoutAskingForTheDefault() =
        runTest {
            val firstJob = SupervisorJob()
            DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO + firstJob)))
                .setRendererBackend(RendererBackend.GLES1)
            firstJob.cancelAndJoin()

            var defaultAsked = false
            val reopened =
                DataStoreSettings(
                    settingsDataStore(path, CoroutineScope(Dispatchers.IO)),
                    rendererBackendDefault = {
                        defaultAsked = true
                        RendererBackend.GLES3
                    },
                )
            assertThat(reopened.rendererBackend.first()).isEqualTo(RendererBackend.GLES1)
            assertThat(defaultAsked).isFalse()
        }

    @Test
    fun compassReminderDismissalsRoundTrip() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.compassReminderDismissals.first()).isEqualTo(0)
            settings.setCompassReminderDismissals(3)
            assertThat(settings.compassReminderDismissals.first()).isEqualTo(3)
        }

    @Test
    fun silentCompassNoticesRoundTrip() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.silentCompassNotices.first()).isEqualTo(0)
            settings.setSilentCompassNotices(2)
            assertThat(settings.silentCompassNotices.first()).isEqualTo(2)
        }

    @Test
    fun theOldDontShowCalibrationDialogOptOutReadsAsRemindersStopped() =
        runTest {
            val store = settingsDataStore(path, CoroutineScope(Dispatchers.IO))
            store.edit { it[booleanPreferencesKey("dont_show_calibration_dialog")] = true }

            assertThat(DataStoreSettings(store).compassRemindersStopped.first()).isTrue()
        }

    @Test
    fun rendererBackendIsClassicByDefault() =
        runTest {
            val settings =
                DataStoreSettings(settingsDataStore(path, CoroutineScope(Dispatchers.IO)))
            assertThat(settings.rendererBackend.first()).isEqualTo(RendererBackend.GLES1)
        }
}
