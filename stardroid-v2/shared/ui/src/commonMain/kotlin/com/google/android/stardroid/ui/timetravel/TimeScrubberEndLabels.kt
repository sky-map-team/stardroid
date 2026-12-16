/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.ui.common.rememberBadgeDateFormatter
import com.google.android.stardroid.ui.common.rememberTimeFormatter
import com.google.android.stardroid.ui.common.rememberWeekdayTimeFormatter
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The window's start and end under the track's ends, with [center] (the span pill) between
 * them. [today] picks which dates need a year.
 */
@Composable
fun TimeScrubberEndLabels(
    window: TimeSpan,
    span: ScrubberSpan,
    today: Instant,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit = {},
) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val time = rememberTimeFormatter()
    val weekdayTime = rememberWeekdayTimeFormatter()
    val badge = rememberBadgeDateFormatter()
    val thisYear = today.toLocalDateTime(zone).year
    val label: (Instant) -> String =
        when {
            span.wholeDays -> { at ->
                val (month, day) = badge(at)
                val year = at.toLocalDateTime(zone).year
                if (year == thisYear) "$month $day" else "$month $day $year"
            }
            window.start.toLocalDateTime(zone).date == window.end.toLocalDateTime(zone).date ->
                time
            else -> weekdayTime
        }
    // Equal weights keep the pill centred under the track whatever the labels' widths.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = INSET),
    ) {
        val style = MaterialTheme.typography.labelSmall
        // One line each: a wrapped label would move the pill off the row's centre line.
        Text(
            label(window.start),
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        center()
        Text(
            label(window.end),
            style = style,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
