/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.astronomy

import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant

/**
 * One frame's time, in two parts: [instant] is when the Sun, Moon and planets are computed,
 * [rotation] is the instant the Earth's spin (local sidereal time) is taken from. They are the
 * same except in whole-day playback, where the date glides but the time of day holds (see
 * [holdingTimeOfDay]).
 */
data class SkyTime(
    val instant: Instant,
    val rotation: Instant = instant,
) {
    /**
     * [location] moved in longitude so that its local sidereal time at [instant] is the one at
     * [rotation]. An observer's position in the equatorial frame depends on longitude only
     * through local sidereal time, so a topocentric position computed at [instant] for this
     * observer is the one the held rotation puts there.
     */
    fun observerFor(location: LatLong): LatLong =
        if (rotation == instant) {
            location
        } else {
            LatLong(
                location.latitudeDeg,
                location.longitudeDeg + meanSiderealTimeDeg(rotation, 0.0) -
                    meanSiderealTimeDeg(instant, 0.0),
            )
        }

    companion object {
        // Degrees the Earth turns against the stars in one solar day.
        private const val SIDEREAL_DEG_PER_DAY = 360.98564737
        private const val DRIFT_PER_SOLAR_DAY =
            (SIDEREAL_DEG_PER_DAY - 360.0) / SIDEREAL_DEG_PER_DAY

        /**
         * The time [exact] with the Earth's rotation held at [shown]'s time of day, for
         * whole-day playback (time-travel.md, "Whole-day playback"). [shown] is a whole number of
         * days from where playback began and within half a day of [exact].
         *
         * Between whole days the rotation only creeps by the sidereal drift, about 0.99° a day,
         * so the stars turn slowly against the horizon instead of spinning once a day. When
         * [shown] moves on by a day the rotation instant jumps by a day less 236 s, which is
         * exactly one turn: local sidereal time stays continuous.
         */
        fun holdingTimeOfDay(
            shown: Instant,
            exact: Instant,
        ): SkyTime = SkyTime(exact, shown + (exact - shown) * DRIFT_PER_SOLAR_DAY)
    }
}
