/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.TonightPick
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TonightPickWarmUpTest {
    private val asked = mutableListOf<LatLong>()
    private val urgency = mutableListOf<Boolean>()

    private fun TestScope.start(
        locations: MutableStateFlow<LatLong?>,
        now: Instant = NOON,
        pick: suspend (NightWindow, PickInputs) -> TonightPick? = { _, inputs ->
            asked += inputs.location
            null
        },
    ): TonightPickWarmUp {
        val warmUp =
            TonightPickWarmUp(
                pick = pick,
                locations = locations,
                inputs = { PickInputs(it, emptyList(), null, emptyList()) },
                now = { now },
                context = StandardTestDispatcher(testScheduler),
                setUrgent = { urgency += it },
            )
        backgroundScope.launch { warmUp.run() }
        return warmUp
    }

    @Test
    fun `it waits out the start delay and then works out the pick once`() =
        runTest {
            start(MutableStateFlow(LONDON))

            advanceTimeBy(5.seconds)
            runCurrent()
            assertThat(asked).isEmpty()

            advanceTimeBy(2.seconds)
            assertThat(asked).isEqualTo(listOf(LONDON))
        }

    @Test
    fun `a new location works it out again and the same one does not`() =
        runTest {
            val locations = MutableStateFlow<LatLong?>(LONDON)
            start(locations)
            advanceTimeBy(7.seconds)

            locations.value = PARIS
            advanceTimeBy(2.seconds)
            locations.value = PARIS
            advanceTimeBy(2.seconds)

            assertThat(asked).isEqualTo(listOf(LONDON, PARIS))
        }

    @Test
    fun `a quick run of changes is worked out once for the last`() =
        runTest {
            val locations = MutableStateFlow<LatLong?>(LONDON)
            start(locations)
            advanceTimeBy(7.seconds)

            locations.value = PARIS
            advanceTimeBy(0.2.seconds)
            locations.value = BERLIN
            advanceTimeBy(0.2.seconds)
            locations.value = ROME
            advanceTimeBy(2.seconds)

            assertThat(asked).isEqualTo(listOf(LONDON, ROME))
        }

    @Test
    fun `without a location it does nothing until one is set`() =
        runTest {
            val locations = MutableStateFlow<LatLong?>(null)
            start(locations)
            advanceTimeBy(7.seconds)
            assertThat(asked).isEmpty()

            locations.value = LONDON
            advanceTimeBy(2.seconds)
            assertThat(asked).isEqualTo(listOf(LONDON))
        }

    @Test
    fun `a midnight sun is skipped`() =
        runTest {
            start(MutableStateFlow(LatLong(70.0, 25.0)), Instant.parse("2024-06-21T12:00:00Z"))
            advanceTimeBy(7.seconds)

            assertThat(asked).isEmpty()
        }

    @Test
    fun `a sheet's hurry holds until the replay finishes`() =
        runTest {
            val replay = CompletableDeferred<Unit>()
            val warmUp =
                start(MutableStateFlow(LONDON), pick = {
                        _,
                        _,
                    ->
                    replay.await().let { null }
                })
            advanceTimeBy(7.seconds)
            warmUp.hurry()
            runCurrent()
            assertThat(urgency).isEqualTo(listOf(true))

            replay.complete(Unit)
            runCurrent()
            assertThat(urgency).isEqualTo(listOf(true, false))
        }

    private companion object {
        val NOON = Instant.parse("2024-08-12T12:00:00Z")
        val LONDON = LatLong(51.51, -0.13)
        val PARIS = LatLong(48.86, 2.35)
        val BERLIN = LatLong(52.52, 13.40)
        val ROME = LatLong(41.90, 12.50)
    }
}
