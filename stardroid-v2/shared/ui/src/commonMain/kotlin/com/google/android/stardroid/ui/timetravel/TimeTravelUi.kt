/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.stardroid.time.TimeTravelClock
import com.google.android.stardroid.ui.common.rememberDateTimeFormatter
import com.google.android.stardroid.ui.map.TimeTravelAnchor
import com.google.android.stardroid.ui.map.scrubChromeAlpha
import com.google.android.stardroid.ui.map.scrubSheetAlpha
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_10minute_speed
import com.google.android.stardroid.ui.resources.time_travel_10minute_speed_back
import com.google.android.stardroid.ui.resources.time_travel_collapse
import com.google.android.stardroid.ui.resources.time_travel_day_speed
import com.google.android.stardroid.ui.resources.time_travel_day_speed_back
import com.google.android.stardroid.ui.resources.time_travel_exit
import com.google.android.stardroid.ui.resources.time_travel_expand
import com.google.android.stardroid.ui.resources.time_travel_hour_speed
import com.google.android.stardroid.ui.resources.time_travel_hour_speed_back
import com.google.android.stardroid.ui.resources.time_travel_jump_action
import com.google.android.stardroid.ui.resources.time_travel_minute_speed
import com.google.android.stardroid.ui.resources.time_travel_minute_speed_back
import com.google.android.stardroid.ui.resources.time_travel_pause
import com.google.android.stardroid.ui.resources.time_travel_pause_description
import com.google.android.stardroid.ui.resources.time_travel_play
import com.google.android.stardroid.ui.resources.time_travel_play_back
import com.google.android.stardroid.ui.resources.time_travel_play_description
import com.google.android.stardroid.ui.resources.time_travel_second_speed
import com.google.android.stardroid.ui.resources.time_travel_second_speed_back
import com.google.android.stardroid.ui.resources.time_travel_stopped
import com.google.android.stardroid.ui.resources.time_travel_week_speed
import com.google.android.stardroid.ui.resources.time_travel_week_speed_back
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.ExperimentalTime

