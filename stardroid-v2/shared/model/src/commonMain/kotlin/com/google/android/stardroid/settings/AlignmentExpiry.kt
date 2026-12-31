/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.google.android.stardroid.settings

import kotlinx.datetime.Clock
import kotlin.time.Duration.Companion.minutes

/**
 * Drops the drag-to-align correction when the app comes back after long enough away to count as a
 * new session: the compass error it cancelled has usually changed by then. Call both methods on
 * the main thread. Uses wall time, because a monotonic clock can stop while the device sleeps.
 */
class AlignmentExpiry(
    private val settings: Settings,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private var backgroundedAt: Long? = null

    fun onBackground() {
        backgroundedAt = nowMillis()
    }

    suspend fun onForeground() {
        val since = backgroundedAt ?: return
        backgroundedAt = null
        if (nowMillis() - since < TIMEOUT.inWholeMilliseconds) return
        settings.setSensorAzimuthAdjustmentDeg(0.0)
        settings.setSensorAltitudeAdjustmentDeg(0.0)
    }

    private companion object {
        val TIMEOUT = 10.minutes
    }
}
