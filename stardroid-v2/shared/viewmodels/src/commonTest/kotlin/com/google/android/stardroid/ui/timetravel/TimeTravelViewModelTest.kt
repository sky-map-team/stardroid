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
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.RiseSetIndicator
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.nextLunarPhaseEvent
import com.google.android.stardroid.astronomy.nextRiseSetTime
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.time.TimeController
import com.google.android.stardroid.time.TimeTravelClock
import com.google.android.stardroid.time.TimeTravelEventType
import com.google.android.stardroid.time.TimeTravelState
import com.google.android.stardroid.time.TransitioningClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class TimeTravelViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val testScope = TestScope(dispatcher)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(
        location: LatLong = LatLong(0.0, 0.0),
        epochMillis: Long = EPOCH_MILLIS,
        zone: TimeZone = TimeZone.UTC,
    ): TimeTravelViewModel =
        TimeTravelViewModel(
            TimeController(
                wallTimeMillis = { epochMillis + testScheduler.currentTime },
                scope = backgroundScope,
            ),
            KeplerianEphemeris,
            meteorShowers = flowOf(listOf(PERSEIDS)),
            location = { location },
            zone = { zone },
        )

    private class CountingEphemeris : Ephemeris by KeplerianEphemeris {
        var calls = 0

        override fun topocentricPosition(
            body: SolarSystemBody,
            time: Instant,
            observer: LatLong,
        ) = KeplerianEphemeris.topocentricPosition(body, time, observer).also { calls++ }
    }

    private fun TestScope.overlayViewModel(
        locations: Flow<LatLong>,
        ephemeris: Ephemeris = KeplerianEphemeris,
    ) = TimeTravelViewModel(
        TimeController(
            wallTimeMillis = { EPOCH_MILLIS + testScheduler.currentTime },
            scope = backgroundScope,
        ),
        ephemeris,
        meteorShowers = flowOf(emptyList()),
        location = { LONDON },
        zone = { TimeZone.UTC },
        scrubberOverlaySource =
            ScrubberOverlaySource(
                presets = emptyList(),
                objectRef = { ScrubberObjectRef(null, RaDec(90.0, 60.0)) },
                locations = locations,
                dispatcher = dispatcher,
            ),
    )

    @Test
    fun `the overlay is empty without a source`() =
        testScope.runTest {
            val vm = viewModel()
            backgroundScope.launch { vm.scrubberOverlay.collect {} }
            runCurrent()
            assertThat(vm.scrubberOverlay.value).isEqualTo(ScrubberOverlayState.EMPTY)
        }

    @Test
    fun `the overlay holds the shown window's bands and a strip only for a chosen object`() =
        testScope.runTest {
            val vm = overlayViewModel(MutableStateFlow(LONDON))
            backgroundScope.launch { vm.scrubberOverlay.collect {} }
            runCurrent()
            val bands = vm.scrubberOverlay.value
            assertThat(bands.window).isEqualTo(vm.window.value)
            assertThat(bands.bands).isNotEmpty()
            assertThat(bands.objectUp).isEmpty()

            vm.setScrubberObject(SUN_ID)
            runCurrent()
            assertThat(vm.scrubberOverlay.value.objectUp).isNotEmpty()
            assertThat(vm.scrubberOverlay.value.objectId).isEqualTo(SUN_ID)

            vm.setScrubberObject(null)
            runCurrent()
            assertThat(vm.scrubberOverlay.value.objectUp).isEmpty()
        }

    @Test
    fun `a jittering fix does not recompute the overlay but a move does`() =
        testScope.runTest {
            val ephemeris = CountingEphemeris()
            val fix = MutableStateFlow(LONDON)
            val vm = overlayViewModel(fix, ephemeris)
            backgroundScope.launch { vm.scrubberOverlay.collect {} }
            runCurrent()
            val settled = ephemeris.calls

            fix.value = LatLong(LONDON.latitudeDeg + 0.004, LONDON.longitudeDeg - 0.003)
            advanceTimeBy(5_000)
            runCurrent()
            assertThat(ephemeris.calls).isEqualTo(settled)

            fix.value = TOKYO
            advanceTimeBy(5_000)
            runCurrent()
            assertThat(ephemeris.calls).isGreaterThan(settled)
        }

    @Test
    fun `walks normal - transitioning - travelling - and home again`() =
        testScope.runTest {
            val vm = viewModel()
            assertThat(vm.state.value).isEqualTo(TimeTravelState.REAL_TIME)

            vm.goTo(TARGET)
            assertThat(vm.state.value).isEqualTo(TimeTravelState.TRANSITIONING)

            // The readout StateFlow's collector is also the pacer that promotes arrival.
            val readout = launchReadout(vm)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()
            assertThat(vm.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            assertThat(vm.currentTime.value).isEqualTo(TARGET)

            vm.returnToRealTime()
            assertThat(vm.state.value).isEqualTo(TimeTravelState.REAL_TIME)
            readout.cancel()
        }

    @Test
    fun `rate steps ride the v1 ladder and pause freezes`() =
        testScope.runTest {
            val vm = viewModel()
            vm.goTo(TARGET)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            vm.accelerate()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(1.0)
            vm.accelerate()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(60.0)
            vm.decelerate()
            vm.decelerate()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            vm.accelerate()
            vm.pauseTime()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
        }

    @Test
    fun `fixed events resolve to their timestamps`() =
        testScope.runTest {
            val vm = viewModel()
            val apollo = Instant.fromEpochMilliseconds(-14182953622L)
            assertThat(vm.resolve(TimeTravelEventType.FIXED, apollo)).isEqualTo(apollo)
        }

    @Test
    fun `relative events resolve forward from the given start instead of the clock`() =
        testScope.runTest {
            val location = LatLong(51.5, -0.1)
            val vm = viewModel(location)
            val from = Instant.fromEpochMilliseconds(EPOCH_MILLIS) + 40.days

            assertThat(vm.resolve(TimeTravelEventType.NEXT_SUNSET, null, from))
                .isEqualTo(
                    nextRiseSetTime(
                        SolarSystemBody.SUN,
                        from,
                        location,
                        RiseSetIndicator.SET,
                        KeplerianEphemeris,
                    ),
                )
            assertThat(vm.resolve(TimeTravelEventType.NEXT_FULL_MOON, null, from))
                .isEqualTo(nextLunarPhaseEvent(LunarPhase.FULL, from, KeplerianEphemeris))
            val fixed = Instant.fromEpochMilliseconds(-14182953622L)
            assertThat(vm.resolve(TimeTravelEventType.FIXED, fixed, from)).isEqualTo(fixed)
        }

    @Test
    fun `resolve searches against the context it is given`() =
        testScope.runTest {
            val vm = viewModel(LatLong(-33.9, 151.2))
            val elsewhere = LatLong(51.5, -0.1)
            val from = Instant.fromEpochMilliseconds(EPOCH_MILLIS)
            val context = ResolveContext(elsewhere, TimeZone.UTC, listOf(PERSEIDS))

            assertThat(vm.resolve(TimeTravelEventType.NEXT_SUNSET, null, from, context))
                .isEqualTo(
                    nextRiseSetTime(
                        SolarSystemBody.SUN,
                        from,
                        elsewhere,
                        RiseSetIndicator.SET,
                        KeplerianEphemeris,
                    ),
                )
            val destination =
                vm.resolveDestination(
                    TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK,
                    null,
                    null,
                    from,
                    context,
                )
            assertNotNull(destination)
            assertThat(destination.searchTarget).isEqualTo(PERSEIDS.id)
            val noShowers = context.copy(showers = emptyList())
            assertThat(
                vm.resolve(TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK, null, from, noShowers),
            )
                .isNull()
        }

    @Test
    fun `a solar eclipse under way at the start moves on to the next one`() =
        testScope.runTest {
            val vm = viewModel(LatLong(40.0, -100.0))
            val first = vm.resolve(TimeTravelEventType.NEXT_SOLAR_ECLIPSE, null)
            assertNotNull(first)
            val next = vm.resolve(TimeTravelEventType.NEXT_SOLAR_ECLIPSE, null, first)
            assertNotNull(next)
            assertTrue(next > first)
        }

    @Test
    fun `now resolves to the wall clock even mid-travel`() =
        testScope.runTest {
            val vm = viewModel()
            vm.goTo(TARGET)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            assertThat(vm.resolve(TimeTravelEventType.NOW, null))
                .isEqualTo(Instant.fromEpochMilliseconds(EPOCH_MILLIS + testScheduler.currentTime))
        }

    @Test
    fun `lunar events resolve through the shared solver`() =
        testScope.runTest {
            val vm = viewModel()
            val wallNow = Instant.fromEpochMilliseconds(EPOCH_MILLIS)
            val fullMoon = TimeTravelEventType.NEXT_FULL_MOON
            val newMoon = TimeTravelEventType.NEXT_NEW_MOON
            assertThat(vm.resolve(fullMoon, null))
                .isEqualTo(nextLunarPhaseEvent(LunarPhase.FULL, wallNow, KeplerianEphemeris))
            assertThat(vm.resolve(newMoon, null))
                .isEqualTo(nextLunarPhaseEvent(LunarPhase.NEW, wallNow, KeplerianEphemeris))
            assertThat(vm.resolve(fullMoon, null)).isGreaterThan(wallNow)
        }

    @Test
    fun `sunrise and sunset resolve through the rise-set solver at the observer's location`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            val wallNow = Instant.fromEpochMilliseconds(EPOCH_MILLIS)
            val sunrise = TimeTravelEventType.NEXT_SUNRISE
            val sunset = TimeTravelEventType.NEXT_SUNSET
            assertThat(vm.resolve(sunrise, null))
                .isEqualTo(
                    nextRiseSetTime(
                        SolarSystemBody.SUN,
                        wallNow,
                        LONDON,
                        RiseSetIndicator.RISE,
                        KeplerianEphemeris,
                    ),
                )
            assertThat(vm.resolve(sunset, null))
                .isEqualTo(
                    nextRiseSetTime(
                        SolarSystemBody.SUN,
                        wallNow,
                        LONDON,
                        RiseSetIndicator.SET,
                        KeplerianEphemeris,
                    ),
                )
            assertThat(vm.resolve(sunrise, null)).isGreaterThan(wallNow)
        }

    @Test
    fun `the next lunar eclipse resolves to its greatest eclipse`() =
        testScope.runTest {
            // The total lunar eclipse of 2026-03-03, greatest at about 11:34 UTC: night in
            // Sydney.
            val vm = viewModel(location = SYDNEY)
            assertResolvesNear(
                vm.resolve(TimeTravelEventType.NEXT_LUNAR_ECLIPSE, null),
                Instant.parse("2026-03-03T11:34:00Z"),
            )
        }

    @Test
    fun `a lunar eclipse with the Moon down is passed over`() =
        testScope.runTest {
            // The Moon has set in London throughout the 2026-03-03 eclipse.
            assertResolvesNear(
                viewModel(location = LONDON).resolve(TimeTravelEventType.NEXT_LUNAR_ECLIPSE, null),
                Instant.parse("2026-08-28T04:13:00Z"),
            )
        }

    @Test
    fun `picking a lunar eclipse again after travelling to it gives the following one`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            val type = TimeTravelEventType.NEXT_LUNAR_ECLIPSE
            val first = assertNotNull(vm.resolve(type, null))
            travelTo(vm, first)
            assertResolvesNear(vm.resolve(type, null), Instant.parse("2027-02-20T23:13:00Z"))
        }

    @Test
    fun `a lunar eclipse a few minutes off is still the next one`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            val type = TimeTravelEventType.NEXT_LUNAR_ECLIPSE
            val first = assertNotNull(vm.resolve(type, null))
            travelTo(vm, first - 2.minutes)
            assertResolvesNear(vm.resolve(type, null), first)
        }

    @Test
    fun `picking a solar eclipse again after travelling to it gives the following one`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            val type = TimeTravelEventType.NEXT_SOLAR_ECLIPSE
            val first = assertNotNull(vm.resolve(type, null))
            travelTo(vm, first)
            val second = assertNotNull(vm.resolve(type, null))
            assertThat(second.toLocalDateTime(TimeZone.UTC).date)
                .isEqualTo(LocalDate(2027, 8, 2))
        }

    @Test
    fun `picking a shower again after travelling to its peak gives next year's`() =
        testScope.runTest {
            val vm = viewModel()
            runCurrent()
            val type = TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK
            val first = assertNotNull(vm.resolve(type, null))
            travelTo(vm, first)
            assertThat(vm.resolve(type, null))
                .isEqualTo(Instant.parse("2027-08-11T22:00:00Z"))
        }

    @Test
    fun `later on peak night the next shower is next year's`() =
        testScope.runTest {
            val vm =
                viewModel(
                    epochMillis = Instant.parse("2026-08-11T23:00:00Z").toEpochMilliseconds(),
                )
            runCurrent()
            assertThat(vm.resolve(TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK, null))
                .isEqualTo(Instant.parse("2027-08-11T22:00:00Z"))
        }

    @Test
    fun `the next solar eclipse is the one seen from the observer's location`() =
        testScope.runTest {
            val type = TimeTravelEventType.NEXT_SOLAR_ECLIPSE
            // From February 2026: London first sees 12 August 2026; Sydney's first is
            // 22 July 2028.
            assertResolvesNear(
                viewModel(location = LONDON).resolve(type, null),
                Instant.parse("2026-08-12T18:13:00Z"),
            )
            assertResolvesNear(
                viewModel(location = SYDNEY).resolve(type, null),
                Instant.parse("2028-07-22T04:00:00Z"),
            )
        }

    @Test
    fun `a solar eclipse more than three years off is still found`() =
        testScope.runTest {
            val vm =
                viewModel(
                    location = TOKYO,
                    epochMillis = Instant.parse("2026-12-11T00:00:00Z").toEpochMilliseconds(),
                )
            val resolved = assertNotNull(vm.resolve(TimeTravelEventType.NEXT_SOLAR_ECLIPSE, null))
            assertThat(resolved.toLocalDateTime(TimeZone.UTC).date)
                .isEqualTo(LocalDate(2030, 6, 1))
        }

    @Test
    fun `eclipses resolve forward from the visited time`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, Instant.parse("2025-03-01T00:00:00Z"))
            assertResolvesNear(
                vm.resolve(TimeTravelEventType.NEXT_LUNAR_ECLIPSE, null),
                Instant.parse("2025-03-14T06:59:00Z"),
            )
        }

    @Test
    fun `the next major shower goes to the evening of its peak - aimed at its radiant`() =
        testScope.runTest {
            val vm = viewModel()
            runCurrent()
            assertThat(
                vm.resolveDestination(TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK, null, null),
            ).isEqualTo(
                TimeTravelDestination(Instant.parse("2026-08-11T22:00:00Z"), PERSEIDS.id),
            )
        }

    @Test
    fun `other events keep their own search target`() =
        testScope.runTest {
            val destination =
                viewModel().resolveDestination(TimeTravelEventType.NEXT_FULL_MOON, null, MOON_ID)
            assertThat(destination?.searchTarget).isEqualTo(MOON_ID)
        }

    @Test
    fun `a shower whose peak has passed this year resolves to next year's`() =
        testScope.runTest {
            val vm =
                viewModel(
                    epochMillis = Instant.parse("2026-12-11T12:00:00Z").toEpochMilliseconds(),
                )
            runCurrent()
            assertThat(vm.resolve(TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK, null))
                .isEqualTo(Instant.parse("2027-08-11T22:00:00Z"))
        }

    @Test
    fun `no major shower resolves when none can be seen from the location`() =
        testScope.runTest {
            // The Perseids' radiant, at +58 degrees, never rises at 70 degrees south.
            val vm = viewModel(location = LatLong(-70.0, 0.0))
            runCurrent()
            val type = TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK
            assertThat(vm.resolve(type, null)).isNull()
            assertThat(vm.resolveDestination(type, null, null)).isNull()
        }

    @Test
    fun `sunset resolves to null under the midnight sun`() =
        testScope.runTest {
            // Tromsø at the June solstice: no sunset within a day → the v1 toast case.
            val vm = viewModel(location = TROMSO, epochMillis = MIDSUMMER_MILLIS)
            assertThat(vm.resolve(TimeTravelEventType.NEXT_SUNSET, null)).isNull()
        }

    @Test
    fun `travel and return emit their effects - start-from-now neither`() =
        testScope.runTest {
            val vm = viewModel()
            val effects = mutableListOf<TravelEffect>()
            backgroundScope.launch { vm.effects.collect { effects += it } }
            runCurrent()

            vm.goTo(TARGET)
            runCurrent()
            assertThat(effects).containsExactly(TravelEffect.Travel(TARGET))

            vm.returnToRealTime()
            runCurrent()
            assertThat(effects)
                .containsExactly(TravelEffect.Travel(TARGET), TravelEffect.Return)
                .inOrder()

            vm.goToNow()
            runCurrent()
            assertThat(effects).hasSize(2)
        }

    @Test
    fun `the search target waits for arrival`() =
        testScope.runTest {
            val vm = viewModel()
            val targets = mutableListOf<CelestialObjectId>()
            backgroundScope.launch { vm.searchTargets.collect { targets += it } }
            val readout = launchReadout(vm)

            vm.goTo(TARGET, searchTarget = SUN_ID)
            runCurrent()
            // Still transitioning: v1 delayed its search past the sweep for the same reason.
            assertThat(targets).isEmpty()

            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()
            assertThat(targets).containsExactly(SUN_ID)
            readout.cancel()
        }

    @Test
    fun `bailing home mid-transition drops the search target`() =
        testScope.runTest {
            val vm = viewModel()
            val targets = mutableListOf<CelestialObjectId>()
            backgroundScope.launch { vm.searchTargets.collect { targets += it } }
            val readout = launchReadout(vm)

            vm.goTo(TARGET, searchTarget = SUN_ID)
            runCurrent()
            vm.returnToRealTime()
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()
            assertThat(targets).isEmpty()
            readout.cancel()
        }

    @Test
    fun `seekTo jumps the readout there - paused - with no effects`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            vm.accelerate()
            val effects = mutableListOf<TravelEffect>()
            backgroundScope.launch { vm.effects.collect { effects += it } }
            val readout = launchReadout(vm)
            runCurrent()

            val seek = TARGET + 90.minutes
            vm.seekTo(seek)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(seek)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            assertThat(vm.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            assertThat(effects).isEmpty()
            readout.cancel()
        }

    @Test
    fun `seekTo on the wall clock is ignored`() =
        testScope.runTest {
            val vm = viewModel()
            vm.seekTo(TARGET)
            assertThat(vm.state.value).isEqualTo(TimeTravelState.REAL_TIME)
            assertThat(vm.pickerSeed()).isEqualTo(vm.wallTime())
        }

    @Test
    fun `seeking mid-glide drops the pending search target`() =
        testScope.runTest {
            val vm = viewModel()
            val targets = mutableListOf<CelestialObjectId>()
            backgroundScope.launch { vm.searchTargets.collect { targets += it } }
            val readout = launchReadout(vm)

            vm.goTo(TARGET, searchTarget = SUN_ID)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS / 2)
            runCurrent()
            assertThat(targets).isEmpty()

            vm.seekTo(TARGET + 30.minutes)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()
            assertThat(vm.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            assertThat(targets).isEmpty()
            readout.cancel()
        }

    @Test
    fun `window starts at one day around the app clock`() =
        testScope.runTest {
            val vm = viewModel()
            val now = Instant.fromEpochMilliseconds(EPOCH_MILLIS)
            assertThat(vm.span.value).isEqualTo(ScrubberSpan.ONE_DAY)
            assertThat(vm.window.value).isEqualTo(TimeSpan(now - 1.days, now + 1.days))
            assertThat(vm.nowMark()).isEqualTo(0.5)
        }

    @Test
    fun `a trip recentres the window on its target and drops the now mark`() =
        testScope.runTest {
            val vm = viewModel()
            vm.goTo(TARGET)
            assertThat(vm.window.value).isEqualTo(TimeSpan(TARGET - 1.days, TARGET + 1.days))
            assertThat(vm.nowMark()).isNull()

            val later = TARGET + 10.days
            vm.goTo(later)
            assertThat(vm.window.value).isEqualTo(TimeSpan(later - 1.days, later + 1.days))
        }

    @Test
    fun `the live now mark advances while time is paused`() =
        testScope.runTest {
            val vm = viewModel()
            vm.setSpan(ScrubberSpan.THREE_HOURS)
            val marks = mutableListOf<Double?>()
            backgroundScope.launch { vm.liveNowMark.collect { marks += it } }
            runCurrent()
            val first = vm.liveNowMark.value

            advanceTimeBy(30.minutes)
            runCurrent()
            // The window stayed put, so the wall clock moved the present along it.
            assertTrue(vm.liveNowMark.value!! > first!!)
            assertTrue(marks.size > 2)
        }

    @Test
    fun `enter starts a paused trip at the present`() =
        testScope.runTest {
            val vm = viewModel()
            vm.enter()
            assertThat(vm.state.value).isEqualTo(TimeTravelState.TRANSITIONING)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            assertThat(vm.nowMark()).isEqualTo(0.5)
        }

    @Test
    fun `enter mid-trip keeps the time travelled to`() =
        testScope.runTest {
            val vm = viewModel()
            vm.goTo(TARGET)
            val readout = launchReadout(vm)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()

            vm.enter()
            runCurrent()
            assertThat(vm.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            assertThat(vm.currentTime.value).isEqualTo(TARGET)
            assertThat(vm.window.value).isEqualTo(TimeSpan(TARGET - 1.days, TARGET + 1.days))
            readout.cancel()
        }

    @Test
    fun `a daytime jump on the Tonight span widens to the day span`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            vm.setSpan(ScrubberSpan.TONIGHT)
            // 18:20 UTC in December is night in London, so Tonight holds it.
            vm.goTo(TARGET)
            assertThat(vm.span.value).isEqualTo(ScrubberSpan.TONIGHT)
            assertTrue(TARGET in vm.window.value)

            val noon = TARGET + 18.hours
            vm.goTo(noon)
            assertThat(vm.span.value).isEqualTo(ScrubberSpan.ONE_DAY)
            assertThat(vm.window.value).isEqualTo(TimeSpan(noon - 1.days, noon + 1.days))
        }

    @Test
    fun `start from now recentres on the present`() =
        testScope.runTest {
            val vm = viewModel()
            vm.goTo(TARGET)
            vm.goToNow()
            val now = Instant.fromEpochMilliseconds(EPOCH_MILLIS)
            assertThat(vm.window.value).isEqualTo(TimeSpan(now - 1.days, now + 1.days))
            assertThat(vm.nowMark()).isEqualTo(0.5)
        }

    @Test
    fun `a month drag moves in whole days at the drag-start time of day`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            vm.setSpan(ScrubberSpan.ONE_MONTH)
            val readout = launchReadout(vm)

            vm.onScrub(0.5 + 6.4 / 60)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(TARGET + 6.days)
            vm.onScrub(0.5 + 6.6 / 60)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(TARGET + 7.days)
            readout.cancel()
        }

    @Test
    fun `day snapping keeps the local time of day across a DST change`() =
        testScope.runTest {
            val newYork = TimeZone.of("America/New_York")
            val vm = viewModel(zone = newYork)
            // 10:00 EST, three days before the clocks go forward on 8 March.
            val start = Instant.parse("2026-03-05T15:00:00Z")
            travelTo(vm, start)
            vm.setSpan(ScrubberSpan.ONE_YEAR)
            val readout = launchReadout(vm)

            vm.onScrub(0.5 + 4.2 / 730)
            runCurrent()
            // 10:00 EDT on the 9th is 14:00Z, not 15:00Z.
            assertThat(vm.currentTime.value).isEqualTo(Instant.parse("2026-03-09T14:00:00Z"))
            readout.cancel()
        }

    @Test
    fun `a span change mid-drag snaps from the clock at the change`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            val readout = launchReadout(vm)
            vm.onScrub(0.5 + 1.0 / 96)
            advanceTimeBy(1_000L)
            runCurrent()

            // From the drag's original start this would snap to TARGET + 6 days.
            vm.setSpan(ScrubberSpan.ONE_MONTH)
            vm.onScrub(0.5 + 6.4 / 60)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(TARGET + 6.days + 30.minutes)
            readout.cancel()
        }

    @Test
    fun `a day or shorter drag stays continuous`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            val readout = launchReadout(vm)
            vm.onScrub(0.5 + 1.0 / 96)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(TARGET + 30.minutes)
            readout.cancel()
        }

    @Test
    fun `dragging seeks the clock - clamped - and stays paused`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            val readout = launchReadout(vm)
            vm.accelerate()
            val window = vm.window.value

            vm.onScrub(0.6)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(TARGET + 4.hours + 48.minutes)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)

            vm.onScrub(-0.5)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(window.start)
            vm.onScrub(3.0)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(window.end)

            vm.onScrubEnd(1.0)
            advanceTimeBy(5_000L)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            assertThat(vm.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            readout.cancel()
        }

    @Test
    fun `releasing in the outer tenth recentres on the new time`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            val window = vm.window.value

            vm.onScrub(0.95)
            vm.onScrubEnd(0.95)
            val released = window.start + (window.end - window.start) * 0.95
            assertThat(vm.window.value)
                .isEqualTo(TimeSpan(released - 1.days, released + 1.days))

            val low = vm.window.value
            vm.onScrubEnd(0.05)
            val released2 = low.start + (low.end - low.start) * 0.05
            assertThat(vm.window.value)
                .isEqualTo(TimeSpan(released2 - 1.days, released2 + 1.days))
        }

    @Test
    fun `releasing in the middle leaves the window alone`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            val window = vm.window.value
            vm.onScrub(0.9)
            vm.onScrubEnd(0.9)
            vm.onScrubEnd(0.1)
            vm.onScrubEnd(0.5)
            assertThat(vm.window.value).isEqualTo(window)
        }

    @Test
    fun `a chosen span recentres on the clock and outlives the trip`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            vm.setSpan(ScrubberSpan.THREE_HOURS)
            assertThat(vm.window.value)
                .isEqualTo(TimeSpan(TARGET - 3.hours, TARGET + 3.hours))

            vm.returnToRealTime()
            vm.goTo(TARGET + 1.days)
            assertThat(vm.span.value).isEqualTo(ScrubberSpan.THREE_HOURS)
            assertThat(vm.window.value)
                .isEqualTo(TimeSpan(TARGET + 21.hours, TARGET + 27.hours))
        }

    @Test
    fun `tonight follows the trip to the night of that time`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            vm.setSpan(ScrubberSpan.TONIGHT)
            val first = vm.window.value
            vm.goTo(TARGET)
            val second = vm.window.value
            assertThat(second.start).isNotEqualTo(first.start)
            assertThat(TARGET in second).isTrue()
            assertThat(second.end - second.start).isAtLeast(14.hours)
            assertThat(second.end - second.start).isAtMost(17.hours)
        }

    @Test
    fun `releasing a tonight window at an edge steps to the adjacent night and seeks there`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            vm.setSpan(ScrubberSpan.TONIGHT)
            travelTo(vm, TARGET)
            val readout = launchReadout(vm)
            val night = vm.window.value

            vm.onScrubEnd(0.95)
            val next = vm.window.value
            assertThat(next).isEqualTo(ScrubberWindow.adjacentNight(night, true, LONDON))
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(next.start)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)

            vm.onScrubEnd(0.5)
            assertThat(vm.window.value).isEqualTo(next)

            vm.onScrubEnd(0.05)
            val back = vm.window.value
            assertThat((back.start - night.start).absoluteValue).isAtMost(1.minutes)
            advanceTimeBy(1_000L)
            runCurrent()
            assertThat(vm.currentTime.value).isEqualTo(back.end)

            vm.onScrubEnd(0.05)
            val previous = vm.window.value
            assertThat(night.start - previous.start).isAtLeast(24.hours - 10.minutes)
            assertThat(night.start - previous.start).isAtMost(24.hours + 10.minutes)
            readout.cancel()
        }

    @Test
    fun `releasing at NaN does nothing`() =
        testScope.runTest {
            val vm = viewModel()
            val window = vm.window.value
            vm.onScrubEnd(Double.NaN)
            assertThat(vm.window.value).isEqualTo(window)
        }

    @Test
    fun `dragging during the glide drops the pending search target`() =
        testScope.runTest {
            val vm = viewModel()
            val targets = mutableListOf<CelestialObjectId>()
            backgroundScope.launch { vm.searchTargets.collect { targets += it } }
            val readout = launchReadout(vm)

            vm.goTo(TARGET, searchTarget = SUN_ID)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS / 2)
            runCurrent()
            vm.onScrub(0.5)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()
            assertThat(targets).isEmpty()
            readout.cancel()
        }

    @Test
    fun `start from now drops a pending search target`() =
        testScope.runTest {
            val vm = viewModel()
            val targets = mutableListOf<CelestialObjectId>()
            backgroundScope.launch { vm.searchTargets.collect { targets += it } }
            val readout = launchReadout(vm)

            vm.goTo(TARGET, searchTarget = SUN_ID)
            vm.goToNow()
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()
            assertThat(targets).isEmpty()
            readout.cancel()
        }

    @Test
    fun `playRate follows the last speed set and survives a pause`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            assertThat(vm.playRate.value).isEqualTo(TimeTravelClock.SECONDS_PER_10_MINUTES)
            vm.setRate(TimeTravelClock.SECONDS_PER_HOUR)
            vm.pauseTime()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            assertThat(vm.playRate.value).isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
        }

    @Test
    fun `after returning while playing - nothing reads as playing at home`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            val effects = mutableListOf<TravelEffect>()
            backgroundScope.launch { vm.effects.collect { effects += it } }
            runCurrent()
            vm.play()
            vm.returnToRealTime()
            runCurrent()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)

            vm.togglePlay()
            runCurrent()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            assertThat(vm.state.value).isEqualTo(TimeTravelState.REAL_TIME)
            assertThat(effects).containsExactly(TravelEffect.Return)
        }

    @Test
    fun `togglePlay plays at the last speed and pauses`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            vm.togglePlay()
            assertThat(
                vm.rateSecondsPerSecond.value,
            ).isEqualTo(TimeTravelClock.SECONDS_PER_10_MINUTES)
            vm.setRate(-TimeTravelClock.SECONDS_PER_WEEK)
            vm.togglePlay()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            vm.togglePlay()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(-TimeTravelClock.SECONDS_PER_WEEK)
        }

    @Test
    fun `dragging stops playback and it stays stopped after release`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            vm.setRate(TimeTravelClock.SECONDS_PER_HOUR)
            vm.onScrub(0.6)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            vm.onScrubEnd(0.6)
            advanceTimeBy(1_000L)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            vm.play()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
        }

    @Test
    fun `a fling plays at a pinned named speed and a slow release stays paused`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            vm.onScrub(0.6)
            vm.onScrubEnd(0.6)
            vm.onFling(0.2)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)

            vm.onScrub(0.5)
            vm.onScrubEnd(0.5)
            vm.onFling(-3.0)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(-TimeTravelClock.SECONDS_PER_DAY)
            advanceTimeBy(5_000L)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(-TimeTravelClock.SECONDS_PER_DAY)

            // A tap on the track stops it dead, and Play resumes the flung speed.
            vm.onScrub(0.5)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(0.0)
            vm.onScrubEnd(0.5)
            vm.play()
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(-TimeTravelClock.SECONDS_PER_DAY)
        }

    @Test
    fun `a fling after an outer-tenth release plays from the recentred window`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            val window = vm.window.value

            vm.onScrub(0.95)
            vm.onScrubEnd(0.95)
            vm.onFling(2.0)
            val released = window.start + (window.end - window.start) * 0.95
            assertThat(vm.window.value).isEqualTo(TimeSpan(released - 1.days, released + 1.days))
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(TimeTravelClock.SECONDS_PER_DAY)
        }

    @Test
    fun `a fling at a tonight edge plays from the adjacent night`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            vm.setSpan(ScrubberSpan.TONIGHT)
            travelTo(vm, TARGET)
            val readout = launchReadout(vm)
            val night = vm.window.value

            vm.onScrubEnd(0.95)
            vm.onFling(1.0)
            val next = vm.window.value
            assertThat(next).isEqualTo(ScrubberWindow.adjacentNight(night, true, LONDON))
            assertThat(vm.rateSecondsPerSecond.value).isNotEqualTo(0.0)
            runCurrent()
            assertThat(vm.currentTime.value).isAtLeast(next.start)
            readout.cancel()
        }

    @Test
    fun `a fling while playing replaces the speed`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            vm.setRate(TimeTravelClock.SECONDS_PER_WEEK)
            vm.onScrub(0.5)
            vm.onScrubEnd(0.5)
            vm.onFling(-1.0)
            assertThat(vm.rateSecondsPerSecond.value).isEqualTo(-TimeTravelClock.SECONDS_PER_HOUR)
        }

    @Test
    fun `playing at an hour a second pages the window along`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            vm.setSpan(ScrubberSpan.THREE_HOURS)
            val readout = launchReadout(vm)
            vm.setRate(TimeTravelClock.SECONDS_PER_HOUR)

            advanceTimeBy(2_900L)
            runCurrent()
            assertThat(vm.window.value).isEqualTo(TimeSpan(TARGET - 3.hours, TARGET + 3.hours))

            // One tick past the edge is under two minutes of sky at this speed.
            advanceTimeBy(200L)
            runCurrent()
            val paged = vm.window.value
            val centre = paged.start + 3.hours
            assertThat(paged.end - paged.start).isEqualTo(6.hours)
            assertThat(centre - (TARGET + 3.hours)).isAtLeast(0.minutes)
            assertThat(centre - (TARGET + 3.hours)).isAtMost(2.minutes)
            assertThat(vm.currentTime.value in paged).isTrue()

            // Paused, the window stays put even when time is moved outside it.
            vm.pauseTime()
            advanceTimeBy(10_000L)
            runCurrent()
            assertThat(vm.window.value).isEqualTo(paged)
            readout.cancel()
        }

    @Test
    fun `playing backward pages the window back`() =
        testScope.runTest {
            val vm = viewModel()
            travelTo(vm, TARGET)
            val readout = launchReadout(vm)
            vm.setRate(-TimeTravelClock.SECONDS_PER_DAY)

            // Whole-day steps: a day back is the window's start, still inside; two days is not.
            advanceTimeBy(1_500L)
            runCurrent()
            assertThat(vm.window.value).isEqualTo(TimeSpan(TARGET - 1.days, TARGET + 1.days))
            advanceTimeBy(1_000L)
            runCurrent()
            val paged = vm.window.value
            assertThat(paged.end).isEqualTo(TARGET - 1.days)
            assertThat(vm.currentTime.value in paged).isTrue()
            assertThat(vm.currentTime.value).isEqualTo(paged.start + 1.days)
            readout.cancel()
        }

    @Test
    fun `tonight pages night by night forward - waiting through the day`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            vm.setSpan(ScrubberSpan.TONIGHT)
            travelTo(vm, TARGET)
            val night = vm.window.value
            val readout = launchReadout(vm)
            vm.setRate(TimeTravelClock.SECONDS_PER_HOUR)

            // Past the night's end and into the day: the window moves to the coming night.
            advanceTimeBy(hourPerSecondWall(night.end - TARGET) + 100L)
            runCurrent()
            val next = vm.window.value
            assertThat(next).isEqualTo(ScrubberWindow.adjacentNight(night, true, LONDON))
            assertThat(vm.currentTime.value).isLessThan(next.start)

            // Daylight to dusk leaves it alone; the next night's end moves it on again.
            advanceTimeBy(hourPerSecondWall(next.start - vm.currentTime.value) - 100L)
            runCurrent()
            assertThat(vm.window.value).isEqualTo(next)
            advanceTimeBy(hourPerSecondWall(next.end - vm.currentTime.value) + 100L)
            runCurrent()
            assertThat(vm.window.value).isEqualTo(ScrubberWindow.adjacentNight(next, true, LONDON))
            readout.cancel()
        }

    @Test
    fun `tonight pages back to the previous night - waiting through the day`() =
        testScope.runTest {
            val vm = viewModel(location = LONDON)
            vm.setSpan(ScrubberSpan.TONIGHT)
            travelTo(vm, TARGET)
            val night = vm.window.value
            val readout = launchReadout(vm)
            vm.setRate(-TimeTravelClock.SECONDS_PER_HOUR)

            advanceTimeBy(hourPerSecondWall(TARGET - night.start) + 100L)
            runCurrent()
            val previous = vm.window.value
            assertThat((night.start - previous.start - 24.hours).absoluteValue).isAtMost(10.minutes)
            assertThat(vm.currentTime.value).isGreaterThan(previous.end)

            advanceTimeBy(4_000L)
            runCurrent()
            assertThat(vm.window.value).isEqualTo(previous)
            advanceTimeBy(hourPerSecondWall(vm.currentTime.value - previous.start) + 100L)
            runCurrent()
            val before = vm.window.value
            assertThat((previous.start - before.start - 24.hours).absoluteValue)
                .isAtMost(10.minutes)
            readout.cancel()
        }

    @Test
    fun `tonight in the midnight sun pages a day at a time`() =
        testScope.runTest {
            val vm = viewModel(location = TROMSO, epochMillis = MIDSUMMER_MILLIS)
            vm.setSpan(ScrubberSpan.TONIGHT)
            val start = Instant.fromEpochMilliseconds(MIDSUMMER_MILLIS + 1_000L)
            travelTo(vm, start)
            assertThat(vm.window.value).isEqualTo(TimeSpan(start - 12.hours, start + 12.hours))
            val readout = launchReadout(vm)
            vm.setRate(TimeTravelClock.SECONDS_PER_HOUR)

            advanceTimeBy(12_100L)
            runCurrent()
            val paged = vm.window.value
            assertThat(paged.end - paged.start).isEqualTo(24.hours)
            // Recentred on the first tick past the edge, under two minutes of sky beyond it.
            val centre = paged.start + 12.hours
            assertThat(centre).isGreaterThan(start + 12.hours)
            assertThat(centre).isAtMost(start + 12.hours + 2.minutes)
            assertThat(vm.currentTime.value in paged).isTrue()
            readout.cancel()
        }

    /** Wall milliseconds that play [sky] of time at an hour a second. */
    private fun hourPerSecondWall(sky: Duration): Long =
        (sky.inWholeMilliseconds / TimeTravelClock.SECONDS_PER_HOUR).toLong()

    private fun TestScope.travelTo(
        vm: TimeTravelViewModel,
        target: Instant,
    ) {
        vm.goTo(target)
        val readout = launchReadout(vm)
        advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
        runCurrent()
        assertThat(vm.state.value).isEqualTo(TimeTravelState.TRAVELLING)
        readout.cancel()
    }

    private fun assertResolvesNear(
        actual: Instant?,
        expected: Instant,
    ) {
        val error = (assertNotNull(actual) - expected).absoluteValue
        assertTrue(error < ECLIPSE_TOLERANCE, "$actual is not within tolerance of $expected")
    }

    /** Collects [TimeTravelViewModel.currentTime] so its `WhileSubscribed` pacer runs. */
    private fun TestScope.launchReadout(vm: TimeTravelViewModel) =
        backgroundScope.launch {
            vm.currentTime.collect {}
        }

    companion object {
        // 2026-02-15T00:26:40Z: a quiet wall-clock epoch for the fake scheduler clock.
        private const val EPOCH_MILLIS = 1_771_115_200_000L

        // 2026-06-20T12:00:00Z, deep in Tromsø's midnight sun.
        private const val MIDSUMMER_MILLIS = 1_781_956_800_000L
        private val TARGET = Instant.fromEpochMilliseconds(1_608_574_800_000L)
        private val LONDON = LatLong(51.51, -0.13)
        private val TROMSO = LatLong(69.65, 18.96)
        private val SUN_ID = CelestialObjectId("planet/sun")
        private val MOON_ID = CelestialObjectId("planet/moon")
        private val SYDNEY = LatLong(-33.87, 151.21)
        private val TOKYO = LatLong(35.68, 139.69)
        private val ECLIPSE_TOLERANCE = 15.minutes
        private val PERSEIDS =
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
