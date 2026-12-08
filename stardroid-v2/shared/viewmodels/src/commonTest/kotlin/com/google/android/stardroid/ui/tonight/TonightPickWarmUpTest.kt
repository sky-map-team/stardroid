/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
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

    private fun TestScope.warmUp(locations: MutableStateFlow<LatLong?>) =
        TonightPickWarmUp(
            pick = { _, inputs ->
                asked += inputs.location
                null
            },
            locations = locations,
            inputs = { PickInputs(it, emptyList(), null, emptyList()) },
            now = { NOON },
            context = StandardTestDispatcher(testScheduler),
            startDelay = 5.seconds,
        )

    @Test
    fun `it waits out the start delay and then works out the pick once`() =
        runTest {
            val locations = MutableStateFlow<LatLong?>(LONDON)
            backgroundScope.launch { warmUp(locations).run() }

            advanceTimeBy(4.seconds)
            runCurrent()
            assertThat(asked).isEmpty()

            advanceTimeBy(2.seconds)
            runCurrent()
            assertThat(asked).isEqualTo(listOf(LONDON))
        }

    @Test
    fun `a new location works it out again and the same one does not`() =
        runTest {
            val locations = MutableStateFlow<LatLong?>(LONDON)
            backgroundScope.launch { warmUp(locations).run() }
            advanceTimeBy(6.seconds)
            runCurrent()

            locations.value = PARIS
            runCurrent()
            locations.value = PARIS
            runCurrent()

            assertThat(asked).isEqualTo(listOf(LONDON, PARIS))
        }

    @Test
    fun `without a location it does nothing until one is set`() =
        runTest {
            val locations = MutableStateFlow<LatLong?>(null)
            backgroundScope.launch { warmUp(locations).run() }
            advanceTimeBy(6.seconds)
            runCurrent()
            assertThat(asked).isEmpty()

            locations.value = LONDON
            runCurrent()
            assertThat(asked).isEqualTo(listOf(LONDON))
        }

    @Test
    fun `a midnight sun is skipped`() =
        runTest {
            val locations = MutableStateFlow<LatLong?>(LatLong(70.0, 25.0))
            backgroundScope.launch {
                TonightPickWarmUp(
                    pick = { _, inputs ->
                        asked += inputs.location
                        null
                    },
                    locations = locations,
                    inputs = { PickInputs(it, emptyList(), null, emptyList()) },
                    now = { Instant.parse("2024-06-21T12:00:00Z") },
                    context = StandardTestDispatcher(testScheduler),
                    startDelay = 5.seconds,
                ).run()
            }
            advanceTimeBy(6.seconds)
            runCurrent()

            assertThat(asked).isEmpty()
        }

    @Test
    fun `a waiting sheet raises its priority and the next run lowers it`() =
        runTest {
            val urgency = mutableListOf<Boolean>()
            val locations = MutableStateFlow<LatLong?>(LONDON)
            val warmUp =
                TonightPickWarmUp(
                    pick = { _, _ -> null },
                    locations = locations,
                    inputs = { PickInputs(it, emptyList(), null, emptyList()) },
                    now = { NOON },
                    context = StandardTestDispatcher(testScheduler),
                    startDelay = 5.seconds,
                    setUrgent = { urgency += it },
                )
            backgroundScope.launch { warmUp.run() }
            advanceTimeBy(6.seconds)
            runCurrent()
            warmUp.hurry()
            locations.value = PARIS
            runCurrent()

            assertThat(urgency).isEqualTo(listOf(false, true, false))
        }

    private companion object {
        val NOON = Instant.parse("2024-08-12T12:00:00Z")
        val LONDON = LatLong(51.51, -0.13)
        val PARIS = LatLong(48.86, 2.35)
    }
}
