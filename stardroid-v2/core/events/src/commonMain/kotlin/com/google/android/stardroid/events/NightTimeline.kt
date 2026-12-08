/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.ASTRONOMICAL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.CIVIL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.NAUTICAL_TWILIGHT_SUN_ALT_DEG
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.horizonAltitudeDeg
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

data class TimeSpan(
    val start: Instant,
    val end: Instant,
) {
    operator fun contains(t: Instant): Boolean = t in start..end
}

sealed interface TimelineMark {
    /**
     * Drawn faint over [spans] and solid over [strong]. The Moon's [strong] is empty by design:
     * its lane's alpha comes from [NightTimeline.moonIllumination].
     */
    data class Bar(
        val spans: List<TimeSpan>,
        val strong: List<TimeSpan>,
    ) : TimelineMark

    data class Point(
        val at: Instant,
    ) : TimelineMark
}

data class TimelineLane(
    val objectId: String,
    val mark: TimelineMark,
)

/** [level]: 0 civil twilight, 1 nautical, 2 astronomical, 3 dark. */
data class SkyBand(
    val span: TimeSpan,
    val level: Int,
)

/** The night timeline's model (D151 §5.2); the sheet only draws it. */
data class NightTimeline(
    val window: NightWindow,
    val bands: List<SkyBand>,
    val moon: TimelineLane?,
    val moonIllumination: Double,
    val lanes: List<TimelineLane>,
)

private const val PLANET_LANE_MIN_ALT_DEG = 10.0
private const val RADIANT_LANE_MIN_ALT_DEG = 20.0
private const val MAX_HIGHLIGHT_LANES = 3

private val TIMELINE_STEP = 5.minutes
private val REFINE_TO = 30.seconds

/**
 * Bands, the Moon lane and one lane per highlight across [window]. [objectId] names each
 * highlight's lane (the row's target, which lives above this module). Empty for a midnight sun:
 * the sheet draws no timeline then.
 */
fun nightTimeline(
    window: NightWindow,
    location: LatLong,
    highlights: List<SkyEvent>,
    objectId: (SkyEvent) -> String,
    ephemeris: Ephemeris = KeplerianEphemeris,
): NightTimeline {
    val span = TimeSpan(window.start, window.end)
    val moonIllumination =
        ephemeris.illuminatedFraction(
            SolarSystemBody.MOON,
            window.start + (window.end - window.start) / 2,
        )
    if (window.kind == NightKind.MIDNIGHT_SUN) {
        return NightTimeline(window, emptyList(), null, moonIllumination, emptyList())
    }

    fun bodyAltitude(
        body: SolarSystemBody,
        t: Instant,
    ) = altitudeDeg(ephemeris.topocentricPosition(body, t, location), t, location)

    val sunAltitude = { t: Instant -> bodyAltitude(SolarSystemBody.SUN, t) }
    val bands =
        runs(span) { t -> twilightLevel(sunAltitude(t)) }
            .map { (s, level) -> SkyBand(s, level) }

    val moonSpans =
        spansWhere(span) { t ->
            bodyAltitude(SolarSystemBody.MOON, t) > horizonAltitudeDeg(SolarSystemBody.MOON)
        }
    val moon =
        moonSpans.takeIf { it.isNotEmpty() }?.let {
            TimelineLane(
                SolarSystemIds.idFor(SolarSystemBody.MOON).value,
                TimelineMark.Bar(it, emptyList()),
            )
        }

    // Lazy, so highlights past the cap are never sampled.
    val lanes =
        highlights
            .asSequence()
            .mapNotNull { event ->
                when (event) {
                    is SkyEvent.WellPlacedPlanet -> planetBar(span) { bodyAltitude(event.body, it) }
                    is SkyEvent.SatellitePassTonight ->
                        event.pass.culmination
                            .takeIf { it in span }
                            ?.let { TimelineMark.Point(it) }
                    is SkyEvent.ShowerPeak -> {
                        val up =
                            spansWhere(span) {
                                altitudeDeg(event.shower.radiant, it, location) >
                                    RADIANT_LANE_MIN_ALT_DEG &&
                                    sunAltitude(it) < NAUTICAL_TWILIGHT_SUN_ALT_DEG
                            }
                        // Not a faint-and-strong bar: the whole span is worth watching.
                        TimelineMark.Bar(up, up)
                    }
                    is SkyEvent.MoonPhaseTonight,
                    is SkyEvent.BrightMoon,
                    is SkyEvent.LunarEclipseUpcoming,
                    is SkyEvent.SolarEclipseUpcoming,
                    -> null
                }?.takeUnless { it is TimelineMark.Bar && it.spans.isEmpty() }
                    ?.let { TimelineLane(objectId(event), it) }
            }.take(MAX_HIGHLIGHT_LANES)
            .toList()

    return NightTimeline(window, bands, moon, moonIllumination, lanes)
}

