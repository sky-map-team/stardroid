/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.layers

import com.google.android.stardroid.astronomy.meanSiderealTimeDeg
import com.google.android.stardroid.catalog.CatalogObject
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

class VisibleStarCounterTest {
    // On a bucket boundary, so the count is taken at exactly this instant.
    private val time =
        Instant.fromEpochMilliseconds(
            1_800_000_000_000L / VisibleStarCounter.BUCKET_MS * VisibleStarCounter.BUCKET_MS,
        )
    private val northern = LatLong(45.0, 0.0)
    private val southern = LatLong(-45.0, 0.0)
    private val lst = meanSiderealTimeDeg(time, 0.0)

    private fun star(
        magnitude: Double?,
        raDeg: Double,
        decDeg: Double,
    ) = CatalogObject(
        id = CelestialObjectId("star-$magnitude-$raDeg-$decDeg"),
        layerKind = LayerKind.STARS,
        type = TypeCode("star"),
        position = RaDec((raDeg % 360 + 360) % 360, decDeg),
        magnitude = magnitude,
        colorIndex = null,
        name = "",
        nameIsPrimary = false,
        searchFovDeg = null,
    )

    // From 45°N at `time`: the first four are up, the next two are below the horizon.
    private val stars =
        listOf(
            star(1.0, lst, 0.0),
            star(2.0, 10.0, 89.0),
            star(4.0, lst + 30, 0.0),
            star(5.0, 10.0, 80.0),
            star(3.0, lst + 180, 0.0),
            star(6.0, 10.0, -80.0),
            // No magnitude, so no way to say whether it passes the limit.
            star(null, lst, 0.0),
        )

    /** What a counter has emitted so far; the horizon pass runs on the test scheduler. */
    private class Run(
        val counter: VisibleStarCounter,
        val counts: MutableList<Int>,
    )

    private fun TestScope.start(
        catalogue: suspend () -> List<CatalogObject> = { stars },
        place: Flow<LatLong> = flowOf(northern),
        at: Flow<Instant> = flowOf(time),
        limit: Flow<Double?> = flowOf(null),
        logError: (String, Throwable) -> Unit = { _, _ -> },
    ): Run {
        val counter =
            VisibleStarCounter(
                catalogue,
                place,
                at,
                StandardTestDispatcher(testScheduler),
                logError,
            )
        val counts = mutableListOf<Int>()
        backgroundScope.launch { counter.counts(limit).collect { counts += it } }
        runCurrent()
        return Run(counter, counts)
    }

    private fun TestScope.count(
        limit: Double?,
        place: LatLong = northern,
        at: Instant = time,
        catalogue: List<CatalogObject> = stars,
    ): Int? = start({ catalogue }, flowOf(place), flowOf(at), flowOf(limit)).counts.lastOrNull()

    @Test
    fun `no limit counts every star above the horizon`() =
        runTest { assertThat(count(null)).isEqualTo(4) }

    @Test
    fun `a limit counts only the stars at or brighter than it`() =
        runTest {
            assertThat(count(6.0)).isEqualTo(4)
            assertThat(count(4.0)).isEqualTo(3)
            assertThat(count(2.0)).isEqualTo(2)
            assertThat(count(1.0)).isEqualTo(1)
            assertThat(count(0.5)).isEqualTo(0)
        }

    @Test
    fun `a star below the horizon is counted once it rises`() =
        runTest {
            // Twelve hours on, the sky has turned over: the star opposite the meridian is up.
            val later = time + 12.hours
            assertThat(count(3.0, at = later)).isEqualTo(2)
            assertThat(count(3.0)).isEqualTo(2)
            assertThat(count(1.0, at = later)).isEqualTo(0)
        }

    @Test
    fun `the southern hemisphere sees the southern stars`() =
        runTest {
            assertThat(count(null, southern)).isEqualTo(3)
            assertThat(count(5.0, southern)).isEqualTo(2)
            assertThat(count(6.0, southern)).isEqualTo(3)
        }

    @Test
    fun `time inside a bucket does not recount and the next bucket does`() =
        runTest {
            // Half a degree short of rising at the bucket start: up only in the next bucket.
            val withRising = stars + star(2.5, lst + 90.5, 0.0)
            val justInside = time + (VisibleStarCounter.BUCKET_MS - 1).milliseconds
            val nextBucket = time + VisibleStarCounter.BUCKET_MS.milliseconds
            assertThat(count(null, at = time, catalogue = withRising)).isEqualTo(4)
            assertThat(count(null, at = justInside, catalogue = withRising)).isEqualTo(4)
            assertThat(count(null, at = nextBucket, catalogue = withRising)).isEqualTo(5)
        }

    @Test
    fun `a small move does not recount and half a degree does`() =
        runTest {
            val place = MutableStateFlow(northern)
            val run = start(place = place)
            assertThat(run.counter.tallyRuns).isEqualTo(1)
            place.value = LatLong(45.2, 0.0)
            runCurrent()
            assertThat(run.counter.tallyRuns).isEqualTo(1)
            place.value = LatLong(45.5, 0.0)
            runCurrent()
            assertThat(run.counter.tallyRuns).isEqualTo(2)
        }

    @Test
    fun `the two sides of the date line are one place`() =
        runTest {
            val place = MutableStateFlow(LatLong(0.0, 179.9))
            val run = start(place = place)
            place.value = LatLong(0.0, -179.9)
            runCurrent()
            assertThat(run.counter.tallyRuns).isEqualTo(1)
        }

    @Test
    fun `a limit change reuses the tally and the loaded catalogue`() =
        runTest {
            var loads = 0
            val limit = MutableStateFlow<Double?>(null)
            val run =
                start(
                    catalogue = {
                        loads++
                        stars
                    },
                    limit = limit,
                )
            limit.value = 2.0
            runCurrent()
            limit.value = 1.0
            runCurrent()
            assertThat(run.counts).containsExactly(4, 2, 1).inOrder()
            assertThat(run.counter.tallyRuns).isEqualTo(1)
            assertThat(loads).isEqualTo(1)
        }

    @Test
    fun `an empty catalogue counts zero`() =
        runTest { assertThat(count(null, catalogue = emptyList())).isEqualTo(0) }

    @Test
    fun `a catalogue that fails to load emits nothing and is logged`() =
        runTest {
            val logged = mutableListOf<String?>()
            val run =
                start(
                    catalogue = { error("no catalogue") },
                    logError = { _, cause -> logged += cause.message },
                )
            assertThat(run.counts).isEmpty()
            assertThat(logged).containsExactly("no catalogue")
        }

    @Test
    fun `display rounds to tens and says few under ten`() {
        assertThat(VisibleStarCounter.displayCount(9)).isEqualTo(0)
        assertThat(VisibleStarCounter.displayCount(10)).isEqualTo(10)
        assertThat(VisibleStarCounter.displayCount(243)).isEqualTo(240)
        assertThat(VisibleStarCounter.displayCount(2995)).isEqualTo(3000)
    }
}
