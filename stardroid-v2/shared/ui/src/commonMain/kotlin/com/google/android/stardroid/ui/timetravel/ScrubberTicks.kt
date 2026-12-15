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

/** Ticks are drawn thin but take a touch this wide, centred on the line (Material minimum). */
internal val TICK_TOUCH_WIDTH = 24.dp

/**
 * The tick whose x is nearest [x] and within [tolerance] of it, as an index into [tickXs]; null
 * when none is. Units only have to agree between the three. The earlier tick wins an exact tie.
 */
internal fun tickAt(
    x: Float,
    tickXs: List<Float>,
    tolerance: Float,
): Int? {
    var best: Int? = null
    var bestGap = Float.MAX_VALUE
    tickXs.forEachIndexed { i, tickX ->
        val gap = abs(tickX - x)
        if (gap <= tolerance && gap < bestGap) {
            best = i
            bestGap = gap
        }
    }
    return best
}

/** Where the 0..1 [fraction] of a track [width] px wide with [inset] px of margin falls. */
internal fun fractionToX(
    fraction: Double,
    width: Float,
    inset: Float,
): Float = inset + (width - 2 * inset) * fraction.toFloat()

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
            TimeTravelEvents.ALL.map {
                TimeTravelPreset(
                    it.type,
                    it.timestamp,
                    it.searchTarget,
                )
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
 * full night, rising toward the accent as the sky brightens.
 */
internal fun twilightShades(colors: ColorScheme): Map<SkyBrightness, Color> {
    val dark = colors.surfaceContainerHighest
    return mapOf(
        SkyBrightness.NIGHT to dark,
        SkyBrightness.ASTRONOMICAL to lerp(dark, colors.primary, 0.14f),
        SkyBrightness.NAUTICAL to lerp(dark, colors.primary, 0.28f),
        SkyBrightness.CIVIL to lerp(dark, colors.primary, 0.45f),
        SkyBrightness.DAY to lerp(dark, colors.primary, 0.62f),
    )
}

/** The bands are for this window only, so one still computing draws none of another's. */
internal fun ScrubberOverlayState.forWindow(window: TimeSpan): ScrubberOverlayState? =
    takeIf { it.window == window }
