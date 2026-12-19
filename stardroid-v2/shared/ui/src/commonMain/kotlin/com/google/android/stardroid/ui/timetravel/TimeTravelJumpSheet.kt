/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.time.TimeTravelEvent
import com.google.android.stardroid.time.TimeTravelEventType
import com.google.android.stardroid.time.TimeTravelEvents
import com.google.android.stardroid.ui.common.formattedStringResource
import com.google.android.stardroid.ui.common.rememberDateFormatter
import com.google.android.stardroid.ui.common.rememberDateTimeFormatter
import com.google.android.stardroid.ui.common.rememberIs24HourClock
import com.google.android.stardroid.ui.common.rememberTimeFormatter
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ic_time_travel
import com.google.android.stardroid.ui.resources.sun_wont_set_message
import com.google.android.stardroid.ui.resources.time_travel_cancel
import com.google.android.stardroid.ui.resources.time_travel_event_unavailable
import com.google.android.stardroid.ui.resources.time_travel_go
import com.google.android.stardroid.ui.resources.time_travel_group_coming_up
import com.google.android.stardroid.ui.resources.time_travel_group_past
import com.google.android.stardroid.ui.resources.time_travel_group_tonight
import com.google.android.stardroid.ui.resources.time_travel_in_days
import com.google.android.stardroid.ui.resources.time_travel_in_hours
import com.google.android.stardroid.ui.resources.time_travel_in_minutes
import com.google.android.stardroid.ui.resources.time_travel_jump_title
import com.google.android.stardroid.ui.resources.time_travel_ok
import com.google.android.stardroid.ui.resources.time_travel_pick_date
import com.google.android.stardroid.ui.resources.time_travel_pick_time
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

/** The sheet's event groups, in the order shown (time-travel.md, Part 5). */
internal enum class JumpGroup(
    val title: StringResource,
) {
    TONIGHT(Res.string.time_travel_group_tonight),
    COMING_UP(Res.string.time_travel_group_coming_up),
    PAST(Res.string.time_travel_group_past),
}

internal fun jumpGroup(
    event: TimeTravelEvent,
    wallNow: Instant,
): JumpGroup =
    when (event.type) {
        TimeTravelEventType.NOW,
        TimeTravelEventType.NEXT_SUNSET,
        TimeTravelEventType.NEXT_SUNRISE,
        -> JumpGroup.TONIGHT
        TimeTravelEventType.FIXED ->
            if (event.isPastAt(wallNow)) JumpGroup.PAST else JumpGroup.COMING_UP
        TimeTravelEventType.NEXT_FULL_MOON,
        TimeTravelEventType.NEXT_NEW_MOON,
        TimeTravelEventType.NEXT_LUNAR_ECLIPSE,
        TimeTravelEventType.NEXT_SOLAR_ECLIPSE,
        TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK,
        -> JumpGroup.COMING_UP
    }

/** [events] by [JumpGroup], keeping their order within a group and leaving out empty groups. */
internal fun jumpGroups(
    events: List<TimeTravelEvent>,
    wallNow: Instant,
): List<Pair<JumpGroup, List<TimeTravelEvent>>> =
    JumpGroup.entries
        .map { group -> group to events.filter { jumpGroup(it, wallNow) == group } }
        .filter { (_, members) -> members.isNotEmpty() }

/** How far ahead a computed event is: minutes under an hour, hours under two days, else days. */
internal sealed interface TimeAway {
    data class Minutes(
        val minutes: Int,
    ) : TimeAway

    data class Hours(
        val hours: Int,
    ) : TimeAway

    data class Days(
        val days: Int,
    ) : TimeAway
}

internal fun timeAway(ahead: Duration): TimeAway =
    when {
        ahead < 1.hours -> TimeAway.Minutes(maxOf(1, (ahead / 1.minutes).roundToInt()))
        ahead < 48.hours -> TimeAway.Hours((ahead / 1.hours).roundToInt())
        else -> TimeAway.Days((ahead / 1.days).roundToInt())
    }

/** [events] soonest first by [timeOf], with Now kept at the top and those with no time last. */
internal fun inTimeOrder(
    events: List<TimeTravelEvent>,
    timeOf: (TimeTravelEvent) -> Instant?,
): List<TimeTravelEvent> {
    val (now, rest) = events.partition { it.type == TimeTravelEventType.NOW }
    return now + rest.sortedWith(compareBy(nullsLast()) { timeOf(it) })
}

