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
import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.math.RaDec
import kotlinx.datetime.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.days

/*
 * Local circumstances of a solar eclipse: unlike a lunar eclipse (LunarEclipse.kt), whether and
 * how a solar eclipse is seen depends on where the observer stands, so everything here is
 * computed from the topocentric Sun–Moon separation at one location. No Besselian elements: the
 * Meeus Sun and Moon (D84) are accurate enough to find the contacts directly by search.
 */

/** What the observer sees at the deepest moment of the eclipse that happens with the Sun up. */
enum class SolarEclipseType { PARTIAL, ANNULAR, TOTAL }

/**
 * A solar eclipse as seen from one location. Contacts follow the C1–C4 convention: C1/C4 bound
 * the partial phase, C2/C3 the total or annular phase (null when the observer is outside the
 * path). The `visible*` fields clip that to the time the Sun is above the horizon, and [type],
 * [magnitude] and [obscuration] describe the deepest moment within it, since that is what the
 * observer can actually see.
 */
data class SolarEclipseCircumstances(
    val type: SolarEclipseType,
    /** The deepest moment with the Sun up: greatest eclipse, or sunrise/sunset if it's below. */
    val greatestEclipse: Instant,
    /** Fraction of the Sun's diameter covered at [greatestEclipse]; ≥ 1 during totality. */
    val magnitude: Double,
    /** Fraction of the Sun's area covered at [greatestEclipse], in `[0, 1]`. */
    val obscuration: Double,
    val sunAltitudeDeg: Double,
    /** C1, the Moon first touches the Sun. May be before sunrise; see [visibleBegin]. */
    val partialBegin: Instant,
    /** C2, the total or annular phase begins. */
    val centralBegin: Instant?,
    /** C3, the total or annular phase ends. */
    val centralEnd: Instant?,
    /** C4, the Moon leaves the Sun. */
    val partialEnd: Instant,
    /**
     * What the central path is, TOTAL or ANNULAR, whether or not the observer is in it: the
     * Moon's disc against the Sun's at greatest eclipse. Names the path for [nearPathEdge].
     */
    val pathType: SolarEclipseType,
    /** The later of C1 and sunrise. */
    val visibleBegin: Instant,
    /** The earlier of C4 and sunset. */
    val visibleEnd: Instant,
    /**
     * The observer is close enough to the edge of the total or annular path, on either side,
     * that this model can't say for sure whether they're in it, at a time the Sun is up. Show
     * "edge of the path" rather than a promise.
     */
    val nearPathEdge: Boolean,
)

/** Whether the total or annular phase is seen with the Sun up. */
val SolarEclipseCircumstances.isCentral: Boolean get() = type != SolarEclipseType.PARTIAL

/**
 * The solar eclipse seen from [location] at the new moon nearest [newMoon], or null when there is
 * none there or it happens entirely with the Sun below the horizon.
 */
