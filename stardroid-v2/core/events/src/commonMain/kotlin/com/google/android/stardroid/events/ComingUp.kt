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
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.nextLunarEclipse
import com.google.android.stardroid.astronomy.nextLunarPhaseEvent
import com.google.android.stardroid.astronomy.nextSolarEclipse
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.math.LatLong
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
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

/** How far ahead an eclipse is worth listing. */
internal const val COMING_UP_ECLIPSE_HORIZON_DAYS = 180

private const val COMING_UP_LIMIT = 3
private const val LUNAR_ECLIPSE_SEARCHES = 4

/**
 * The next few events to look forward to, soonest first: shower peaks of ZHR 20 or more within
 * 45 days, the next new and full Moon, and the next eclipses within 180 days that are visible from
 * [location]. Without a location there are no eclipses (they depend on where you stand); the rest
 * still list.
 *
 * Anything tonight is left out, since it is already a highlight or the quiet line: whatever falls
 * on today's local date, a Moon phase in the next 24 hours (as [tonightSky] counts it), and
 * anything equal to an event in [shown] (the highlights the sheet lists, so a shower two days out
 * isn't listed twice).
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
        .filter { it.time.toLocalDateTime(zone).date != today }
        .filter { it !is ComingUp.MoonPhase || it.time >= now + 24.hours }
        .filterNot { upcoming -> shown.any { upcoming.isShownAs(it) } }
        .sortedBy { it.time }
        .take(limit)
}

private fun showerPeaks(
    now: Instant,
    showers: List<MeteorShower>,
    zone: TimeZone,
    ephemeris: Ephemeris,
): List<ComingUp> {
    val today = now.toLocalDateTime(zone).date
    return showers
        .filter { it.peakZhr >= COUNTDOWN_MIN_ZHR }
        .map { it to nextOccurrence(it.peak, now, zone) }
        .filter { (_, peak) ->
            today.daysUntil(peak.toLocalDateTime(zone).date) <= COUNTDOWN_HORIZON_DAYS
        }.map { (shower, peak) ->
            ComingUp.ShowerPeak(
                shower = shower,
                time = peak,
                darkPeak =
                    ephemeris.illuminatedFraction(SolarSystemBody.MOON, peak) <
                        DARK_MOON_FRACTION,
            )
        }
}

private fun moonPhases(
    now: Instant,
    ephemeris: Ephemeris,
): List<ComingUp> =
    listOf(LunarPhase.NEW, LunarPhase.FULL).map {
        ComingUp.MoonPhase(it, nextLunarPhaseEvent(it, now, ephemeris))
    }

private fun eclipses(
    now: Instant,
    location: LatLong?,
): List<ComingUp> {
    if (location == null) return emptyList()
    val horizon = now + COMING_UP_ECLIPSE_HORIZON_DAYS.days
    val lunar = nextVisibleLunarEclipse(now, location)?.let { ComingUp.LunarEclipse(it) }
    val solar =
        nextSolarEclipse(now, location, SOLAR_ECLIPSE_MIN_OBSCURATION)?.let {
            ComingUp.SolarEclipse(it)
        }
    return listOfNotNull(lunar, solar).filter { it.time <= horizon }
}

/** The first lunar eclipse from [after] with the Moon up for some of it where [location] is. */
private fun nextVisibleLunarEclipse(
    after: Instant,
    location: LatLong,
): LunarEclipseCircumstances? {
    var from = after
    repeat(LUNAR_ECLIPSE_SEARCHES) {
        val eclipse = nextLunarEclipse(from, MeeusEphemeris) ?: return null
        val begins = eclipse.penumbralBegin ?: eclipse.greatestEclipse
        val ends = eclipse.penumbralEnd ?: eclipse.greatestEclipse
        if (begins > after + COMING_UP_ECLIPSE_HORIZON_DAYS.days) return null
        if (moonAboveHorizonBetween(begins, ends, location)) return eclipse
        from = ends + 1.hours
    }
    return null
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
