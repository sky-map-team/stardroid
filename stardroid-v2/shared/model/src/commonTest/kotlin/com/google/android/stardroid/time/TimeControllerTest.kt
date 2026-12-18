/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.time

import com.google.android.stardroid.astronomy.SkyTime
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * The wall clock is the test scheduler's virtual time (offset to a plausible epoch), so
 * `advanceTimeBy` moves the wall and the pacer's `delay`s together — exactly the coupling the
 * controller sees in production.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TimeControllerTest {
    private fun TestScope.controller() =
        TimeController(
            wallTimeMillis = { EPOCH_MILLIS + testScheduler.currentTime },
            scope = backgroundScope,
        )

    private fun TestScope.collectTimes(
        controller: TimeController,
        into: MutableList<Instant>,
    ): Job = backgroundScope.launch { controller.times.collect { into += it } }

    @Test
    fun `real time ticks lazily on the wall clock`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            runCurrent()
            assertThat(times).containsExactly(instantAt(0))

            // Nothing more until the lazy tick elapses.
            advanceTimeBy(TimeController.REAL_TIME_TICK_MS - 1)
            assertThat(times).hasSize(1)
            advanceTimeBy(1)
            runCurrent()
            assertThat(times).hasSize(2)
            assertThat(times[1]).isEqualTo(instantAt(TimeController.REAL_TIME_TICK_MS))
        }

    @Test
    fun `goTimeTravel sweeps the bus to the target and promotes to travelling`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            runCurrent()

            val target = instantAt(-1_000_000_000L)
            controller.goTimeTravel(target)
            assertThat(controller.state.value).isEqualTo(TimeTravelState.TRANSITIONING)

            // A real-time collector parked in its lazy 60 s tick must notice immediately:
            // the state change restarts the pacer at the fast cadence.
            advanceTimeBy(TimeController.TRAVEL_TICK_MS)
            runCurrent()
            assertThat(times.size).isAtLeast(2)

            // Mid-transition the bus is strictly between departure and destination.
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS / 2)
            runCurrent()
            val mid = times.last()
            assertThat(mid).isGreaterThan(target)
            assertThat(mid).isLessThan(instantAt(testScheduler.currentTime))

            // Arrival: frozen at the target, state promoted by the pacer.
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS)
            runCurrent()
            assertThat(controller.now()).isEqualTo(target)
            assertThat(controller.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            assertThat(times.last()).isEqualTo(target)
        }

    @Test
    fun `frozen travel emits nothing but accelerating plays the bus forward`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            val target = instantAt(5_000_000L)
            controller.goTimeTravel(target)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()

            // Frozen: fast ticks, but distinct emissions only.
            times.clear()
            advanceTimeBy(TimeController.TRAVEL_TICK_MS * 10)
            runCurrent()
            assertThat(times).isEmpty()

            controller.accelerate()
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(1.0)
            advanceTimeBy(1_000)
            runCurrent()
            assertThat(times).isNotEmpty()
            assertThat(times.last()).isGreaterThan(target)
        }

    @Test
    fun `returnToRealTime leaves travel immediately and glides home`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            controller.goTimeTravel(instantAt(5_000_000L))
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()

            controller.returnToRealTime()
            assertThat(controller.state.value).isEqualTo(TimeTravelState.REAL_TIME)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS + TimeController.TRAVEL_TICK_MS)
            runCurrent()
            assertThat(controller.now()).isEqualTo(instantAt(testScheduler.currentTime))
        }

    @Test
    fun `a trip lasts from departure until the glide home lands`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            runCurrent()
            assertThat(controller.trip.value).isNull()

            val departure = controller.now()
            controller.goTimeTravel(instantAt(5_000_000L))
            assertThat(controller.trip.value).isEqualTo(TimeTravelTrip(departure, 1))
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()

            // Going again mid-trip is the same trip.
            controller.goTimeTravel(instantAt(6_000_000L))
            assertThat(controller.trip.value?.number).isEqualTo(1)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()

            controller.returnToRealTime()
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS / 2)
            runCurrent()
            assertThat(controller.state.value).isEqualTo(TimeTravelState.REAL_TIME)
            assertThat(controller.trip.value?.number).isEqualTo(1)

            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS + TimeController.TRAVEL_TICK_MS)
            runCurrent()
            assertThat(controller.trip.value).isNull()
        }

    @Test
    fun `going again during the glide home starts a new trip from mid-glide`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            controller.goTimeTravel(instantAt(5_000_000L))
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()
            controller.returnToRealTime()
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS / 2)
            runCurrent()

            val midGlide = controller.now()
            controller.goTimeTravel(instantAt(7_000_000L))

            assertThat(controller.trip.value).isEqualTo(TimeTravelTrip(midGlide, 2))
        }

    private fun TestScope.arriveAt(
        controller: TimeController,
        target: Instant,
    ) {
        controller.goTimeTravel(target)
        advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
        runCurrent()
        assertThat(controller.state.value).isEqualTo(TimeTravelState.TRAVELLING)
    }

    @Test
    fun `seekTo while travelling moves the bus there at once and stays frozen`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            arriveAt(controller, instantAt(5_000_000L))
            val trip = controller.trip.value

            val seek = instantAt(9_000_000L)
            controller.seekTo(seek)
            assertThat(controller.now()).isEqualTo(seek)
            times.clear()
            advanceTimeBy(TimeController.TRAVEL_TICK_MS)
            runCurrent()
            assertThat(times).containsExactly(seek)

            advanceTimeBy(10_000L)
            runCurrent()
            assertThat(controller.now()).isEqualTo(seek)
            assertThat(controller.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)
            assertThat(controller.trip.value).isEqualTo(trip)
        }

    @Test
    fun `seekTo while playing pauses and playback stays off afterwards`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            arriveAt(controller, instantAt(5_000_000L))
            // 0 → 1 s/s → 1 min/s → 10 min/s → 1 h/s.
            repeat(4) { controller.accelerate() }
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
            advanceTimeBy(1_000L)

            val seek = instantAt(-3_000_000L)
            controller.seekTo(seek)
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)
            advanceTimeBy(5_000L)
            runCurrent()
            assertThat(controller.now()).isEqualTo(seek)
        }

    @Test
    fun `seekTo mid-glide cancels the glide and arrives at once`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            runCurrent()
            controller.goTimeTravel(instantAt(-1_000_000_000L))
            val trip = controller.trip.value
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS / 2)
            runCurrent()

            val seek = instantAt(42_000_000L)
            controller.seekTo(seek)
            assertThat(controller.now()).isEqualTo(seek)
            advanceTimeBy(TimeController.TRAVEL_TICK_MS)
            runCurrent()
            assertThat(controller.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            assertThat(times.last()).isEqualTo(seek)

            // Past where the glide would have landed: no snap to its old target.
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            runCurrent()
            assertThat(controller.now()).isEqualTo(seek)
            assertThat(controller.trip.value).isEqualTo(trip)
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)
        }

    @Test
    fun `seekTo on the wall clock does nothing`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            runCurrent()

            controller.seekTo(instantAt(5_000_000L))
            assertThat(controller.state.value).isEqualTo(TimeTravelState.REAL_TIME)
            assertThat(controller.trip.value).isNull()
            assertThat(controller.now()).isEqualTo(instantAt(testScheduler.currentTime))
            advanceTimeBy(1_000L)
            assertThat(controller.now()).isEqualTo(instantAt(testScheduler.currentTime))
        }

    @Test
    fun `seekTo during the glide home does nothing`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            arriveAt(controller, instantAt(5_000_000L))
            val trip = controller.trip.value
            controller.returnToRealTime()
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS / 2)
            runCurrent()

            controller.seekTo(instantAt(9_000_000L))
            assertThat(controller.state.value).isEqualTo(TimeTravelState.REAL_TIME)
            assertThat(controller.trip.value).isEqualTo(trip)

            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS + TimeController.TRAVEL_TICK_MS)
            runCurrent()
            assertThat(controller.now()).isEqualTo(instantAt(testScheduler.currentTime))
            assertThat(controller.trip.value).isNull()
        }

    @Test
    fun `repeated seeks emit each value`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            arriveAt(controller, instantAt(5_000_000L))
            times.clear()

            val seeks = listOf(6_000_000L, 7_000_000L, 6_500_000L).map(::instantAt)
            for (seek in seeks) {
                controller.seekTo(seek)
                advanceTimeBy(TimeController.TRAVEL_TICK_MS)
                runCurrent()
            }
            assertThat(times).containsExactlyElementsIn(seeks).inOrder()
        }

    @Test
    fun `play starts at ten minutes per second the first time`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            val target = instantAt(5_000_000L)
            arriveAt(controller, target)

            controller.play()
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(TimeTravelClock.SECONDS_PER_10_MINUTES)
            advanceTimeBy(1_000L)
            assertThat(controller.now()).isEqualTo(target + 10.minutes)
        }

    @Test
    fun `play resumes the last speed used`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            arriveAt(controller, instantAt(5_000_000L))

            controller.setRate(-TimeTravelClock.SECONDS_PER_DAY)
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(-TimeTravelClock.SECONDS_PER_DAY)
            controller.pauseTime()
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)
            controller.play()
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(-TimeTravelClock.SECONDS_PER_DAY)

            // A step on the ladder counts as a speed used; stopping on it does not.
            controller.accelerate()
            controller.setRate(0.0)
            controller.play()
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(-TimeTravelClock.SECONDS_PER_HOUR)
        }

    @Test
    fun `play after a seek or a new trip resumes the speed from before`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            arriveAt(controller, instantAt(5_000_000L))
            controller.setRate(TimeTravelClock.SECONDS_PER_HOUR)

            controller.seekTo(instantAt(6_000_000L))
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)
            controller.play()
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)

            controller.returnToRealTime()
            arriveAt(controller, instantAt(7_000_000L))
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)
            controller.play()
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
        }

    @Test
    fun `a set speed plays the bus on without decaying`() =
        runTest {
            val controller = controller()
            val times = mutableListOf<Instant>()
            collectTimes(controller, times)
            val target = instantAt(5_000_000L)
            arriveAt(controller, target)

            controller.setRate(TimeTravelClock.SECONDS_PER_HOUR)
            advanceTimeBy(60_000L)
            runCurrent()
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
            assertThat(controller.now()).isEqualTo(target + 60.hours)
            assertThat(times.last()).isGreaterThan(target + 59.hours)
        }

    @Test
    fun `speeds changed during the glide arrive without a jump`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            val target = instantAt(5_000_000L)
            controller.goTimeTravel(target)
            controller.setRate(TimeTravelClock.SECONDS_PER_HOUR)
            advanceTimeBy(1_000L)
            controller.setRate(TimeTravelClock.SECONDS_PER_10_MINUTES)
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS)
            runCurrent()
            assertThat(controller.state.value).isEqualTo(TimeTravelState.TRAVELLING)
            // Arrival is about 1 s back, so about 10 minutes played since, not the glide's hour.
            assertThat(controller.now()).isAtMost(target + 12.minutes)
            assertThat(controller.now()).isAtLeast(target)
        }

    @Test
    fun `returning home stops playback but play resumes the speed on the next trip`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            arriveAt(controller, instantAt(5_000_000L))
            controller.setRate(TimeTravelClock.SECONDS_PER_HOUR)

            controller.returnToRealTime()
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)

            arriveAt(controller, instantAt(7_000_000L))
            controller.play()
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(TimeTravelClock.SECONDS_PER_HOUR)
        }

    @Test
    fun `speed changes are ignored on the wall clock`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            controller.play()
            controller.setRate(TimeTravelClock.SECONDS_PER_DAY)
            controller.accelerate()
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)

            // Nor during the glide home.
            arriveAt(controller, instantAt(5_000_000L))
            controller.returnToRealTime()
            controller.play()
            controller.decelerate()
            assertThat(controller.rateSecondsPerSecond.value).isEqualTo(0.0)

            // The ignored speeds were never used: Play's first speed is still 10 min/s.
            arriveAt(controller, instantAt(7_000_000L))
            controller.play()
            assertThat(controller.rateSecondsPerSecond.value)
                .isEqualTo(TimeTravelClock.SECONDS_PER_10_MINUTES)
        }

    @Test
    fun `whole-day playback glides the sky while the time shown holds the time of day`() =
        runTest {
            val controller = controller()
            val start = instantAt(5_000_000L)
            val shown = mutableListOf<Instant>()
            val sky = mutableListOf<SkyTime>()
            collectTimes(controller, shown)
            backgroundScope.launch { controller.skyTimes.collect { sky += it } }
            arriveAt(controller, start)

            controller.setRate(TimeTravelClock.SECONDS_PER_DAY)
            // 0.3 of a wall second at a day/sec: 0.3 of a day on, nearest whole day still today.
            advanceTimeBy(300L)
            runCurrent()
            assertThat(shown.last()).isEqualTo(start)
            // The last tick, and a read between ticks, agree on the shape.
            for (held in listOf(sky.last(), controller.skyNow())) {
                assertThat(held.instant).isGreaterThan(start + 6.hours)
                // The Earth's rotation creeps by the sidereal drift only: about a minute.
                assertThat(held.rotation).isGreaterThan(start)
                assertThat(held.rotation).isLessThan(start + 2.minutes)
            }
        }

    @Test
    fun `off the whole-day speeds the sky time is the time shown`() =
        runTest {
            val controller = controller()
            collectTimes(controller, mutableListOf())
            arriveAt(controller, instantAt(5_000_000L))
            controller.setRate(TimeTravelClock.SECONDS_PER_HOUR)
            advanceTimeBy(300L)
            runCurrent()
            assertThat(controller.skyNow()).isEqualTo(SkyTime(controller.now()))
        }

    @Test
    fun `wallNow ignores travel`() =
        runTest {
            val controller = controller()
            controller.goTimeTravel(instantAt(5_000_000L))
            advanceTimeBy(TransitioningClock.TRANSITION_TIME_MILLIS * 2)
            assertThat(controller.wallNow()).isEqualTo(instantAt(testScheduler.currentTime))
        }

    companion object {
        private const val EPOCH_MILLIS = 1_770_000_000_000L

        private fun instantAt(schedulerMillis: Long) =
            Instant.fromEpochMilliseconds(EPOCH_MILLIS + schedulerMillis)
    }
}
