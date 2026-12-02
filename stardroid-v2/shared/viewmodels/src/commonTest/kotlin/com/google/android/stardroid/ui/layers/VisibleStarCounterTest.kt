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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class VisibleStarCounterTest {
    // On a bucket boundary, so the count is taken at exactly this instant.
    private val time = Instant.fromEpochMilliseconds(1_800_000_000_000L / 300_000 * 300_000)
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

    private fun counter(
        place: LatLong = northern,
        at: Instant = time,
    ) = VisibleStarCounter({ stars }, flowOf(place), flowOf(at))

    private suspend fun count(
        limit: Double?,
        place: LatLong = northern,
        at: Instant = time,
    ) = counter(place, at).counts(flowOf(limit)).first()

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
    fun `minutes within a bucket do not recount`() =
        runTest {
            // Half a degree short of rising at `time`, so up four minutes later without bucketing.
            val rising = star(2.5, lst + 90.5, 0.0)
            val withRising = stars + rising
            val atBucketStart =
                VisibleStarCounter({ withRising }, flowOf(northern), flowOf(time))
                    .counts(flowOf(null)).first()
            val fourMinutesOn =
                VisibleStarCounter({ withRising }, flowOf(northern), flowOf(time + 4.minutes))
                    .counts(flowOf(null)).first()
            assertThat(atBucketStart).isEqualTo(4)
            assertThat(fourMinutesOn).isEqualTo(4)
            // The next bucket does see it.
            val nextBucket =
                VisibleStarCounter({ withRising }, flowOf(northern), flowOf(time + 5.minutes))
                    .counts(flowOf(null)).first()
            assertThat(nextBucket).isEqualTo(5)
        }

    @Test
    fun `a limit change reuses the tally and the loaded catalogue`() =
        runTest {
            var loads = 0
            val limit = MutableStateFlow<Double?>(null)
            val counter =
                VisibleStarCounter(
                    { loads++.let { stars } },
                    flowOf(northern),
                    flowOf(time),
                )
            val results = Channel<Int>(Channel.UNLIMITED)
            backgroundScope.launch { counter.counts(limit).collect { results.send(it) } }
            assertThat(results.receive()).isEqualTo(4)
            limit.value = 2.0
            assertThat(results.receive()).isEqualTo(2)
            limit.value = 1.0
            assertThat(results.receive()).isEqualTo(1)
            assertThat(counter.tallyRuns).isEqualTo(1)
            assertThat(loads).isEqualTo(1)
        }

    @Test
    fun `display rounds to tens and says few under ten`() {
        assertThat(VisibleStarCounter.displayCount(9)).isEqualTo(0)
        assertThat(VisibleStarCounter.displayCount(10)).isEqualTo(10)
        assertThat(VisibleStarCounter.displayCount(243)).isEqualTo(240)
        assertThat(VisibleStarCounter.displayCount(2995)).isEqualTo(3000)
    }
}
