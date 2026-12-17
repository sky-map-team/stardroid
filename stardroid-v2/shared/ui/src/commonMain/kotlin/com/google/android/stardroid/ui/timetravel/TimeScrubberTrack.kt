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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.events.SkyBrightness
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_scrubber_description
import com.google.android.stardroid.ui.resources.time_travel_scrubber_ticks_hint
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource

/**
 * The draggable track under the player's top row (time-travel.md, Part 2): the twilight bands, the
 * selected object's strip and the event ticks of [overlay] under a thumb at [time]'s place across
 * [window], and a dashed mark where the present falls ([nowFraction], null when it is outside).
 * A press or drag reports a 0..1 fraction to [onScrub]; the release goes to [onScrubEnd] so the
 * caller can recentre the window. A tap on a tick, one that stays within touch slop, goes to
 * [onTickTap] instead of moving the thumb. [selectedObject] is the object [overlay]'s strip was
 * asked for (the ViewModel's `scrubberObject`); a strip for any other is not drawn.
 */
@Composable
fun TimeScrubberTrack(
    window: TimeSpan,
    time: Instant,
    nowFraction: Double?,
    overlay: ScrubberOverlayState,
    selectedObject: CelestialObjectId?,
    zone: TimeZone,
    onScrub: (Double) -> Unit,
    onScrubEnd: (Double) -> Unit,
    onTickTap: (ScrubberTick) -> Unit,
    modifier: Modifier = Modifier,
    // True once a press moves past touch slop, false at its release: a tap, or a slow scrub
    // still within slop, seeks without it.
    onDraggingChange: (Boolean) -> Unit = {},
    // A drag released still moving, in track widths a second (positive forward), after onScrubEnd.
    onFling: (Double) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val baseDescription = stringResource(Res.string.time_travel_scrubber_description)
    val tickHint = stringResource(Res.string.time_travel_scrubber_ticks_hint)
    val scrub by rememberUpdatedState(onScrub)
    val scrubEnd by rememberUpdatedState(onScrubEnd)
    val tickTap by rememberUpdatedState(onTickTap)
    val draggingChange by rememberUpdatedState(onDraggingChange)
    val fling by rememberUpdatedState(onFling)
    // Remembered: a stripped copy made on every clock tick would defeat OverlayLayer's skipping.
    val current =
        remember(overlay, window, selectedObject) { overlay.forTrack(window, selectedObject) }
    val ticks = current?.ticks.orEmpty()
    val currentWindow by rememberUpdatedState(window)
    val currentTicks by rememberUpdatedState(ticks)
    val thumbFraction = ScrubberWindow.clamp(ScrubberWindow.fractionOf(window, time))
    val style =
        remember(colors) {
            TrackStyle(
                trough = colors.surfaceContainerHighest,
                line = colors.outline,
                now = colors.onSurface,
                thumb = colors.primary,
                shades = twilightShades(colors),
                strip = colors.onSurface.copy(alpha = STRIP_ALPHA),
                // The day bands ramp toward secondary too: pick another colour if the ticks
                // (EVENT_TICKS_ENABLED) are turned back on.
                tick = colors.secondary,
            )
        }
    Box(
        modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .height(TRACK_HEIGHT)
            .semantics {
                contentDescription =
                    if (ticks.isEmpty()) baseDescription else "$baseDescription $tickHint"
            },
    ) {
        OverlayLayer(window, current, zone, style)
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitPointerEvent()
                            if (down.type != PointerEventType.Press) continue
                            // The first finger owns the drag; others are ignored until it lifts.
                            val press = down.changes.firstOrNull { it.pressed } ?: continue
                            val width = size.width.toFloat()
                            val inset = INSET.toPx()
                            val tickXs =
                                currentTicks.map {
                                    fractionToX(
                                        ScrubberWindow.fractionOf(currentWindow, it.at),
                                        width,
                                        inset,
                                    )
                                }
                            val hit =
                                tickAt(press.position.x, tickXs, TICK_TOUCH_WIDTH.toPx() / 2)
                            var fraction = trackFraction(press.position.x, width, inset)
                            // A press on a tick waits to learn whether it is a tap or a drag.
                            val tapped = hit?.let { currentTicks[it] }
                            var dragging = hit == null
                            var moved = false
                            var lastMoveMillis = press.uptimeMillis
                            // Set only on a real release, never on cancellation.
                            var flingVelocity: Float? = null
                            val velocity = VelocityTracker()
                            velocity.addPointerInputChange(press)
                            press.consume()
                            try {
                                if (dragging) scrub(fraction)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change =
                                        event.changes.firstOrNull { it.id == press.id } ?: break
                                    fraction = trackFraction(change.position.x, width, inset)
                                    velocity.addPointerInputChange(change)
                                    if (change.position != change.previousPosition) {
                                        lastMoveMillis = change.uptimeMillis
                                    }
                                    if (!moved &&
                                        (change.position - press.position).getDistance() >
                                        viewConfiguration.touchSlop
                                    ) {
                                        moved = true
                                        dragging = true
                                        draggingChange(true)
                                    }
                                    change.consume()
                                    // The release position counts too, so the clock is where the
                                    // recentre will look.
                                    if (dragging) scrub(fraction)
                                    if (!change.pressed) {
                                        if (!dragging && tapped != null) tickTap(tapped)
                                        // A finger held still before lifting is a stop, not a
                                        // fling.
                                        val fresh =
                                            change.uptimeMillis - lastMoveMillis <= STALE_FLING_MS
                                        val trackWidth = width - 2 * inset
                                        if (moved && fresh && trackWidth > 0) {
                                            flingVelocity =
                                                velocity.calculateVelocity().x / trackWidth
                                        }
                                        break
                                    }
                                }
                            } finally {
                                // Also on cancellation (the player collapsing mid-drag): the clock
                                // already sits at the drag's end, so treating it as a release is
                                // right and it ends the drag's day snapping.
                                if (dragging) scrubEnd(fraction)
                                if (moved) draggingChange(false)
                                flingVelocity?.let { fling(it.toDouble()) }
                            }
                        }
                    }
                },
        ) {
            nowFraction?.let { drawNowMark(it, style) }
            drawThumb(thumbFraction, style)
        }
    }
}

