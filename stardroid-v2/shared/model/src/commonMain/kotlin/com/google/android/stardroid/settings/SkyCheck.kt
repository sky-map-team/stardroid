/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.astronomy.MeeusEphemeris
import com.google.android.stardroid.astronomy.NAUTICAL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.azimuthDeg
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import kotlinx.datetime.Instant

/**
 * "Check my sky" (sky-legibility.md §1.5): the naked-eye limiting-magnitude test, made tappable.
 * The user looks at a well-placed asterism, finds the faintest lettered group of its stars they
 * can make out, and that group's limit becomes the Faintest object. No numbers reach the screen.
 */
object SkyCheck {
    enum class AsterismId { LITTLE_DIPPER, ORION, PLEIADES, SCORPIUS }

    /** A star at [x], [y] degrees from the asterism's centre on a chart with east to the left. */
    class Star(
        val x: Double,
        val y: Double,
        val magnitude: Double,
    ) {
        /** Null for the bright anchor stars that only orient the user. */
        val group: Int? get() = groupOf(magnitude)
    }

    class Asterism(
        val id: AsterismId,
        val center: RaDec,
        val stars: List<Star>,
        /** Pairs of indexes into [stars] to join with a line. */
        val lines: List<Pair<Int, Int>> = emptyList(),
    ) {
        /** The groups that have stars here, faintest last; a group is an index into [LIMITS]. */
        val groups: List<Int> get() = stars.mapNotNull { it.group }.distinct().sorted()
    }

    /** What each group means as a limit: its faintest edge, since the user could see them all. */
    private val LIMITS = doubleArrayOf(2.5, 3.5, 4.5, 5.5)

    /** Brighter than this is an anchor: anyone sees it, so it says nothing about the sky. */
    private const val ANCHOR_MAGNITUDE = 1.5

    /** Answering "I can't see any of these". */
    const val NOTHING_LIMIT = 1.5

    /** Below this the asterism is too low to judge: haze and the horizon term take over. */
    const val MIN_ALTITUDE_DEG = 30.0

    val groupCount: Int get() = LIMITS.size

    fun groupOf(magnitude: Double): Int? {
        if (magnitude <= ANCHOR_MAGNITUDE) return null
        return LIMITS.indexOfFirst { magnitude <= it }.takeIf { it >= 0 }
    }

    /** The limit for a user who saw [group] but not fainter ones, in the slider's own steps. */
    fun limitForGroup(group: Int): Double = LIMITS[group]

    fun groupLetter(group: Int): String = ('A' + group).toString()

    /** Whether the test can run now, and if not, why; the button shows the reason. */
    sealed interface Availability {
        data class Ready(
            val asterism: Asterism,
            val direction: Direction,
        ) : Availability {
            // Facing north, so the chart is turned half way round: north down, east right.
            val northDown: Boolean get() = northIsDown(direction.compass)
        }

        /** The Sun is too high for faint stars to show. */
        data object NotDark : Availability

        /** It is dark, but none of the asterisms is [MIN_ALTITUDE_DEG] up. */
        data object NothingUp : Availability

        data object NoLocation : Availability
    }

    enum class Compass { NORTH, NORTH_EAST, EAST, SOUTH_EAST, SOUTH, SOUTH_WEST, WEST, NORTH_WEST }

    enum class Height { LOW, HALFWAY, HIGH, OVERHEAD }

    /** Where to face and how far up to look, in words that need no compass or sensors. */
    data class Direction(
        val compass: Compass,
        val height: Height,
    )

    /** The eight-point compass sector containing [azimuthDeg] (from north, eastward); wraps at 0. */
    internal fun compassOf(azimuthDeg: Double): Compass {
        val sector = ((azimuthDeg % 360.0 + 360.0) % 360.0 + 22.5) / 45.0
        return Compass.entries[sector.toInt() % Compass.entries.size]
    }

    internal fun heightOf(altitudeDeg: Double): Height =
        when {
            altitudeDeg < 40.0 -> Height.LOW
            altitudeDeg < 60.0 -> Height.HALFWAY
            altitudeDeg < 75.0 -> Height.HIGH
            else -> Height.OVERHEAD
        }

