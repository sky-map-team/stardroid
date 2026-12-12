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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyProjection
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
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The guide ring's state, hoisted so the screen can follow its [phase]: the search chip
 * compacts once the ring has settled on the target (search.md, slice C).
 */
@Stable
class SearchRingState {
    internal var guidance by mutableStateOf(RingGuidance())

    // The frame clock at the last step; time only moves the ring while it animates.
    internal var frameMs by mutableLongStateOf(0L)

    val phase: GuidancePhase get() = guidance.phase
}

/** A fresh ring for each search: key it on [SearchTarget.session]. */
@Composable
fun rememberSearchRingState(session: Int?): SearchRingState =
    remember(session) { SearchRingState() }

/**
 * The search guide (search.md, "Go to"): v1's centre ring and arrow, with no dim. The ring is
 * tinted amber (near) to blue (far), flat red at night, with the angle to the target under it.
 * Once the target is clearly in view the ring flies to it and lands as v1's crosshair, calling
 * [onLanded]; it flies back when the target leaves the screen. [bottomInsetPx] is the strip
 * owned by whatever sits on the bottom edge, where a target counts as hidden.
 *
 * Projects through the same [SkyProjection] as the GL backend (D21); why this is a Canvas
 * rather than a scene layer is in D43.
 */
@Composable
fun SearchOverlay(
    camera: SkyCamera,
    target: SearchTarget,
    nightMode: Boolean,
    state: SearchRingState,
    bottomInsetPx: Int,
    onLanded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    var screen by remember { mutableStateOf(IntSize.Zero) }
    val currentCamera by rememberUpdatedState(camera)
    val currentDirection by rememberUpdatedState(target.direction)
    val currentInset by rememberUpdatedState(bottomInsetPx)
    val currentOnLanded by rememberUpdatedState(onLanded)

    // Steps the ring once per frame while it animates; otherwise only when what it sees
    // changes, so a still ring costs no frames.
    LaunchedEffect(state, density) {
        var stepped: RingInputs? = null
        while (true) {
            if (!state.guidance.isAnimating(state.frameMs)) {
                snapshotFlow { RingInputs(currentCamera, currentDirection, screen, currentInset) }
                    .first { it != stepped }
            }
            withFrameMillis { now ->
                val inputs = RingInputs(currentCamera, currentDirection, screen, currentInset)
                stepped = inputs
                val bounds =
                    GuidanceBounds(screen.width, screen.height, density, inputs.bottomInsetPx)
                val point = SearchGeometry.project(inputs.camera, inputs.direction, bounds)
                val before = state.guidance
                val pose = before.pose(now, screen.width / 2f, screen.height / 2f, point, density)
                val after =
                    before.step(
                        now,
                        SearchGeometry.isClearlyInView(point, bounds),
                        SearchGeometry.isLost(point, bounds),
                        pose,
                    )
                state.guidance = after
                state.frameMs = now
                if (after.phase.onTarget && !before.phase.onTarget) currentOnLanded()
            }
        }
    }

    val separationDeg = SearchGeometry.separationDeg(camera, target.direction)
    val color = ringColor(nightMode, separationDeg)
    val showAngle by remember(state) {
        derivedStateOf { state.guidance.showsAngle(state.frameMs) }
    }

    Box(modifier.onSizeChanged { screen = it }) {
        Canvas(Modifier.matchParentSize()) {
            if (screen.width < 1 || screen.height < 1) return@Canvas
            val bounds = GuidanceBounds(screen.width, screen.height, density, bottomInsetPx)
            val point = SearchGeometry.project(camera, target.direction, bounds)
            val pose =
                state.guidance.pose(
                    state.frameMs,
                    size.width / 2f,
                    size.height / 2f,
                    point,
                    density,
                )
            val bearingDeg =
                SearchGeometry.screenBearingRad(camera, target.direction) * RADIANS_TO_DEGREES
            if (pose.arrowAlpha > 0f) {
                rotate(degrees = bearingDeg.toFloat(), pivot = Offset(pose.x, pose.y)) {
                    drawArrow(pose, color)
                }
            }
            drawRing(pose, color)
        }
        if (showAngle) {
            Text(
                "${separationDeg.roundToInt()}°",
                color = color,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .offset(y = (RingGuidance.RING_RADIUS_DP + ANGLE_LABEL_GAP_DP).dp)
                        .background(
                            if (nightMode) NIGHT_LABEL_BACKGROUND else LABEL_BACKGROUND,
                            RoundedCornerShape(50),
                        ).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

/** What a ring step reads, so a still ring waits for one of them to change. */
private data class RingInputs(
    val camera: SkyCamera,
    val direction: Vector3,
    val size: IntSize,
    val bottomInsetPx: Int,
)

/** Amber near, blue far (the mockup's tint()); flat red at night, as before. */
private fun ringColor(
    nightMode: Boolean,
    separationDeg: Double,
): Color {
    if (nightMode) return NIGHT_RING
    val k = SearchGeometry.tintFraction(separationDeg)
    return Color(
        red = lerp(NEAR_RING.red, FAR_RING.red, k),
        green = lerp(NEAR_RING.green, FAR_RING.green, k),
        blue = lerp(NEAR_RING.blue, FAR_RING.blue, k),
    )
}

// In sRGB, as the mockup's tint() mixes it.
private fun lerp(
    a: Float,
    b: Float,
    t: Float,
) = a + (b - a) * t

/** The ring, with v1's crosshair ticks growing in as it lands, over a soft dark halo. */
private fun DrawScope.drawRing(
    pose: RingPose,
    color: Color,
) {
    val width = RING_STROKE_DP.dp.toPx()
    drawRingStrokes(
        pose,
        HALO.copy(alpha = HALO.alpha * pose.ringAlpha),
        width + HALO_EXTRA_DP.dp.toPx(),
    )
    drawRingStrokes(pose, color.copy(alpha = pose.ringAlpha), width)
}

private fun DrawScope.drawRingStrokes(
    pose: RingPose,
    color: Color,
    width: Float,
) {
    drawCircle(color, pose.radiusPx, Offset(pose.x, pose.y), style = Stroke(width))
    if (pose.ticks <= 0f) return
    val tickColor = color.copy(alpha = color.alpha * pose.ticks)
    for ((dx, dy) in CROSSHAIR_TICK_DIRECTIONS) {
        drawLine(
            tickColor,
            start = Offset(pose.x + dx * pose.radiusPx, pose.y + dy * pose.radiusPx),
            end =
                Offset(
                    pose.x + dx * pose.radiusPx * TICK_REACH,
                    pose.y + dy * pose.radiusPx * TICK_REACH,
                ),
            strokeWidth = width,
        )
    }
}

/** v1's crosshair glyph for the chip: a ring with four ticks. */
private fun DrawScope.drawCrosshair(
    at: Offset,
    radius: Float,
    color: Color,
) {
    val stroke = Stroke(RING_STROKE_DP.dp.toPx())
    drawCircle(color, radius * 0.6f, at, style = stroke)
    for ((dx, dy) in listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)) {
        drawLine(
            color,
            start = Offset(at.x + dx * radius * 0.6f, at.y + dy * radius * 0.6f),
            end = Offset(at.x + dx * radius, at.y + dy * radius),
            strokeWidth = stroke.width,
        )
    }
}

/** The mockup's narrow arrow just outside the ring, pointing +x (the rotation supplies bearing). */
private fun DrawScope.drawArrow(
    pose: RingPose,
    color: Color,
) {
    val base = pose.x + pose.radiusPx + ARROW_GAP_DP.dp.toPx()
    val tip = base + ARROW_LENGTH_DP.dp.toPx()
    val halfWidth = ARROW_HALF_WIDTH_DP.dp.toPx()
    val path =
        Path().apply {
            moveTo(tip, pose.y)
            lineTo(base, pose.y - halfWidth)
            lineTo(base, pose.y + halfWidth)
            close()
        }
    drawPath(
        path,
        HALO.copy(alpha = HALO.alpha * pose.arrowAlpha),
        style = Stroke(HALO_EXTRA_DP.dp.toPx()),
    )
    drawPath(path, color.copy(alpha = pose.arrowAlpha))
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
            modifier = Modifier.animateContentSize(),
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
 * True once [inView] has held for [SETTLE_MILLIS]. [target] is the target's name, so a tracked
 * satellite's moving position doesn't restart it. This is the stand-in for the ring's settled
 * phase: replace it when that lands.
 */
@Composable
fun rememberChipCompact(
    target: String,
    inView: Boolean,
): Boolean {
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(target, inView) {
        settled = false
        if (inView) {
            delay(SETTLE_MILLIS)
            settled = true
        }
    }
    // The effect runs a frame after inView drops; don't compact in that gap.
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

private const val CHIP_ALPHA = 0.88f
private const val CHIP_BORDER_ALPHA = 0.45f
private val CHIP_MIN_HEIGHT = 48.dp
private val CHIP_GLYPH_SIZE = 18.dp

/** How long the target stays in view before the chip compacts. */
private const val SETTLE_MILLIS = 2500L

private val NEAR_RING = Color(255, 212, 137)
private val FAR_RING = Color(96, 168, 255)
private val NIGHT_RING = Color(0.6f, 0f, 0f)

/** A soft dark edge so the ring reads over a bright sky or the camera image. */
private val HALO = Color.Black.copy(alpha = 0.35f)
private const val HALO_EXTRA_DP = 2f

private val LABEL_BACKGROUND = Color(14, 20, 40).copy(alpha = 0.85f)
private val NIGHT_LABEL_BACKGROUND = Color.Black.copy(alpha = 0.85f)
private const val ANGLE_LABEL_GAP_DP = 22f

private const val RING_STROKE_DP = 2.5f
private val CROSSHAIR_TICK_DIRECTIONS = listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)

/** v1's crosshair: ticks run from the ring out to 1.6 times its radius. */
private const val TICK_REACH = 1.6f

/** The mockup's drawArrow: from 6 to 34 dp out from the ring, 18 dp across. */
private const val ARROW_GAP_DP = 6f
private const val ARROW_LENGTH_DP = 28f
private const val ARROW_HALF_WIDTH_DP = 9f