private fun twilightLevel(sunAltitudeDeg: Double): Int =
    when {
        sunAltitudeDeg >= CIVIL_TWILIGHT_SUN_ALT_DEG -> 0
        sunAltitudeDeg >= NAUTICAL_TWILIGHT_SUN_ALT_DEG -> 1
        sunAltitudeDeg >= ASTRONOMICAL_TWILIGHT_SUN_ALT_DEG -> 2
        else -> 3
    }

private enum class PlanetHeight { LOW, FAINT, STRONG }

/** Faint above [PLANET_LANE_MIN_ALT_DEG], solid at or above [WELL_PLACED_MIN_ALT_DEG]. */
private fun planetBar(
    span: TimeSpan,
    altitude: (Instant) -> Double,
): TimelineMark.Bar {
    val heights =
        runs(span) {
            val alt = altitude(it)
            when {
                alt >= WELL_PLACED_MIN_ALT_DEG -> PlanetHeight.STRONG
                alt > PLANET_LANE_MIN_ALT_DEG -> PlanetHeight.FAINT
                else -> PlanetHeight.LOW
            }
        }
    val up =
        heights
            .filter { it.second != PlanetHeight.LOW }
            .map { it.first }
            .fold(emptyList<TimeSpan>()) { joined, next ->
                val last = joined.lastOrNull()
                if (last?.end == next.start) {
                    joined.dropLast(1) + TimeSpan(last.start, next.end)
                } else {
                    joined + next
                }
            }
    return TimelineMark.Bar(
        up,
        heights.filter { it.second == PlanetHeight.STRONG }.map { it.first },
    )
}

private fun spansWhere(
    span: TimeSpan,
    condition: (Instant) -> Boolean,
): List<TimeSpan> = runs(span, condition).filter { it.second }.map { it.first }

/**
 * [span] cut into runs of equal [classify], refined as [nightWindow] refines its times. A run
 * shorter than one step can fall between two samples and be missed.
 */
private fun <T> runs(
    span: TimeSpan,
    classify: (Instant) -> T,
): List<Pair<TimeSpan, T>> {
    if (span.end <= span.start) return emptyList()
    val times =
        generateSequence(span.start) { it + TIMELINE_STEP }
            .takeWhile { it < span.end }
            .toList() + span.end
    val classes = times.map(classify)
    val result = mutableListOf<Pair<TimeSpan, T>>()
    var runStart = span.start
    for (i in 1 until times.size) {
        if (classes[i] == classes[i - 1]) continue
        // Assumes one change per step: a third class mid-step would converge on either edge.
        val change = refine(times[i - 1], times[i]) { classify(it) == classes[i - 1] }
        result += TimeSpan(runStart, change) to classes[i - 1]
        runStart = change
    }
    result += TimeSpan(runStart, span.end) to classes.last()
    return result
}

/** The instant in [from]..[to] where [before] stops holding, found by bisection. */
private fun refine(
    from: Instant,
    to: Instant,
    before: (Instant) -> Boolean,
): Instant {
    var lo = from
    var hi = to
    while (hi - lo > REFINE_TO) {
        val mid = lo + (hi - lo) / 2
        if (before(mid)) lo = mid else hi = mid
    }
    val mid = lo + (hi - lo) / 2
    return Instant.fromEpochSeconds(mid.epochSeconds)
}