    /** The most findable asterism that is at least [MIN_ALTITUDE_DEG] up, once it is dark. */
    fun availability(
        location: LatLong,
        time: Instant,
    ): Availability {
        val sun = MeeusEphemeris.topocentricPosition(SolarSystemBody.SUN, time, location)
        // Not astronomical twilight, but dark enough that the faint groups are a fair test.
        if (altitudeDeg(sun, time, location) > NAUTICAL_TWILIGHT_SUN_ALT_DEG) {
            return Availability.NotDark
        }
        for (asterism in ASTERISMS) {
            val altitude = altitudeDeg(asterism.center, time, location)
            if (altitude < MIN_ALTITUDE_DEG) continue
            val direction =
                Direction(
                    compassOf(azimuthDeg(asterism.center, time, location)),
                    heightOf(altitude),
                )
            return Availability.Ready(asterism, direction)
        }
        return Availability.NothingUp
    }

    /** Facing north, the sky is turned half way round, as Orion is from the south. */
    internal fun northIsDown(compass: Compass): Boolean =
        compass == Compass.NORTH || compass == Compass.NORTH_EAST || compass == Compass.NORTH_WEST

    // Positions are schematic: relative, in degrees, east to the left. Magnitudes are catalogue.
    val LITTLE_DIPPER =
        Asterism(
            AsterismId.LITTLE_DIPPER,
            RaDec(240.0, 80.0),
            listOf(
                Star(0.0, 0.0, 1.98),
                Star(-1.0, -3.5, 4.35),
                Star(-3.5, -5.5, 4.21),
                Star(-6.5, -6.0, 4.32),
                Star(-7.0, -9.5, 4.95),
                Star(-11.0, -8.5, 3.05),
                Star(-11.5, -5.2, 2.08),
            ),
            listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6, 6 to 3),
        )

    val ORION =
        Asterism(
            AsterismId.ORION,
            RaDec(83.0, 0.0),
            listOf(
                Star(-5.8, 7.4, 0.5),
                Star(4.4, -8.2, 0.13),
                Star(1.7, 6.4, 1.64),
                Star(0.0, -0.3, 2.23),
                Star(-1.1, -1.2, 1.69),
                Star(-2.2, -1.9, 1.77),
                Star(-3.9, -9.7, 2.07),
                Star(-0.8, 9.9, 3.39),
                Star(1.9, -2.4, 3.36),
                Star(-0.9, -5.9, 2.75),
                Star(10.5, 7.0, 3.19),
                Star(10.2, 5.6, 3.69),
                Star(10.3, 2.4, 3.72),
                Star(9.4, 1.7, 4.47),
                Star(-5.6, 20.3, 4.41),
            ),
            listOf(0 to 5, 5 to 4, 4 to 3, 3 to 2, 5 to 6, 3 to 1, 1 to 6, 2 to 7, 7 to 0),
        )

    val PLEIADES =
        Asterism(
            AsterismId.PLEIADES,
            RaDec(56.9, 24.1),
            listOf(
                Star(0.0, 0.0, 2.87),
                Star(-0.38, -0.06, 3.62),
                Star(0.6, 0.0, 3.70),
                Star(0.4, 0.26, 3.87),
                Star(0.3, -0.16, 4.18),
                Star(0.55, 0.36, 4.30),
                Star(-0.4, 0.03, 5.05),
            ),
        )

    val SCORPIUS =
        Asterism(
            AsterismId.SCORPIUS,
            RaDec(252.0, -32.0),
            listOf(
                Star(3.9, 5.6, 1.06),
                Star(10.1, 9.4, 2.32),
                Star(9.0, 12.2, 2.62),
                Star(10.4, 5.9, 2.89),
                Star(10.8, 2.8, 3.88),
                Star(5.7, 6.4, 2.89),
                Star(2.6, 3.8, 2.82),
                Star(-0.5, -2.3, 2.29),
                Star(-0.8, -6.0, 3.08),
                Star(-1.3, -10.4, 3.62),
                Star(-5.1, -11.2, 3.33),
                Star(-10.5, -11.0, 1.87),
                Star(-12.6, -8.1, 3.03),
                Star(-11.6, -7.0, 2.41),
                Star(-9.7, -5.1, 1.62),
                Star(-9.1, -5.3, 2.69),
                Star(-10.5, -5.0, 3.2),
                Star(8.7, 11.3, 3.96),
                Star(8.5, 12.5, 4.0),
            ),
            listOf(
                2 to 1, 1 to 3, 1 to 5, 5 to 0, 0 to 6, 6 to 7, 7 to 8, 8 to 9, 9 to 10,
                10 to 11, 11 to 12, 12 to 13, 13 to 14, 14 to 15,
            ),
        )

    /**
     * Easiest to find first. Orion's centre is its belt, the best-known sight in the sky; the
     * Pleiades are faint and small, so they are only the fallback.
     */
    val ASTERISMS = listOf(ORION, SCORPIUS, LITTLE_DIPPER, PLEIADES)
}
