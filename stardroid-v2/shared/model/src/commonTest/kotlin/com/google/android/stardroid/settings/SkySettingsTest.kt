/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.astronomy.SkyModel
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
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
    fun horizonZenithsIsTheObserversUpOnlyWhileDimmingApplies() =
        runTest {
            val instant = Instant.fromEpochMilliseconds(1_800_000_000_000)
            val london = LatLong(51.5, -0.1)
            val zeniths = sky.horizonZeniths(flowOf(instant), flowOf(london))
            // No limit: nothing for the horizon term to lower.
            assertThat(zeniths.first()).isNull()
            settings.faintestStarState.value = 4.0
            val up = SkyModel.localFrame(instant, london).up.normalized()
            assertThat(zeniths.first()).isEqualTo(up)
            settings.dimTowardHorizonState.value = false
            assertThat(zeniths.first()).isNull()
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
    fun zoomRevealsIsOffByDefaultAndInactiveWithoutALimit() =
        runTest {
            assertThat(sky.zoomReveals.first()).isFalse()
            sky.setZoomReveals(true)
            assertThat(settings.zoomRevealsState.value).isTrue()
            assertThat(sky.zoomRevealsActive.first()).isFalse()
            sky.preview(4.0)
            assertThat(sky.zoomRevealsActive.first()).isTrue()
        }

    @Test
    fun theEffectiveLimitFollowsTheReportedFovOnlyWhileZoomRevealsIsActive() =
        runTest {
            sky.preview(4.0)
            assertThat(sky.effectiveLimit.first()).isEqualTo(4.0)
            sky.setZoomReveals(true)
            sky.reportFov(3.0)
            assertThat(sky.effectiveLimit.first()!!).isWithin(1e-9).of(5.5)
            sky.reportFov(45.0)
            assertThat(sky.effectiveLimit.first()).isEqualTo(4.0)
            sky.reportFov(3.0)
            sky.setZoomReveals(false)
            assertThat(sky.effectiveLimit.first()).isEqualTo(4.0)
            sky.preview(null)
            sky.setZoomReveals(true)
            assertThat(sky.effectiveLimit.first()).isNull()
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

    /** Holds the first read of the stored limit until [gate] opens. */
    private class SlowReadSettings(
        private val inner: FakeSettings,
    ) : Settings by inner {
        val gate = CompletableDeferred<Unit>()

        override val faintestStarMagnitude: Flow<Double?> =
            flow {
                gate.await()
                emitAll(inner.faintestStarMagnitude)
            }
    }

    @Test
    fun aDragWhileTheAnimationReadsTheStoredLimitLeavesNoPresetSelected() =
        runTest {
            val slow = SlowReadSettings(settings)
            val sky = SkySettings(slow)
            val job = launch { sky.setLimit(3.5, animate = true) }
            testScheduler.runCurrent()
            sky.preview(5.2)
            slow.gate.complete(Unit)
            job.join()
            assertThat(sky.selectedPreset.first()).isNull()
            assertThat(sky.magnitudeLimit.first()).isEqualTo(5.2)
        }

    @Test
    fun cancellingWhileTheAnimationReadsTheStoredLimitStillLandsOnTheTarget() =
        runTest {
            val slow = SlowReadSettings(settings)
            val sky = SkySettings(slow)
            val job = launch { sky.setLimit(3.5, animate = true) }
            testScheduler.runCurrent()
            job.cancel()
            slow.gate.complete(Unit)
            job.join()
            assertThat(settings.faintestStarState.value).isEqualTo(3.5)
        }

    @Test
    fun aNewAnimationStartedDuringTheFinalWriteKeepsItsPreset() =
        runTest {
            val gated = GatedSettings(settings)
            val sky = SkySettings(gated)
            val first = launch { sky.setLimit(3.5, animate = true) }
            advanceTimeBy(SkySettings.TRANSITION_MILLIS + 100)
            val second = launch { sky.setLimit(4.5, animate = true) }
            testScheduler.runCurrent()
            gated.gate.complete(Unit)
            testScheduler.runCurrent()
            assertThat(sky.selectedPreset.first()).isEqualTo(SkyPreset.SUBURB)
            first.join()
            second.join()
            assertThat(settings.faintestStarState.value).isEqualTo(4.5)
            assertThat(sky.selectedPreset.first()).isEqualTo(SkyPreset.SUBURB)
        }

    @Test
    fun setLimitWithoutAnimationPersistsAtOnce() =
        runTest {
            sky.setLimit(4.5)
            assertThat(settings.faintestStarState.value).isEqualTo(4.5)
            assertThat(currentTime == 0L).isTrue()
            assertThat(sky.selectedPreset.first()).isEqualTo(SkyPreset.SUBURB)
        }

    @Test
    fun animatedSetLimitDrainsMonotonicallyOverTheTransitionThenPersists() =
        runTest {
            val seen = mutableListOf<Double?>()
            val watcher = launch { sky.faintestStarMagnitude.collect { seen += it } }
            sky.setLimit(3.5, animate = true)
            advanceUntilIdle()
            watcher.cancel()
            assertThat(
                currentTime,
            ).isEqualTo(SkySettings.TRANSITION_MILLIS - SkySettings.TRANSITION_MILLIS % 16)
            assertThat(seen.first()).isNull()
            assertThat(seen.last()).isEqualTo(3.5)
            assertThat(settings.faintestStarState.value).isEqualTo(3.5)
            val limits = seen.filterNotNull()
            assertThat(limits.zipWithNext().all { (a, b) -> b <= a }).isTrue()
            assertThat(limits.size > 5).isTrue()
        }

    @Test
    fun presetIsSelectedWhileAnimatingToIt() =
        runTest {
            val job = launch { sky.setLimit(3.5, animate = true) }
            advanceTimeBy(100)
            assertThat(sky.selectedPreset.first()).isEqualTo(SkyPreset.CITY)
            assertThat(settings.faintestStarState.value).isNull()
            job.join()
            assertThat(sky.selectedPreset.first()).isEqualTo(SkyPreset.CITY)
        }

    @Test
    fun aSliderDragMidAnimationWinsAndClearsThePreset() =
        runTest {
            val job = launch { sky.setLimit(3.5, animate = true) }
            advanceTimeBy(200)
            sky.preview(5.2)
            job.join()
            assertThat(sky.faintestStarMagnitude.first()).isEqualTo(5.2)
            assertThat(settings.faintestStarState.value).isNull()
            assertThat(sky.selectedPreset.first()).isNull()
        }

    @Test
    fun anotherSetLimitMidAnimationWins() =
        runTest {
            val first = launch { sky.setLimit(3.5, animate = true) }
            advanceTimeBy(200)
            sky.setLimit(4.7)
            first.join()
            assertThat(settings.faintestStarState.value).isEqualTo(4.7)
            assertThat(sky.selectedPreset.first()).isNull()
        }

    @Test
    fun movingOffAPresetByAnyRouteClearsIt() =
        runTest {
            sky.setLimit(SkyPreset.COUNTRY.magnitude)
            assertThat(sky.selectedPreset.first()).isEqualTo(SkyPreset.COUNTRY)
            sky.commit(5.3)
            assertThat(sky.selectedPreset.first()).isNull()
            sky.setLimit(null)
            assertThat(sky.selectedPreset.first()).isNull()
        }

    @Test
    fun cancellingMidAnimationStillLandsOnTheTarget() =
        runTest {
            val job = launch { sky.setLimit(4.5, animate = true) }
            advanceTimeBy(200)
            job.cancelAndJoin()
            assertThat(settings.faintestStarState.value).isEqualTo(4.5)
            assertThat(sky.selectedPreset.first()).isEqualTo(SkyPreset.SUBURB)
        }
}
