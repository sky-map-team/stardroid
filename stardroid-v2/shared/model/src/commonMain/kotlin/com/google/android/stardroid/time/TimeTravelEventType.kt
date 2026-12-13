/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.time

/**
 * What a time-travel preset resolves against: now, the next occurrence of something (sunset, lunar
 * phase, eclipse, meteor shower peak) from the app clock, or a fixed instant. The presets
 * themselves, with their localized labels, are `:shared:ui`'s `TimeTravelEvents`; the screen
 * logic needs only this.
 */
enum class TimeTravelEventType {
    NOW,
    NEXT_SUNRISE,
    NEXT_SUNSET,
    NEXT_FULL_MOON,
    NEXT_NEW_MOON,
    NEXT_LUNAR_ECLIPSE,
    NEXT_SOLAR_ECLIPSE,

    /**
     * The next major meteor shower that can be watched from the observer's location. Which shower
     * that is, and so the radiant to aim at, is only known once resolved.
     */
    NEXT_MAJOR_SHOWER_PEAK,
    FIXED,
}
