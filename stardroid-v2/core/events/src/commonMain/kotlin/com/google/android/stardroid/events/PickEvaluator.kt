/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.CIVIL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.meanSiderealTimeDeg
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.math.normalizeDegrees
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** Who qualifies on one night (tonight-sheet-redesign.md §6.3), and their scores (§6.4–6.5). */
internal class PickEvaluator(
    private val location: LatLong,
    candidates: List<FeaturedCandidate>,
    private val faintestLimit: Double?,
    private val showers: List<MeteorShower>,
    private val ephemeris: Ephemeris,
) {
    private val sinLat = sin(location.latitudeDeg * DEGREES_TO_RADIANS)
    private val cosLat = cos(location.latitudeDeg * DEGREES_TO_RADIANS)
    private val prepared = candidates.map(::Prepared)

    fun evaluate(
        date: LocalDate,
        night: NightWindow?,
    ): PickNight {
        if (night == null || night.kind == NightKind.MIDNIGHT_SUN) {
            return PickNight(date, night, 0.0, emptyList())
        }
        val middle = night.start + (night.end - night.start) / 2
        val illumination = ephemeris.illuminatedFraction(SolarSystemBody.MOON, middle)
        // [date] is the evening the night starts; a shower's peak date is the one it ends on.
        val morning = date.plus(1, DateTimeUnit.DAY)
        val peakDate = MonthDay(morning.monthNumber, morning.dayOfMonth)
        val tonight = Night(illumination, showers.filter { it.peak == peakDate })
        val options =
            if (night.kind == NightKind.NO_FULL_DARKNESS) {
                tonight.brightStarOptions(night)
            } else {
                tonight.darkOptions(night)
            }
        return PickNight(date, night, illumination, options)
    }

    private inner class Night(
        val illumination: Double,
        val peakShowers: List<MeteorShower>,
    ) {
        fun darkOptions(night: NightWindow): List<PickOption> {
            val darkStart = night.darkStart ?: return emptyList()
            val darkEnd = night.darkEnd ?: return emptyList()
            val sky = Sky(grid(darkStart, darkEnd))
            val astroStart = night.astroStart
            val astroEnd = night.astroEnd
            // Rule 2: galaxies and nebulae need an astronomically dark sky.
            val astro =
                if (astroStart != null && astroEnd != null) {
                    sky.indicesWithin(astroStart, astroEnd)
                } else {
                    IntRange.EMPTY
                }
            return prepared.mapNotNull { c ->
                val galaxy = c.candidate.kind == PickKind.GALAXY_NEBULA
                val range = if (galaxy) astro else sky.times.indices
                if (range.isEmpty()) return@mapNotNull null
                val sinAlt = c.sinAltitudes(sky, range)
                // Rule 1: high enough for long enough.
                val threshold = sin(minAltitudeDeg(c.candidate.kind) * DEGREES_TO_RADIANS)
                val run = longestRun(range) { sinAlt[it] >= threshold } ?: return@mapNotNull null
                if (sky.times[run.last] - sky.times[run.first] < MIN_WINDOW) return@mapNotNull null
                val windowStart = if (galaxy) astroStart!! else darkStart
                val windowEnd = if (galaxy) astroEnd!! else darkEnd
                option(c, sky, sinAlt, run, range, windowStart, windowEnd)
            }
        }

        /**
         * Rule 5: with no full darkness only the brightest stars, high at the darkest moment. The
         * dark window becomes the part of the night past civil twilight, or the whole night when
         * the Sun never gets that low.
         */
        fun brightStarOptions(night: NightWindow): List<PickOption> {
            val sky = Sky(grid(night.start, night.end))
            if (sky.times.isEmpty()) return emptyList()
            val sunAlt =
                DoubleArray(sky.times.size) {
                    val t = sky.times[it]
                    altitudeDeg(
                        ephemeris.topocentricPosition(SolarSystemBody.SUN, t, location),
                        t,
                        location,
                    )
                }
            val darkest = sunAlt.indices.minBy { sunAlt[it] }
            val span =
                if (sunAlt[darkest] < CIVIL_TWILIGHT_SUN_ALT_DEG) {
                    runAround(
                        darkest,
                        sky.times.indices,
                    ) { sunAlt[it] < CIVIL_TWILIGHT_SUN_ALT_DEG }
                } else {
                    sky.times.indices
                }
            val threshold = sin(TWILIGHT_STAR_MIN_ALT_DEG * DEGREES_TO_RADIANS)
            return prepared.mapNotNull { c ->
                val magnitude = c.candidate.magnitude
                if (c.candidate.kind != PickKind.STAR) return@mapNotNull null
                if (magnitude == null || magnitude > TWILIGHT_STAR_MAX_MAGNITUDE) {
                    return@mapNotNull null
                }
                val sinAlt = c.sinAltitudes(sky, span)
                if (sinAlt[darkest] < threshold) return@mapNotNull null
                val run = runAround(darkest, span) { sinAlt[it] >= threshold }
                option(c, sky, sinAlt, run, span, sky.times[span.first], sky.times[span.last])
            }
        }

        /** Rules 3 and 4, then the score, for a candidate high enough over [run]. */
        private fun option(
            c: Prepared,
            sky: Sky,
            sinAlt: DoubleArray,
            run: IntRange,
            dark: IntRange,
            darkStart: Instant,
            darkEnd: Instant,
        ): PickOption? {
            val kind = c.candidate.kind
            val galaxy = kind == PickKind.GALAXY_NEBULA
            val middle = (run.first + run.last) / 2
            val moonCos = c.cosToMoon(sky, middle)
            // Rule 3: the Moon allows it.
            if (illumination > GLARE_MIN_LIT && moonCos > COS_NEAR_MOON) return null
            if (galaxy && illumination > GALAXY_MOON_UP_MAX_LIT && sky.moonUpShare(run) > 0.5) {
                return null
            }
            if (galaxy && illumination > GALAXY_MOON_NEAR_MAX_LIT && moonCos > COS_GALAXY_MOON) {
                return null
            }
            // Rule 4: the sky allows it.
            val limit = faintestLimit
            if (c.candidate.needsDarkSky) {
                if (limit != null && limit < DARK_SKY_MIN_LIMIT) return null
                if (illumination > DARK_SKY_MAX_LIT && sky.moonUpShare(run) > 0.0) return null
            }
            val faint = (c.candidate.magnitude ?: Double.POSITIVE_INFINITY) > FAINT_GALAXY_MAGNITUDE
            if (galaxy && faint && limit != null && limit <= BRIGHT_SKY_LIMIT) return null

            val start = sky.times[run.first]
            val end = sky.times[run.last]
            val bestSinAlt = run.maxOf { sinAlt[it] }
            val bestAltitudeDeg = asin(bestSinAlt.coerceIn(-1.0, 1.0)) * RADIANS_TO_DEGREES
            val darkMiddle = darkStart + (darkEnd - darkStart) / 2
            val hoursFromBest = abs((c.transitNear(darkMiddle) - darkMiddle) / 1.hours)
            val season = max(0.0, 1.0 - hoursFromBest / SEASON_HOURS)
            val share = windowShare(end - start, darkEnd - darkStart)

            val peakShower =
                if (kind == PickKind.CONSTELLATION) {
                    peakShowers.firstOrNull { c.candidate.id in it.constellationIds }
                } else {
                    null
                }
            val reasons =
                buildList {
                    if (c.candidate.id == ALGOL_ID) {
                        algolMinimumBetween(start, end)?.let { add(PickReason.AlgolMinimum(it)) }
                    }
                    peakShower?.let { add(PickReason.ShowerRadiant(it)) }
                    if (!galaxy && illumination <= GLARE_MIN_LIT && moonCos > COS_NEAR_MOON) {
                        add(PickReason.NearMoon)
                    }
                    if (hoursFromBest <= AT_BEST_HOURS) add(PickReason.AtItsBest)
                }
            val brightMoon =
                illumination > BRIGHT_MOON_MIN_LIT && sky.moonUpShare(dark) > 0.5
            val reason =
                reasons.maxByOrNull { it.bonus }
                    ?: PickReason.BrightMoon.takeIf { brightMoon }
            val score =
                INTEREST_WEIGHT * c.candidate.interest +
                    ALTITUDE_WEIGHT * bestAltitudeDeg / 90.0 +
                    WINDOW_WEIGHT * share +
                    SEASON_WEIGHT * season +
                    (reason?.bonus ?: 0.0)
            return PickOption(
                candidate = c.candidate,
                window = TimeSpan(start, end),
                bestAltitudeDeg = bestAltitudeDeg,
                meridianTime = c.transitNear(start + (end - start) / 2),
                reason = reason,
                score = score,
                showerPeak = peakShower != null,
            )
        }
    }

    /** Sidereal time and the Moon on a night's sample grid, shared by every candidate. */
    private inner class Sky(val times: List<Instant>) {
        val cosLst = DoubleArray(times.size)
        val sinLst = DoubleArray(times.size)
        val moonUp = BooleanArray(times.size)
        val moonX = DoubleArray(times.size)
        val moonY = DoubleArray(times.size)
        val moonZ = DoubleArray(times.size)

        init {
            times.forEachIndexed { i, t ->
                val lst = meanSiderealTimeDeg(t, location.longitudeDeg) * DEGREES_TO_RADIANS
                cosLst[i] = cos(lst)
                sinLst[i] = sin(lst)
                val moon = ephemeris.topocentricPosition(SolarSystemBody.MOON, t, location)
                moonUp[i] = altitudeDeg(moon, t, location) > 0.0
                val v = moon.toGeocentricVector()
                moonX[i] = v.x
                moonY[i] = v.y
                moonZ[i] = v.z
            }
        }

        fun indicesWithin(
            from: Instant,
            to: Instant,
        ): IntRange {
            val first = times.indexOfFirst { it >= from }
            val last = times.indexOfLast { it <= to }
            return if (first < 0 || last < first) IntRange.EMPTY else first..last
        }

        fun moonUpShare(range: IntRange): Double =
            if (range.isEmpty()) 0.0 else range.count { moonUp[it] }.toDouble() / range.count()
    }

    /** A candidate with its trigonometry worked out once, not once a sample. */
    private inner class Prepared(val candidate: FeaturedCandidate) {
        private val raDeg = candidate.position.raDeg
        private val cosRa = cos(raDeg * DEGREES_TO_RADIANS)
        private val sinRa = sin(raDeg * DEGREES_TO_RADIANS)
        private val cosDec = cos(candidate.position.decDeg * DEGREES_TO_RADIANS)
        private val sinDec = sin(candidate.position.decDeg * DEGREES_TO_RADIANS)
        private val sinLatSinDec = sinLat * sinDec
        private val cosLatCosDec = cosLat * cosDec

        /** sin(altitude) at each sample in [range]; other entries stay 0. */
        fun sinAltitudes(
            sky: Sky,
            range: IntRange,
        ): DoubleArray {
            val out = DoubleArray(sky.times.size)
            for (i in range) {
                // cos(LST − RA), expanded so no trig runs per sample.
                val cosHourAngle = sky.cosLst[i] * cosRa + sky.sinLst[i] * sinRa
                out[i] = sinLatSinDec + cosLatCosDec * cosHourAngle
            }
            return out
        }

        fun cosToMoon(
            sky: Sky,
            i: Int,
        ): Double =
            cosDec * cosRa * sky.moonX[i] + cosDec * sinRa * sky.moonY[i] + sinDec * sky.moonZ[i]

        /** The upper transit nearest [time]. */
        fun transitNear(time: Instant): Instant {
            var hourAngle =
                normalizeDegrees(meanSiderealTimeDeg(time, location.longitudeDeg) - raDeg)
            if (hourAngle > 180.0) hourAngle -= 360.0
            return time - (hourAngle / SIDEREAL_DEG_PER_HOUR).hours
        }
    }
}

