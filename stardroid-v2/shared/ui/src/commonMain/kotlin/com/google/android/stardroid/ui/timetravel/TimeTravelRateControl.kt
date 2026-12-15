/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.stardroid.time.TimeTravelClock
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_rate_menu_action
import com.google.android.stardroid.ui.resources.time_travel_rate_pill_description
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/**
 * The rate pill (time-travel.md, Part 2): a tap stops time or returns to the present, a long
 * press opens all thirteen named speeds. The menu is also a custom accessibility action, since a
 * long press is not reachable for everyone.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimeTravelRateControl(
    rate: Double,
    onTap: () -> Unit,
    onSelect: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val contentColor = LocalContentColor.current
    val description = stringResource(Res.string.time_travel_rate_pill_description)
    val menuAction = stringResource(Res.string.time_travel_rate_menu_action)
    Box(modifier) {
        Surface(
            color = Color.Transparent,
            contentColor = contentColor,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, contentColor),
            modifier =
                Modifier
                    .minimumInteractiveComponentSize()
                    .semantics {
                        contentDescription = description
                        customActions =
                            listOf(
                                CustomAccessibilityAction(menuAction) {
                                    expanded = true
                                    true
                                },
                            )
                    }.combinedClickable(
                        onClick = onTap,
                        onLongClick = { expanded = true },
                        onLongClickLabel = menuAction,
                    ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            ) {
                Text(
                    if (rate == 0.0) PAUSED_PILL_LABEL else directionGlyphs(rate),
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = (10 + 2 * speedStep(rate)).sp,
                )
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in SPEED_MENU_RATES) {
                DropdownMenuItem(
                    text = { Text(stringResource(rateLabel(option))) },
                    leadingIcon = {
                        if (option == rate) Icon(Icons.Filled.Check, contentDescription = null)
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

private const val PAUSED_PILL_LABEL = "0×"

/** All thirteen ladder speeds in menu order: fastest forward to fastest backward, 0 between. */
internal val SPEED_MENU_RATES: List<Double> =
    listOf(
        TimeTravelClock.SECONDS_PER_WEEK,
        TimeTravelClock.SECONDS_PER_DAY,
        TimeTravelClock.SECONDS_PER_HOUR,
        TimeTravelClock.SECONDS_PER_10_MINUTES,
        TimeTravelClock.SECONDS_PER_MINUTE,
        1.0,
    ).let { forward -> forward + 0.0 + forward.reversed().map { -it } }

internal fun directionGlyphs(rateSecondsPerSecond: Double): String =
    if (rateSecondsPerSecond < 0) "◀◀" else "▶▶"

/**
 * The magnitude rung of the v1 rate ladder (0 = 1 s/s … 5 = week/s), sizing the direction glyphs
 * so faster travel reads bigger.
 */
internal fun speedStep(rateSecondsPerSecond: Double): Int =
    when (abs(rateSecondsPerSecond)) {
        TimeTravelClock.SECONDS_PER_WEEK -> 5
        TimeTravelClock.SECONDS_PER_DAY -> 4
        TimeTravelClock.SECONDS_PER_HOUR -> 3
        TimeTravelClock.SECONDS_PER_10_MINUTES -> 2
        TimeTravelClock.SECONDS_PER_MINUTE -> 1
        else -> 0
    }
