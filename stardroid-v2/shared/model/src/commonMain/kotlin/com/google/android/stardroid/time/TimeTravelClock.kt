/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.time

import kotlin.math.abs
import kotlin.math.floor

/**
 * The simulated clock while time travel is engaged: a port of v1's `TimeTravelClock`. Time
 * plays through a thirteen-step speed ladder (a week/sec backward through frozen to a
 * week/sec forward); each query advances the simulated time by wall-clock elapsed × rate.
 *
 * Platform-free: the wall clock arrives as [wallTimeMillis] so tests can drive it.
 */
class TimeTravelClock(
    private val wallTimeMillis: () -> Long,
) {
    private val lock = ReentrantLock()
    private var speedIndex = STOPPED_INDEX
    private var timeLastSetMillis = 0L

    // Continuous, even at the whole-day speeds: [read] rounds it to whole days for display.
    private var simulatedTimeMillis = 0L

    // Where the current speed began. At the whole-day speeds the time shown is a whole number of
    // days from here, so playback keeps the time of day it started at.
    private var dayOriginMillis = 0L

    /** The current playback rate in simulated seconds per wall second; negative is backward. */
    val rateSecondsPerSecond: Double
        get() = lock.withLock { SPEEDS[speedIndex] }

    /** Jumps the simulated clock to [epochMillis] and freezes it there (v1 behavior). */
    fun setTimeTravelDate(epochMillis: Long) =
        lock.withLock {
            pause()
            timeLastSetMillis = wallTimeMillis()
            simulatedTimeMillis = epochMillis
        }

    /**
     * Re-anchors the wall clock to now without disturbing the simulated time or speed. Called
     * when a transition arrives in time travel: the ladder may have advanced during the glide,
     * so anchoring here stops the accumulated wall gap from jumping the sky on the first tick.
     */
    fun resetAnchor() =
        lock.withLock {
            timeLastSetMillis = wallTimeMillis()
        }

    /** One step up the ladder: faster forward, or less fast backward. */
    fun accelerate() =
        lock.withLock {
            changeSpeed((speedIndex + 1).coerceAtMost(SPEEDS.lastIndex))
        }

    /** One step down the ladder: faster backward, or less fast forward. */
    fun decelerate() =
        lock.withLock {
            changeSpeed((speedIndex - 1).coerceAtLeast(0))
        }

    /**
     * Plays at [rateSecondsPerSecond], which must be one of the ladder's thirteen speeds exactly
     * (the public rate constants, their negatives, ±1 or 0); anything else throws.
     */
    fun setRate(rateSecondsPerSecond: Double) =
        lock.withLock {
            val index = SPEEDS.indexOfFirst { it == rateSecondsPerSecond }
            require(index >= 0) { "$rateSecondsPerSecond s/s is not a ladder speed" }
            changeSpeed(index)
        }

    /** Freezes simulated time. */
    fun pause() =
        lock.withLock {
            changeSpeed(STOPPED_INDEX)
        }

    /**
     * Banks the time played so far at the old speed, then starts the new one from the wall's
     * now. Without this a speed chosen after a long unqueried pause would multiply that whole
     * gap. Leaving a whole-day speed starts the next from the time on screen, the nearest whole
     * day, dropping the unshown part. The same speed again keeps it, so re-picking can't stall.
     */
    private fun changeSpeed(index: Int) {
        if (index == speedIndex) return
        simulatedTimeMillis = read().shownMillis
        dayOriginMillis = simulatedTimeMillis
        speedIndex = index
    }

    /** The time on screen: [read]'s [ClockReading.shownMillis]. */
    fun timeInMillisSinceEpoch(): Long = read().shownMillis

    /**
     * Advances the simulated time by the wall time since the last query and reads it. At a
     * day/sec and beyond the shown time is the nearest whole day from where that speed began,
     * so the readout and the Earth's rotation hold the time of day (time-travel.md, "Whole-day
     * playback"); the exact time keeps running so the Sun, Moon and planets glide.
     */
    internal fun read(): ClockReading =
        lock.withLock {
            val now = wallTimeMillis()
            // Guard a backward wall-clock adjustment (NTP) from running simulated time backward.
            val elapsedMillis = (now - timeLastSetMillis).coerceAtLeast(0L)
            timeLastSetMillis = now
            val rate = SPEEDS[speedIndex]
            simulatedTimeMillis += (rate * elapsedMillis).toLong()
            val shown =
                if (abs(rate) >= SECONDS_PER_DAY) {
                    val days = floor((simulatedTimeMillis - dayOriginMillis) / DAY_MILLIS + 0.5)
                    dayOriginMillis + days.toLong() * MILLISECONDS_PER_DAY
                } else {
                    simulatedTimeMillis
                }
            ClockReading(shownMillis = shown, exactMillis = simulatedTimeMillis)
        }

    companion object {
        const val SECONDS_PER_MINUTE = 60.0
        const val SECONDS_PER_10_MINUTES = 600.0
        const val SECONDS_PER_HOUR = 3600.0
        const val SECONDS_PER_DAY = 24.0 * SECONDS_PER_HOUR
        const val SECONDS_PER_WEEK = 7.0 * SECONDS_PER_DAY
        private const val MILLISECONDS_PER_DAY = 24L * 3600L * 1000L
        private const val DAY_MILLIS = MILLISECONDS_PER_DAY.toDouble()

        /** v1's ladder; the UI maps each rate to its label via the public rate constants above. */
        private val SPEEDS =
            doubleArrayOf(
                -SECONDS_PER_WEEK,
                -SECONDS_PER_DAY,
                -SECONDS_PER_HOUR,
                -SECONDS_PER_10_MINUTES,
                -SECONDS_PER_MINUTE,
                -1.0,
                0.0,
                1.0,
                SECONDS_PER_MINUTE,
                SECONDS_PER_10_MINUTES,
                SECONDS_PER_HOUR,
                SECONDS_PER_DAY,
                SECONDS_PER_WEEK,
            )

        private val STOPPED_INDEX = SPEEDS.size / 2
    }
}

/**
 * One read of the travel clock. [shownMillis] is the time on screen and the Earth's rotation;
 * [exactMillis] is where the Sun, Moon and planets are. They differ only at the whole-day speeds,
 * by under half a day.
 */
internal data class ClockReading(
    val shownMillis: Long,
    val exactMillis: Long = shownMillis,
)
