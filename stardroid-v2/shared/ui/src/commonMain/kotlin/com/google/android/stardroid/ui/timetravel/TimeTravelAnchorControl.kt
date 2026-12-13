/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.ui.map.TimeTravelAnchor
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_anchor_ground
import com.google.android.stardroid.ui.resources.time_travel_anchor_ground_detail
import com.google.android.stardroid.ui.resources.time_travel_anchor_sensor_note
import com.google.android.stardroid.ui.resources.time_travel_anchor_sky
import com.google.android.stardroid.ui.resources.time_travel_anchor_sky_detail
import org.jetbrains.compose.resources.stringResource

/**
 * The player's "what stays still" pill and its Ground / Sky menu (time-travel.md, Part 1).
 *
 * Not [selectable] in sensor mode, where the sensors pin the view to the ground: the pill
 * greys out but still opens, so the menu can say why the choice is unavailable.
 */
@Composable
fun TimeTravelAnchorControl(
    anchor: TimeTravelAnchor,
    selectable: Boolean,
    onSelect: (TimeTravelAnchor) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val shown = if (selectable) anchor else TimeTravelAnchor.GROUND
    val baseColor = LocalContentColor.current
    val contentColor = if (selectable) baseColor else baseColor.copy(alpha = UNSELECTABLE_ALPHA)
    Box(modifier) {
        AssistChip(
            onClick = { expanded = true },
            label = {
                Text(
                    stringResource(shown.label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = {
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(AssistChipDefaults.IconSize),
                )
            },
            colors =
                AssistChipDefaults.assistChipColors(
                    labelColor = contentColor,
                    trailingIconContentColor = contentColor,
                ),
            border =
                AssistChipDefaults.assistChipBorder(
                    enabled = true,
                    borderColor = contentColor,
                ),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (!selectable) {
                Text(
                    stringResource(Res.string.time_travel_anchor_sensor_note),
                    style = MaterialTheme.typography.bodySmall,
                    modifier =
                        Modifier
                            .widthIn(max = SENSOR_NOTE_MAX_WIDTH)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            for (option in TimeTravelAnchor.entries) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(stringResource(option.label))
                            Text(
                                stringResource(option.detail),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    },
                    leadingIcon = {
                        if (option == shown) Icon(Icons.Filled.Check, contentDescription = null)
                    },
                    enabled = selectable,
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

private val TimeTravelAnchor.label
    get() =
        when (this) {
            TimeTravelAnchor.GROUND -> Res.string.time_travel_anchor_ground
            TimeTravelAnchor.SKY -> Res.string.time_travel_anchor_sky
        }

private val TimeTravelAnchor.detail
    get() =
        when (this) {
            TimeTravelAnchor.GROUND -> Res.string.time_travel_anchor_ground_detail
            TimeTravelAnchor.SKY -> Res.string.time_travel_anchor_sky_detail
        }

private val SENSOR_NOTE_MAX_WIDTH = 280.dp

private const val UNSELECTABLE_ALPHA = 0.5f
