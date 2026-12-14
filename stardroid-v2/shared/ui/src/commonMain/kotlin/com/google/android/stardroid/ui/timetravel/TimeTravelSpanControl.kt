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
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_span_day
import com.google.android.stardroid.ui.resources.time_travel_span_description
import com.google.android.stardroid.ui.resources.time_travel_span_hours
import com.google.android.stardroid.ui.resources.time_travel_span_month
import com.google.android.stardroid.ui.resources.time_travel_span_tonight
import com.google.android.stardroid.ui.resources.time_travel_span_year
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The scrubber's zoom pill and its menu of the five spans (time-travel.md, Part 2). */
@Composable
fun TimeTravelSpanControl(
    span: ScrubberSpan,
    onSelect: (ScrubberSpan) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val contentColor = LocalContentColor.current
    val description = stringResource(Res.string.time_travel_span_description)
    Box(modifier) {
        AssistChip(
            onClick = { expanded = true },
            modifier = Modifier.semantics { contentDescription = description },
            label = {
                Text(stringResource(span.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            for (option in ScrubberSpan.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    leadingIcon = {
                        if (option == span) Icon(Icons.Filled.Check, contentDescription = null)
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

private val ScrubberSpan.label: StringResource
    get() =
        when (this) {
            ScrubberSpan.THREE_HOURS -> Res.string.time_travel_span_hours
            ScrubberSpan.TONIGHT -> Res.string.time_travel_span_tonight
            ScrubberSpan.ONE_DAY -> Res.string.time_travel_span_day
            ScrubberSpan.ONE_MONTH -> Res.string.time_travel_span_month
            ScrubberSpan.ONE_YEAR -> Res.string.time_travel_span_year
        }
