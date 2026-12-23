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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.google.android.stardroid.events.NightTimeline
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.TimelineMark
import com.google.android.stardroid.ui.common.formatForLocale
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.tonight_timeline_clouds
import com.google.android.stardroid.ui.resources.tonight_timeline_dark
import com.google.android.stardroid.ui.resources.tonight_timeline_description_dark
import com.google.android.stardroid.ui.resources.tonight_timeline_description_moon_all_night
import com.google.android.stardroid.ui.resources.tonight_timeline_description_moon_between
import com.google.android.stardroid.ui.resources.tonight_timeline_description_moon_from
import com.google.android.stardroid.ui.resources.tonight_timeline_description_moon_until
import com.google.android.stardroid.ui.resources.tonight_timeline_moon
import com.google.android.stardroid.ui.resources.tonight_timeline_moon_sets
import com.google.android.stardroid.ui.resources.tonight_timeline_moon_up
import kotlinx.datetime.Instant
import org.jetbrains.compose.resources.stringResource

private val BAND_HEIGHT = 16.dp
private val CLOUD_CELL_HEIGHT = 8.dp
private val CLOUD_CELL_GAP = 1.dp
private val LANE_HEIGHT = 22.dp

// Between a lane's bar and the next lane's label.
private val LANE_GAP = 2.dp

private val AXIS_HEIGHT = 20.dp
private val LABEL_TO_BAR = 14.dp
private val BAR_HEIGHT = 6.dp
private val POINT_RADIUS = 4.dp
private val TICK_HEIGHT = 4.dp
private val HOUR_LABEL_GAP = 4.dp
private const val FAINT_ALPHA = 0.4f
private const val DIM_ALPHA = 0.45f

