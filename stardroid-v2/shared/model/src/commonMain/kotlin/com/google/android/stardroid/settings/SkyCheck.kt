/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import kotlinx.datetime.Instant

/**
 * "Check my sky" (sky-legibility.md §1.5): the naked-eye limiting-magnitude test, made tappable.
 * The user looks at a well-placed asterism, finds the faintest lettered group of its stars they
 * can make out, and that group's limit becomes the Faintest object. No numbers reach the screen.
 */
object SkyCheck {
    enum class AsterismId { LITTLE_DIPPER, ORION, PLEIADES }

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
    fun limitForGroup(group: Int): Double? = SkySettings.normalize(LIMITS[group])

    /** The asterism highest in the sky, if one is at least [MIN_ALTITUDE_DEG] up. */
    fun pick(
        location: LatLong,
        time: Instant,
    ): Asterism? =
        ASTERISMS
            .map { it to altitudeDeg(it.center, time, location) }
            .filter { (_, altitude) -> altitude >= MIN_ALTITUDE_DEG }
            .maxByOrNull { (_, altitude) -> altitude }
            ?.first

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

    val ASTERISMS = listOf(LITTLE_DIPPER, ORION, PLEIADES)
}