fun solarEclipseNear(
    newMoon: Instant,
    location: LatLong,
): SolarEclipseCircumstances? {
    // Cheap rejection first: from Earth's centre, the Sun and Moon must pass within the sum of
    // their radii plus the Moon's greatest parallax for anyone on Earth to see an eclipse.
    val geocentricSeparation =
        separationDeg(
            MeeusEphemeris.geocentricPosition(SolarSystemBody.SUN, newMoon),
            MeeusEphemeris.geocentricPosition(SolarSystemBody.MOON, newMoon),
        )
    if (geocentricSeparation > GEOCENTRIC_REJECTION_DEG) return null

    val disc = DiscGeometry(location)
    val greatestSeconds = disc.greatestEclipseSeconds(newMoon.toEpochSeconds())
    val atGreatest = disc.at(greatestSeconds)
    if (atGreatest.separationDeg >= atGreatest.contactDeg) return null

    val c1 = disc.contact(greatestSeconds, direction = -1) { it.contactDeg } ?: return null
    val c4 = disc.contact(greatestSeconds, direction = 1) { it.contactDeg } ?: return null
    val central = atGreatest.separationDeg < atGreatest.centralDeg
    val c2 = if (central) disc.contact(greatestSeconds, direction = -1) { it.centralDeg } else null
    val c3 = if (central) disc.contact(greatestSeconds, direction = 1) { it.centralDeg } else null

    val (visibleBegin, visibleEnd) = disc.sunUpWithin(c1, c4) ?: return null
    val deepest = greatestSeconds.coerceIn(visibleBegin, visibleEnd)
    val atDeepest = disc.at(deepest)
    val centralSeen = c2 != null && c3 != null && deepest >= c2 && deepest <= c3
    val type =
        when {
            !centralSeen -> SolarEclipseType.PARTIAL
            atDeepest.moonRadiusDeg > atDeepest.sunRadiusDeg -> SolarEclipseType.TOTAL
            else -> SolarEclipseType.ANNULAR
        }
    val edgeGap = abs(atGreatest.separationDeg - atGreatest.centralDeg) * ARCSEC_PER_DEG
    val greatestSeen = deepest == greatestSeconds
    return SolarEclipseCircumstances(
        type = type,
        greatestEclipse = deepest.toInstant(),
        magnitude = atDeepest.magnitude,
        obscuration = atDeepest.obscuration,
        sunAltitudeDeg = disc.sunAltitudeDeg(deepest),
        partialBegin = c1.toInstant(),
        centralBegin = c2?.toInstant(),
        centralEnd = c3?.toInstant(),
        partialEnd = c4.toInstant(),
        pathType =
            if (atGreatest.moonRadiusDeg > atGreatest.sunRadiusDeg) {
                SolarEclipseType.TOTAL
            } else {
                SolarEclipseType.ANNULAR
            },
        visibleBegin = visibleBegin.toInstant(),
        visibleEnd = visibleEnd.toInstant(),
        // Only where the path's edge is crossed with the Sun up; otherwise the label would
        // describe a part of the eclipse that happens below the horizon.
        nearPathEdge = greatestSeen && edgeGap < PATH_EDGE_MARGIN_ARCSEC,
    )
}

/**
 * The solar eclipse seen from [location] that is under way at [after] or comes next, covering at
 * least [minObscuration] of the Sun, or null if none within [newMoonsSearched] new moons. The
 * default is a little over three years, which some places go without a solar eclipse.
 * Seeded half a month back, like [nextLunarEclipse], so an eclipse already in progress is found.
 */
fun nextSolarEclipse(
    after: Instant,
    location: LatLong,
    minObscuration: Double = 0.0,
    newMoonsSearched: Int = MAX_NEW_MOONS_SEARCHED,
): SolarEclipseCircumstances? {
    var newMoon =
        nextLunarPhaseEvent(LunarPhase.NEW, after - HALF_SYNODIC_MONTH, MeeusEphemeris)
    repeat(newMoonsSearched) {
        val eclipse = solarEclipseNear(newMoon, location)
        val wanted = eclipse != null && eclipse.obscuration >= minObscuration
        if (wanted && eclipse.visibleEnd >= after) return eclipse
        newMoon = nextLunarPhaseEvent(LunarPhase.NEW, newMoon, MeeusEphemeris)
    }
    return null
}

/**
 * Fraction of a disc of radius [sunRadius] covered by one of radius [moonRadius] whose centre is
 * [separation] away (any consistent angular unit): the lens area between two circles.
 */
