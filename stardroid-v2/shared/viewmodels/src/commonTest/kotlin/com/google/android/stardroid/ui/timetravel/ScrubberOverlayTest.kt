/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.time.TimeTravelEventType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

@OptIn(ExperimentalCoroutinesApi::class)
class ScrubberOverlayTest {
    private class CountingEphemeris : Ephemeris by KeplerianEphemeris {
        var calls = 0

        override fun topocentricPosition(
            body: SolarSystemBody,
            time: Instant,
            observer: LatLong,
        ) = KeplerianEphemeris.topocentricPosition(body, time, observer).also { calls++ }
    }

    /** Holds work until [runQueued], so a test can change the window while it is pending. */
    private class ManualDispatcher : CoroutineDispatcher() {
        private val queue = ArrayDeque<Runnable>()

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            queue.addLast(block)
        }

        fun runQueued() {
            while (queue.isNotEmpty()) queue.removeFirst().run()
        }
    }

    private class Fixture(
        scope: TestScope,
        val ephemeris: CountingEphemeris = CountingEphemeris(),
        presets: List<TimeTravelPreset> = emptyList(),
        compute: CoroutineDispatcher = StandardTestDispatcher(scope.testScheduler),
    ) {
        val window = MutableStateFlow(SHORT)
        val location = MutableStateFlow<LatLong?>(PLACE)
        val selected = MutableStateFlow<CelestialObjectId?>(null)
        val resolvedFrom = mutableListOf<Instant>()

        val overlay =
            ScrubberOverlay(
                scope.backgroundScope,
                window,
                location,
                selected,
                compute,
                presets,
                resolve = { preset, from ->
                    resolvedFrom += from
                    // One per day, so iteration walks forward and stops at the window's end.
                    TimeTravelDestination(from + 1.days, preset.searchTarget)
                },
                objectRef = { ScrubberObjectRef(null, null) },
                zone = { TimeZone.UTC },
                ephemeris = ephemeris,
            )

        init {
            scope.backgroundScope.launch { overlay.state.collect {} }
        }
    }

    @Test
    fun `a window is computed once and reused`() =
        runTest {
            val f = Fixture(this)
            runCurrent()
            val callsForShort = f.ephemeris.calls
            assertThat(callsForShort).isGreaterThan(0)

            f.window.value = LONG
            runCurrent()
            val callsForBoth = f.ephemeris.calls

            f.window.value = SHORT
            runCurrent()
            assertThat(f.ephemeris.calls).isEqualTo(callsForBoth)
            assertThat(f.overlay.state.value.window).isEqualTo(SHORT)
        }

    @Test
    fun `a new window cancels the old computation`() =
        runTest {
            val compute = ManualDispatcher()
            val f =
                Fixture(
                    this,
                    presets = listOf(TimeTravelPreset(TimeTravelEventType.NEXT_FULL_MOON)),
                    compute = compute,
                )
            runCurrent()
            compute.runQueued()
            runCurrent()
            f.resolvedFrom.clear()

            val first = TimeSpan(T0 + 10.days, T0 + 11.days)
            val second = TimeSpan(T0 + 20.days, T0 + 21.days)
            f.window.value = first
            runCurrent()
            f.window.value = second
            runCurrent()
            repeat(3) {
                compute.runQueued()
                runCurrent()
            }

            assertThat(f.overlay.state.value.window).isEqualTo(second)
            assertThat(f.resolvedFrom.none { it == first.start }).isTrue()
            assertThat(f.resolvedFrom.first()).isEqualTo(second.start)
        }

    @Test
    fun `changing the object does not recompute the bands`() =
        runTest {
            val presets = listOf(TimeTravelPreset(TimeTravelEventType.NEXT_FULL_MOON))
            val f = Fixture(this, presets = presets)
            runCurrent()
            val bands = f.overlay.state.value.bands
            val resolves = f.resolvedFrom.size
            assertThat(bands).isNotEmpty()

            f.selected.value = MOON
            runCurrent()

            val state = f.overlay.state.value
            assertThat(state.bands).isEqualTo(bands)
            assertThat(f.resolvedFrom.size).isEqualTo(resolves)
            assertThat(state.objectUp).isNotEmpty()
        }

    @Test
    fun `short windows use the fine path`() =
        runTest {
            val f = Fixture(this)
            f.selected.value = MOON
            runCurrent()

            val state = f.overlay.state.value
            assertThat(state.bands).isNotEmpty()
            assertThat(state.dailyBands).isEmpty()
            assertThat(state.dailyDarkHoursUp).isEmpty()
        }

    @Test
    fun `long windows use the daily path with hours up in the dark`() =
        runTest {
            val f = Fixture(this)
            f.window.value = LONG
            f.selected.value = MOON
            runCurrent()

            val state = f.overlay.state.value
            assertThat(state.bands).isEmpty()
            assertThat(state.objectUp).isEmpty()
            assertThat(state.dailyBands.size).isAtLeast(30)
            assertThat(state.dailyDarkHoursUp.size).isEqualTo(state.dailyBands.size)
        }

    @Test
    fun `ticks resolve from the window start and keep type and time and target`() =
        runTest {
            val sun = CelestialObjectId("planet/sun")
            val f =
                Fixture(
                    this,
                    presets =
                        listOf(
                            TimeTravelPreset(TimeTravelEventType.NEXT_FULL_MOON, null, MOON),
                            TimeTravelPreset(TimeTravelEventType.NEXT_SUNSET, null, sun),
                            TimeTravelPreset(TimeTravelEventType.FIXED, INSIDE, MOON),
                            TimeTravelPreset(TimeTravelEventType.FIXED, T0 - 400.days, MOON),
                            TimeTravelPreset(TimeTravelEventType.NOW),
                        ),
                )
            f.window.value = TimeSpan(T0, T0 + 3.days)
            runCurrent()

            assertThat(f.resolvedFrom.first()).isEqualTo(T0)
            val ticks = f.overlay.state.value.ticks
            assertThat(ticks.map { it.type }.toSet())
                .containsExactly(
                    TimeTravelEventType.NEXT_FULL_MOON,
                    TimeTravelEventType.NEXT_SUNSET,
                    TimeTravelEventType.FIXED,
                )
            assertThat(ticks.filter { it.type == TimeTravelEventType.FIXED }.map { it.at })
                .containsExactly(INSIDE)
            val moon = ticks.first { it.type == TimeTravelEventType.NEXT_FULL_MOON }
            assertThat(moon.at).isEqualTo(T0 + 1.days)
            assertThat(moon.searchTarget).isEqualTo(MOON)
        }

    @Test
    fun `sun ticks are left off long windows`() =
        runTest {
            val f =
                Fixture(this, presets = listOf(TimeTravelPreset(TimeTravelEventType.NEXT_SUNSET)))
            f.window.value = LONG
            runCurrent()

            assertThat(f.overlay.state.value.ticks).isEmpty()
        }

    @Test
    fun `no location gives an empty overlay`() =
        runTest {
            val f = Fixture(this)
            runCurrent()
            f.location.value = null
            runCurrent()

            assertThat(f.overlay.state.value).isEqualTo(ScrubberOverlayState.EMPTY)
        }

    private companion object {
        val T0 = Instant.parse("2026-12-14T00:00:00Z")
        val SHORT = TimeSpan(T0 - 6.hours, T0 + 6.hours)
        val LONG = TimeSpan(T0 - 30.days, T0 + 30.days)
        val INSIDE = T0 + 1.days + 5.hours
        val PLACE = LatLong(51.5, -0.1)
        val MOON = CelestialObjectId("planet/moon")
    }
}