/** Its own composable so a clock tick, which changes only the thumb, skips redrawing it. */
@Composable
private fun OverlayLayer(
    window: TimeSpan,
    overlay: ScrubberOverlayState?,
    zone: TimeZone,
    style: TrackStyle,
) {
    Canvas(Modifier.fillMaxSize()) {
        drawTrough(style)
        overlay?.let { drawOverlay(window, it, zone, style) }
    }
}

private class TrackStyle(
    val trough: Color,
    val line: Color,
    val now: Color,
    val thumb: Color,
    val shades: Map<SkyBrightness, Color>,
    val strip: Color,
    val tick: Color,
)

private fun DrawScope.fractionX(fraction: Double): Float =
    fractionToX(fraction, size.width, INSET.toPx())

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

private fun DrawScope.timeX(
    window: TimeSpan,
    time: Instant,
): Float = fractionX(ScrubberWindow.clamp(ScrubberWindow.fractionOf(window, time)))

private fun DrawScope.drawOverlay(
    window: TimeSpan,
    overlay: ScrubberOverlayState,
    zone: TimeZone,
    style: TrackStyle,
) {
    val top = troughTop()
    val height = TROUGH_HEIGHT.toPx()
    val clip =
        Path().apply {
            addRoundRect(
                RoundRect(
                    0f,
                    top,
                    size.width,
                    top + height,
                    CornerRadius(TROUGH_RADIUS.toPx()),
                ),
            )
        }
    clipPath(clip) {
        overlay.bands.forEach { band ->
            val x0 = timeX(window, band.span.start)
            val x1 = timeX(window, band.span.end)
            style.shades[band.level]?.let {
                drawRect(it, Offset(x0, top), Size(x1 - x0, height))
            }
        }
        overlay.dailyBands.forEach { day ->
            val (x0, x1) = dayColumn(window, day.date, zone)
            var y = top
            // Brightest at the top, so a day reads as a column of sky from dusk down to night.
            SkyBrightness.entries.forEach { level ->
                val h = (day.fractions[level] ?: 0.0).toFloat() * height
                style.shades[level]?.let { drawRect(it, Offset(x0, y), Size(x1 - x0, h)) }
                y += h
            }
        }
        val stripHeight = STRIP_HEIGHT.toPx()
        overlay.objectUp.forEach { up ->
            val x0 = timeX(window, up.start)
            val x1 = timeX(window, up.end)
            drawRect(
                style.strip,
                Offset(x0, top + height - stripHeight),
                Size(x1 - x0, stripHeight),
            )
        }
        overlay.dailyDarkHoursUp.forEach { day ->
            val (x0, x1) = dayColumn(window, day.date, zone)
            val h = (day.hours / DARK_HOURS_FULL).toFloat().coerceIn(0f, 1f) * height
            drawRect(style.strip, Offset(x0, top + height - h), Size(x1 - x0, h))
        }
    }
    overlay.ticks.forEach { tick ->
        val x = timeX(window, tick.at)
        drawLine(
            style.tick,
            Offset(x, top),
            Offset(x, top + height),
            strokeWidth = TICK_WIDTH.toPx(),
        )
    }
}

/** The x extent of the local [date], clamped to the track. */
private fun DrawScope.dayColumn(
    window: TimeSpan,
    date: LocalDate,
    zone: TimeZone,
): Pair<Float, Float> {
    val start = date.atTime(0, 0).toTravelInstant(zone)
    val end = date.plus(1, DateTimeUnit.DAY).atTime(0, 0).toTravelInstant(zone)
    return timeX(window, start) to timeX(window, end)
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

/** A finger still this long before lifting ends the drag without a fling (time-travel.md). */
private const val STALE_FLING_MS = 120L

internal val INSET = 12.dp
private val TROUGH_HEIGHT = 28.dp
private val TROUGH_RADIUS = 9.dp
private val THUMB_HEIGHT = 40.dp
private val THUMB_WIDTH = 2.dp
private val THUMB_KNOB = 14.dp
private val STRIP_HEIGHT = 5.dp

/** Starlight rather than a warm hue, which reads as daytime beside the bands. */
private const val STRIP_ALPHA = 0.7f
private val TICK_WIDTH = 1.5.dp

/** The dark hours that fill a day's strip: roughly a long winter night. */
private const val DARK_HOURS_FULL = 12.0
