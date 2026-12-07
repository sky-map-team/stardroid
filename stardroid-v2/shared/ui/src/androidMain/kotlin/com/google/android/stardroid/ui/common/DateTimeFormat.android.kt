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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlinx.datetime.Instant
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal actual fun rememberDateTimeFormatter(): (Instant) -> String {
    // Key on the configuration so a runtime locale change re-creates the formatter under the
    // new locale (a bare remember would keep the stale one if the activity isn't recreated).
    val configuration = LocalConfiguration.current
    return remember(configuration) {
        val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        val formatter: (Instant) -> String = { format.format(Date(it.toEpochMilliseconds())) }
        formatter
    }
}

@Composable
internal actual fun rememberIs24HourClock(): Boolean {
    val context = LocalContext.current
    return remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
}

// Keyed on the configuration so a runtime locale or format change re-creates them.
@Composable
internal actual fun rememberTimeFormatter(): (Instant) -> String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(configuration) {
        val format = android.text.format.DateFormat.getTimeFormat(context)
        val formatter: (Instant) -> String = { format.format(Date(it.toEpochMilliseconds())) }
        formatter
    }
}

@Composable
internal actual fun rememberDateFormatter(): (Instant) -> String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(configuration) {
        val format = android.text.format.DateFormat.getMediumDateFormat(context)
        val formatter: (Instant) -> String = { format.format(Date(it.toEpochMilliseconds())) }
        formatter
    }
}

@Composable
internal actual fun rememberBadgeDateFormatter(): (Instant) -> Pair<String, String> {
    val configuration = LocalConfiguration.current
    return remember(configuration) {
        val locale = configuration.locales[0]
        val month = skeletonFormat(locale, "MMM")
        val day = skeletonFormat(locale, "d")
        val formatter: (Instant) -> Pair<String, String> = {
            val date = Date(it.toEpochMilliseconds())
            month.format(date) to day.format(date)
        }
        formatter
    }
}

@Composable
internal actual fun rememberWeekdayFormatter(): (Instant) -> String {
    val configuration = LocalConfiguration.current
    return remember(configuration) { formatterOf(skeletonFormat(configuration.locales[0], "EEE")) }
}

@Composable
internal actual fun rememberWeekdayTimeFormatter(): (Instant) -> String {
    val configuration = LocalConfiguration.current
    val is24Hour = rememberIs24HourClock()
    return remember(configuration, is24Hour) {
        val skeleton = if (is24Hour) "EEEHm" else "EEEhm"
        formatterOf(skeletonFormat(configuration.locales[0], skeleton))
    }
}

private fun skeletonFormat(
    locale: Locale,
    skeleton: String,
): SimpleDateFormat =
    SimpleDateFormat(
        android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton),
        locale,
    )

private fun formatterOf(format: DateFormat): (Instant) -> String =
    { format.format(Date(it.toEpochMilliseconds())) }
