/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.asterism_little_dipper
import com.google.android.stardroid.ui.resources.asterism_orion
import com.google.android.stardroid.ui.resources.asterism_pleiades
import com.google.android.stardroid.ui.resources.asterism_scorpius
import com.google.android.stardroid.ui.resources.check_my_sky
import com.google.android.stardroid.ui.resources.check_my_sky_cancel
import com.google.android.stardroid.ui.resources.check_my_sky_diagram
import com.google.android.stardroid.ui.resources.check_my_sky_direction
import com.google.android.stardroid.ui.resources.check_my_sky_group
import com.google.android.stardroid.ui.resources.check_my_sky_none
import com.google.android.stardroid.ui.resources.check_my_sky_prompt
import com.google.android.stardroid.ui.resources.compass_east
import com.google.android.stardroid.ui.resources.compass_north
import com.google.android.stardroid.ui.resources.compass_north_east
import com.google.android.stardroid.ui.resources.compass_north_west
import com.google.android.stardroid.ui.resources.compass_south
import com.google.android.stardroid.ui.resources.compass_south_east
import com.google.android.stardroid.ui.resources.compass_south_west
import com.google.android.stardroid.ui.resources.compass_west
import com.google.android.stardroid.ui.resources.sky_height_halfway
import com.google.android.stardroid.ui.resources.sky_height_high
import com.google.android.stardroid.ui.resources.sky_height_low
import com.google.android.stardroid.ui.resources.sky_height_overhead
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max

/**
 * "Check my sky" (sky-legibility.md §1.5). Knows nothing about the Layers sheet or the presets: it
 * reports the chosen limit through [onChoose] and the caller applies it.
 */
@Composable
internal fun CheckMySkyDialog(
    asterism: SkyCheck.Asterism,
    direction: SkyCheck.Direction,
    onChoose: (Double) -> Unit,
    onDismiss: () -> Unit,
    northDown: Boolean = false,
) {
    val name = stringResource(asterism.id.nameRes())
    val chartDescription = formattedStringResource(Res.string.check_my_sky_diagram, name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.check_my_sky)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    formattedStringResource(Res.string.check_my_sky_prompt, name),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    formattedStringResource(
                        Res.string.check_my_sky_direction,
                        stringResource(direction.compass.nameRes()),
                        stringResource(direction.height.nameRes()),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                AsterismChart(
                    asterism,
                    northDown = northDown,
                    Modifier.fillMaxWidth().aspectRatio(1f).semantics {
                        contentDescription = chartDescription
                    },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (group in asterism.groups) {
                        val letter = groupLetter(group)
                        val label = formattedStringResource(Res.string.check_my_sky_group, letter)
                        FilledTonalButton(
                            onClick = { SkyCheck.limitForGroup(group)?.let(onChoose) },
                            modifier = Modifier.semantics { contentDescription = label },
                        ) { Text(letter) }
                    }
                }
                TextButton(onClick = { onChoose(SkyCheck.NOTHING_LIMIT) }) {
                    Text(stringResource(Res.string.check_my_sky_none))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.check_my_sky_cancel))
            }
        },
    )
}

internal fun groupLetter(group: Int): String = ('A' + group).toString()

private fun SkyCheck.Compass.nameRes() =
    when (this) {
        SkyCheck.Compass.NORTH -> Res.string.compass_north
        SkyCheck.Compass.NORTH_EAST -> Res.string.compass_north_east
        SkyCheck.Compass.EAST -> Res.string.compass_east
        SkyCheck.Compass.SOUTH_EAST -> Res.string.compass_south_east
        SkyCheck.Compass.SOUTH -> Res.string.compass_south
        SkyCheck.Compass.SOUTH_WEST -> Res.string.compass_south_west
        SkyCheck.Compass.WEST -> Res.string.compass_west
        SkyCheck.Compass.NORTH_WEST -> Res.string.compass_north_west
    }

private fun SkyCheck.Height.nameRes() =
    when (this) {
        SkyCheck.Height.LOW -> Res.string.sky_height_low
        SkyCheck.Height.HALFWAY -> Res.string.sky_height_halfway
        SkyCheck.Height.HIGH -> Res.string.sky_height_high
        SkyCheck.Height.OVERHEAD -> Res.string.sky_height_overhead
    }

private fun SkyCheck.AsterismId.nameRes() =
    when (this) {
        SkyCheck.AsterismId.LITTLE_DIPPER -> Res.string.asterism_little_dipper
        SkyCheck.AsterismId.ORION -> Res.string.asterism_orion
        SkyCheck.AsterismId.PLEIADES -> Res.string.asterism_pleiades
        SkyCheck.AsterismId.SCORPIUS -> Res.string.asterism_scorpius
    }

/** Stars at the size and brightness the map draws them, so the chart is what the sky looks like. */
@Composable
private fun AsterismChart(
    asterism: SkyCheck.Asterism,
    northDown: Boolean,
    modifier: Modifier,
) {
    val sky = MaterialTheme.colorScheme.surfaceContainerLowest
    val star = MaterialTheme.colorScheme.onSurface
    val line = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = star)
    Canvas(modifier) {
        drawRect(sky)
        val frame =
            ChartFrame(asterism, northDown = northDown, size.width, size.height, 24.dp.toPx())
        for ((a, b) in asterism.lines) {
            drawLine(
                line,
                frame.offset(asterism.stars[a]),
                frame.offset(asterism.stars[b]),
                strokeWidth = 1.dp.toPx(),
            )
        }
        for (s in asterism.stars) {
            val at = frame.offset(s)
            val radius =
                StellarRamps.starSizeDp(s.magnitude).dp.toPx() * CHART_STAR_SCALE / 2f
            drawCircle(
                star.copy(alpha = StellarRamps.starBrightness(s.magnitude)),
                max(radius, 1.5.dp.toPx()),
                at,
            )
            s.group?.let { drawLetter(measurer, labelStyle, groupLetter(it), at, radius) }
        }
    }
}

private const val CHART_STAR_SCALE = 1.5f

private fun DrawScope.drawLetter(
    measurer: TextMeasurer,
    style: androidx.compose.ui.text.TextStyle,
    letter: String,
    at: Offset,
    radius: Float,
) {
    val text = measurer.measure(letter, style)
    drawText(text, topLeft = Offset(at.x + radius + 3.dp.toPx(), at.y - text.size.height / 2f))
}

/** Fits the stars into the canvas with [margin] to spare and the aspect ratio kept. */
private class ChartFrame(
    asterism: SkyCheck.Asterism,
    private val northDown: Boolean,
    private val width: Float,
    private val height: Float,
    private val margin: Float,
) {
    private val minX = asterism.stars.minOf { it.x }
    private val maxX = asterism.stars.maxOf { it.x }
    private val minY = asterism.stars.minOf { it.y }
    private val maxY = asterism.stars.maxOf { it.y }
    private val scale =
        minOf(
            (width - 2 * margin) / max(maxX - minX, 1e-6),
            (height - 2 * margin) / max(maxY - minY, 1e-6),
        ).toFloat()

    fun offset(star: SkyCheck.Star): Offset {
        val cx = (width - (maxX - minX).toFloat() * scale) / 2f
        val cy = (height - (maxY - minY).toFloat() * scale) / 2f
        // East is left and north is up, so x grows rightwards and y is flipped; north down turns
        // the chart half way round, which flips both.
        val dx = (if (northDown) maxX - star.x else star.x - minX).toFloat() * scale
        val dy = (if (northDown) star.y - minY else maxY - star.y).toFloat() * scale
        return Offset(cx + dx, cy + dy)
    }
}
