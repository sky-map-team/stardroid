/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.astronomy

import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * Lunar phase classification and event finding. Phase-event reference times are from published
 * almanacs (timeanddate.com, USNO); the tolerance reflects the low-precision ephemeris.
 */
class LunarPhaseTest {
    private val eventTol = 2.hours

    private fun assertNear(
        actual: Instant,
        expected: Instant,
    ) {
        val diff = (actual - expected)
        assertThat(abs(diff.inWholeMinutes)).isLessThan(eventTol.inWholeMinutes)
    }

    @Test
    fun bucket_classifiesFullAndNewMoon() {
        // 2024-01-25 17:54 UTC full moon; 2024-02-09 22:59 UTC new moon.
        assertThat(lunarPhaseBucket(utc(2024, 1, 25, 17, 54))).isEqualTo(LunarPhase.FULL)
        assertThat(lunarPhaseBucket(utc(2024, 2, 9, 22, 59))).isEqualTo(LunarPhase.NEW)
    }

    @Test
    fun illumination_matchesThePhaseAllYear() {
        var time = utc(2027, 1, 1)

        fun assertNext(
            phase: LunarPhase,
            lit: Double,
            tolerance: Double,
        ) {
            time = nextLunarPhaseEvent(phase, time)
            assertThat(KeplerianEphemeris.illuminatedFraction(SolarSystemBody.MOON, time))
                .isWithin(tolerance)
                .of(lit)
            assertThat(lunarPhaseBucket(time)).isEqualTo(phase)
        }
        repeat(13) {
            assertNext(LunarPhase.NEW, 0.0, 0.01)
            assertNext(LunarPhase.FIRST_QUARTER, 0.5, 0.01)
            assertNext(LunarPhase.FULL, 1.0, 0.01)
            assertNext(LunarPhase.LAST_QUARTER, 0.5, 0.01)
        }
    }

    @Test
    fun nextLunarPhaseEvent_findsFullMoon() {
        val full = nextLunarPhaseEvent(LunarPhase.FULL, utc(2024, 1, 20))
        assertNear(full, utc(2024, 1, 25, 17, 54))
        assertThat(lunarPhaseBucket(full)).isEqualTo(LunarPhase.FULL)
    }

    @Test
    fun nextLunarPhaseEvent_findsNewMoon() {
        val new = nextLunarPhaseEvent(LunarPhase.NEW, utc(2024, 2, 1))
        assertNear(new, utc(2024, 2, 9, 22, 59))
        assertThat(lunarPhaseBucket(new)).isEqualTo(LunarPhase.NEW)
    }

    @Test
    fun nextLunarPhaseEvent_matchesTheAlmanacToMinutes() {
        // USNO, "Phases of the Moon", UTC. Solved on right ascension, the new moon of 6 April and
        // the full moon of 20 April come out on the next date.
        val published =
            listOf(
                LunarPhase.NEW to utc(2027, 3, 8, 9, 29),
                LunarPhase.FIRST_QUARTER to utc(2027, 3, 15, 16, 25),
                LunarPhase.FULL to utc(2027, 3, 22, 10, 44),
                LunarPhase.LAST_QUARTER to utc(2027, 3, 30, 0, 54),
                LunarPhase.NEW to utc(2027, 4, 6, 23, 51),
                LunarPhase.FIRST_QUARTER to utc(2027, 4, 13, 22, 56),
                LunarPhase.FULL to utc(2027, 4, 20, 22, 27),
                LunarPhase.LAST_QUARTER to utc(2027, 4, 28, 20, 18),
            )
        var time = utc(2027, 3, 1)
        for ((phase, expected) in published) {
            time = nextLunarPhaseEvent(phase, time, MeeusEphemeris)
            assertThat((time - expected).absoluteValue).isLessThan(3.minutes)
        }
    }

    @Test
    fun nextLunarPhaseEvent_searchedFromTheEventItself_movesOnAMonth() {
        var time = nextLunarPhaseEvent(LunarPhase.FULL, utc(2026, 1, 1), MeeusEphemeris)
        repeat(60) {
            val next = nextLunarPhaseEvent(LunarPhase.FULL, time, MeeusEphemeris)
            assertThat((next - time).inWholeDays).isAtLeast(29)
            time = next
        }
    }

    @Test
    fun nextLunarPhaseEvent_isStrictlyAfterAndConverges() {
        val after = utc(2024, 6, 1, 12)
        for (phase in LunarPhase.entries) {
            val event = nextLunarPhaseEvent(phase, after)
            assertThat(event).isGreaterThan(after)
            // Within one synodic month.
            assertThat((event - after).inWholeDays).isLessThan(31)
        }
    }
}