/**
 * The expanded time player, at the bottom of the map while time travel is engaged (v1
 * `time_player_view`; time-travel.md, Part 4): the simulated date/time readout, the playback-rate
 * label, play/pause, the speed pill, the anchor and span pills, the full-width track, and the exit.
 * Travelling state is made unmistakable (UX feedback: the player read as a passive caption):
 * the surface turns `tertiaryContainer` while the clock sweeps, direction glyphs grow with
 * the speed step (v1's `<`/`>` labels), and the readout ticks in with a slide when the rate
 * allows (`readoutAnimates`).
 *
 * Drags that start on it never reach the sky beneath: a Material `Surface` takes the touch.
 *
 * While the track is dragged everything but the readout, the track and its end labels fades and
 * the fill turns see-through, so the sky being scrubbed shows (time-travel.md, "Fade while
 * scrubbing"). [onScrubbingChange] lets the map fade its chrome too.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeTravelPlayer(
    viewModel: TimeTravelViewModel,
    anchor: TimeTravelAnchor,
    anchorSelectable: Boolean,
    onAnchorSelected: (TimeTravelAnchor) -> Unit,
    onCollapse: () -> Unit,
    onOpenJump: () -> Unit,
    onScrubbingChange: (Boolean) -> Unit = {},
) {
    val currentTime by viewModel.currentTime.collectAsStateWithLifecycle()
    val rate by viewModel.rateSecondsPerSecond.collectAsStateWithLifecycle()
    val playRate by viewModel.playRate.collectAsStateWithLifecycle()
    val span by viewModel.span.collectAsStateWithLifecycle()
    val window by viewModel.window.collectAsStateWithLifecycle()
    val nowMark by viewModel.liveNowMark.collectAsStateWithLifecycle()
    val overlay by viewModel.scrubberOverlay.collectAsStateWithLifecycle()
    val selectedObject by viewModel.scrubberObject.collectAsStateWithLifecycle()
    val formatter = rememberDateTimeFormatter()
    val sweeping = rate != 0.0
    val density = LocalDensity.current
    var widestPx by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    val currentOnScrubbingChange by rememberUpdatedState(onScrubbingChange)
    // Clears the map's flag when the player leaves mid-drag (collapse, trip end).
    DisposableEffect(Unit) { onDispose { currentOnScrubbingChange(false) } }
    val chrome by scrubChromeAlpha(scrubbing)
    val fill by scrubSheetAlpha(scrubbing)
    // Solid while scrubbing, so the readout stays legible over the see-through player.
    val readoutBox by animateColorAsState(
        if (scrubbing) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            playerContentColor(sweeping).copy(alpha = READOUT_BOX_ALPHA)
        },
        animationSpec = tween(durationMillis = 120),
        label = "readoutBox",
    )
    val faded = Modifier.graphicsLayer { alpha = chrome }
    val baseColor = playerColor(sweeping)
    Surface(
        color = baseColor.copy(alpha = baseColor.alpha * fill),
        contentColor = playerContentColor(sweeping),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            // The track fills the player, not the screen, and the player never narrows while
            // open: a shorter readout would otherwise move the thumb under a still finger.
            modifier =
                Modifier
                    .widthIn(min = with(density) { widestPx.toDp() })
                    .width(IntrinsicSize.Max)
                    .onSizeChanged { widestPx = maxOf(widestPx, it.width) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The whole column takes the tap, a comfortable target where the box alone is
                // short; the box is what marks it as a control.
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(
                                onClickLabel = stringResource(Res.string.time_travel_jump_action),
                                role = Role.Button,
                                // A second finger mid-drag shouldn't open the sheet.
                                enabled = !scrubbing,
                                onClick = onOpenJump,
                            ).padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
                ) {
                    // The icon leads so it never moves as the date ticks, and stays apart from ✕ and ⌄.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier =
                            Modifier
                                .clip(MaterialTheme.shapes.small)
                                .background(readoutBox)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            Icons.Filled.DateRange,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        ReadoutText(formatter(currentTime), animate = readoutAnimates(rate))
                    }
                    Text(
                        stringResource(rateLabel(rate)),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = faded.padding(start = 8.dp),
                    )
                }
                IconButton(onClick = viewModel::returnToRealTime, modifier = faded) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(Res.string.time_travel_exit),
                    )
                }
                IconButton(onClick = onCollapse, modifier = faded) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(Res.string.time_travel_collapse),
                    )
                }
            }
            // Flowed so the controls wrap on a narrow screen or a large font.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.Center,
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().then(faded),
            ) {
                val playPauseDescription =
                    stringResource(
                        if (sweeping) {
                            Res.string.time_travel_pause_description
                        } else {
                            Res.string.time_travel_play_description
                        },
                    )
                TextButton(
                    onClick = viewModel::togglePlay,
                    modifier = Modifier.semantics { contentDescription = playPauseDescription },
                ) {
                    Text(stringResource(playPauseGlyph(sweeping, playRate)))
                }
                TimeTravelRateControl(
                    rate = if (sweeping) rate else playRate,
                    onSelect = viewModel::setRate,
                )
                TimeTravelAnchorControl(
                    anchor = anchor,
                    selectable = anchorSelectable,
                    onSelect = onAnchorSelected,
                )
            }
            TimeScrubberTrack(
                window = window,
                time = currentTime,
                nowFraction = nowMark,
                overlay = overlay,
                selectedObject = selectedObject,
                zone = remember { TimeZone.currentSystemDefault() },
                onScrub = viewModel::onScrub,
                onScrubEnd = viewModel::onScrubEnd,
                onDraggingChange = {
                    scrubbing = it
                    currentOnScrubbingChange(it)
                },
                onFling = viewModel::onFling,
                onTickTap = { tick ->
                    viewModel.goTo(
                        tick.at,
                        eventKey = eventFor(tick)?.displayNameRes?.key,
                        searchTarget = tick.searchTarget,
                    )
                },
            )
            // Remembered, so the labels skip recomposition on clock ticks. Stale only by a year
            // boundary, which just changes whether a year is shown.
            val today = remember { viewModel.wallTime() }
            TimeScrubberEndLabels(window, span, today) {
                TimeTravelSpanControl(
                    span = span,
                    onSelect = viewModel::setSpan,
                    modifier = faded,
                )
            }
        }
    }
}

/**
 * The date readout. It slides per tick while the clock is slow enough to read, so the motion is
 * visible; at fast rates it swaps at once, since overlapping slides show two dates at a time.
 */
