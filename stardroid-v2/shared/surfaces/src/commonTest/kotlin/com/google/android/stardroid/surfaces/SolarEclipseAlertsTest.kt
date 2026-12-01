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
import com.google.android.stardroid.astronomy.nextSolarEclipse
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.text.TextSource
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class SolarEclipseAlertsTest {
    private val zone = TimeZone.of("Europe/London")
    private val london = LatLong(51.5074, -0.1278)
    private val luxor = LatLong(25.6872, 32.6396)
    private val madrid = LatLong(40.4168, -3.7038)

    // London, 12 August 2026: 91% covered, visible from about 18:17 BST.
    private val londonEclipse: SolarEclipseCircumstances =
        nextSolarEclipse(Instant.parse("2026-08-01T00:00:00Z"), london)!!

    private val text =
        NotificationText(
            texts = TextSource { id, args -> "$id(${args.joinToString()})" },
            formatTime = { "t" },
        )

    @Test
    fun `a week ahead both alerts are planned - the evening before and just before`() {
        val now = Instant.parse("2026-08-05T12:00:00Z")
        val alerts = SolarEclipseAlertPlanner.plan(now, londonEclipse, zone)

        assertThat(alerts.map { it.kind })
            .isEqualTo(listOf(SolarEclipseAlertKind.TOMORROW, SolarEclipseAlertKind.SOON))
        // 19:00 BST on the 11th.
        assertThat(alerts[0].fireAt).isEqualTo(Instant.parse("2026-08-11T18:00:00Z"))
        assertThat(alerts[1].fireAt).isEqualTo(londonEclipse.visibleBegin - 30.minutes)
        assertThat(alerts.map { it.key })
            .isEqualTo(listOf("solar-eclipse-2026-08-12-tomorrow", "solar-eclipse-2026-08-12-soon"))
    }

    @Test
    fun `the horizon keeps only what is near`() {
        val now = Instant.parse("2026-08-11T12:00:00Z")
        val alerts = SolarEclipseAlertPlanner.plan(now, londonEclipse, zone, horizon = 12.hours)
        assertThat(alerts.map { it.kind }).isEqualTo(listOf(SolarEclipseAlertKind.TOMORROW))
    }

    @Test
    fun `once the evening before has passed only the soon alert is left`() {
        val now = Instant.parse("2026-08-12T08:00:00Z")
        val alerts = SolarEclipseAlertPlanner.plan(now, londonEclipse, zone)
        assertThat(alerts.map { it.kind }).isEqualTo(listOf(SolarEclipseAlertKind.SOON))
    }

    @Test
    fun `under way the soon alert keeps its key so a platform can tell it was posted`() {
        val now = londonEclipse.greatestEclipse
        val first = SolarEclipseAlertPlanner.plan(now, londonEclipse, zone).single()
        val again = SolarEclipseAlertPlanner.plan(now + 5.minutes, londonEclipse, zone).single()
        assertThat(again.key).isEqualTo(first.key)
    }

    @Test
    fun `nothing after it ends`() {
        val now = londonEclipse.visibleEnd + 1.minutes
        assertThat(SolarEclipseAlertPlanner.plan(now, londonEclipse, zone)).isEmpty()
        assertThat(SolarEclipseAlertPlanner.plan(now, null, zone)).isEmpty()
    }

    @Test
    fun `plan ahead schedules both and opens the Sun card`() {
        val planned =
            NotificationPlanAhead(text, satelliteObjectId = { "sat/$it" }).plan(
                NotificationPlanAhead.Inputs(
                    now = Instant.parse("2026-08-05T12:00:00Z"),
                    zone = zone,
                    location = london,
                    showers = emptyList(),
                    passes = emptyList(),
                    eclipse = null,
                    preferences = AlertPreferences(eclipses = true),
                    solarEclipse = londonEclipse,
                ),
            )
        assertThat(planned.map { it.id })
            .isEqualTo(listOf("solar-eclipse-2026-08-12-tomorrow", "solar-eclipse-2026-08-12-soon"))
        assertThat(planned.map { it.objectId }.distinct()).isEqualTo(listOf("planet/sun"))
        assertThat(planned[0].title)
            .isEqualTo("NOTIF_SOLAR_ECLIPSE_TOMORROW_TITLE(TONIGHT_SOLAR_ECLIPSE_PARTIAL())")
    }

    @Test
    fun `plan ahead sends nothing with eclipse alerts off`() {
        val planned =
            NotificationPlanAhead(text, satelliteObjectId = { "sat/$it" }).plan(
                NotificationPlanAhead.Inputs(
                    now = Instant.parse("2026-08-05T12:00:00Z"),
                    zone = zone,
                    location = london,
                    showers = emptyList(),
                    passes = emptyList(),
                    eclipse = null,
                    preferences = AlertPreferences(),
                    solarEclipse = londonEclipse,
                ),
            )
        assertThat(planned).isEmpty()
    }

    @Test
    fun `a partial gives the coverage and the safety line`() {
        assertThat(text.solarEclipseBody(londonEclipse))
            .isEqualTo("NOTIF_SOLAR_ECLIPSE_PARTIAL_TEXT(t, 91, t)")
    }

    @Test
    fun `a total well inside the path gives totality`() {
        val luxorEclipse = nextSolarEclipse(Instant.parse("2027-07-26T00:00:00Z"), luxor)!!
        assertThat(luxorEclipse.nearPathEdge).isFalse()
        assertThat(text.solarEclipseSoonTitle(luxorEclipse))
            .isEqualTo("NOTIF_SOLAR_ECLIPSE_SOON_TITLE(TONIGHT_SOLAR_ECLIPSE_TOTAL())")
        assertThat(text.solarEclipseBody(luxorEclipse))
            .isEqualTo("NOTIF_SOLAR_ECLIPSE_TOTAL_TEXT(t, t, t)")
    }

    @Test
    fun `near the edge of the path it never promises totality`() {
        val madridEclipse = nextSolarEclipse(Instant.parse("2026-08-01T00:00:00Z"), madrid)!!
        assertThat(madridEclipse.nearPathEdge).isTrue()
        assertThat(text.solarEclipseSoonTitle(madridEclipse))
            .isEqualTo("NOTIF_SOLAR_ECLIPSE_SOON_TITLE(TONIGHT_SOLAR_ECLIPSE_EDGE_TOTAL())")
        assertThat(text.solarEclipseBody(madridEclipse))
            .startsWith("NOTIF_SOLAR_ECLIPSE_PARTIAL_TEXT(")
    }

    @Test
    fun `the tonight row gives the coverage and time`() {
        val row = text.highlight(SkyEvent.SolarEclipseUpcoming(londonEclipse, quality = 0.9))
        assertThat(row.text).isEqualTo("TONIGHT_SOLAR_ECLIPSE_PARTIAL()")
        assertThat(row.trailing).isEqualTo("TONIGHT_TRAILING_ECLIPSE_COVERED(91, t)")
    }
}
