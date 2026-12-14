/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_scrubber_description
import kotlinx.datetime.Instant
import org.jetbrains.compose.resources.stringResource

/**
 * The draggable track under the player's top row (time-travel.md, Part 2): a thumb at [time]'s
 * place across [window], and a dashed mark where the present falls ([nowFraction], null when it
 * is outside). A press or drag reports a 0..1 fraction to [onScrub]; the release goes to
 * [onScrubEnd] so the caller can recentre the window.
 */
@Composable
fun TimeScrubberTrack(
    window: TimeSpan,
    time: Instant,
    nowFraction: Double?,
    onScrub: (Double) -> Unit,
    onScrubEnd: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(Res.string.time_travel_scrubber_description)
    val scrub by rememberUpdatedState(onScrub)
    val scrubEnd by rememberUpdatedState(onScrubEnd)
    val thumbFraction = ScrubberWindow.clamp(ScrubberWindow.fractionOf(window, time))
    val style =
        TrackStyle(
            trough = colors.surfaceContainerHighest,
            line = colors.outline,
            now = colors.onSurface,
            thumb = colors.primary,
        )
    Canvas(
        modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .height(TRACK_HEIGHT)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent()
                        if (down.type != PointerEventType.Press) continue
                        // The first finger owns the drag; others are ignored until it lifts.
                        val press = down.changes.firstOrNull { it.pressed } ?: continue
                        var fraction =
                            trackFraction(press.position.x, size.width.toFloat(), INSET.toPx())
                        press.consume()
                        try {
                            scrub(fraction)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change =
                                    event.changes.firstOrNull { it.id == press.id } ?: break
                                fraction =
                                    trackFraction(
                                        change.position.x,
                                        size.width.toFloat(),
                                        INSET.toPx(),
                                    )
                                change.consume()
                                // The release position counts too, so the clock is where the
                                // recentre will look.
                                scrub(fraction)
                                if (!change.pressed) break
                            }
                        } finally {
                            // Also on cancellation (the player collapsing mid-drag): the clock
                            // already sits at the drag's end, so treating it as a release is right
                            // and it ends the drag's day snapping.
                            scrubEnd(fraction)
                        }
                    }
                }
            },
    ) {
        drawTrough(style)
        nowFraction?.let { drawNowMark(it, style) }
        drawThumb(thumbFraction, style)
    }
}

private class TrackStyle(
    val trough: Color,
    val line: Color,
    val now: Color,
    val thumb: Color,
)

private fun DrawScope.fractionX(fraction: Double): Float =
    INSET.toPx() + (size.width - 2 * INSET.toPx()) * fraction.toFloat()

private fun DrawScope.troughTop(): Float = (size.height - TROUGH_HEIGHT.toPx()) / 2

private fun DrawScope.drawTrough(style: TrackStyle) {
    val top = troughTop()
    drawRoundRect(
        style.trough,
        topLeft = Offset(0f, top),
        size = Size(size.width, TROUGH_HEIGHT.toPx()),
        cornerRadius = CornerRadius(TROUGH_RADIUS.toPx()),
    )
    drawLine(
        style.line,
        Offset(INSET.toPx(), size.height / 2),
        Offset(size.width - INSET.toPx(), size.height / 2),
        strokeWidth = 1.dp.toPx(),
    )
}

private fun DrawScope.drawNowMark(
    fraction: Double,
    style: TrackStyle,
) {
    val x = fractionX(fraction)
    drawLine(
        style.now,
        Offset(x, troughTop()),
        Offset(x, troughTop() + TROUGH_HEIGHT.toPx()),
        strokeWidth = 1.dp.toPx(),
        pathEffect =
            PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
    )
}

private fun DrawScope.drawThumb(
    fraction: Double,
    style: TrackStyle,
) {
    val x = fractionX(fraction)
    drawLine(
        style.thumb,
        Offset(x, (size.height - THUMB_HEIGHT.toPx()) / 2),
        Offset(x, (size.height + THUMB_HEIGHT.toPx()) / 2),
        strokeWidth = THUMB_WIDTH.toPx(),
    )
    drawCircle(style.thumb, THUMB_KNOB.toPx() / 2, Offset(x, size.height / 2))
}

/** The 0..1 place of pointer [x] across a track [width] px wide with [inset] px of margin. */
internal fun trackFraction(
    x: Float,
    width: Float,
    inset: Float,
): Double {
    val usable = width - 2 * inset
    return if (usable <= 0f) 0.0 else ((x - inset) / usable).toDouble().coerceIn(0.0, 1.0)
}

private val TRACK_HEIGHT = 48.dp
internal val INSET = 12.dp
private val TROUGH_HEIGHT = 28.dp
private val TROUGH_RADIUS = 9.dp
private val THUMB_HEIGHT = 40.dp
private val THUMB_WIDTH = 2.dp
private val THUMB_KNOB = 14.dp
