/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightWindow
import kotlinx.datetime.Instant

/** The sheet's header row (D151 §4.3), worded. A null item is not shown. */
data class TonightHeader(
    val kind: NightKind,
    val sunset: String?,
    val dark: DarkSpan?,
    val sunrise: String?,
)

data class DarkSpan(
    val start: String,
    val end: String,
)

fun tonightHeader(
    window: NightWindow,
    formatTime: (Instant) -> String,
): TonightHeader {
    val darkStart = window.darkStart
    val darkEnd = window.darkEnd
    // A polar night dark from noon to noon has no span worth a time.
    val darkAllDay =
        window.kind == NightKind.POLAR_NIGHT &&
            darkStart == window.start &&
            darkEnd == window.end
    val dark =
        if (darkStart != null && darkEnd != null && !darkAllDay) {
            DarkSpan(formatTime(darkStart), formatTime(darkEnd))
        } else {
            null
        }
    // The engine leaves null what each kind of night doesn't have.
    return TonightHeader(
        window.kind,
        window.sunset?.let(formatTime),
        dark,
        window.sunrise?.let(formatTime),
    )
}