/** The window's share of the dark window; a one-sample dark window counts as filled. */
internal fun windowShare(
    window: Duration,
    dark: Duration,
): Double = if (dark.isPositive()) (window / dark).coerceAtMost(1.0) else 1.0

/** Samples every [PICK_SAMPLE_STEP] across [from]..[to], on a grid fixed to the epoch. */
private fun grid(
    from: Instant,
    to: Instant,
): List<Instant> {
    val step = PICK_SAMPLE_STEP.inWholeSeconds
    var first = (from.epochSeconds + step - 1).floorDiv(step) * step
    if (Instant.fromEpochSeconds(first) < from) first += step
    return generateSequence(Instant.fromEpochSeconds(first)) { it + PICK_SAMPLE_STEP }
        .takeWhile { it <= to }
        .toList()
}

/** The first longest run of consecutive indices in [range] where [ok] holds. */
private fun longestRun(
    range: IntRange,
    ok: (Int) -> Boolean,
): IntRange? {
    var best: IntRange? = null
    var start = -1
    for (i in range.first..range.last + 1) {
        val inside = i <= range.last && ok(i)
        if (inside && start < 0) start = i
        if (!inside && start >= 0) {
            if (best == null || i - start > best.last - best.first + 1) best = start until i
            start = -1
        }
    }
    return best
}