private sealed interface Resolution {
    data object Unresolved : Resolution

    data class Resolved(
        val destination: TimeTravelDestination,
    ) : Resolution
}

/**
 * The one place to jump to a time, opened from the player's readout (time-travel.md, Part 5).
 * The date and time are staged behind Go; an event is a whole destination, so it jumps at once.
 *
 * ExperimentalTime: `atStartOfDayIn` returns kotlin.time.Instant under the iOS compat build of
 * kotlinx-datetime (skymap.DatetimeCompat).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalTime::class)
@Composable
fun TimeTravelJumpSheet(
    viewModel: TimeTravelViewModel,
    onDismiss: () -> Unit,
) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val formatter = rememberDateTimeFormatter()
    // Taken once: the rows' "in 5 h" and their destinations are both measured from it.
    val from = rememberSaveable(saver = instantSaver) { viewModel.pickerSeed() }
    val wallNow = remember { viewModel.wallTime() }
    // Read here, on the main thread; every row searches from the same place.
    val context = remember { viewModel.resolveContext() }
    val groups = remember(wallNow) { jumpGroups(TimeTravelEvents.ALL, wallNow) }
    // Searched off the main thread, as eclipses can take a while; an event is absent until done.
    // The map is written back on the main thread, so rows finishing together lose nothing.
    val resolutions by produceState(emptyMap<TimeTravelEvent, Resolution>(), from, context) {
        coroutineScope {
            for (event in TimeTravelEvents.ALL) {
                launch {
                    val resolution =
                        withContext(Dispatchers.Default) {
                            viewModel.resolveDestination(
                                event.type,
                                event.timestamp,
                                event.searchTarget,
                                from,
                                context,
                            )
                        }?.let(Resolution::Resolved) ?: Resolution.Unresolved
                    value = value + (event to resolution)
                }
            }
        }
    }
    var target by rememberSaveable(stateSaver = instantSaver) { mutableStateOf(from) }
    val dateFormatter = rememberDateFormatter()
    val timeFormatter = rememberTimeFormatter()
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    fun jump(
        time: Instant,
        eventKey: String? = null,
        searchTarget: CelestialObjectId? = null,
    ) {
        viewModel.goTo(time, eventKey = eventKey, searchTarget = searchTarget)
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Text(
                stringResource(Res.string.time_travel_jump_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            // Flowed: long translations (e.g. Greek) can outgrow the width side by side.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                PickerButton(
                    label = stringResource(Res.string.time_travel_pick_date),
                    value = dateFormatter(target),
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    onClick = { showDatePicker = true },
                )
                PickerButton(
                    label = stringResource(Res.string.time_travel_pick_time),
                    value = timeFormatter(target),
                    icon = {
                        Icon(
                            painterResource(Res.drawable.ic_time_travel),
                            contentDescription = null,
                        )
                    },
                    onClick = { showTimePicker = true },
                )
                // Off until something changed: Go would land where the clock already is.
                Button(onClick = { jump(target) }, enabled = target != from) {
                    Text(stringResource(Res.string.time_travel_go))
                }
            }
            for ((group, listed) in groups) {
                // Tonight sorts by time once all of it is in, so its rows move at most once.
                val events =
                    if (group == JumpGroup.TONIGHT && listed.all { it in resolutions }) {
                        inTimeOrder(listed) {
                            (resolutions[it] as? Resolution.Resolved)?.destination?.time
                        }
                    } else {
                        listed
                    }
                Text(
                    stringResource(group.title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                )
                for (event in events) {
                    EventRow(event, resolutions[event], from, formatter) { destination ->
                        // Now is the wall clock at the tap, not when the sheet opened.
                        val time =
                            if (event.type == TimeTravelEventType.NOW) {
                                viewModel.wallTime()
                            } else {
                                destination.time
                            }
                        // The resource entry name keys the analytics funnel; it is
                        // locale-independent, unlike the display string.
                        jump(time, event.displayNameRes.key, destination.searchTarget)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        // The picker works in UTC epoch-day millis. Seeded with the local date at midnight UTC so
        // it highlights the local day, not the UTC day (they can differ near midnight); the pick
        // keeps the local time of day the clock is at.
        val initialMillis =
            target
                .toLocalDateTime(zone)
                .date
                .atStartOfDayIn(TimeZone.UTC)
                .toEpochMilliseconds()
        val pickerState =
            rememberDatePickerState(
                initialSelectedDateMillis = initialMillis,
                // The default 1900..2100 is too narrow for a planetarium.
                yearRange = TIME_TRAVEL_YEAR_RANGE,
            )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDatePicker = false
                        pickerState.selectedDateMillis?.let { millis ->
                            val date =
                                Instant
                                    .fromEpochMilliseconds(millis)
                                    .toLocalDateTime(TimeZone.UTC)
                                    .date
                            val time = target.toLocalDateTime(zone).time
                            target = LocalDateTime(date, time).toTravelInstant(zone)
                        }
                    },
                ) { Text(stringResource(Res.string.time_travel_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(Res.string.time_travel_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val local = target.toLocalDateTime(zone)
        val is24Hour = rememberIs24HourClock()
        val pickerState =
            rememberTimePickerState(
                initialHour = local.hour,
                initialMinute = local.minute,
                is24Hour = is24Hour,
            )
        AlertDialog(
            // Wrap the wide M3 TimePicker so it isn't clipped inside the dialog's default width.
            modifier = Modifier.width(IntrinsicSize.Min),
            onDismissRequest = { showTimePicker = false },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTimePicker = false
                        val time = LocalTime(pickerState.hour, pickerState.minute)
                        target = LocalDateTime(local.date, time).toTravelInstant(zone)
                    },
                ) { Text(stringResource(Res.string.time_travel_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(Res.string.time_travel_cancel))
                }
            },
        )
    }
}

/**
 * A date or time button showing the destination's [value]; [label] ("Set date") leads what a
 * screen reader says, since the visible text alone does not say what tapping it does.
 */
