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
import com.google.android.stardroid.astronomy.RiseSetIndicator
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.nextRiseSetTime
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.events.SkyBrightness
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class ScrubberOverlayTest {
    private class CountingEphemeris : Ephemeris by KeplerianEphemeris {
        var calls = 0
        var onCall: () -> Unit = {}

        override fun topocentricPosition(
            body: SolarSystemBody,
            time: Instant,
            observer: LatLong,
        ) = KeplerianEphemeris.topocentricPosition(body, time, observer).also {
            calls++
            onCall()
        }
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

        fun runNext() {
            queue.removeFirst().run()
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
        stepDays: Int = 1,
        failResolve: Boolean = false,
        failObjectRef: Boolean = false,
        onResolve: () -> Unit = {},
        logError: (String, Throwable) -> Unit = { _, _ -> },
    ) {
        val window = MutableStateFlow(SHORT)
        val location = MutableStateFlow<LatLong?>(PLACE)
        val zone = MutableStateFlow(TimeZone.UTC)
        val showers = MutableStateFlow<List<MeteorShower>>(emptyList())
        val selected = MutableStateFlow<CelestialObjectId?>(null)
        val resolvedFrom = mutableListOf<Instant>()
        val contexts = mutableListOf<ResolveContext>()

        val overlay =
            ScrubberOverlay(
                scope.backgroundScope,
                window,
                location,
                zone,
                showers,
                selected,
                compute,
                presets,
                resolve = { preset, from, context ->
                    resolvedFrom += from
                    contexts += context
                    onResolve()
                    check(!failResolve) { "search failed" }
                    // Like a solver, the first event on a fixed grid at or after [from]: searching
                    // from the hit itself would find it again.
                    val step = stepDays.days
                    val gaps = ((from - T0) / step).let { ceil(it).toLong() }
                    TimeTravelDestination(T0 + step * gaps.toInt(), preset.searchTarget)
                },
                objectRef = { id ->
                    check(!failObjectRef) { "lookup failed" }
                    ScrubberObjectRef(null, if (id == POLAR) RaDec(0.0, 89.0) else null)
                },
                ephemeris = ephemeris,
                logError = logError,
            )

        init {
            scope.backgroundScope.launch { overlay.state.collect {} }
        }
    }

    @Test
    fun `a band object has no position to chart - others keep theirs`() {
        val position = RaDec(266.4, -28.9)
        val info =
            ObjectInfo(
                id = CelestialObjectId("dso/milky_way"),
                name = "Milky Way",
                type = TypeCode("galaxy.spiral"),
                position = position,
                parent = null,
                magnitude = null,
                description = null,
                funFact = null,
                distance = null,
                size = null,
                mass = null,
                spectralClass = null,
                imageRef = null,
                imageCredit = null,
                searchSubtext = null,
            )
        val band = info.copy(extent = Extent.Band(RaDec(192.859, 27.128), 10.0))

        assertThat(info.toScrubberObjectRef()).isEqualTo(ScrubberObjectRef(null, position))
        assertThat(band.toScrubberObjectRef()).isEqualTo(ScrubberObjectRef(null, null))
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
            repeat(4) {
                runCurrent()
                compute.runQueued()
            }
            runCurrent()
            f.resolvedFrom.clear()

            val first = TimeSpan(T0 + 10.days, T0 + 11.days)
            val second = TimeSpan(T0 + 20.days, T0 + 21.days)
            f.window.value = first
            runCurrent()
            f.window.value = second
            runCurrent()
            repeat(6) {
                compute.runQueued()
                runCurrent()
            }

            assertThat(f.overlay.state.value.window).isEqualTo(second)
            assertThat(f.resolvedFrom.none { it == first.start - ARRIVAL_SLACK }).isTrue()
            assertThat(f.resolvedFrom.first()).isEqualTo(second.start - ARRIVAL_SLACK)
        }

    @Test
    fun `a window left mid-compute is still cached`() =
        runTest {
            val compute = ManualDispatcher()
            val f = Fixture(this, compute = compute)
            runCurrent()
            compute.runQueued()
            runCurrent()

            val first = TimeSpan(T0 + 10.days, T0 + 10.days + 12.hours)
            val second = TimeSpan(T0 + 20.days, T0 + 20.days + 12.hours)
            var left = false
            f.ephemeris.onCall = {
                if (!left) {
                    left = true
                    f.window.value = second
                    testScheduler.runCurrent()
                }
            }
            f.window.value = first
            runCurrent()
            repeat(4) {
                compute.runQueued()
                runCurrent()
            }
            assertThat(left).isTrue()
            assertThat(f.overlay.state.value.window).isEqualTo(second)

            val calls = f.ephemeris.calls
            f.window.value = first
            runCurrent()
            compute.runQueued()
            runCurrent()
            assertThat(f.overlay.state.value.window).isEqualTo(first)
            assertThat(f.ephemeris.calls).isEqualTo(calls)
        }

    @Test
    fun `the cache keeps the eight most recently used windows`() =
        runTest {
            val f = Fixture(this)
            val windows = (0 until 9).map { TimeSpan(T0 + it.days, T0 + it.days + 6.hours) }

            fun visit(w: TimeSpan): Int {
                val before = f.ephemeris.calls
                f.window.value = w
                runCurrent()
                return f.ephemeris.calls - before
            }
            windows.take(8).forEach { visit(it) }
            assertThat(visit(windows[0])).isEqualTo(0)
            assertThat(visit(windows[8])).isGreaterThan(0)

            assertThat(visit(windows[0])).isEqualTo(0)
            assertThat(visit(windows[1])).isGreaterThan(0)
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
            assertSame(bands, state.bands)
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

            assertThat(f.resolvedFrom.first()).isEqualTo(T0 - ARRIVAL_SLACK)
            val ticks = f.overlay.state.value.ticks
            assertThat(ticks.map { it.type }.toSet())
                .containsExactly(
                    TimeTravelEventType.NEXT_FULL_MOON,
                    TimeTravelEventType.NEXT_SUNSET,
                    TimeTravelEventType.FIXED,
                )
            assertThat(ticks.filter { it.type == TimeTravelEventType.FIXED }.map { it.at })
                .containsExactly(INSIDE)
            val moons = ticks.filter { it.type == TimeTravelEventType.NEXT_FULL_MOON }
            assertThat(moons.map { it.at })
                .containsExactly(T0, T0 + 1.days, T0 + 2.days, T0 + 3.days)
            assertThat(moons.first().searchTarget).isEqualTo(MOON)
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
    fun `lunar phase ticks run to the end of a plus or minus one year window`() =
        runTest {
            val f =
                Fixture(
                    this,
                    presets = listOf(TimeTravelPreset(TimeTravelEventType.NEXT_FULL_MOON)),
                    stepDays = 29,
                )
            val year = TimeSpan(T0 - 365.days, T0 + 365.days)
            f.window.value = year
            runCurrent()

            val ticks = f.overlay.state.value.ticks
            assertThat(ticks.any { it.at > year.start + 547.days }).isTrue()
            assertThat(ticks.all { it.at <= year.end }).isTrue()
            assertThat(year.end - ticks.last().at < 30.days).isTrue()
        }

    @Test
    fun `the object strip is reused when the object comes back`() =
        runTest {
            val f = Fixture(this)
            f.selected.value = MOON
            runCurrent()
            f.selected.value = null
            runCurrent()
            val calls = f.ephemeris.calls

            f.selected.value = MOON
            runCurrent()

            assertThat(f.ephemeris.calls).isEqualTo(calls)
            assertThat(f.overlay.state.value.objectUp).isNotEmpty()
        }

    @Test
    fun `the bands and the ticks arrive as separate stages`() =
        runTest {
            val compute = ManualDispatcher()
            val f =
                Fixture(
                    this,
                    presets = listOf(TimeTravelPreset(TimeTravelEventType.FIXED, T0, MOON)),
                    compute = compute,
                )
            runCurrent()
            compute.runNext()
            runCurrent()

            val first = f.overlay.state.value
            assertThat(first.bands.isNotEmpty() != first.ticks.isNotEmpty()).isTrue()

            compute.runQueued()
            runCurrent()

            val both = f.overlay.state.value
            assertThat(both.bands).isNotEmpty()
            assertThat(both.ticks).isNotEmpty()
        }

    @Test
    fun `ticks are searched against the overlay's own location and showers`() =
        runTest {
            val f =
                Fixture(
                    this,
                    presets = listOf(TimeTravelPreset(TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK)),
                )
            runCurrent()
            val calls = f.ephemeris.calls
            assertThat(f.contexts).isNotEmpty()
            assertThat(f.contexts.all { it.observer == PLACE && it.showers.isEmpty() }).isTrue()

            val showers = listOf(PERSEIDS)
            f.showers.value = showers
            runCurrent()
            assertThat(f.contexts.last().showers).isEqualTo(showers)
            assertThat(f.ephemeris.calls).isEqualTo(calls)

            val elsewhere = LatLong(-33.9, 151.2)
            f.location.value = elsewhere
            runCurrent()
            assertThat(f.contexts.last().observer).isEqualTo(elsewhere)
            assertThat(f.contexts.last().showers).isEqualTo(showers)
        }

    @Test
    fun `changing the object mid-search does not restart the tick search`() =
        runTest {
            lateinit var f: Fixture
            var switched = false
            f =
                Fixture(
                    this,
                    presets = listOf(TimeTravelPreset(TimeTravelEventType.NEXT_FULL_MOON)),
                    onResolve = {
                        if (!switched) {
                            switched = true
                            f.selected.value = MOON
                        }
                    },
                )
            f.window.value = TimeSpan(T0, T0 + 3.days)
            runCurrent()

            val searches = f.resolvedFrom.count { it == T0 - ARRIVAL_SLACK }
            assertThat(searches).isEqualTo(1)
            val state = f.overlay.state.value
            assertThat(state.ticks).isNotEmpty()
            assertThat(state.objectUp).isNotEmpty()
        }

    @Test
    fun `switching between two objects recomputes only the strip`() =
        runTest {
            val f = Fixture(this)
            f.selected.value = MOON
            runCurrent()
            val bands = f.overlay.state.value.bands
            val moonUp = f.overlay.state.value.objectUp

            f.selected.value = POLAR
            runCurrent()
            val polar = f.overlay.state.value
            assertSame(bands, polar.bands)
            // Circumpolar from London: up for the whole window.
            assertThat(polar.objectUp).isEqualTo(listOf(SHORT))

            f.selected.value = MOON
            runCurrent()
            assertThat(f.overlay.state.value.objectUp).isEqualTo(moonUp)
        }

    @Test
    fun `the moon strip edges sit on its rise and set`() =
        runTest {
            val f = Fixture(this)
            val day = TimeSpan(T0 - 12.hours, T0 + 12.hours)
            f.window.value = day
            f.selected.value = MOON
            runCurrent()

            val spans = f.overlay.state.value.objectUp
            val rise =
                nextRiseSetTime(SolarSystemBody.MOON, day.start, PLACE, RiseSetIndicator.RISE)
            val set = nextRiseSetTime(SolarSystemBody.MOON, day.start, PLACE, RiseSetIndicator.SET)
            var checked = 0
            if (rise != null && rise in day) {
                assertThat(spans.any { (it.start - rise).absoluteValue < 2.minutes }).isTrue()
                checked++
            }
            if (set != null && set in day) {
                assertThat(spans.any { (it.end - set).absoluteValue < 2.minutes }).isTrue()
                checked++
            }
            assertThat(checked).isAtLeast(1)
        }

    @Test
    fun `daily dark hours match the night for a circumpolar object`() =
        runTest {
            val f = Fixture(this)
            f.window.value = LONG
            f.selected.value = POLAR
            runCurrent()

            val state = f.overlay.state.value
            state.dailyDarkHoursUp.zip(state.dailyBands).forEach { (hours, day) ->
                val dark =
                    (
                        day.fractions.getValue(SkyBrightness.ASTRONOMICAL) +
                            day.fractions.getValue(SkyBrightness.NIGHT)
                    ) * 24
                assertThat(abs(hours.hours - dark) < 0.01).isTrue()
            }
            assertThat(state.dailyDarkHoursUp.any { it.hours > 0.0 }).isTrue()
        }

    @Test
    fun `a failed search keeps the bands`() =
        runTest {
            val f =
                Fixture(
                    this,
                    presets = listOf(TimeTravelPreset(TimeTravelEventType.NEXT_FULL_MOON)),
                    failResolve = true,
                )
            runCurrent()

            assertThat(f.overlay.state.value.bands).isNotEmpty()
            assertThat(f.overlay.state.value.ticks).isEmpty()
        }

    @Test
    fun `a failing object lookup keeps the bands and ticks`() =
        runTest {
            val errors = mutableListOf<Throwable>()
            val f =
                Fixture(
                    this,
                    presets = listOf(TimeTravelPreset(TimeTravelEventType.FIXED, T0, MOON)),
                    failObjectRef = true,
                    logError = { _, e -> errors += e },
                )
            f.selected.value = MOON
            runCurrent()

            val state = f.overlay.state.value
            assertThat(state.bands).isNotEmpty()
            assertThat(state.ticks).isNotEmpty()
            assertThat(state.objectUp).isEmpty()
            assertThat(errors).isNotEmpty()

            val other = TimeSpan(T0 - 2.hours, T0 + 2.hours)
            f.window.value = other
            runCurrent()
            assertThat(f.overlay.state.value.window).isEqualTo(other)
        }

    @Test
    fun `exactly three days is fine and a minute more is daily`() =
        runTest {
            val f = Fixture(this)
            f.window.value = TimeSpan(T0, T0 + 3.days)
            runCurrent()
            assertThat(f.overlay.state.value.bands).isNotEmpty()
            assertThat(f.overlay.state.value.dailyBands).isEmpty()

            f.window.value = TimeSpan(T0, T0 + 3.days + 1.minutes)
            runCurrent()
            assertThat(f.overlay.state.value.bands).isEmpty()
            assertThat(f.overlay.state.value.dailyBands).isNotEmpty()
        }

    @Test
    fun `no location gives an empty overlay`() =
        runTest {
            val f = Fixture(this)
            runCurrent()
            assertThat(f.overlay.state.value.bands).isNotEmpty()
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
        val POLAR = CelestialObjectId("star/polar")
        val PERSEIDS =
            MeteorShower(
                id = CelestialObjectId("shower/perseids"),
                name = "Perseids",
                radiant = RaDec(48.0, 58.0),
                activeFrom = MonthDay(7, 17),
                peak = MonthDay(8, 12),
                activeTo = MonthDay(8, 24),
                peakZhr = 100,
            )
    }
}
