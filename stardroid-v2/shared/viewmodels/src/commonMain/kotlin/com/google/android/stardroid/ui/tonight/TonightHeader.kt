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
    val dark =
        if (darkStart != null && darkEnd != null &&
            !(darkStart == window.start && darkEnd == window.end)
        ) {
            DarkSpan(formatTime(darkStart), formatTime(darkEnd))
        } else {
            null
        }
    val sunset = window.sunset?.let(formatTime)
    val sunrise = window.sunrise?.let(formatTime)
    return when (window.kind) {
        NightKind.NORMAL -> TonightHeader(window.kind, sunset, dark, sunrise)
        NightKind.NO_FULL_DARKNESS -> TonightHeader(window.kind, sunset, null, sunrise)
        NightKind.MIDNIGHT_SUN -> TonightHeader(window.kind, null, null, null)
        NightKind.POLAR_NIGHT -> TonightHeader(window.kind, null, dark, null)
    }
}
