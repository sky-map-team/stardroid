/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.events.SkyBrightness
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.time.TimeTravelEvent
import com.google.android.stardroid.time.TimeTravelEventType
import com.google.android.stardroid.time.TimeTravelEvents
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

/** Ticks are drawn thin but take a touch this wide, centred on the line (WCAG 2.2 AA, 2.5.8). */
internal val TICK_TOUCH_WIDTH = 24.dp

/**
 * The tick whose x is nearest [x] and within its reach, as an index into [tickXs]; null when none
 * is. A tick's reach is [tolerance], capped at a quarter of the gap to its nearest neighbour, so
 * the middle half of any gap still seeks. Ticks at the same x count as one, and the earlier wins.
 * [x], [tickXs] and [tolerance] share one unit.
 */
internal fun tickAt(
    x: Float,
    tickXs: List<Float>,
    tolerance: Float,
): Int? {
    var best: Int? = null
    var bestGap = Float.MAX_VALUE
    tickXs.forEachIndexed { i, tickX ->
        val reach = minOf(tolerance, nearestNeighbourGap(tickXs, i) / 4)
        val gap = abs(tickX - x)
        if (gap <= reach && gap < bestGap) {
            best = i
            bestGap = gap
        }
    }
    return best
}

private fun nearestNeighbourGap(
    xs: List<Float>,
    index: Int,
): Float {
    var nearest = Float.MAX_VALUE
    xs.forEach { other ->
        val gap = abs(other - xs[index])
        if (gap > 0f) nearest = minOf(nearest, gap)
    }
    return nearest
}

/** Where the 0..1 [fraction] of a track [width] px wide with [inset] px of margin falls. */
internal fun fractionToX(
    fraction: Double,
    width: Float,
    inset: Float,
): Float = inset + (width - 2 * inset) * fraction.toFloat()

/**
 * Event ticks are built but off: crowded, and every kind looks alike. With no presets the overlay
 * searches and draws nothing. See "Open" in docs/design/time-travel.md.
 */
private const val EVENT_TICKS_ENABLED = false

/**
 * The track overlay's inputs from the app: the picker's presets (the overlay skips "now"), and
 * [objectRef] to look an object's catalog facts up by id.
 */
fun scrubberOverlaySource(
    objectRef: suspend (CelestialObjectId) -> ScrubberObjectRef?,
    locations: Flow<LatLong>,
    logError: (message: String, cause: Throwable) -> Unit,
): ScrubberOverlaySource =
    ScrubberOverlaySource(
        presets =
            if (EVENT_TICKS_ENABLED) {
                TimeTravelEvents.ALL.map {
                    TimeTravelPreset(
                        it.type,
                        it.timestamp,
                        it.searchTarget,
                    )
                }
            } else {
                emptyList()
            },
        objectRef = objectRef,
        locations = locations,
        logError = logError,
    )

/** The picker entry [tick] came from, so a tap logs the same analytics key as picking it. */
internal fun eventFor(tick: ScrubberTick): TimeTravelEvent? =
    TimeTravelEvents.ALL.firstOrNull {
        it.type == tick.type && (tick.type != TimeTravelEventType.FIXED || it.timestamp == tick.at)
    }

/**
 * Five twilight shades from [colors] alone, night mode's red included: the trough itself for
 * full night, rising toward the sky-blue secondary as the sky brightens. Not the gold primary:
 * day must stand apart from the gold thumb and the light object strip.
 */
internal fun twilightShades(colors: ColorScheme): Map<SkyBrightness, Color> {
    val dark = colors.surfaceContainerHighest
    return mapOf(
        SkyBrightness.NIGHT to dark,
        SkyBrightness.ASTRONOMICAL to lerp(dark, colors.secondary, 0.14f),
        SkyBrightness.NAUTICAL to lerp(dark, colors.secondary, 0.28f),
        SkyBrightness.CIVIL to lerp(dark, colors.secondary, 0.45f),
        SkyBrightness.DAY to lerp(dark, colors.secondary, 0.62f),
    )
}

/**
 * The overlay as the track may draw it: null unless it is for [window], so one still computing
 * draws none of another's; and without the strip unless that is for [selected], so a changed
 * object does not show the last one's up-times while its own compute.
 */
internal fun ScrubberOverlayState.forTrack(
    window: TimeSpan,
    selected: CelestialObjectId?,
): ScrubberOverlayState? =
    takeIf { it.window == window }?.let {
        if (it.objectId == selected) {
            it
        } else {
            it.copy(
                objectUp = emptyList(),
                dailyDarkHoursUp = emptyList(),
            )
        }
    }
