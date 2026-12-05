/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.calibration

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.stardroid.sensors.SensorAccuracy
import com.google.android.stardroid.ui.common.topBarWindowInsets
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.compass_button
import com.google.android.stardroid.ui.resources.compass_callout_body
import com.google.android.stardroid.ui.resources.compass_callout_case
import com.google.android.stardroid.ui.resources.compass_callout_indoors
import com.google.android.stardroid.ui.resources.compass_callout_metal
import com.google.android.stardroid.ui.resources.compass_callout_title
import com.google.android.stardroid.ui.resources.compass_done
import com.google.android.stardroid.ui.resources.compass_figure_eight_description
import com.google.android.stardroid.ui.resources.compass_good_body
import com.google.android.stardroid.ui.resources.compass_good_title
import com.google.android.stardroid.ui.resources.compass_level_good
import com.google.android.stardroid.ui.resources.compass_level_no_contact
import com.google.android.stardroid.ui.resources.compass_level_ok
import com.google.android.stardroid.ui.resources.compass_level_poor
import com.google.android.stardroid.ui.resources.compass_level_uncalibrated
import com.google.android.stardroid.ui.resources.compass_level_unknown
import com.google.android.stardroid.ui.resources.compass_nearly_body
import com.google.android.stardroid.ui.resources.compass_nearly_title
import com.google.android.stardroid.ui.resources.compass_phone_reports
import com.google.android.stardroid.ui.resources.compass_watch_how
import com.google.android.stardroid.ui.resources.compass_wave_body
import com.google.android.stardroid.ui.resources.compass_wave_title
import com.google.android.stardroid.ui.resources.diagnostics_sensor_absent
import com.google.android.stardroid.ui.resources.settings_back
import com.google.android.stardroid.ui.theme.documentColors
import com.google.android.stardroid.ui.theme.statusColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The Compass screen (compass-expectations.md C5): a figure-8 demonstration, the calibration
 * level the phone reports on a 4-step meter, what to do about it, and why Good still isn't a
 * promise of accuracy. Only ever opened by the user, so it never closes itself. The host
 * supplies the figure-8 video [demoVideoUrl], as each platform's users are shown their own
 * phones. Back belongs to the host.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompassCalibrationScreen(
    viewModel: CompassCalibrationViewModel,
    nightMode: Boolean,
    demoVideoUrl: String,
    onBack: () -> Unit,
) {
    val accuracy by viewModel.accuracy.collectAsStateWithLifecycle()
    val barTitle = stringResource(Res.string.compass_button)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(barTitle) },
                windowInsets = topBarWindowInsets(barTitle),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.settings_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FigureEight(
                    Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                )
                Reading(viewModel.hasMagnetometer, accuracy, nightMode)
                if (viewModel.hasMagnetometer) Instruction(accuracy, demoVideoUrl)
                AccuracyCallout(nightMode)
                Button(onClick = onBack, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(Res.string.compass_done))
                }
            }
        }
    }
}

/** A phone tracing a figure-8 (a lemniscate of Gerono), side-on to its path. */
@Composable
private fun FigureEight(modifier: Modifier) {
    val description = stringResource(Res.string.compass_figure_eight_description)
    val phase by rememberInfiniteTransition(label = "figure-eight")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(FIGURE_EIGHT_MILLIS, easing = LinearEasing)),
            label = "phase",
        )
    val colors = MaterialTheme.colorScheme
    val track = colors.outline
    val phoneFill = colors.surfaceVariant
    val phoneEdge = colors.primary
    Spacer(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.background)
            .semantics {
                contentDescription = description
                role = Role.Image
            }.drawWithCache {
                // Rebuilt only when the size (or the palette) changes; each frame moves the phone.
                val phoneSize = Size(18.dp.toPx(), 30.dp.toPx())
                val margin = phoneSize.height / 2 + 4.dp.toPx()
                // x spans ±a and y ±a/2, so the height allows twice as much a as the width.
                val a = min(size.width / 2 - margin, (size.height / 2 - margin) * 2)
                val centre = Offset(size.width / 2, size.height / 2)

                fun pointAt(t: Float) = centre + Offset(a * sin(t), a * sin(t) * cos(t))

                val path =
                    Path().apply {
                        for (i in 0..TRACK_SEGMENTS) {
                            val p = pointAt(2 * PI.toFloat() * i / TRACK_SEGMENTS)
                            if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                        }
                        close()
                    }
                val trackStroke =
                    Stroke(
                        width = 2.dp.toPx(),
                        pathEffect =
                            PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx())),
                    )
                val phoneStroke = Stroke(2.dp.toPx())
                val corner = CornerRadius(4.dp.toPx())
                onDrawBehind {
                    drawPath(path, track, style = trackStroke)
                    val t = 2 * PI.toFloat() * phase
                    val at = pointAt(t)
                    val headingDegrees = atan2(a * cos(2 * t), a * cos(t)) * 180 / PI.toFloat()
                    val topLeft = at - Offset(phoneSize.width / 2, phoneSize.height / 2)
                    rotate(headingDegrees, pivot = at) {
                        drawRoundRect(phoneFill, topLeft, phoneSize, corner)
                        drawRoundRect(phoneEdge, topLeft, phoneSize, corner, style = phoneStroke)
                    }
                }
            },
    )
}

