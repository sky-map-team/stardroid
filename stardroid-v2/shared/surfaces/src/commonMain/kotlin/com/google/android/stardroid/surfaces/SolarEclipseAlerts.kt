/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.surfaces

import com.google.android.stardroid.astronomy.SolarEclipseCircumstances
import com.google.android.stardroid.events.SOLAR_ECLIPSE_MIN_OBSCURATION
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The two alerts for a solar eclipse: the evening before, and just before it starts. */
enum class SolarEclipseAlertKind { TOMORROW, SOON }

/**
 * A solar eclipse alert to arm. [key] names the eclipse and the kind, stable across replanning
 * (it uses the local date, since recomputed contact times differ by milliseconds), so a platform
 * can record what it has posted and never post the same alert twice.
 */
data class PlannedSolarEclipseAlert(
    val kind: SolarEclipseAlertKind,
    val eclipse: SolarEclipseCircumstances,
    val fireAt: Instant,
    val key: String,
)

/**
 * Plans solar eclipse alerts. Kept apart from [NotificationPlanner]'s lunar eclipse alert: a solar
 * eclipse needs warning a day ahead (eclipse glasses have to be found or bought), and its
 * visibility is already decided by [SolarEclipseCircumstances], which is per location.
 */
object SolarEclipseAlertPlanner {
    /** Evening the day before: late enough to be the day before, early enough to act on. */
    val TOMORROW_AT: LocalTime = LocalTime(19, 0)

    val SOON_LEAD = 30.minutes

    /** A "tomorrow" alert so close to the start that the "soon" one covers it isn't sent. */
    private val TOMORROW_MIN_NOTICE = 6.hours

    /**
     * The alerts still to come for [eclipse] (the next one at the user's location), soonest
     * first; [horizon] drops any further off than that, for platforms that arm a job near the
     * time. Once the eclipse is visible, the "soon" alert is due a moment from now until it ends:
     * the platform must check [PlannedSolarEclipseAlert.key] against what it has posted.
     */
    fun plan(
        now: Instant,
        eclipse: SolarEclipseCircumstances?,
        zone: TimeZone,
        horizon: Duration? = null,
    ): List<PlannedSolarEclipseAlert> {
        if (eclipse == null || now >= eclipse.visibleEnd) return emptyList()
        if (eclipse.obscuration < SOLAR_ECLIPSE_MIN_OBSCURATION) return emptyList()
        val date = eclipse.visibleBegin.toLocalDateTime(zone).date
        val alerts = mutableListOf<PlannedSolarEclipseAlert>()

        val tomorrowAt = date.minus(1, DateTimeUnit.DAY).atTime(TOMORROW_AT).toInstant(zone)
        if (tomorrowAt > now && eclipse.visibleBegin - tomorrowAt >= TOMORROW_MIN_NOTICE) {
            alerts +=
                PlannedSolarEclipseAlert(
                    SolarEclipseAlertKind.TOMORROW,
                    eclipse,
                    tomorrowAt,
                    keyFor(SolarEclipseAlertKind.TOMORROW, eclipse, zone),
                )
        }
        val soonAt =
            maxOf(eclipse.visibleBegin - SOON_LEAD, now + NotificationPlanner.MINIMUM_LEAD)
        alerts +=
            PlannedSolarEclipseAlert(
                SolarEclipseAlertKind.SOON,
                eclipse,
                soonAt,
                keyFor(SolarEclipseAlertKind.SOON, eclipse, zone),
            )
        return alerts.filter { horizon == null || it.fireAt - now <= horizon }
    }

    fun keyFor(
        kind: SolarEclipseAlertKind,
        eclipse: SolarEclipseCircumstances,
        zone: TimeZone,
    ): String {
        val date = eclipse.visibleBegin.toLocalDateTime(zone).date
        return "solar-eclipse-$date-${kind.name.lowercase()}"
    }
}
