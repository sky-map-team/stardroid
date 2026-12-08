/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.LunarEclipseCircumstances
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.MeeusEphemeris
import com.google.android.stardroid.astronomy.SolarEclipseCircumstances
import com.google.android.stardroid.astronomy.nextLunarEclipse
import com.google.android.stardroid.astronomy.nextSolarEclipse
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** What the Tonight sheet lists under "Coming up" (D151): something worth looking ahead to. */
sealed interface ComingUp {
    val time: Instant

    data class ShowerPeak(
        val shower: MeteorShower,
        override val time: Instant,
        val darkPeak: Boolean,
    ) : ComingUp

    data class MoonPhase(
        val phase: LunarPhase,
        override val time: Instant,
    ) : ComingUp

    data class LunarEclipse(
        val circumstances: LunarEclipseCircumstances,
    ) : ComingUp {
        override val time: Instant get() = circumstances.greatestEclipse
    }

    data class SolarEclipse(
        val circumstances: SolarEclipseCircumstances,
    ) : ComingUp {
        override val time: Instant get() = circumstances.greatestEclipse
    }
}

internal const val COMING_UP_ECLIPSE_HORIZON_DAYS = 180

private const val COMING_UP_LIMIT = 3

/**
 * The next few events to look forward to, soonest first: shower peaks, the next new and full Moon,
 * and eclipses within 180 days seen from [location] (none without one). Shower and Moon
 * timings follow [ephemeris]; the eclipse finders use their own.
 *
 * Only events from tomorrow on are listed: nothing on today's local date or already begun, no
 * Moon phase in the [tonightSky] window, and nothing equal to an event in [shown] (the sheet's
 * highlights, so a shower two days out isn't listed twice).
 */
fun comingUp(
    now: Instant,
    location: LatLong?,
    showers: List<MeteorShower>,
    zone: TimeZone,
    limit: Int = COMING_UP_LIMIT,
    ephemeris: Ephemeris = KeplerianEphemeris,
    shown: List<SkyEvent> = emptyList(),
): List<ComingUp> {
    val today = now.toLocalDateTime(zone).date
    val candidates =
        showerPeaks(now, showers, zone, ephemeris) +
            moonPhases(now, ephemeris) +
            eclipses(now, location)
    return candidates
        .filter { it.time > now && it.time.toLocalDateTime(zone).date > today }
        .filter { it !is ComingUp.MoonPhase || it.time >= now + MOON_PHASE_TONIGHT_WINDOW }
        .filterNot { upcoming -> shown.any { upcoming.isShownAs(it) } }
        .sortedBy { it.time }
        .take(limit)
}

private fun showerPeaks(
    now: Instant,
    showers: List<MeteorShower>,
    zone: TimeZone,
    ephemeris: Ephemeris,
): List<ComingUp> =
    majorShowerPeaks(now, showers, zone).map { (shower, peak) ->
        ComingUp.ShowerPeak(shower, peak, isDarkPeak(peak, ephemeris))
    }

private fun moonPhases(
    now: Instant,
    ephemeris: Ephemeris,
): List<ComingUp> =
    nextMoonExtremes(now, ephemeris).map { (phase, time) -> ComingUp.MoonPhase(phase, time) }

/**
 * Only the next eclipse of each kind is fetched, on purpose: eclipses are about six months
 * apart, so a second one inside the horizon is rare and not worth a longer search.
 */
private fun eclipses(
    now: Instant,
    location: LatLong?,
): List<ComingUp> {
    if (location == null) return emptyList()
    val horizon = now + COMING_UP_ECLIPSE_HORIZON_DAYS.days
    val lunar = nextVisibleLunarEclipse(now, location, horizon)?.let { ComingUp.LunarEclipse(it) }
    val solar =
        nextSolarEclipse(now, location, SOLAR_ECLIPSE_MIN_OBSCURATION)
            ?.takeIf { it.greatestEclipse <= horizon }
            ?.let { ComingUp.SolarEclipse(it) }
    return listOfNotNull(lunar, solar)
}

/**
 * The first lunar eclipse from [after], up to [horizon], with the Moon up for some of it where
 * [location] is. Each pass moves past the previous eclipse, so the horizon ends the search.
 */
private fun nextVisibleLunarEclipse(
    after: Instant,
    location: LatLong,
    horizon: Instant,
): LunarEclipseCircumstances? {
    var from = after
    while (true) {
        val eclipse = nextLunarEclipse(from, MeeusEphemeris) ?: return null
        if (eclipse.greatestEclipse > horizon) return null
        val begins = eclipse.penumbralBegin ?: eclipse.greatestEclipse
        val ends = eclipse.penumbralEnd ?: eclipse.greatestEclipse
        if (moonAboveHorizonBetween(begins, ends, location)) return eclipse
        from = ends + 1.hours
    }
}

private fun ComingUp.isShownAs(event: SkyEvent): Boolean =
    when (this) {
        is ComingUp.ShowerPeak -> event is SkyEvent.ShowerPeak && event.shower.id == shower.id
        is ComingUp.MoonPhase -> event is SkyEvent.MoonPhaseTonight && event.phase == phase
        is ComingUp.LunarEclipse ->
            event is SkyEvent.LunarEclipseUpcoming &&
                event.circumstances.greatestEclipse == time
        is ComingUp.SolarEclipse ->
            event is SkyEvent.SolarEclipseUpcoming &&
                event.circumstances.greatestEclipse == time
    }