@Composable
private fun ReadoutText(
    readout: String,
    animate: Boolean,
) {
    if (!animate) {
        Text(readout, style = MaterialTheme.typography.titleSmall)
        return
    }
    AnimatedContent(
        targetState = readout,
        transitionSpec = {
            (
                slideInVertically(tween(DATE_TICK_MS)) { it / 2 } +
                    fadeIn(tween(DATE_TICK_MS))
            ).togetherWith(
                slideOutVertically(tween(DATE_TICK_MS)) { -it / 2 } +
                    fadeOut(tween(DATE_TICK_MS)),
            )
        },
        label = "timeTravelDateTicker",
    ) { text ->
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

/** The collapsed player: the simulated time, and a tap to get the controls back. */
@Composable
fun TimeTravelChip(
    viewModel: TimeTravelViewModel,
    onClick: () -> Unit,
) {
    val currentTime by viewModel.currentTime.collectAsStateWithLifecycle()
    val rate by viewModel.rateSecondsPerSecond.collectAsStateWithLifecycle()
    val formatter = rememberDateTimeFormatter()
    val sweeping = rate != 0.0
    Surface(
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize(),
        color = playerColor(sweeping),
        contentColor = playerContentColor(sweeping),
        shape = CircleShape,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        ) {
            if (sweeping) {
                Text(directionGlyphs(rate), style = MaterialTheme.typography.bodySmall)
            }
            Text(formatter(currentTime), style = MaterialTheme.typography.labelLarge)
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = stringResource(Res.string.time_travel_expand),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun playerColor(sweeping: Boolean): Color =
    if (sweeping) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
    }

@Composable
private fun playerContentColor(sweeping: Boolean): Color =
    if (sweeping) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

/** The DatePicker year span — wide enough for historical and far-future sky-watching. */
internal val TIME_TRAVEL_YEAR_RANGE = 1600..3000

/** Persists a picked [Instant] across configuration changes as epoch millis. */
internal val instantSaver =
    Saver<Instant, Long>(
        save = { it.toEpochMilliseconds() },
        restore = { Instant.fromEpochMilliseconds(it) },
    )

/**
 * [LocalDateTime.toInstant] as the kotlinx.datetime.Instant the time-travel API takes, on
 * kotlinx-datetime 0.6 (Android) and the 0.7 compat build (iOS, skymap.DatetimeCompat), whose
 * toInstant returns kotlin.time.Instant. The pickers carry minutes, so milliseconds lose nothing.
 */
@OptIn(ExperimentalTime::class)
internal fun LocalDateTime.toTravelInstant(zone: TimeZone): Instant =
    Instant.fromEpochMilliseconds(toInstant(zone).toEpochMilliseconds())

/** When paused, Play points in the direction the clock will resume. */
internal fun playPauseGlyph(
    sweeping: Boolean,
    playRate: Double,
): StringResource =
    when {
        sweeping -> Res.string.time_travel_pause
        playRate < 0 -> Res.string.time_travel_play_back
        else -> Res.string.time_travel_play
    }

/** The v1 speed-label ladder, keyed by the exact rate constants in [TimeTravelClock]. */
internal fun rateLabel(rateSecondsPerSecond: Double): StringResource =
    when (rateSecondsPerSecond) {
        -TimeTravelClock.SECONDS_PER_WEEK -> Res.string.time_travel_week_speed_back
        -TimeTravelClock.SECONDS_PER_DAY -> Res.string.time_travel_day_speed_back
        -TimeTravelClock.SECONDS_PER_HOUR -> Res.string.time_travel_hour_speed_back
        -TimeTravelClock.SECONDS_PER_10_MINUTES -> Res.string.time_travel_10minute_speed_back
        -TimeTravelClock.SECONDS_PER_MINUTE -> Res.string.time_travel_minute_speed_back
        -1.0 -> Res.string.time_travel_second_speed_back
        1.0 -> Res.string.time_travel_second_speed
        TimeTravelClock.SECONDS_PER_MINUTE -> Res.string.time_travel_minute_speed
        TimeTravelClock.SECONDS_PER_10_MINUTES -> Res.string.time_travel_10minute_speed
        TimeTravelClock.SECONDS_PER_HOUR -> Res.string.time_travel_hour_speed
        TimeTravelClock.SECONDS_PER_DAY -> Res.string.time_travel_day_speed
        TimeTravelClock.SECONDS_PER_WEEK -> Res.string.time_travel_week_speed
        else -> Res.string.time_travel_stopped
    }

private const val READOUT_BOX_ALPHA = 0.12f
