/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.nightWindow
import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * The scrubber's zoom. [halfWidth] is null for [TONIGHT], whose window is the night itself.
 * [wholeDays] spans are labelled by date rather than time, and a drag snaps to whole days.
 */
enum class ScrubberSpan(
    val halfWidth: Duration?,
    val wholeDays: Boolean = false,
) {
    THREE_HOURS(3.hours),
    TONIGHT(null),
    ONE_DAY(1.days),
    ONE_MONTH(30.days, wholeDays = true),
    ONE_YEAR(365.days, wholeDays = true),
}

object ScrubberWindow {
    val DEFAULT_SPAN = ScrubberSpan.ONE_DAY

    /** A release in the outer tenth at either end moves the window to the new time. */
    const val RECENTRE_EDGE = 0.1

    // TODO(#1584): nightWindow mishandles a time within a few minutes of a rise or set, so probes
    // sit past its 5-minute grid. Drop this and the re-probes once it is fixed.
    private val PROBE_OFFSET = 10.minutes

    // nightWindow refines a crossing to within 30 s, so two finds of one night can differ slightly.
    private val STEP_TOLERANCE = 1.minutes

    /** The window for [span] around [centre]; Tonight is the night containing or after it. */
    fun windowFor(
        centre: Instant,
        span: ScrubberSpan,
        location: LatLong,
        ephemeris: Ephemeris = KeplerianEphemeris,
    ): TimeSpan {
        val half = span.halfWidth ?: return night(tonightAt(centre, location, ephemeris))
        return TimeSpan(centre - half, centre + half)
    }

    // Within a grid step after a rise or set nightWindow can return the night just ended (#1584).
    private fun tonightAt(
        centre: Instant,
        location: LatLong,
        ephemeris: Ephemeris,
    ): NightWindow {
        val found = nightWindow(centre, location, ephemeris)
        return if (found.end <= centre) {
            nightWindow(found.end + PROBE_OFFSET, location, ephemeris)
        } else {
            found
        }
    }

    /**
     * The Tonight window next to [window]: the night after it when [forward], else the one before,
     * with none between. In the midnight sun, which has no nights, it is the 24 hours after or
     * before; in the polar night, the neighbouring noon-to-noon window.
     */
    fun adjacentNight(
        window: TimeSpan,
        forward: Boolean,
        location: LatLong,
        ephemeris: Ephemeris = KeplerianEphemeris,
    ): TimeSpan {
        if (forward) {
            val next = nightWindow(window.end + PROBE_OFFSET, location, ephemeris)
            return stepSpan(next, window, true)
        }
        // A window near the polar-night edge may have the previous one right behind it.
        val just = nightWindow(window.start - PROBE_OFFSET, location, ephemeris)
        if (just.kind == NightKind.MIDNIGHT_SUN || just.start < window.start - STEP_TOLERANCE) {
            return stepSpan(just, window, false)
        }
        // In daylight before this dusk, so that probe found this night: look a day back.
        val before = nightWindow(window.start - 25.hours, location, ephemeris)
        // That may be the night before the previous one, so check for one after it.
        val after = nightWindow(before.end + PROBE_OFFSET, location, ephemeris)
        val previous = if (after.start < window.start - STEP_TOLERANCE) after else before
        return stepSpan(previous, window, false)
    }

    private fun stepSpan(
        found: NightWindow,
        from: TimeSpan,
        forward: Boolean,
    ): TimeSpan =
        when {
            // nightWindow can return an open-ended night overlapping this one; never step back.
            found.kind != NightKind.MIDNIGHT_SUN && forward ->
                TimeSpan(maxOf(found.start, from.end), found.end)
            found.kind != NightKind.MIDNIGHT_SUN ->
                TimeSpan(found.start, minOf(found.end, from.start))
            forward -> TimeSpan(from.end, from.end + 24.hours)
            else -> TimeSpan(from.start - 24.hours, from.start)
        }

    // The midnight sun has no night to bound, so a day centred on the time lets it scroll back.
    private fun night(w: NightWindow): TimeSpan =
        if (w.kind == NightKind.MIDNIGHT_SUN) {
            TimeSpan(w.start - 12.hours, w.start + 12.hours)
        } else {
            TimeSpan(w.start, w.end)
        }

    // NaN: the UI may divide by a zero width before layout.
    fun clamp(fraction: Double): Double = if (fraction.isNaN()) 0.0 else fraction.coerceIn(0.0, 1.0)

    /** The instant at [fraction] of the way across [window], clamped to its ends. */
    fun timeAt(
        window: TimeSpan,
        fraction: Double,
    ): Instant = window.start + (window.end - window.start) * clamp(fraction)

    /** Where [time] sits across [window]: outside [0, 1] when it is off either end. */
    fun fractionOf(
        window: TimeSpan,
        time: Instant,
    ): Double = (time - window.start) / (window.end - window.start)

    /** Whether a release at [fraction] recentres; never for NaN, which is no position at all. */
    fun shouldRecentre(fraction: Double): Boolean =
        !fraction.isNaN() && clamp(fraction).let { it < RECENTRE_EDGE || it > 1.0 - RECENTRE_EDGE }

    /** The present's place across [window], or null when it is not inside. */
    fun nowMark(
        window: TimeSpan,
        wallNow: Instant,
    ): Double? = if (wallNow in window) fractionOf(window, wallNow) else null
}
