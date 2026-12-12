/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyProjection
import com.google.android.stardroid.render.api.Viewport
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.search_cancel
import com.google.android.stardroid.ui.resources.search_chip_info_description
import com.google.android.stardroid.ui.resources.search_chip_stop_description
import com.google.android.stardroid.ui.resources.search_coordinates_hint
import com.google.android.stardroid.ui.resources.search_go
import com.google.android.stardroid.ui.resources.search_hint
import com.google.android.stardroid.ui.resources.search_label
import com.google.android.stardroid.ui.resources.search_no_results
import com.google.android.stardroid.ui.resources.search_standing_on_earth
import com.google.android.stardroid.ui.resources.search_status_almost_there
import com.google.android.stardroid.ui.resources.search_status_behind
import com.google.android.stardroid.ui.resources.search_status_below_horizon
import com.google.android.stardroid.ui.resources.search_status_down
import com.google.android.stardroid.ui.resources.search_status_down_left
import com.google.android.stardroid.ui.resources.search_status_down_right
import com.google.android.stardroid.ui.resources.search_status_in_view
import com.google.android.stardroid.ui.resources.search_status_left
import com.google.android.stardroid.ui.resources.search_status_right
import com.google.android.stardroid.ui.resources.search_status_up
import com.google.android.stardroid.ui.resources.search_status_up_left
import com.google.android.stardroid.ui.resources.search_status_up_right
import com.google.android.stardroid.ui.resources.search_status_with_angle
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The search overlay, v1's `OverlayManager` in Compose: a 60% dim over the sky, the pulsing
 * crosshair on the target, and — until the target centers — the guide circle with the
 * directional arrow, morphing into an expanding "found" circle over v1's one-second fade.
 *
 * Projects through the same [SkyProjection] as the GL backend (D21); why this is a Canvas
 * rather than a scene layer is in D43.
 */
@Composable
fun SearchOverlay(
    camera: SkyCamera,
    target: SearchTarget,
    nightMode: Boolean,
    found: Boolean,
    modifier: Modifier = Modifier,
) {
    // v1 CrosshairOverlay: intensity = 0.7 + 0.3·sin(2πt), period one second.
    val pulsePhase by rememberInfiniteTransition(label = "crosshairPulse")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(tween(PULSE_PERIOD_MILLIS, easing = LinearEasing)),
            label = "crosshairPulsePhase",
        )
    // v1 SearchHelper: the seeking↔found transition sweeps 0..1 in about a second.
    val transition by animateFloatAsState(
        targetValue = if (found) 1f else 0f,
        animationSpec = tween(TRANSITION_MILLIS, easing = LinearEasing),
        label = "searchFocusTransition",
    )

    Canvas(modifier) {
        // v1 OverlayManager's mDarkQuad: dim the whole sky while searching.
        drawRect(Color.Black.copy(alpha = DIM_ALPHA))
        if (size.width < 1f || size.height < 1f) return@Canvas

        val projection =
            SkyProjection(
                camera,
                Viewport(size.width.roundToInt(), size.height.roundToInt(), density),
            )
        val center = Offset(size.width / 2f, size.height / 2f)
        val focusRadius = min(size.width, size.height) - SearchGeometry.FOCUS_RADIUS_INSET_PX

        projection.worldToScreen(target.direction)?.let { point ->
            val intensity = 0.7f + 0.3f * sin(2f * PI.toFloat() * pulsePhase)
            val color =
                if (nightMode) {
                    Color(intensity, 0f, 0f, CROSSHAIR_ALPHA)
                } else {
                    Color(intensity, intensity, 0f, CROSSHAIR_ALPHA)
                }
            drawCrosshair(Offset(point.xPx, point.yPx), CROSSHAIR_RADIUS_DP.dp.toPx(), color)
        }

        val guideRadius = GUIDE_CIRCLE_FRACTION * focusRadius
        if (transition == 0f) {
            // Seeking: v1's red-near → blue-far tint on the guide circle and arrow.
            val distance =
                SearchGeometry.normalizedSeparation(camera, target.direction).toFloat()
            val color =
                if (nightMode) Color(0.6f, 0f, 0f) else Color(1f - distance, 0f, distance)
            drawCircle(color, guideRadius, center, style = Stroke(RING_STROKE_DP.dp.toPx()))
            val bearingDeg =
                SearchGeometry.screenBearingRad(camera, target.direction) * RADIANS_TO_DEGREES
            rotate(degrees = bearingDeg.toFloat(), pivot = center) {
                drawArrow(center, guideRadius, ARROW_FRACTION * min(size.width, size.height), color)
            }
        } else {
            // Locking on: v1's expanding orange circle (red in night mode), no arrow.
            val color = if (nightMode) Color(1f, 0f, 0f) else Color(1f, 0.5f, 0f)
            val radius = guideRadius + (0.5f * focusRadius - guideRadius) * transition
            drawCircle(
                color.copy(alpha = FOUND_CIRCLE_ALPHA),
                radius,
                center,
                style = Stroke(RING_STROKE_DP.dp.toPx()),
            )
        }
    }
}

