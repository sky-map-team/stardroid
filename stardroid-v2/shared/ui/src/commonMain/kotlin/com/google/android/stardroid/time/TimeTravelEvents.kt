/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.time

import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_apollo_11
import com.google.android.stardroid.ui.resources.time_travel_jupiter_saturn_2020
import com.google.android.stardroid.ui.resources.time_travel_mercury_transit_2016
import com.google.android.stardroid.ui.resources.time_travel_next_full_moon
import com.google.android.stardroid.ui.resources.time_travel_next_geminids
import com.google.android.stardroid.ui.resources.time_travel_next_lunar_eclipse
import com.google.android.stardroid.ui.resources.time_travel_next_lyrids
import com.google.android.stardroid.ui.resources.time_travel_next_new_moon
import com.google.android.stardroid.ui.resources.time_travel_next_perseids
import com.google.android.stardroid.ui.resources.time_travel_next_solar_eclipse
import com.google.android.stardroid.ui.resources.time_travel_next_sunrise
import com.google.android.stardroid.ui.resources.time_travel_next_sunset
import com.google.android.stardroid.ui.resources.time_travel_now
import com.google.android.stardroid.ui.resources.time_travel_solar_eclipse_2024
import kotlinx.datetime.Instant
import org.jetbrains.compose.resources.StringResource

/**
 * A named destination in the time-travel picker (v1 `TimeTravelEvent`).
 *
 * @param timestamp the target for [TimeTravelEventType.FIXED] events; null for computed types.
 * @param searchTarget the object the map aims at once travel completes (v1's
 *   `searchTargetRes`, by stable catalog id instead of localized name); null does nothing.
 *   Meteor showers target their radiant, which unlike in v1 is a catalog object in its own
 *   right — so travelling to a shower lands where searching for it does.
 */
data class TimeTravelEvent(
    val displayNameRes: StringResource,
    val type: TimeTravelEventType,
    val timestamp: Instant? = null,
    val searchTarget: CelestialObjectId? = null,
) {
    /** A fixed event already in the past is shown greyed (but stays selectable), as in v1. */
    fun isPastAt(now: Instant): Boolean =
        type == TimeTravelEventType.FIXED && timestamp != null && timestamp < now
}

/**
 * The canonical picker contents: computed events first, then v1's historical ones (same epoch
 * timestamps). Upcoming events must be computed, not pinned to a date that will pass. To add an
 * event: a string in :shared:ui's `strings.xml`, an entry here.
 */
object TimeTravelEvents {
    private val SUN = CelestialObjectId("planet/sun")
    private val MOON = CelestialObjectId("planet/moon")

    private fun fixed(
        displayNameRes: StringResource,
        epochMillis: Long,
        searchTarget: CelestialObjectId? = null,
    ) = TimeTravelEvent(
        displayNameRes,
        TimeTravelEventType.FIXED,
        Instant.fromEpochMilliseconds(epochMillis),
        searchTarget,
    )

    private fun showerPeak(
        displayNameRes: StringResource,
        id: String,
    ) = TimeTravelEvent(
        displayNameRes,
        TimeTravelEventType.NEXT_SHOWER_PEAK,
        searchTarget = CelestialObjectId(id),
    )

    val ALL: List<TimeTravelEvent> =
        listOf(
            TimeTravelEvent(Res.string.time_travel_now, TimeTravelEventType.NOW),
            TimeTravelEvent(
                Res.string.time_travel_next_sunset,
                TimeTravelEventType.NEXT_SUNSET,
                searchTarget = SUN,
            ),
            TimeTravelEvent(
                Res.string.time_travel_next_sunrise,
                TimeTravelEventType.NEXT_SUNRISE,
                searchTarget = SUN,
            ),
            TimeTravelEvent(
                Res.string.time_travel_next_full_moon,
                TimeTravelEventType.NEXT_FULL_MOON,
                searchTarget = MOON,
            ),
            TimeTravelEvent(
                Res.string.time_travel_next_new_moon,
                TimeTravelEventType.NEXT_NEW_MOON,
                searchTarget = MOON,
            ),
            TimeTravelEvent(
                Res.string.time_travel_next_lunar_eclipse,
                TimeTravelEventType.NEXT_LUNAR_ECLIPSE,
                searchTarget = MOON,
            ),
            TimeTravelEvent(
                Res.string.time_travel_next_solar_eclipse,
                TimeTravelEventType.NEXT_SOLAR_ECLIPSE,
                searchTarget = SUN,
            ),
            showerPeak(Res.string.time_travel_next_lyrids, "shower/lyrids"),
            showerPeak(Res.string.time_travel_next_perseids, "shower/perseids"),
            showerPeak(Res.string.time_travel_next_geminids, "shower/geminids"),
            // Historical events.
            fixed(
                Res.string.time_travel_mercury_transit_2016,
                1462805846000L,
                CelestialObjectId("planet/mercury"),
            ),
            fixed(Res.string.time_travel_solar_eclipse_2024, 1712604000000L, SUN),
            fixed(Res.string.time_travel_apollo_11, -14182953622L, MOON),
            fixed(
                Res.string.time_travel_jupiter_saturn_2020,
                1608574800000L,
                CelestialObjectId("planet/jupiter"),
            ),
        )
}
