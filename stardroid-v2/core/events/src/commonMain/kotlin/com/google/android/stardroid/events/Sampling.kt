/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

// The sampler behind nightWindow and nightTimeline: a 5-minute grid fixed to the epoch, so opens a
// minute apart refine the same crossings.

internal val SAMPLE_STEP = 5.minutes
private val REFINE_TO = 30.seconds

/** The grid point at or before [t]. */
internal fun gridFloor(t: Instant): Instant {
    val step = SAMPLE_STEP.inWholeSeconds
    val seconds = t.epochSeconds
    return Instant.fromEpochSeconds(seconds - seconds.mod(step))
}

/** Runs of equal value among [values] within [from]..[to], each with its value. */
internal fun <T> indexRuns(
    values: List<T>,
    from: Int = 0,
    to: Int = values.lastIndex,
): List<Pair<IntRange, T>> {
    val runs = mutableListOf<Pair<IntRange, T>>()
    var runStart = from
    for (i in from + 1..to) {
        if (values[i] == values[i - 1]) continue
        runs += (runStart until i) to values[runStart]
        runStart = i
    }
    if (from <= to) runs += (runStart..to) to values[runStart]
    return runs
}

/** The instant in [from]..[to] where [before] stops holding, found by bisection. */
internal fun refine(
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
    return lo + (hi - lo) / 2
}

/**
 * [span] cut into runs of equal [classify]: sampled at its ends and on the grid between, each
 * change refined. A run shorter than one step can fall between two samples and be missed.
 */
internal fun <T> runs(
    span: TimeSpan,
    classify: (Instant) -> T,
): List<Pair<TimeSpan, T>> {
    if (span.end <= span.start) return emptyList()
    val times =
        listOf(span.start) +
            generateSequence(gridFloor(span.start) + SAMPLE_STEP) { it + SAMPLE_STEP }
                .takeWhile { it < span.end } +
            span.end
    val classes = times.map(classify)
    val classRuns = indexRuns(classes)
    // Assumes one change per step: a third class mid-step would converge on either edge.
    val changes =
        classRuns.drop(1).map { (run, _) ->
            refine(
                times[run.first - 1],
                times[run.first],
            ) { classify(it) == classes[run.first - 1] }
        }
    val edges = listOf(span.start) + changes + span.end
    return classRuns.mapIndexed { i, (_, value) -> TimeSpan(edges[i], edges[i + 1]) to value }
}

/** The parts of [span] where [condition] holds. */
internal fun spansWhere(
    span: TimeSpan,
    condition: (Instant) -> Boolean,
): List<TimeSpan> = runs(span, condition).filter { it.second }.map { it.first }
