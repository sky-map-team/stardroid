/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.events.NightTimeline
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.TimelineMark
import com.google.android.stardroid.ui.common.formatForLocale
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.tonight_timeline_dark
import com.google.android.stardroid.ui.resources.tonight_timeline_description_dark
import com.google.android.stardroid.ui.resources.tonight_timeline_description_moon_all_night
import com.google.android.stardroid.ui.resources.tonight_timeline_description_moon_between
import com.google.android.stardroid.ui.resources.tonight_timeline_description_moon_from
import com.google.android.stardroid.ui.resources.tonight_timeline_description_moon_until
import com.google.android.stardroid.ui.resources.tonight_timeline_moon
import com.google.android.stardroid.ui.resources.tonight_timeline_moon_sets
import com.google.android.stardroid.ui.resources.tonight_timeline_moon_up
import org.jetbrains.compose.resources.stringResource

private val BAND_HEIGHT = 16.dp
private val LANE_HEIGHT = 22.dp
private val AXIS_HEIGHT = 20.dp
private val LABEL_TO_BAR = 14.dp
private val BAR_HEIGHT = 6.dp
private val POINT_RADIUS = 4.dp
private val TICK_HEIGHT = 4.dp
private const val FAINT_ALPHA = 0.4f
private const val DIM_ALPHA = 0.45f
private const val LAST_BAND_LEVEL = 3f

