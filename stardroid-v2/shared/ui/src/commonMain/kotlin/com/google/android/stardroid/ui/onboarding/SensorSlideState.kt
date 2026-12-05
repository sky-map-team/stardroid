/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.onboarding

/** What welcome slide 3 shows for the sensors the device has (compass-expectations.md C2). */
internal enum class SensorSlideState {
    /** Everything present: the expectation rows and the "ready" chip. */
    Ready,

    /** Tracking works but without a gyroscope: the rows and a gentle "less smooth" note. */
    NoGyroscope,

    /** No compass or accelerometer: Manual Mode reassurance and the per-sensor rows. */
    CannotTrack,
}

internal fun sensorSlideState(
    hasCompass: Boolean,
    hasAccelerometer: Boolean,
    hasGyroscope: Boolean,
): SensorSlideState =
    when {
        !hasCompass || !hasAccelerometer -> SensorSlideState.CannotTrack
        !hasGyroscope -> SensorSlideState.NoGyroscope
        else -> SensorSlideState.Ready
    }