fun discObscuration(
    sunRadius: Double,
    moonRadius: Double,
    separation: Double,
): Double {
    if (separation >= sunRadius + moonRadius) return 0.0
    if (separation <= abs(sunRadius - moonRadius)) {
        return min(1.0, (moonRadius / sunRadius) * (moonRadius / sunRadius))
    }
    val r2 = moonRadius * moonRadius
    val s2 = sunRadius * sunRadius
    val d2 = separation * separation
    val moonPart = r2 * acos(((d2 + r2 - s2) / (2 * separation * moonRadius)).coerceIn(-1.0, 1.0))
    val sunPart = s2 * acos(((d2 + s2 - r2) / (2 * separation * sunRadius)).coerceIn(-1.0, 1.0))
    val kite =
        0.5 *
            sqrt(
                max(
                    0.0,
                    (-separation + moonRadius + sunRadius) *
                        (separation + moonRadius - sunRadius) *
                        (separation - moonRadius + sunRadius) *
                        (separation + moonRadius + sunRadius),
                ),
            )
    return ((moonPart + sunPart - kite) / (PI * s2)).coerceIn(0.0, 1.0)
}

/** Moon parallax (≤ 1.02°) + both radii (≤ 0.56°), with a little room. */
private const val GEOCENTRIC_REJECTION_DEG = 1.65

/**
 * How close, in arcseconds of least Sun–Moon separation, the observer must be to the C2/C3
 * boundary to be called near the edge of the path; 1″ is roughly 2 km across the path. Against
 * DE421, the Meeus Sun is off by up to ~23″ and the Moon by up to ~11″ in 2024–2028, and their
 * relative error reached ~21″, so this is a ~45 km band. A sharper Sun would narrow it.
 */
private const val PATH_EDGE_MARGIN_ARCSEC = 25.0

private const val ARCSEC_PER_DEG = 3600.0
private const val MAX_NEW_MOONS_SEARCHED = 40
private val HALF_SYNODIC_MONTH = 16.days

// The topocentric minimum can fall a couple of hours from the geocentric new moon.
private const val SEARCH_HALF_WINDOW_SECONDS = 6 * 3600.0
private const val COARSE_STEP_SECONDS = 10 * 60.0
private const val CONTACT_STEP_SECONDS = 5 * 60.0
private const val MAX_CONTACT_STEPS = 60
private const val SUN_STEP_SECONDS = 2 * 60.0
private const val REFINE_ITERATIONS = 40

private class DiscSample(
    val separationDeg: Double,
    val sunRadiusDeg: Double,
    val moonRadiusDeg: Double,
) {
    val contactDeg get() = sunRadiusDeg + moonRadiusDeg
    val centralDeg get() = abs(sunRadiusDeg - moonRadiusDeg)
    val magnitude get() = (sunRadiusDeg + moonRadiusDeg - separationDeg) / (2 * sunRadiusDeg)
    val obscuration get() = discObscuration(sunRadiusDeg, moonRadiusDeg, separationDeg)
}

