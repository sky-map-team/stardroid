/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

/**
 * The "how dark is your sky" presets (sky-legibility.md §1.2, W13): each is a value of the one
 * Faintest object limit, not a separate setting.
 */
enum class SkyPreset(
    val magnitude: Double,
) {
    CITY(3.5),
    SUBURB(4.5),
    COUNTRY(5.5),

    // Just under SkySettings.MAX_FAINTEST_STAR, which is stored as "no limit"; the catalogue
    // ends near 6.16, so the sky is the same.
    DARK(6.4),
    ;

    companion object {
        /** The preset whose value is [limit], or null for no limit or a hand-set value. */
        fun matching(limit: Double?): SkyPreset? {
            val stored = SkySettings.normalize(limit) ?: return null
            return entries.firstOrNull { SkySettings.normalize(it.magnitude) == stored }
        }

        const val TRANSITION_MILLIS = 600

        /** The limit [t] (0..1) of the way from [from] to [to], eased so it settles gently. */
        fun transition(
            from: Double,
            to: Double,
            t: Double,
        ): Double {
            val x = t.coerceIn(0.0, 1.0)
            return from + (to - from) * (x * x * (3 - 2 * x))
        }
    }
}
