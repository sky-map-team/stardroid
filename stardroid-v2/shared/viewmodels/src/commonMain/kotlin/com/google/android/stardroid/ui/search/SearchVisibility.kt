/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.astronomy.RiseSetIndicator
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.azimuthDeg
import com.google.android.stardroid.astronomy.nextRiseSetTime
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.settings.SkyCheck
import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.hours

/**
 * Whether a search result can be seen at the searched time, and where: the visibility line on
 * a result row (search.md, decision 5). The time is the map's, so it follows time travel.
 */
sealed interface Visibility {
    /** Above the horizon: which way to face and how high to look. */
    data class Up(
        val compass: SkyCheck.Compass,
        val height: Height,
    ) : Visibility

    /** Above the horizon, but past the sky's magnitude limit, so the map hides it (#1402). */
    data object TooFaint : Visibility

    /** Below the horizon, and rising within [SearchVisibility.RISE_WINDOW]. */
    data class Rises(
        val at: Instant,
    ) : Visibility

    /** Below the horizon, and not rising within [SearchVisibility.RISE_WINDOW]. */
    data object BelowHorizon : Visibility

    /** A satellite's next good pass starts [at]; [withinDay] says whether to show its weekday. */
    data class Passes(
        val at: Instant,
        val withinDay: Boolean,
    ) : Visibility

    enum class Height { LOW, MIDWAY, HIGH, OVERHEAD }

    /** The row's status dot: green for up, amber for a pass coming, grey for the rest. */
    val dot: Dot
        get() =
            when (this) {
                is Up -> Dot.UP
                is Passes -> Dot.SOON
                else -> Dot.NOT_UP
            }

    enum class Dot { UP, SOON, NOT_UP }
}

object SearchVisibility {
    /** How far ahead "Rises at" looks: a time with no date is only unambiguous within a day. */
    val RISE_WINDOW = 24.hours

    /**
     * The visibility of an object whose position at a time is [position] (fixed for a star,
     * moving for a planet), for [observer] at [at]. [horizonDeg] is where it counts as risen
     * (the Sun and Moon allow for refraction and their size). [tooFaint] is asked only when it
     * is up, with its position then.
     */
    suspend fun of(
        position: (Instant) -> RaDec,
        at: Instant,
        observer: LatLong,
        horizonDeg: Double = 0.0,
        tooFaint: suspend (RaDec) -> Boolean = { false },
    ): Visibility {
        val now = position(at)
        val altitude = altitudeDeg(now, at, observer)
        if (altitude > horizonDeg) {
            return if (tooFaint(now)) Visibility.TooFaint else up(now, altitude, at, observer)
        }
        val rise = nextRiseSetTime(position, at, observer, RiseSetIndicator.RISE, horizonDeg)
        return if (rise != null && rise - at <= RISE_WINDOW) {
            Visibility.Rises(rise)
        } else {
            Visibility.BelowHorizon
        }
    }

    /**
     * A band's visibility, at the [anchor] a search aims at. Half of a great circle is always up,
     * so it never rises or sets.
     */
    fun ofBand(
        anchor: RaDec,
        at: Instant,
        observer: LatLong,
    ): Visibility = up(anchor, altitudeDeg(anchor, at, observer), at, observer)

    /**
     * A satellite's visibility from its good [passes]: up while one is under way, else when the
     * next starts; null when none is known (the elements may be too old to time one honestly).
     */
    fun ofSatellite(
        position: RaDec?,
        passes: List<SatellitePass>,
        at: Instant,
        observer: LatLong,
    ): Visibility? {
        val next = passes.filter { it.end > at }.minByOrNull { it.start } ?: return null
        if (next.start > at) return Visibility.Passes(next.start, next.start - at <= RISE_WINDOW)
        position ?: return null
        val altitude = altitudeDeg(position, at, observer)
        return if (altitude > 0.0) up(position, altitude, at, observer) else null
    }

    internal fun heightOf(altitudeDeg: Double): Visibility.Height =
        when {
            altitudeDeg < LOW_BELOW_DEG -> Visibility.Height.LOW
            altitudeDeg < MIDWAY_BELOW_DEG -> Visibility.Height.MIDWAY
            altitudeDeg < HIGH_BELOW_DEG -> Visibility.Height.HIGH
            else -> Visibility.Height.OVERHEAD
        }

    private fun up(
        position: RaDec,
        altitude: Double,
        at: Instant,
        observer: LatLong,
    ) = Visibility.Up(
        SkyCheck.compassOf(azimuthDeg(position, at, observer)),
        heightOf(altitude),
    )

    // Low is where haze, trees and buildings get in the way; overhead is where the compass
    // stops helping.
    private const val LOW_BELOW_DEG = 20.0
    private const val MIDWAY_BELOW_DEG = 50.0
    private const val HIGH_BELOW_DEG = 75.0
}
