/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.surfaces

import com.google.android.stardroid.astronomy.MoonWidgetModel
import com.google.android.stardroid.astronomy.SunWidgetModel
import com.google.android.stardroid.astronomy.moonWidgetModel
import com.google.android.stardroid.astronomy.sunWidgetModel
import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/** The catalog id the Moon widgets open when tapped. */
const val MOON_OBJECT_ID = "planet/moon"

/** One "rises 17:42" / "sets 03:12" line of the moon widget, for the Moon or the Sun. */
data class RiseSetCrossing(
    val rise: Boolean,
    val time: Instant,
)

/**
 * Rise and set in the order they happen. Each is independently "next after now" (#1067), so
 * listing rise first would put "rises 6:36PM" above a "sets 5:56AM" that comes earlier tonight.
 * Either is missing when it didn't converge (D51), and both without a location.
 */
val MoonWidgetModel.crossingsInOrder: List<RiseSetCrossing>
    get() = crossingsInOrder(riseTime, setTime)

val SunWidgetModel.crossingsInOrder: List<RiseSetCrossing>
    get() = crossingsInOrder(riseTime, setTime)

private fun crossingsInOrder(
    rise: Instant?,
    set: Instant?,
): List<RiseSetCrossing> =
    listOfNotNull(
        rise?.let { RiseSetCrossing(rise = true, time = it) },
        set?.let { RiseSetCrossing(rise = false, time = it) },
    ).sortedBy { it.time }

/** A day length as whole hours and minutes, rounded to the nearest minute. */
fun hoursAndMinutes(length: Duration): Pair<Int, Int> {
    val minutes = length.inWholeSeconds.plus(30).div(60).toInt()
    return minutes / 60 to minutes % 60
}

/** A day length in whole minutes, rounded the same way as [hoursAndMinutes]. */
fun wholeMinutes(length: Duration): Int {
    val (hours, minutes) = hoursAndMinutes(length)
    return hours * 60 + minutes
}

/** A day-length change rounded to whole minutes; the solver is only good to about 30 s. */
fun changeMinutes(change: Duration): Int = (change.inWholeSeconds.toDouble() / 60).roundToInt()

/**
 * How many local calendar days after [now]'s day [time] falls on; negative if before. A widget
 * shows the next crossing, often tomorrow's, and marks it with a compact "+1" rather than a date.
 */
fun dayOffset(
    now: Instant,
    time: Instant,
    zone: TimeZone,
): Int {
    val nowDay = now.toLocalDateTime(zone).date.toEpochDays()
    val timeDay = time.toLocalDateTime(zone).date.toEpochDays()
    return timeDay - nowDay
}

/** One moment of a widget timeline and what the moon widget shows from then on. */
data class MoonWidgetEntry(
    val time: Instant,
    val model: MoonWidgetModel,
    /** For the wide layout's sun column. */
    val sun: SunWidgetModel,
)

/**
 * The moon widget's timeline from [start], one entry per [step] over [span], for an iOS
 * WidgetKit provider to hand over in one go (ios-platform-surfaces.md §6.2). The phase and the
 * rise and set times change slowly, so hourly entries stay accurate, and every entry is computed
 * on the device: precomputed results would go stale while the app goes unopened.
 */
fun moonWidgetTimeline(
    start: Instant,
    location: LatLong?,
    span: Duration = 24.hours,
    step: Duration = 1.hours,
): List<MoonWidgetEntry> {
    require(step.isPositive()) { "step must be positive" }
    val count = (span / step).toInt() + 1
    return List(count) { i ->
        val time = start + step * i
        MoonWidgetEntry(time, moonWidgetModel(time, location), sunWidgetModel(time, location))
    }
}
