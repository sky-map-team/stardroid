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
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeZoneWithName

private const val MILLIS_PER_SECOND = 1000.0
private const val SECONDS_PER_DAY = 86_400.0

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

// "Wed 30 Jul", in the order and words of the device's locale (as the iOS widget writes it).
internal fun deviceDateFormat(): (LocalDate) -> String = dateFormatter("EEEdMMM")

private fun dateFormatter(template: String): (LocalDate) -> String {
    val formatter =
        NSDateFormatter().apply {
            setLocalizedDateFormatFromTemplate(template)
            // A plain calendar day: format its UTC midnight in UTC so no zone shifts it.
            timeZone = NSTimeZone.timeZoneWithName("UTC")!!
        }
    return { date ->
        formatter.stringFromDate(
            NSDate.dateWithTimeIntervalSince1970(date.toEpochDays() * SECONDS_PER_DAY),
        )
    }
}

// "Sat 13 Dec 2026": deviceDateFormat with the year.
internal fun deviceDateMediumFormat(): (LocalDate) -> String =
    dateFormatter("EEEdMMMy")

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