/** The night timeline (D151 §5.1): everything it draws comes from [timeline] and [labels]. */
@Composable
internal fun TimelineCard(
    timeline: NightTimeline,
    labels: TimelineLabels,
) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val darkWord = stringResource(Res.string.tonight_timeline_dark)
    val moonText =
        labels.moon?.let {
            when (it.phase) {
                MoonPhase.RISES ->
                    formattedStringResource(Res.string.tonight_timeline_moon, it.percent, it.time!!)
                MoonPhase.SETS ->
                    formattedStringResource(
                        Res.string.tonight_timeline_moon_sets,
                        it.percent,
                        it.time!!,
                    )
                MoonPhase.UP_ALL_NIGHT ->
                    formattedStringResource(Res.string.tonight_timeline_moon_up, it.percent)
            }
        }
    val description = labels.describe(sentences())
    val laneCount = (if (timeline.moon != null) 1 else 0) + timeline.lanes.size
    val height = BAND_HEIGHT + LANE_HEIGHT * laneCount + AXIS_HEIGHT
    val spanOf = TimeSpan(timeline.window.start, timeline.window.end)

    val bandColors =
        List(4) { lerp(colors.surfaceBright, colors.surfaceContainerLowest, it / LAST_BAND_LEVEL) }
    val laneColors =
        timeline.lanes.indices.map {
            dotColor(
                labels.lanes.getOrNull(it)?.quality ?: 0.0,
            )
        }
    val textColor = colors.onSurfaceVariant
    val barColor = colors.onSurface
    val dimColor = colors.surfaceContainerLow.copy(alpha = DIM_ALPHA)
    val tickColor = colors.outlineVariant
    val nowColor = colors.onSurface

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainer)
            .padding(12.dp),
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .semantics { contentDescription = description.orEmpty() },
        ) {
            val w = size.width
            val x = { t: kotlinx.datetime.Instant -> timelineX(t, spanOf, w) }
            val style = labelStyle.copy(color = textColor)

            // Sky band.
            timeline.bands.forEach {
                val left = x(it.span.start)
                drawRect(
                    bandColors[it.level.coerceIn(0, 3)],
                    Offset(left, 0f),
                    Size(x(it.span.end) - left, BAND_HEIGHT.toPx()),
                )
            }
            darkLabelCentre(timeline)?.let {
                val layout = measurer.measure(darkWord, style)
                val left =
                    labelStartX(x(it) - layout.size.width / 2f, layout.size.width.toFloat(), w)
                drawText(
                    layout,
                    topLeft = Offset(left, (BAND_HEIGHT.toPx() - layout.size.height) / 2f),
                )
            }

            // Lanes: the Moon first, then the highlights.
            var lane = 0

            fun laneTop() = BAND_HEIGHT.toPx() + LANE_HEIGHT.toPx() * lane
            timeline.moon?.let { moon ->
                val bar = moon.mark as? TimelineMark.Bar
                val alpha = moonAlpha(timeline.moonIllumination)
                bar?.spans?.let { spans ->
                    drawBars(
                        spans,
                        barColor.copy(alpha = alpha),
                        laneTop() + LABEL_TO_BAR.toPx(),
                        x,
                    )
                    moonText?.let {
                        drawLabel(measurer, it, style, x(spans.first().start), laneTop(), w)
                    }
                }
                lane++
            }
            timeline.lanes.forEachIndexed { i, entry ->
                val color = laneColors[i]
                val barTop = laneTop() + LABEL_TO_BAR.toPx()
                val start =
                    when (val mark = entry.mark) {
                        is TimelineMark.Bar -> {
                            drawBars(mark.spans, color.copy(alpha = FAINT_ALPHA), barTop, x)
                            drawBars(mark.strong, color, barTop, x)
                            mark.spans.firstOrNull()?.start
                        }
                        is TimelineMark.Point -> {
                            drawCircle(
                                color,
                                POINT_RADIUS.toPx(),
                                Offset(x(mark.at), barTop + BAR_HEIGHT.toPx() / 2f),
                            )
                            mark.at
                        }
                    }
                val label = labels.lanes.getOrNull(i)?.text.orEmpty()
                start?.let {
                    drawLabel(measurer, label, style.copy(color = color), x(it), laneTop(), w)
                }
                lane++
            }
            val lanesBottom = BAND_HEIGHT.toPx() + LANE_HEIGHT.toPx() * laneCount

            // Hour ticks and labels.
            labels.ticks.forEach {
                val tx = x(it.at)
                drawLine(
                    tickColor,
                    Offset(tx, lanesBottom),
                    Offset(tx, lanesBottom + TICK_HEIGHT.toPx()),
                )
                val layout = measurer.measure(it.label, style)
                val left = labelStartX(tx - layout.size.width / 2f, layout.size.width.toFloat(), w)
                drawText(layout, topLeft = Offset(left, lanesBottom + TICK_HEIGHT.toPx()))
            }

            // Now: only while it is inside the span.
            labels.now?.let {
                val nx = x(it)
                drawRect(
                    dimColor,
                    Offset(0f, BAND_HEIGHT.toPx()),
                    Size(nx, lanesBottom - BAND_HEIGHT.toPx()),
                )
                drawLine(
                    nowColor,
                    Offset(nx, 0f),
                    Offset(nx, lanesBottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect =
                        PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())),
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(
    spans: List<TimeSpan>,
    color: Color,
    top: Float,
    x: (kotlinx.datetime.Instant) -> Float,
) {
    val h = BAR_HEIGHT.toPx()
    spans.forEach {
        val left = x(it.start)
        drawRoundRect(
            color,
            Offset(left, top),
            Size((x(it.end) - left).coerceAtLeast(h), h),
            CornerRadius(h / 2f),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    x: Float,
    top: Float,
    widthPx: Float,
) {
    val layout = measurer.measure(text, style)
    drawText(layout, topLeft = Offset(labelStartX(x, layout.size.width.toFloat(), widthPx), top))
}

@Composable
private fun sentences(): TimelineSentences {
    val dark = stringResource(Res.string.tonight_timeline_description_dark)
    val from = stringResource(Res.string.tonight_timeline_description_moon_from)
    val until = stringResource(Res.string.tonight_timeline_description_moon_until)
    val between = stringResource(Res.string.tonight_timeline_description_moon_between)
    return TimelineSentences(
        dark = { a, b -> formatForLocale(dark, arrayOf(a, b)) },
        moonUpAllNight = stringResource(Res.string.tonight_timeline_description_moon_all_night),
        moonUpFrom = { formatForLocale(from, arrayOf(it)) },
        moonUpUntil = { formatForLocale(until, arrayOf(it)) },
        moonUpBetween = { a, b -> formatForLocale(between, arrayOf(a, b)) },
    )
}