/** The run of indices in [range] around [index] where [ok] holds; [ok] must hold at [index]. */
private fun runAround(
    index: Int,
    range: IntRange,
    ok: (Int) -> Boolean,
): IntRange {
    var first = index
    var last = index
    while (first > range.first && ok(first - 1)) first--
    while (last < range.last && ok(last + 1)) last++
    return first..last
}

private fun minAltitudeDeg(kind: PickKind) =
    when (kind) {
        PickKind.STAR, PickKind.CONSTELLATION -> 25.0
        PickKind.CLUSTER, PickKind.GALAXY_NEBULA -> 30.0
    }

private val ALGOL_ID = CelestialObjectId("star/algol")

private val PICK_SAMPLE_STEP = 10.minutes
private val MIN_WINDOW = 60.minutes

private const val TWILIGHT_STAR_MIN_ALT_DEG = 20.0
private const val TWILIGHT_STAR_MAX_MAGNITUDE = 1.5

private const val GLARE_MIN_LIT = 0.5
private val COS_NEAR_MOON = cos(5.0 * DEGREES_TO_RADIANS)
private const val GALAXY_MOON_UP_MAX_LIT = 0.4
private const val GALAXY_MOON_NEAR_MAX_LIT = 0.2
private val COS_GALAXY_MOON = cos(30.0 * DEGREES_TO_RADIANS)
private const val DARK_SKY_MIN_LIMIT = 5.5
private const val DARK_SKY_MAX_LIT = 0.25
private const val FAINT_GALAXY_MAGNITUDE = 5.0
private const val BRIGHT_SKY_LIMIT = 4.5
private const val BRIGHT_MOON_MIN_LIT = 0.6

// §6.4's starting weights; the simulation report is where they get tuned.
private const val INTEREST_WEIGHT = 0.45
private const val ALTITUDE_WEIGHT = 0.2
private const val WINDOW_WEIGHT = 0.15
private const val SEASON_WEIGHT = 0.2
private const val SEASON_HOURS = 6.0
private const val AT_BEST_HOURS = 1.0

private const val SIDEREAL_DEG_PER_HOUR = 360.98564737 / 24.0
