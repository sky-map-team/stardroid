/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.events.NightTimeline
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.TimelineMark
import kotlinx.datetime.Instant

/** Where [t] falls across [widthPx] for [span], clamped to the edges. */
fun timelineX(
    t: Instant,
    span: TimeSpan,
    widthPx: Float,
): Float {
    val length = (span.end - span.start).inWholeMilliseconds
    if (length <= 0) return 0f
    val fraction = (t - span.start).inWholeMilliseconds.toDouble() / length
    return (fraction.coerceIn(0.0, 1.0) * widthPx).toFloat()
}

/** The sentences of the timeline's screen-reader summary, in the platform's language. */
class TimelineSentences(
    val dark: (from: String, to: String) -> String,
    val moonUpAllNight: String,
    val moonUpFrom: (String) -> String,
    val moonUpUntil: (String) -> String,
    val moonUpBetween: (from: String, to: String) -> String,
)

/**
 * The timeline's one-sentence summary, like "Dark from 17:58 to 05:42. Moon up from 21:10.", or
 * null when there is nothing to say. "Dark" is the band's dark stretch (Sun below −18°), as the
 * band's label marks it.
 */
fun timelineDescription(
    timeline: NightTimeline,
    formatTime: (Instant) -> String,
    sentences: TimelineSentences,
): String? {
    val window = timeline.window
    val astroStart = window.astroStart
    val astroEnd = window.astroEnd
    // Dark from noon to noon in a polar night has no span worth a time. Exact equality holds
    // because nightWindow clamps a run reaching the window's ends to those very instants.
    val dark =
        if (astroStart != null && astroEnd != null &&
            !(astroStart == window.start && astroEnd == window.end)
        ) {
            sentences.dark(formatTime(astroStart), formatTime(astroEnd))
        } else {
            null
        }
    // Only the Moon's first time up: a second rise fits only in a long polar window, and one
    // sentence is enough for a screen reader.
    val moonUp = (timeline.moon?.mark as? TimelineMark.Bar)?.spans?.firstOrNull()
    val moon =
        moonUp?.let {
            val rises = it.start > window.start
            val sets = it.end < window.end
            when {
                rises && sets -> sentences.moonUpBetween(formatTime(it.start), formatTime(it.end))
                rises -> sentences.moonUpFrom(formatTime(it.start))
                sets -> sentences.moonUpUntil(formatTime(it.end))
                else -> sentences.moonUpAllNight
            }
        }
    return listOfNotNull(dark, moon).joinToString(" ").ifEmpty { null }
}
