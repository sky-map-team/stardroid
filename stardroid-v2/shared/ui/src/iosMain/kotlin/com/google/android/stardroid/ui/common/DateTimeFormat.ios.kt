/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.datetime.Instant
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSDateFormatterStyle
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970

// iOS restarts an app whose language or region changes, so the formatters need no re-keying.
@Composable
internal actual fun rememberDateTimeFormatter(): (Instant) -> String =
    remember { formatterOf(NSDateFormatterMediumStyle, NSDateFormatterShortStyle) }

@Composable
internal actual fun rememberTimeFormatter(): (Instant) -> String =
    remember { formatterOf(NSDateFormatterNoStyle, NSDateFormatterShortStyle) }

@Composable
internal actual fun rememberDateFormatter(): (Instant) -> String =
    remember { formatterOf(NSDateFormatterMediumStyle, NSDateFormatterNoStyle) }

@Composable
internal actual fun rememberBadgeDateFormatter(): (Instant) -> Pair<String, String> =
    remember {
        val month = templateFormatter("MMM")
        val day = templateFormatter("d")
        val formatter: (Instant) -> Pair<String, String> = {
            val date = it.toFoundationDate()
            month.stringFromDate(date) to day.stringFromDate(date)
        }
        formatter
    }

@Composable
internal actual fun rememberWeekdayFormatter(): (Instant) -> String =
    remember { templateFormatter("EEE").asFunction() }

// "j" is the locale's preferred hour, so the 12/24-hour choice follows the user's setting.
@Composable
internal actual fun rememberWeekdayTimeFormatter(): (Instant) -> String =
    remember { templateFormatter("EEEjmm").asFunction() }

// The locale's hour template: an AM/PM marker ("a") in it means a 12-hour clock.
@Composable
internal actual fun rememberIs24HourClock(): Boolean =
    remember {
        val template = NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale)
        template?.contains('a') != true
    }

/** Foundation's formatter for the current locale, in the given date and time styles. */
private fun formatterOf(
    dateStyle: NSDateFormatterStyle,
    timeStyle: NSDateFormatterStyle,
): (Instant) -> String {
    val format =
        NSDateFormatter().apply {
            this.dateStyle = dateStyle
            this.timeStyle = timeStyle
            locale = NSLocale.currentLocale
        }
    return format.asFunction()
}

private fun templateFormatter(template: String): NSDateFormatter =
    NSDateFormatter().apply {
        locale = NSLocale.currentLocale
        setLocalizedDateFormatFromTemplate(template)
    }

private fun NSDateFormatter.asFunction(): (Instant) -> String =
    {
        stringFromDate(it.toFoundationDate())
    }

private fun Instant.toFoundationDate(): NSDate =
    NSDate.dateWithTimeIntervalSince1970(toEpochMilliseconds() / 1000.0)
