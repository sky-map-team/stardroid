/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.time.TimeTravelState
import com.google.android.stardroid.ui.common.formatForLocale
import kotlinx.datetime.Instant

/**
 * What a shared sky image says about when its sky is, or null in real time. A trip in its
 * opening sweep counts: the drawn sky has already left the present.
 */
internal fun sharedSkyTimeLabel(
    state: TimeTravelState,
    time: Instant,
    template: String,
    formatDateTime: (Instant) -> String,
): String? =
    if (state == TimeTravelState.REAL_TIME) {
        null
    } else {
        formatForLocale(template, arrayOf(formatDateTime(time)))
    }
