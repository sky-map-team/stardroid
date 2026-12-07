/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** How far off an upcoming event's day is, in calendar days: "today", "tomorrow", "in 5 days". */
sealed interface RelativeDay {
    data object Today : RelativeDay

    data object Tomorrow : RelativeDay

    data class InDays(val days: Int) : RelativeDay
}

/**
 * Calendar days from [today] to [date], both in the device's zone (as `TonightViewModel`). A day
 * already past counts as today: it is an event under way, such as an eclipse begun last night.
 */
fun relativeDay(
    today: LocalDate,
    date: LocalDate,
): RelativeDay {
    val days = today.daysUntil(date)
    return when {
        days <= 0 -> RelativeDay.Today
        days == 1 -> RelativeDay.Tomorrow
        else -> RelativeDay.InDays(days)
    }
}

/** Whether the row at [index] gets a date badge: not when the previous row is on the same day. */
fun showBadge(
    index: Int,
    dates: List<LocalDate>,
): Boolean = index == 0 || dates[index - 1] != dates[index]