/** The night timeline (D151 §5.1): everything it draws comes from [timeline] and [labels]. */
@Composable
internal fun TimelineCard(
    timeline: NightTimeline,
    labels: TimelineLabels,
    // Keeps an empty lane for a pick still being worked out, so the card doesn't grow when it
    // arrives (D151m).
    pickPending: Boolean = false,
    clouds: CloudsState? = null,
    // The forecast in words, for the content description.
    cloudSentence: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val darkWord = stringResource(Res.string.tonight_timeline_dark)
    val moonRises = stringResource(Res.string.tonight_timeline_moon)
    val moonSets = stringResource(Res.string.tonight_timeline_moon_sets)
    val moonUp = stringResource(Res.string.tonight_timeline_moon_up)
    val moonText =
        remember(labels.moon, moonRises, moonSets, moonUp) {
            when (val moon = labels.moon) {
                is MoonLabel.Rises -> formatForLocale(moonRises, arrayOf(moon.percent, moon.time))
                is MoonLabel.Sets -> formatForLocale(moonSets, arrayOf(moon.percent, moon.time))
                is MoonLabel.UpAllNight -> formatForLocale(moonUp, arrayOf(moon.percent))
                null -> null
            }
        }
    val sentences = sentences()
    val description =
        remember(labels, sentences, cloudSentence) {
            listOfNotNull(labels.describe(sentences), cloudSentence)
                .joinToString(" ")
                .ifEmpty { null }
        }
    val cloudHours = (clouds as? CloudsState.Forecast)?.hours.orEmpty()
    val cloudsWord = stringResource(Res.string.tonight_timeline_clouds)
    val cloudLabelHeight =
        with(LocalDensity.current) {
            remember(measurer, cloudsWord, labelStyle) {
                measurer.measure(cloudsWord, labelStyle)
            }.size.height.toDp()
        }
    // Grows with the font, so the label stays off its cells and the lane below.
    val cloudCellTop = max(LABEL_TO_BAR, cloudLabelHeight - LANE_GAP)
    val cloudLane =
        if (cloudHours.isNotEmpty() || clouds == CloudsState.Loading) {
            cloudCellTop + CLOUD_CELL_HEIGHT + LANE_GAP
        } else {
            0.dp
        }
    // Lane order under the clouds: the Moon, the highlights, then the pick.
    val firstHighlight = if (timeline.moon != null) 1 else 0
    val pickIndex = firstHighlight + timeline.lanes.size
    val laneCount = pickIndex + if (timeline.pick != null || pickPending) 1 else 0
    val height = BAND_HEIGHT + cloudLane + LANE_HEIGHT * laneCount + AXIS_HEIGHT
    val span = TimeSpan(timeline.window.start, timeline.window.end)

    val bandColors =
        remember(colors.surfaceBright, colors.surfaceContainerLowest) {
            List(DARK_BAND_LEVEL + 1) {
                val fraction = it / DARK_BAND_LEVEL.toFloat()
                lerp(colors.surfaceBright, colors.surfaceContainerLowest, fraction)
            }
        }
    val laneColors =
        remember(labels.lanes, colors) { labels.lanes.map { colors.dotColor(it.quality) } }
    val textColor = colors.onSurfaceVariant
    val barColor = colors.onSurface
    val dimColor = colors.surfaceContainerLow.copy(alpha = DIM_ALPHA)
    val tickColor = colors.outlineVariant
    val nowColor = colors.onSurface
    val pickColor = colors.secondary
    val cloudColor = colors.onSurfaceVariant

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
                .then(
                    if (description != null) {
                        Modifier.semantics { contentDescription = description }
                    } else {
                        Modifier
                    },
                ),
        ) {
            val w = size.width
            val x = { t: Instant -> timelineX(t, span, w) }
            val style = labelStyle.copy(color = textColor)

            timeline.bands.forEach {
                val left = x(it.span.start)
                drawRect(
                    bandColors[it.level.coerceIn(0, DARK_BAND_LEVEL)],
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

            if (cloudLane > 0.dp) {
                drawLabel(measurer, cloudsWord, style, 0f, BAND_HEIGHT.toPx(), w)
            }
            cloudCells(cloudHours, span, w).forEach {
                drawRect(
                    cloudColor.copy(alpha = it.alpha),
                    Offset(it.left, (BAND_HEIGHT + cloudCellTop).toPx()),
                    Size(
                        (it.right - it.left - CLOUD_CELL_GAP.toPx()).coerceAtLeast(0f),
                        CLOUD_CELL_HEIGHT.toPx(),
                    ),
                )
            }

            fun laneTop(index: Int) = (BAND_HEIGHT + cloudLane).toPx() + LANE_HEIGHT.toPx() * index
            timeline.moon?.let { moon ->
                val bar = moon.mark as? TimelineMark.Bar
                val alpha = moonAlpha(timeline.moonIllumination)
                bar?.spans?.let { spans ->
                    drawBars(
                        spans,
                        barColor.copy(alpha = alpha),
                        laneTop(0) + LABEL_TO_BAR.toPx(),
                        x,
                    )
                    moonText?.let {
                        drawLabel(measurer, it, style, x(spans.first().start), laneTop(0), w)
                    }
                }
            }
            timeline.lanes.forEachIndexed { i, entry ->
                val top = laneTop(firstHighlight + i)
                val color = laneColors[i]
                val barTop = top + LABEL_TO_BAR.toPx()
                val start =
                    when (val mark = entry.mark) {
                        is TimelineMark.Bar -> {
                            drawBars(mark.spans, color.copy(alpha = FAINT_ALPHA), barTop, x)
                            drawBars(mark.strong, color, barTop, x)
                            mark.spans.firstOrNull()?.start
                        }
                        is TimelineMark.Point -> {
                            val radius = POINT_RADIUS.toPx()
                            drawCircle(
                                color,
                                radius,
                                Offset(
                                    x(mark.at).coerceIn(radius, w - radius),
                                    barTop + BAR_HEIGHT.toPx() / 2f,
                                ),
                            )
                            mark.at
                        }
                    }
                val label = labels.lanes[i].text
                start?.let {
                    drawLabel(measurer, label, style.copy(color = color), x(it), top, w)
                }
            }
            timeline.pick?.let { lane ->
                val top = laneTop(pickIndex)
                val spans = (lane.mark as? TimelineMark.Bar)?.spans.orEmpty()
                drawBars(spans, pickColor, top + LABEL_TO_BAR.toPx(), x)
                val label = labels.pick
                val start = spans.firstOrNull()?.start
                if (label != null && start != null) {
                    drawLabel(measurer, label, style.copy(color = pickColor), x(start), top, w)
                }
            }
            val lanesBottom = laneTop(laneCount)

            val hourLabels = labels.ticks.map { measurer.measure(it.label, style) }
            val labelStarts =
                hourLabelStarts(
                    labels.ticks.map { x(it.at) },
                    hourLabels.map { it.size.width.toFloat() },
                    w,
                    HOUR_LABEL_GAP.toPx(),
                )
            labels.ticks.forEachIndexed { i, tick ->
                val tx = x(tick.at)
                drawLine(
                    tickColor,
                    Offset(tx, lanesBottom),
                    Offset(tx, lanesBottom + TICK_HEIGHT.toPx()),
                )
                labelStarts[i]?.let { left ->
                    val topLeft = Offset(left, lanesBottom + TICK_HEIGHT.toPx())
                    drawText(hourLabels[i], topLeft = topLeft)
                }
            }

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

private fun DrawScope.drawBars(
    spans: List<TimeSpan>,
    color: Color,
    top: Float,
    x: (Instant) -> Float,
) {
    val h = BAR_HEIGHT.toPx()
    spans.forEach {
        val width = (x(it.end) - x(it.start)).coerceAtLeast(h)
        // A short bar at the right edge slides in, so it isn't clipped.
        drawRoundRect(
            color,
            Offset(labelStartX(x(it.start), width, size.width), top),
            Size(width, h),
            CornerRadius(h / 2f),
        )
    }
}

private fun DrawScope.drawLabel(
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