/** "Your phone reports", the level in large type, and the 4-step meter. */
@Composable
private fun Reading(
    hasMagnetometer: Boolean,
    accuracy: SensorAccuracy?,
    nightMode: Boolean,
) {
    val status = statusColors(nightMode)
    val label: StringResource
    val color: Color
    if (!hasMagnetometer) {
        label = Res.string.diagnostics_sensor_absent
        color = status.absent
    } else {
        label =
            when (accuracy) {
                SensorAccuracy.HIGH -> Res.string.compass_level_good
                SensorAccuracy.MEDIUM -> Res.string.compass_level_ok
                SensorAccuracy.LOW -> Res.string.compass_level_poor
                SensorAccuracy.UNRELIABLE -> Res.string.compass_level_uncalibrated
                SensorAccuracy.NO_CONTACT -> Res.string.compass_level_no_contact
                null -> Res.string.compass_level_unknown
            }
        color =
            when (accuracy) {
                SensorAccuracy.HIGH -> status.good
                SensorAccuracy.MEDIUM -> status.ok
                SensorAccuracy.LOW -> status.warning
                SensorAccuracy.UNRELIABLE, SensorAccuracy.NO_CONTACT -> status.bad
                null -> status.absent
            }
    }
    val steps = if (hasMagnetometer) meterSteps(accuracy) else 0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.compass_phone_reports),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Text(
                stringResource(label),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Medium,
                color = color,
            )
        }
        // The level above already says all of this to a screen reader.
        Column(
            Modifier.clearAndSetSemantics {},
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MeterRow { i ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (i < steps) color else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                )
            }
            MeterRow { i ->
                Text(
                    stringResource(METER_LABELS[i]),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MeterRow(cell: @Composable (index: Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(METER_LABELS.size) { i -> Box(Modifier.weight(1f)) { cell(i) } }
    }
}

/** How many of the meter's four steps a reading fills. */
internal fun meterSteps(accuracy: SensorAccuracy?): Int =
    when (accuracy) {
        SensorAccuracy.UNRELIABLE -> 1
        SensorAccuracy.LOW -> 2
        SensorAccuracy.MEDIUM -> 3
        SensorAccuracy.HIGH -> 4
        SensorAccuracy.NO_CONTACT, null -> 0
    }

/** What the screen tells the user to do at a level. */
internal enum class CompassInstruction { WAVE, NEARLY, NO_NEED }

/** Good needs nothing, OK is nearly there, and anything less (or unknown) asks for a figure-8. */
internal fun instructionFor(accuracy: SensorAccuracy?): CompassInstruction =
    when (accuracy) {
        SensorAccuracy.HIGH -> CompassInstruction.NO_NEED
        SensorAccuracy.MEDIUM -> CompassInstruction.NEARLY
        SensorAccuracy.LOW, SensorAccuracy.UNRELIABLE, SensorAccuracy.NO_CONTACT, null ->
            CompassInstruction.WAVE
    }

private val METER_LABELS =
    listOf(
        Res.string.compass_level_uncalibrated,
        Res.string.compass_level_poor,
        Res.string.compass_level_ok,
        Res.string.compass_level_good,
    )

/** What to do at this level, plus the demonstration video. */
@Composable
private fun Instruction(
    accuracy: SensorAccuracy?,
    demoVideoUrl: String,
) {
    val (title, body) =
        when (instructionFor(accuracy)) {
            CompassInstruction.NO_NEED ->
                Res.string.compass_good_title to Res.string.compass_good_body
            CompassInstruction.NEARLY ->
                Res.string.compass_nearly_title to Res.string.compass_nearly_body
            CompassInstruction.WAVE -> Res.string.compass_wave_title to Res.string.compass_wave_body
        }
    val linkStyle =
        TextLinkStyles(
            SpanStyle(
                color = MaterialTheme.colorScheme.secondary,
                textDecoration = TextDecoration.Underline,
            ),
        )
    val bodyText = stringResource(body)
    val watchHow = stringResource(Res.string.compass_watch_how)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            buildAnnotatedString {
                append(bodyText)
                append(' ')
                withLink(LinkAnnotation.Url(demoVideoUrl, linkStyle)) { append(watchHow) }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Good doesn't always mean accurate": the hardware sets the accuracy, not Sky Map. */
@Composable
private fun AccuracyCallout(nightMode: Boolean) {
    val colors = documentColors(nightMode)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.calloutBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(Res.string.compass_callout_title),
            style = MaterialTheme.typography.titleSmall,
            color = colors.calloutAccent,
        )
        Text(
            stringResource(Res.string.compass_callout_body),
            style = MaterialTheme.typography.bodyMedium,
        )
        for (cause in CALLOUT_CAUSES) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("•", style = MaterialTheme.typography.bodyMedium, color = colors.calloutAccent)
                Text(stringResource(cause), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val CALLOUT_CAUSES =
    listOf(
        Res.string.compass_callout_case,
        Res.string.compass_callout_metal,
        Res.string.compass_callout_indoors,
    )

/** One lap of the figure-8. */
private const val FIGURE_EIGHT_MILLIS = 4_000

/** Straight segments approximating the drawn track. */
private const val TRACK_SEGMENTS = 96
