/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import platform.Foundation.NSCalendar
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.dateWithTimeIntervalSince1970

private const val MILLIS_PER_SECOND = 1000.0

internal fun deviceTimeFormat(): (Instant) -> String {
    val formatter =
        NSDateFormatter().apply {
            timeStyle = NSDateFormatterShortStyle
            dateStyle = NSDateFormatterNoStyle
        }
    return { time ->
        formatter.stringFromDate(
            NSDate.dateWithTimeIntervalSince1970(time.toEpochMilliseconds() / MILLIS_PER_SECOND),
        )
    }
}

/** A short date like the Tonight widget's header, "Mon 7 Dec", in the device's language. */
internal fun deviceShortDateFormat(): (LocalDate) -> String {
    val formatter = NSDateFormatter().apply { setLocalizedDateFormatFromTemplate("EEEdMMM") }
    return { date ->
        val components =
            NSDateComponents().apply {
                year = date.year.toLong()
                month = date.monthNumber.toLong()
                day = date.dayOfMonth.toLong()
                // Noon, so no DST shift can move it to another day.
                hour = 12
            }
        NSCalendar.currentCalendar.dateFromComponents(components)
            ?.let { formatter.stringFromDate(it) }
            .orEmpty()
    }
}

/** An hour of the day alone, in the device's clock style: "18" or "6 PM". */
internal fun deviceHourFormat(): (Int) -> String {
    val formatter = NSDateFormatter().apply { setLocalizedDateFormatFromTemplate("j") }
    return { hour ->
        val components = NSDateComponents().apply { this.hour = hour.toLong() }
        // The date part is the calendar's default and doesn't show in an hour-only format.
        NSCalendar.currentCalendar.dateFromComponents(components)
            ?.let { formatter.stringFromDate(it) }
            .orEmpty()
    }
}