@Composable
private fun PickerButton(
    label: String,
    value: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        modifier =
            Modifier.semantics(
                mergeDescendants = true,
            ) { contentDescription = "$label, $value" },
    ) {
        Box(Modifier.size(ButtonDefaults.IconSize)) { icon() }
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(value)
    }
}

/**
 * One event: greyed and untappable while [resolution] is null (still resolving), and for good,
 * with the reason, when there is nothing to go to.
 */
@Composable
private fun EventRow(
    event: TimeTravelEvent,
    resolution: Resolution?,
    from: Instant,
    formatter: (Instant) -> String,
    onPick: (TimeTravelDestination) -> Unit,
) {
    val resolved = resolution as? Resolution.Resolved
    val supporting: String? =
        when (val r = resolution) {
            null -> null
            Resolution.Unresolved -> stringResource(unresolvedMessage(event.type))
            is Resolution.Resolved ->
                when (event.type) {
                    TimeTravelEventType.NOW -> null
                    TimeTravelEventType.FIXED -> formatter(r.destination.time)
                    else ->
                        "${formatter(r.destination.time)} · " +
                            timeAwayText(timeAway(r.destination.time - from))
                }
        }
    ListItem(
        headlineContent = { Text(stringResource(event.displayNameRes)) },
        supportingContent = supporting?.let { { Text(it) } },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier =
            Modifier
                .clickable(enabled = resolved != null, role = Role.Button) {
                    resolved?.let { onPick(it.destination) }
                }
                .alpha(if (resolved != null) 1f else DISABLED_ALPHA)
                .padding(horizontal = 8.dp),
    )
}

private fun unresolvedMessage(type: TimeTravelEventType): StringResource =
    when (type) {
        TimeTravelEventType.NEXT_SUNRISE,
        TimeTravelEventType.NEXT_SUNSET,
        -> Res.string.sun_wont_set_message
        TimeTravelEventType.NEXT_LUNAR_ECLIPSE,
        TimeTravelEventType.NEXT_SOLAR_ECLIPSE,
        TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK,
        // These always resolve; listed so a new type needs a message.
        TimeTravelEventType.NOW,
        TimeTravelEventType.NEXT_FULL_MOON,
        TimeTravelEventType.NEXT_NEW_MOON,
        TimeTravelEventType.FIXED,
        -> Res.string.time_travel_event_unavailable
    }

@Composable
private fun timeAwayText(away: TimeAway): String =
    when (away) {
        is TimeAway.Minutes ->
            formattedStringResource(
                Res.string.time_travel_in_minutes,
                away.minutes,
            )
        is TimeAway.Hours -> formattedStringResource(Res.string.time_travel_in_hours, away.hours)
        is TimeAway.Days -> formattedStringResource(Res.string.time_travel_in_days, away.days)
    }

private const val DISABLED_ALPHA = 0.38f