/** v1's 40 px crosshair texture as strokes: a ring with four ticks, in dp for today's density. */
private fun DrawScope.drawCrosshair(
    at: Offset,
    radius: Float,
    color: Color,
) {
    val stroke = Stroke(RING_STROKE_DP.dp.toPx())
    drawCircle(color, radius * 0.6f, at, style = stroke)
    for ((dx, dy) in CROSSHAIR_TICK_DIRECTIONS) {
        drawLine(
            color,
            start = Offset(at.x + dx * radius * 0.6f, at.y + dy * radius * 0.6f),
            end = Offset(at.x + dx * radius, at.y + dy * radius),
            strokeWidth = stroke.width,
        )
    }
}

/** A solid triangle just outside the guide circle, pointing +x (the rotation supplies bearing). */
private fun DrawScope.drawArrow(
    center: Offset,
    circleRadius: Float,
    length: Float,
    color: Color,
) {
    val base = center.x + circleRadius + ARROW_GAP_DP.dp.toPx()
    val path =
        Path().apply {
            moveTo(base + length, center.y)
            lineTo(base, center.y - length / 2f)
            lineTo(base, center.y + length / 2f)
            close()
        }
    drawPath(path, color)
}

/**
 * The search chip: what is being looked for and where it is, in words, with ⓘ and ✕. Tapping
 * the body or ⓘ calls [onInfo] (null for a target with no card, which drops both). [compact]
 * keeps only the name once the target has settled in view. Ends only through [onClear].
 */
@Composable
fun SearchChip(
    name: String,
    status: TargetStatus,
    compact: Boolean,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    onInfo: (() -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = CHIP_ALPHA),
        // The translucent colour is not an exact M3 role, so contentColorFor() can't derive a
        // readable foreground. Set it explicitly.
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = CHIP_BORDER_ALPHA)),
        shadowElevation = 4.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = CHIP_MIN_HEIGHT).animateContentSize(),
        ) {
            if (!compact) {
                Canvas(Modifier.padding(start = 14.dp).size(CHIP_GLYPH_SIZE)) {
                    drawCrosshair(center, size.minDimension / 2f, accent)
                }
            }
            Column(
                verticalArrangement = Arrangement.Center,
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .then(
                            if (onInfo != null) Modifier.clickable(onClick = onInfo) else Modifier,
                        )
                        .padding(start = if (compact) 16.dp else 8.dp, end = 4.dp)
                        .heightIn(min = CHIP_MIN_HEIGHT),
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact) {
                    Text(
                        status.text(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onInfo != null) {
                IconButton(onClick = onInfo) {
                    Icon(
                        Icons.Outlined.Info,
                        stringResource(Res.string.search_chip_info_description),
                    )
                }
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Default.Close, stringResource(Res.string.search_chip_stop_description))
            }
        }
    }
}

@Composable
private fun TargetStatus.text(): String {
    val words =
        stringResource(
            when (kind) {
                TargetStatus.Kind.IN_VIEW -> Res.string.search_status_in_view
                TargetStatus.Kind.BELOW_HORIZON -> Res.string.search_status_below_horizon
                TargetStatus.Kind.BEHIND -> Res.string.search_status_behind
                TargetStatus.Kind.UP_LEFT -> Res.string.search_status_up_left
                TargetStatus.Kind.UP_RIGHT -> Res.string.search_status_up_right
                TargetStatus.Kind.DOWN_LEFT -> Res.string.search_status_down_left
                TargetStatus.Kind.DOWN_RIGHT -> Res.string.search_status_down_right
                TargetStatus.Kind.LEFT -> Res.string.search_status_left
                TargetStatus.Kind.RIGHT -> Res.string.search_status_right
                TargetStatus.Kind.UP -> Res.string.search_status_up
                TargetStatus.Kind.DOWN -> Res.string.search_status_down
                TargetStatus.Kind.ALMOST_THERE -> Res.string.search_status_almost_there
            },
        )
    val degrees = separationDeg
    return if (degrees == null) {
        words
    } else {
        formattedStringResource(Res.string.search_status_with_angle, words, degrees)
    }
}