private class DiscGeometry(
    private val location: LatLong,
) {
    private val sunRadiusKm = equatorialRadiusKm(SolarSystemBody.SUN)
    private val moonRadiusKm = equatorialRadiusKm(SolarSystemBody.MOON)

    fun at(seconds: Double): DiscSample {
        val time = seconds.toInstant()
        val sun = MeeusEphemeris.topocentricPosition(SolarSystemBody.SUN, time, location)
        val moon = MeeusEphemeris.topocentricPosition(SolarSystemBody.MOON, time, location)
        val sunDistanceKm = MeeusEphemeris.earthDistanceAu(SolarSystemBody.SUN, time) * KM_PER_AU
        val moonDistanceKm = MeeusEphemeris.topocentricMoonDistanceKm(time, location)
        return DiscSample(
            separationDeg = separationDeg(sun, moon),
            sunRadiusDeg = asin(sunRadiusKm / sunDistanceKm) * RADIANS_TO_DEGREES,
            moonRadiusDeg = asin(moonRadiusKm / moonDistanceKm) * RADIANS_TO_DEGREES,
        )
    }

    fun sunAltitudeDeg(seconds: Double): Double {
        val time = seconds.toInstant()
        return altitudeDeg(
            MeeusEphemeris.topocentricPosition(SolarSystemBody.SUN, time, location),
            time,
            location,
        )
    }

    private fun sunUp(seconds: Double) =
        sunAltitudeDeg(seconds) > horizonAltitudeDeg(SolarSystemBody.SUN)

    /** Coarse scan to bracket the least separation, then golden-section refinement. */
    fun greatestEclipseSeconds(centerSeconds: Double): Double {
        var best = centerSeconds
        var bestSeparation = at(centerSeconds).separationDeg
        var t = centerSeconds - SEARCH_HALF_WINDOW_SECONDS
        while (t <= centerSeconds + SEARCH_HALF_WINDOW_SECONDS) {
            val separation = at(t).separationDeg
            if (separation < bestSeparation) {
                bestSeparation = separation
                best = t
            }
            t += COARSE_STEP_SECONDS
        }
        var a = best - COARSE_STEP_SECONDS
        var b = best + COARSE_STEP_SECONDS
        val ratio = (sqrt(5.0) - 1.0) / 2.0
        repeat(REFINE_ITERATIONS) {
            val c = b - (b - a) * ratio
            val d = a + (b - a) * ratio
            if (at(c).separationDeg < at(d).separationDeg) b = d else a = c
        }
        return (a + b) / 2.0
    }

    /**
     * Steps out from [centerSeconds] in [direction] until the separation reaches [threshold],
     * then bisects. Null if it never does, which only happens at the boundary of the search.
     */
    fun contact(
        centerSeconds: Double,
        direction: Int,
        threshold: (DiscSample) -> Double,
    ): Double? {
        fun gap(seconds: Double) = at(seconds).let { it.separationDeg - threshold(it) }
        if (gap(centerSeconds) >= 0.0) return null
        var inside = centerSeconds
        repeat(MAX_CONTACT_STEPS) {
            val next = inside + direction * CONTACT_STEP_SECONDS
            if (gap(next) >= 0.0) return bisect(inside, next) { gap(it) < 0.0 }
            inside = next
        }
        return null
    }

    /** The part of [[begin], [end]] with the Sun up, or null if it never rises in that span. */
    fun sunUpWithin(
        begin: Double,
        end: Double,
    ): Pair<Double, Double>? {
        var firstUp: Double? = null
        var lastUp: Double? = null
        var t = begin
        while (t < end + SUN_STEP_SECONDS) {
            val sample = min(t, end)
            if (sunUp(sample)) {
                if (firstUp == null) firstUp = sample
                lastUp = sample
            }
            t += SUN_STEP_SECONDS
        }
        if (firstUp == null || lastUp == null) return null
        val rise =
            if (firstUp == begin) {
                begin
            } else {
                bisect(
                    firstUp,
                    firstUp - SUN_STEP_SECONDS,
                ) { sunUp(it) }
            }
        val set =
            if (lastUp == end) {
                end
            } else {
                bisect(lastUp, min(lastUp + SUN_STEP_SECONDS, end)) {
                    sunUp(it)
                }
            }
        return rise to set
    }
}

/** Bisects between [good] (where [isGood] holds) and [bad] for the boundary. */
private fun bisect(
    good: Double,
    bad: Double,
    isGood: (Double) -> Boolean,
): Double {
    var lo = good
    var hi = bad
    repeat(REFINE_ITERATIONS) {
        val mid = (lo + hi) / 2.0
        if (isGood(mid)) lo = mid else hi = mid
    }
    return (lo + hi) / 2.0
}

/** Separation via atan2, which keeps its precision at the arcsecond scale where acos doesn't. */
private fun separationDeg(
    a: RaDec,
    b: RaDec,
): Double {
    val u = a.toGeocentricVector()
    val v = b.toGeocentricVector()
    return atan2((u cross v).length, u dot v) * RADIANS_TO_DEGREES
}

private fun Instant.toEpochSeconds(): Double = toEpochMilliseconds() / 1000.0

private fun Double.toInstant(): Instant = Instant.fromEpochMilliseconds((this * 1000.0).toLong())
