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
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.TimelineMark
import com.google.android.stardroid.events.TonightPick
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.surfaces.targetObjectId
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.minutes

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
    val moon =
        moonUpSpan(timeline)?.let {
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

/** The Moon's first time up across the night, or null when it is down all night. */
fun moonUpSpan(timeline: NightTimeline): TimeSpan? =
    (timeline.moon?.mark as? TimelineMark.Bar)?.spans?.firstOrNull()

/** An hour label under the timeline: [label] is the platform's own hour format. */
data class HourTick(
    val at: Instant,
    val label: String,
)

/** Ticks at every even local hour inside [span], [formatHour] taking the hour 0..23. */
fun hourTicks(
    span: TimeSpan,
    zone: TimeZone,
    formatHour: (Int) -> String,
): List<HourTick> {
    // Walks the span in instants, in half-hour steps so a 30-minute DST shift (Lord Howe) can't
    // skip a local hour.
    val start = span.start.toLocalDateTime(zone)
    val first = LocalDateTime(start.date, LocalTime(start.hour, 0)).toInstant(zone)
    val ticks = mutableListOf<HourTick>()
    var t = first
    while (t <= span.end) {
        val local = t.toLocalDateTime(zone)
        // The autumn change repeats a local hour: one tick for it.
        val repeated = ticks.lastOrNull()?.at?.toLocalDateTime(zone) == local
        if (t >= span.start && local.minute == 0 && local.hour % 2 == 0 && !repeated) {
            ticks += HourTick(t, formatHour(local.hour))
        }
        t += 30.minutes
    }
    return ticks
}

/** The Moon lane's label: how much is lit, and when it rises or sets. */
sealed interface MoonLabel {
    val percent: Int

    data class Rises(
        override val percent: Int,
        val time: String,
    ) : MoonLabel

    data class Sets(
        override val percent: Int,
        val time: String,
    ) : MoonLabel

    data class UpAllNight(
        override val percent: Int,
    ) : MoonLabel
}

/** One highlight lane's label and the quality that picks its row's dot colour. */
data class LaneLabel(
    val text: String,
    val quality: Double,
)

/** Everything the timeline card needs besides the model itself, worded and placed. */
data class TimelineLabels(
    val ticks: List<HourTick>,
    val moon: MoonLabel?,
    /** One per [NightTimeline.lanes] entry, in the same order. */
    val lanes: List<LaneLabel>,
    /** The pick lane's label, its object's name; null when [NightTimeline.pick] is. */
    val pick: String?,
    /** The moment of opening when it is inside the span, else null: no now line, no dimming. */
    val now: Instant?,
    /** The screen-reader sentence, worded by the platform's sentences. */
    val describe: (TimelineSentences) -> String?,
)

fun moonLabel(
    timeline: NightTimeline,
    formatTime: (Instant) -> String,
): MoonLabel? {
    val up = moonUpSpan(timeline) ?: return null
    val window = timeline.window
    val percent = (timeline.moonIllumination * 100).roundToInt()
    return when {
        up.start > window.start -> MoonLabel.Rises(percent, formatTime(up.start))
        up.end < window.end -> MoonLabel.Sets(percent, formatTime(up.end))
        else -> MoonLabel.UpAllNight(percent)
    }
}

/**
 * Labels for the lanes, matched to [highlights] by the object id the lanes were built with.
 * A satellite's reads "Name hh:mm", with the time of its pass.
 */
fun laneLabels(
    timeline: NightTimeline,
    highlights: List<SkyEvent>,
    text: NotificationText,
    formatTime: (Instant) -> String,
): List<LaneLabel> =
    timeline.lanes.map { lane ->
        val event = highlights.firstOrNull { it.targetObjectId == lane.objectId }
        val name = event?.let { text.laneName(it) }.orEmpty()
        val point = lane.mark as? TimelineMark.Point
        LaneLabel(
            if (point != null) "$name ${formatTime(point.at)}".trim() else name,
            event?.quality ?: 0.0,
        )
    }

fun timelineLabels(
    timeline: NightTimeline,
    highlights: List<SkyEvent>,
    now: Instant,
    zone: TimeZone,
    text: NotificationText,
    formatTime: (Instant) -> String,
    formatHour: (Int) -> String,
    pick: TonightPick? = null,
): TimelineLabels {
    val span = TimeSpan(timeline.window.start, timeline.window.end)
    return TimelineLabels(
        ticks = hourTicks(span, zone, formatHour),
        moon = moonLabel(timeline, formatTime),
        lanes = laneLabels(timeline, highlights, text, formatTime),
        pick = pick?.candidate?.name?.takeIf { timeline.pick != null },
        now = now.takeIf { it in span },
        describe = { timelineDescription(timeline, formatTime, it) },
    )
}

/** The darkest sky band level: the Sun below −18°. */
const val DARK_BAND_LEVEL = 3

private const val MOON_ALPHA_MIN = 0.3f
private const val MOON_ALPHA_RANGE = 0.6f

fun moonAlpha(illumination: Double): Float =
    MOON_ALPHA_MIN + MOON_ALPHA_RANGE * illumination.coerceIn(0.0, 1.0).toFloat()

/** The middle of the longest fully dark band, where "Dark" is written; null with none. */
fun darkLabelCentre(timeline: NightTimeline): Instant? =
    timeline.bands
        .filter { it.level == DARK_BAND_LEVEL }
        .maxByOrNull { it.span.end - it.span.start }
        ?.let { it.span.start + (it.span.end - it.span.start) / 2 }

/** Where a label of [textWidthPx] starts: at [x], but pulled left to stay inside [widthPx]. */
fun labelStartX(
    x: Float,
    textWidthPx: Float,
    widthPx: Float,
): Float = x.coerceAtMost(widthPx - textWidthPx).coerceAtLeast(0f)

/**
 * Where each hour label starts, or null for one left out because it would come within [gapPx] of
 * another. [centresPx] are the ticks from the chart's left edge, in ascending order. A label pushed
 * off its tick by either edge gives way to one that isn't; otherwise the earlier one stays.
 */
fun hourLabelStarts(
    centresPx: List<Float>,
    textWidthsPx: List<Float>,
    widthPx: Float,
    gapPx: Float,
): List<Float?> {
    val centred = centresPx.zip(textWidthsPx) { centre, width -> centre - width / 2f }
    val starts = centred.zip(textWidthsPx) { x, width -> labelStartX(x, width, widthPx) }
    val kept = mutableSetOf<Int>()
    val (onTick, pushed) = starts.indices.partition { starts[it] == centred[it] }
    for (i in onTick + pushed) {
        val clear =
            kept.all {
                starts[i] >= starts[it] + textWidthsPx[it] + gapPx ||
                    starts[it] >= starts[i] + textWidthsPx[i] + gapPx
            }
        if (clear) kept += i
    }
    return starts.mapIndexed { i, start -> start.takeIf { i in kept } }
}
