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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class SkySettingsTest {
    private val settings = FakeSettings()
    private val sky = SkySettings(settings)

    @Test
    fun noLimitByDefault() =
        runTest {
            assertThat(sky.faintestStarMagnitude.first()).isNull()
            assertThat(sky.magnitudeLimit.first()).isNull()
        }

    @Test
    fun horizonDimmingIsOnByDefaultButInactiveWithoutALimit() =
        runTest {
            assertThat(sky.dimTowardHorizon.first()).isTrue()
            assertThat(sky.horizonDimmingActive.first()).isFalse()
            sky.preview(4.0)
            assertThat(sky.horizonDimmingActive.first()).isTrue()
            sky.setDimTowardHorizon(false)
            assertThat(settings.dimTowardHorizonState.value).isFalse()
            assertThat(sky.horizonDimmingActive.first()).isFalse()
        }

    @Test
    fun previewIsLiveButNotStored() =
        runTest {
            sky.preview(3.5)
            assertThat(sky.magnitudeLimit.first()).isEqualTo(3.5)
            assertThat(settings.faintestStarState.value).isNull()
        }

    @Test
    fun previewOfNoLimitHidesAStoredLimit() =
        runTest {
            settings.faintestStarState.value = 3.0
            sky.preview(null)
            assertThat(sky.magnitudeLimit.first()).isNull()
        }

    @Test
    fun commitStoresAndHandsBackToTheStoredValue() =
        runTest {
            sky.preview(2.0)
            sky.commit(4.5)
            assertThat(settings.faintestStarState.value).isEqualTo(4.5)
            // With the preview cleared, another writer's value shows through.
            settings.faintestStarState.value = 5.0
            assertThat(sky.magnitudeLimit.first()).isEqualTo(5.0)
        }

    @Test
    fun valuesAreClampedAndRoundedToTenths() {
        assertThat(SkySettings.normalize(0.2)).isEqualTo(SkySettings.MIN_FAINTEST_STAR)
        assertThat(SkySettings.normalize(4.04)).isEqualTo(4.0)
        assertThat(SkySettings.normalize(4.06)).isEqualTo(4.1)
        assertThat(SkySettings.normalize(6.44)).isEqualTo(6.4)
        assertThat(SkySettings.normalize(SkySettings.MAX_FAINTEST_STAR)).isNull()
        assertThat(SkySettings.normalize(9.0)).isNull()
        assertThat(SkySettings.normalize(null)).isNull()
    }

    @Test
    fun whatRoundsToTheFarEndIsNoLimit() {
        assertThat(SkySettings.normalize(6.45)).isNull()
        assertThat(SkySettings.normalize(6.46)).isNull()
        assertThat(SkySettings.normalize(6.49)).isNull()
    }

    @Test
    fun aDragDuringAnInFlightCommitKeepsItsPreview() =
        runTest {
            val gated = GatedSettings(settings)
            val sky = SkySettings(gated)
            val write = launch { sky.commit(4.0) }
            testScheduler.runCurrent()
            sky.preview(2.0)
            gated.gate.complete(Unit)
            write.join()
            assertThat(settings.faintestStarState.value).isEqualTo(4.0)
            assertThat(sky.magnitudeLimit.first()).isEqualTo(2.0)
        }

    @Test
    fun aCancelledCommitStillClearsItsPreview() =
        runTest {
            val gated = GatedSettings(settings)
            val sky = SkySettings(gated)
            settings.faintestStarState.value = 5.0
            val write = launch { sky.commit(3.0) }
            testScheduler.runCurrent()
            assertThat(sky.magnitudeLimit.first()).isEqualTo(3.0)
            write.cancelAndJoin()
            assertThat(sky.magnitudeLimit.first()).isEqualTo(5.0)
        }

    /** Holds every faintest-star write until [gate] opens. */
    private class GatedSettings(
        private val inner: FakeSettings,
    ) : Settings by inner {
        val gate = CompletableDeferred<Unit>()

        override suspend fun setFaintestStarMagnitude(magnitude: Double?) {
            gate.await()
            inner.setFaintestStarMagnitude(magnitude)
        }
    }

    @Test
    fun hiddenOutlinesAreOffByDefaultAndNeedALimit() =
        runTest {
            assertThat(sky.hiddenOutlines.first()).isFalse()
            sky.setHiddenOutlines(true)
            assertThat(settings.hiddenOutlinesState.value).isTrue()
            // Chosen, but nothing is hidden at "All stars".
            assertThat(sky.hiddenOutlinesActive.first()).isFalse()
            assertThat(sky.outlineLimit.first()).isNull()
            sky.preview(4.0)
            assertThat(sky.hiddenOutlinesActive.first()).isTrue()
            assertThat(sky.outlineLimit.first()).isEqualTo(4.0)
            sky.setHiddenOutlines(false)
            assertThat(sky.hiddenOutlinesActive.first()).isFalse()
            assertThat(sky.outlineLimit.first()).isNull()
        }
}
