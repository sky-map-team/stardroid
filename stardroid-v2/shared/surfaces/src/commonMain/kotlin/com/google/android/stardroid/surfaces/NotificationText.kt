/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.google.android.stardroid.surfaces

import com.google.android.stardroid.astronomy.LunarEclipseCircumstances
import com.google.android.stardroid.astronomy.LunarEclipseType
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.SolarEclipseCircumstances
import com.google.android.stardroid.astronomy.SolarEclipseType
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.SpaceStations
import com.google.android.stardroid.astronomy.azimuthDeg
import com.google.android.stardroid.astronomy.isCentral
import com.google.android.stardroid.events.DARK_MOON_FRACTION
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.events.TonightSky
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.compassPointIndex
import com.google.android.stardroid.text.TextId
import com.google.android.stardroid.text.TextSource
import kotlinx.datetime.Instant
import kotlin.math.roundToInt

/** A tonight row's two halves: the sentence and the small note after it. */
data class HighlightText(
    val text: String,
    val trailing: String,
)

/**
 * The words of the notifications and the tonight rows, built the same way on both platforms.
 *
 * [formatTime] is the platform's own clock format (12 or 24 hour follows the device).
 */
class NotificationText(
    private val texts: TextSource,
    private val formatTime: (Instant) -> String,
) {
    fun showerTitle(peak: SkyEvent.ShowerPeak): String =
        texts.text(TextId.NOTIF_SHOWER_TITLE, peak.shower.name)

    /** Which way to look, then whether the moon is a problem. */
    fun showerBody(
        peak: SkyEvent.ShowerPeak,
        location: LatLong?,
    ): String {
        val direction =
            location?.let {
                texts.text(
                    TextId.NOTIF_SHOWER_DIRECTION,
                    compassPoint(azimuthDeg(peak.shower.radiant, peak.peakTime, it)),
                )
            }
        val moonLine =
            if (peak.moonIllumination < DARK_MOON_FRACTION) {
                texts.text(TextId.NOTIF_SHOWER_DARK_MOON, peak.shower.peakZhr)
            } else {
                texts.text(
                    TextId.NOTIF_SHOWER_BRIGHT_MOON,
                    (peak.moonIllumination * 100).roundToInt(),
                    peak.shower.peakZhr,
                )
            }
        return listOfNotNull(direction, moonLine).joinToString(" ")
    }

    fun digestTitle(): String = texts.text(TextId.NOTIF_DIGEST_TITLE)

    /** The widget's highlight sentences, verbatim; empty when there is nothing worth a look. */
    fun digestLines(sky: TonightSky): List<String> = sky.highlights.map { highlight(it).text }

    fun highlight(event: SkyEvent): HighlightText =
        when (event) {
            is SkyEvent.WellPlacedPlanet ->
                HighlightText(
                    texts.text(
                        TextId.TONIGHT_WELL_PLACED,
                        bodyName(event.body),
                        formatTime(event.from),
                    ),
                    texts.text(
                        TextId.TONIGHT_TRAILING_DIRECTION,
                        compassPoint(event.azimuthDeg),
                        event.bestAltitudeDeg.roundToInt(),
                    ),
                )
            is SkyEvent.SatellitePassTonight ->
                HighlightText(
                    texts.text(
                        TextId.TONIGHT_SATELLITE_PASS,
                        event.pass.satelliteName,
                        formatTime(event.pass.start),
                    ),
                    // One decimal and no more: the magnitude model is good to about half a
                    // magnitude (D94).
                    texts.text(
                        TextId.TONIGHT_TRAILING_PASS_PEAK,
                        event.pass.maxAltitudeDeg.roundToInt(),
                        event.pass.peakMagnitude,
                    ),
                )
            is SkyEvent.ShowerPeak ->
                HighlightText(
                    when (event.daysUntilPeak) {
                        0 -> texts.text(TextId.TONIGHT_SHOWER_PEAK, event.shower.name)
                        // "1 days" is ungrammatical, so one day has its own string.
                        1 -> texts.text(TextId.TONIGHT_SHOWER_TOMORROW, event.shower.name)
                        else ->
                            texts.text(
                                TextId.TONIGHT_SHOWER_DAYS,
                                event.shower.name,
                                event.daysUntilPeak,
                            )
                    },
                    if (event.moonIllumination < DARK_MOON_FRACTION) {
                        texts.text(TextId.TONIGHT_DARK_SKIES)
                    } else {
                        texts.text(
                            TextId.TONIGHT_TRAILING_MOON,
                            (event.moonIllumination * 100).roundToInt(),
                        )
                    },
                )
            is SkyEvent.MoonPhaseTonight ->
                HighlightText(
                    texts.text(
                        if (event.phase == LunarPhase.NEW) {
                            TextId.TONIGHT_NEW_MOON
                        } else {
                            TextId.TONIGHT_FULL_MOON
                        },
                    ),
                    formatTime(event.time),
                )
            is SkyEvent.BrightMoon ->
                HighlightText(
                    texts.text(TextId.TONIGHT_BRIGHT_MOON),
                    event.moonSet?.let { texts.text(TextId.MOON_SET_TIME, formatTime(it)) }
                        ?: "",
                )
            is SkyEvent.LunarEclipseUpcoming ->
                HighlightText(
                    eclipseType(event.circumstances),
                    formatTime(event.circumstances.greatestEclipse),
                )
            is SkyEvent.SolarEclipseUpcoming ->
                HighlightText(
                    solarEclipseType(event.circumstances),
                    texts.text(
                        TextId.TONIGHT_TRAILING_ECLIPSE_COVERED,
                        percentCovered(event.circumstances),
                        formatTime(event.circumstances.greatestEclipse),
                    ),
                )
        }

    /** [satelliteName] names a satellite that is not one of the stations. */
    fun passTitle(
        noradId: Int,
        satelliteName: String,
    ): String = texts.text(TextId.NOTIF_PASS_TITLE, stationName(noradId, satelliteName))

    fun passBody(passStart: Instant): String =
        texts.text(
            TextId.NOTIF_PASS_TEXT,
            formatTime(passStart),
        )

    fun eclipseTitle(eclipse: LunarEclipseCircumstances): String =
        texts.text(TextId.NOTIF_ECLIPSE_TITLE, eclipseType(eclipse))

    // "Begins around": the visible start the alert is timed from, not the peak.
    fun eclipseBody(eclipse: LunarEclipseCircumstances): String =
        texts.text(
            TextId.NOTIF_ECLIPSE_TEXT,
            formatTime(NotificationPlanner.eclipseAlertPoint(eclipse)),
        )

    /** The evening-before heads-up, so there is time to find eclipse glasses. */
    fun solarEclipseTomorrowTitle(eclipse: SolarEclipseCircumstances): String =
        texts.text(TextId.NOTIF_SOLAR_ECLIPSE_TOMORROW_TITLE, solarEclipseType(eclipse))

    fun solarEclipseSoonTitle(eclipse: SolarEclipseCircumstances): String =
        texts.text(TextId.NOTIF_SOLAR_ECLIPSE_SOON_TITLE, solarEclipseType(eclipse))

    /**
     * When it starts and how deep it gets, with the safety line. Near the path edge it reads as a
     * partial: promising totality there could have someone take their glasses off too soon.
     */
    fun solarEclipseBody(eclipse: SolarEclipseCircumstances): String {
        val begins = formatTime(eclipse.visibleBegin)
        val centralBegin = eclipse.centralBegin
        val centralEnd = eclipse.centralEnd
        val centralShown = eclipse.isCentral && !eclipse.nearPathEdge
        if (centralShown && centralBegin != null && centralEnd != null) {
            return texts.text(
                if (eclipse.type == SolarEclipseType.TOTAL) {
                    TextId.NOTIF_SOLAR_ECLIPSE_TOTAL_TEXT
                } else {
                    TextId.NOTIF_SOLAR_ECLIPSE_ANNULAR_TEXT
                },
                begins,
                formatTime(maxOf(centralBegin, eclipse.visibleBegin)),
                formatTime(minOf(centralEnd, eclipse.visibleEnd)),
            )
        }
        return texts.text(
            TextId.NOTIF_SOLAR_ECLIPSE_PARTIAL_TEXT,
            begins,
            percentCovered(eclipse),
            formatTime(eclipse.greatestEclipse),
        )
    }

    fun solarEclipseType(eclipse: SolarEclipseCircumstances): String =
        texts.text(
            when {
                eclipse.nearPathEdge && eclipse.pathType == SolarEclipseType.TOTAL ->
                    TextId.TONIGHT_SOLAR_ECLIPSE_EDGE_TOTAL
                eclipse.nearPathEdge -> TextId.TONIGHT_SOLAR_ECLIPSE_EDGE_ANNULAR
                eclipse.type == SolarEclipseType.TOTAL -> TextId.TONIGHT_SOLAR_ECLIPSE_TOTAL
                eclipse.type == SolarEclipseType.ANNULAR -> TextId.TONIGHT_SOLAR_ECLIPSE_ANNULAR
                else -> TextId.TONIGHT_SOLAR_ECLIPSE_PARTIAL
            },
        )

    private fun percentCovered(eclipse: SolarEclipseCircumstances): Int =
        (eclipse.obscuration * 100).roundToInt()

    fun eclipseType(eclipse: LunarEclipseCircumstances): String =
        texts.text(
            when (eclipse.type) {
                LunarEclipseType.TOTAL -> TextId.TONIGHT_LUNAR_ECLIPSE_TOTAL
                LunarEclipseType.PARTIAL -> TextId.TONIGHT_LUNAR_ECLIPSE_PARTIAL
                LunarEclipseType.PENUMBRAL -> TextId.TONIGHT_LUNAR_ECLIPSE_PENUMBRAL
                LunarEclipseType.NONE -> error("An eclipse alert must carry a real eclipse type")
            },
        )

    /** The short name a timeline lane carries; null for events that have no lane. */
    fun laneName(event: SkyEvent): String? =
        when (event) {
            is SkyEvent.WellPlacedPlanet -> bodyName(event.body)
            is SkyEvent.ShowerPeak -> event.shower.name
            is SkyEvent.SatellitePassTonight ->
                if (event.pass.noradId == SpaceStations.ISS_NORAD_ID) {
                    texts.text(TextId.SATELLITE_LANE_ISS)
                } else {
                    stationName(event.pass.noradId, event.pass.satelliteName)
                }
            else -> null
        }

    /** The stations have translated names; anything else is named by its element set. */
    private fun stationName(
        noradId: Int,
        satelliteName: String,
    ): String =
        when (noradId) {
            SpaceStations.ISS_NORAD_ID -> texts.text(TextId.SATELLITE_NAME_ISS)
            SpaceStations.TIANGONG_NORAD_ID -> texts.text(TextId.SATELLITE_NAME_TIANGONG)
            else -> satelliteName
        }

    /** The 16-point compass name for [azimuthDeg], as the rows and notifications word it. */
    fun compassPoint(azimuthDeg: Double): String =
        texts.text(TextId.compass(compassPointIndex(azimuthDeg)))

    private fun bodyName(body: SolarSystemBody): String =
        texts.text(
            when (body) {
                SolarSystemBody.SUN -> TextId.BODY_SUN
                SolarSystemBody.MOON -> TextId.BODY_MOON
                SolarSystemBody.MERCURY -> TextId.BODY_MERCURY
                SolarSystemBody.VENUS -> TextId.BODY_VENUS
                SolarSystemBody.EARTH -> TextId.BODY_EARTH
                SolarSystemBody.MARS -> TextId.BODY_MARS
                SolarSystemBody.JUPITER -> TextId.BODY_JUPITER
                SolarSystemBody.SATURN -> TextId.BODY_SATURN
                SolarSystemBody.URANUS -> TextId.BODY_URANUS
                SolarSystemBody.NEPTUNE -> TextId.BODY_NEPTUNE
                SolarSystemBody.PLUTO -> TextId.BODY_PLUTO
            },
        )
}