/**
 * True once [inView] has held for [SETTLE_MILLIS], false the moment it drops (or [target]
 * changes; a tracked satellite's moving position is not a new target). Stands in for the ring's "settled" phase until that lands; swap this call for it.
 */
@Composable
fun rememberChipCompact(
    target: String,
    inView: Boolean,
): Boolean {
    var settled by remember(target) { mutableStateOf(false) }
    LaunchedEffect(target, inView) {
        if (inView) {
            delay(SETTLE_MILLIS)
            settled = true
        } else {
            settled = false
        }
    }
    return settled && inView
}

/**
 * The in-app search box: v1's system `SearchView` + `SearchTermsProvider` suggestions folded
 * into one Compose dialog. The as-you-type list doubles as v1's "Did you mean?" dialog; the
 * keyboard's search action is v1's query submit (coordinates first, then names).
 */
@Composable
fun SearchDialog(
    viewModel: SearchViewModel,
    onDismiss: () -> Unit,
) {
    // The field keeps its own text rather than showing the view model's: that StateFlow lags a
    // frame behind the keyboard, and a recomposition in the gap put the cursor back to the start,
    // so on iOS "Mars" could come out as "arsM" (#1104).
    var text by remember { mutableStateOf(viewModel.query.value) }
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val noResults by viewModel.noResults.collectAsStateWithLifecycle()
    val standingOnEarth by viewModel.standingOnEarth.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    // Requesting focus from a LaunchedEffect keyed on SearchDialog itself can fire before the
    // AlertDialog's own subcomposition (it composes text into a separate Popup) has attached
    // this field's focus node, throwing IllegalStateException. Request focus only once the
    // field has actually been placed, when the node is guaranteed to be attached.
    var hasRequestedFocus by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.search_label)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        viewModel.setQuery(it)
                    },
                    placeholder = { Text(stringResource(Res.string.search_hint)) },
                    // RA/Dec entry was invisible before: show the formats under the field.
                    supportingText = {
                        Text(stringResource(Res.string.search_coordinates_hint))
                    },
                    singleLine = true,
                    // Names aren't words: autocorrect would "fix" them as they're typed.
                    keyboardOptions =
                        KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.submit() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onGloballyPositioned {
                                if (!hasRequestedFocus) {
                                    hasRequestedFocus = true
                                    focusRequester.requestFocus()
                                }
                            },
                )
                if (noResults) {
                    Text(
                        stringResource(Res.string.search_no_results),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (standingOnEarth) {
                    Text(
                        stringResource(Res.string.search_standing_on_earth),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                // Not a LazyColumn: on iOS, a lazy list in a dialog crashed Compose as the
                // suggestions changed (#1104). There are at most 20, so laziness buys nothing.
                Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                    suggestions.forEach { hit ->
                        key(hit.id.value) {
                            SuggestionRow(hit, onClick = { viewModel.select(hit) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.submit() }) {
                Text(stringResource(Res.string.search_go))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.search_cancel))
            }
        },
    )
}

@Composable
private fun SuggestionRow(
    hit: SearchHit,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Text(hit.name, style = MaterialTheme.typography.bodyLarge)
        hit.subtext?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The chip's pill: translucent surface, accent border at the mockup's strength. */
private const val CHIP_ALPHA = 0.88f
private const val CHIP_BORDER_ALPHA = 0.45f
private val CHIP_MIN_HEIGHT = 48.dp
private val CHIP_GLYPH_SIZE = 18.dp

/** How long the target stays in view before the chip compacts. */
private const val SETTLE_MILLIS = 2500L

/** v1 OverlayManager: 60% black dim behind the overlay. */
private const val DIM_ALPHA = 0.6f

/** v1 CrosshairOverlay: one-second pulse, fixed 0.7 alpha, 40 px (here dp) across. */
private const val PULSE_PERIOD_MILLIS = 1000
private const val CROSSHAIR_ALPHA = 0.7f
private const val CROSSHAIR_RADIUS_DP = 20
private val CROSSHAIR_TICK_DIRECTIONS = listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)

/** v1 SearchHelper's ±0.001/ms transition factor: a one-second seeking↔found fade. */
private const val TRANSITION_MILLIS = 1000

/** v1 SearchArrow: CIRCLE_SIZE 0.4 of the focus diameter → 0.2 of it as a radius. */
private const val GUIDE_CIRCLE_FRACTION = 0.2f

/** v1 SearchArrow: ARROW_SIZE 0.1 of the short screen side. */
private const val ARROW_FRACTION = 0.1f
private const val ARROW_GAP_DP = 4
private const val RING_STROKE_DP = 3

/** v1 SearchArrow's expandFactor path draws the found circle at 0.7 alpha. */
private const val FOUND_CIRCLE_ALPHA = 0.7f
