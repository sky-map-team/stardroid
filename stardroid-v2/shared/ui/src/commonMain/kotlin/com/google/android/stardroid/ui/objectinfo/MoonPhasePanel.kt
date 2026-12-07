/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.moon_widget_age
import com.google.android.stardroid.ui.resources.moon_widget_illumination
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

private const val PERCENT = 100f
private const val HALF_TURN = 180f

/** True while the lit limb is the western one in a northern-hemisphere view (lit on the right). */
internal fun LunarPhase.isWaxing(): Boolean =
    when (this) {
        LunarPhase.NEW,
        LunarPhase.WAXING_CRESCENT,
        LunarPhase.FIRST_QUARTER,
        LunarPhase.WAXING_GIBBOUS,
        -> true
        LunarPhase.FULL,
        LunarPhase.WANING_GIBBOUS,
        LunarPhase.LAST_QUARTER,
        LunarPhase.WANING_CRESCENT,
        -> false
    }

/** Half the terminator's width, as a fraction of the radius: 1 at new or full, 0 at quarter. */
internal fun terminatorHalfWidth(litFraction: Float): Float =
    abs(1f - 2f * litFraction.coerceIn(0f, 1f))

/** The Moon's disc: lit as seen from the north, flipped left to right when [mirrored]. */
@Composable
private fun PhaseDisc(
    litFraction: Float,
    waxing: Boolean,
    mirrored: Boolean,
    modifier: Modifier = Modifier,
) {
    val lit = MaterialTheme.colorScheme.onSurface
    val dark = MaterialTheme.colorScheme.surface
    val rim = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val flip = if (mirrored) -1f else 1f
        scale(flip, 1f, pivot = center) { drawDisc(litFraction, waxing, dark, lit, rim) }
    }
}

private fun DrawScope.drawDisc(
    litFraction: Float,
    waxing: Boolean,
    dark: Color,
    lit: Color,
    rim: Color,
) {
    val radius = size.minDimension / 2f
    val disc = Rect(center, radius)
    drawCircle(dark, radius, center)
    drawPath(litPath(disc, litFraction, waxing), lit)
    drawCircle(rim, radius, center, style = Stroke(1.dp.toPx()))
}

/** Lit limb as a half-circle on one side, closed by the terminator's half-ellipse. */
private fun litPath(
    disc: Rect,
    litFraction: Float,
    waxing: Boolean,
): Path {
    val side = if (waxing) 1f else -1f
    val halfWidth = disc.width / 2f * terminatorHalfWidth(litFraction)
    val terminator =
        Rect(disc.center.x - halfWidth, disc.top, disc.center.x + halfWidth, disc.bottom)
    // A crescent's terminator bulges toward the lit side, a gibbous one away from it.
    val crescent = litFraction < 0.5f
    return Path().apply {
        arcTo(disc, -HALF_TURN / 2f, HALF_TURN * side, true)
        arcTo(
            terminator,
            HALF_TURN / 2f,
            if (crescent) -HALF_TURN * side else HALF_TURN * side,
            false,
        )
        close()
    }
}

/** V11: the phase disc, name and day, and an illumination bar, at the top of the Moon's Tonight. */
@Composable
internal fun MoonPhasePanel(
    phase: CardFact.MoonPhase,
    age: CardFact.MoonAge?,
) {
    val percent = phase.illuminationPercent
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PhaseDisc(
            percent / PERCENT,
            phase.phase.isWaxing(),
            phase.mirrored,
            Modifier.size(44.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    stringResource(phase.phase.nameRes()),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f, fill = false),
                )
                age?.let {
                    Text(
                        formattedStringResource(Res.string.moon_widget_age, it.dayOfCycle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            IlluminationBar(percent / PERCENT)
            Text(
                formattedStringResource(Res.string.moon_widget_illumination, percent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun IlluminationBar(fraction: Float) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}
