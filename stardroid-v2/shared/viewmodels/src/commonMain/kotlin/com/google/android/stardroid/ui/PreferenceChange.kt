/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui

import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents

/** v1 `PreferenceChangeAnalyticsTracker`'s `"$key:$value"` payload. */
internal fun Analytics.trackPreferenceChange(
    key: String,
    value: Any,
) {
    trackEvent(
        AnalyticsEvents.PREFERENCE_CHANGE_EVENT,
        mapOf(AnalyticsEvents.PREFERENCE_CHANGE_EVENT_VALUE to "$key:$value"),
    )
}

internal const val CLOUD_FORECAST_PREFERENCE = "cloud_forecast"
