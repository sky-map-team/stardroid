/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.illuminationPercent
import com.google.android.stardroid.astronomy.moonWidgetModel
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.surfaces.HighlightDot
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.text.TextSource
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes

class TonightShareCardTest {
    private val at = LocalDateTime(2024, 8, 12, 18, 0, 0).toInstant(TimeZone.UTC)
    private val text =
        NotificationText(
            TextSource {
                    id,
                    args,
                ->
                "$id(${args.joinToString()})"
            },
        ) { "t" }

    private fun card(
        events: List<SkyEvent>,
        location: LatLong? = LONDON,
        time: Instant = at,
        dull: Boolean = false,
        comingUp: List<ComingUpRow> = emptyList(),
    ) = tonightShareCard(
        at = time,
        location = location,
        highlights = events,
        date = "12 Aug 2024",
        comingUp = comingUp,
        dull = dull,
        text = text,
        formatTime = { "t" },
        formatDate = { it.toString() },
        zone = TimeZone.UTC,
        imageFor = { if (it == "planet/jupiter") "planets/hubble_jupiter.webp" else null },
    )

    private fun planet(
        body: SolarSystemBody,
        quality: Double,
    ) = SkyEvent.WellPlacedPlanet(body, at, 40.0, 180.0, quality)

    private fun pass(quality: Double) =
        SkyEvent.SatellitePassTonight(
            SatellitePass(
                satelliteName = "ISS (ZARYA)",
                noradId = 25544,
                start = at,
                culmination = at + 3.minutes,
                end = at + 6.minutes,
                maxAltitudeDeg = 60.0,
                startAzimuthDeg = 270.0,
                endAzimuthDeg = 90.0,
                peakMagnitude = -2.0,
                shadowEntry = null,
            ),
            quality,
        )

    private fun shower(moonIllumination: Double) =
        SkyEvent.ShowerPeak(PERSEIDS, at, 0, moonIllumination, 0.8)

    private val row =
        ComingUpRow(ComingUpKind.SHOWER_PEAK, "Geminids", "14 Dec", 2, true, HighlightDot.GOLD, "x")

    @Test
    fun `no location means no card`() {
        assertThat(card(listOf(planet(SolarSystemBody.JUPITER, 0.66)), location = null)).isNull()
    }

    @Test
    fun `the Moon comes from the ephemeris whatever the highlights are`() {
        val model = moonWidgetModel(at, LONDON)
        val moon = card(emptyList())!!.moon
        assertThat(moon.phase).isEqualTo(model.phase)
        assertThat(moon.illuminationPercent).isEqualTo(model.illuminationPercent)
        assertThat(moon.waxing).isEqualTo(model.waxing)
        assertThat(moon.mirrored).isFalse()
    }

    @Test
    fun `the Moon waxes after the new Moon and wanes after the full`() {
        // New Moon 4 Aug 2024, full Moon 19 Aug.
        assertThat(card(emptyList())!!.moon.waxing).isTrue()
        val waning = LocalDateTime(2024, 8, 25, 18, 0, 0).toInstant(TimeZone.UTC)
        assertThat(card(emptyList(), time = waning)!!.moon.waxing).isFalse()
    }

    @Test
    fun `a southern hemisphere Moon is mirrored`() {
        assertThat(card(emptyList(), location = SYDNEY)!!.moon.mirrored).isTrue()
    }

    @Test
    fun `a Moon phase event only changes the label`() {
        val plain = card(emptyList())!!.moon
        val full = card(listOf(SkyEvent.MoonPhaseTonight(LunarPhase.FULL, at, 0.7)))!!
        assertThat(full.moon.phase).isEqualTo(LunarPhase.FULL)
        assertThat(full.moon.illuminationPercent).isEqualTo(plain.illuminationPercent)
        assertThat(full.tiles).isEmpty()
    }

    @Test
    fun `a bright Moon adds nothing`() {
        val bright = card(listOf(SkyEvent.BrightMoon(0.9, null, 0.3)))!!
        assertThat(bright.tiles).isEmpty()
        assertThat(bright.moon).isEqualTo(card(emptyList())!!.moon)
    }

    @Test
    fun `dropping the Moon events still leaves three tiles`() {
        val events =
            listOf(
                SkyEvent.MoonPhaseTonight(LunarPhase.NEW, at, 0.9),
                planet(SolarSystemBody.VENUS, 0.68),
                planet(SolarSystemBody.JUPITER, 0.66),
                planet(SolarSystemBody.SATURN, 0.62),
            )
        val tiles = card(events)!!.tiles
        assertThat(tiles.map { it.name })
            .isEqualTo(listOf("BODY_VENUS()", "BODY_JUPITER()", "BODY_SATURN()"))
        assertThat(tiles.map { it.kind }.toSet()).isEqualTo(setOf(ShareTileKind.PLANET))
    }

    @Test
    fun `at most three tiles follow the Moon`() {
        val events = List(4) { planet(SolarSystemBody.MARS, 0.58) }
        assertThat(card(events)!!.tiles.size).isEqualTo(3)
    }

    @Test
    fun `a planet tile has its photo and a time`() {
        val tile = card(listOf(planet(SolarSystemBody.JUPITER, 0.66)))!!.tiles.single()
        assertThat(tile.imageRef).isEqualTo("planets/hubble_jupiter.webp")
        assertThat(tile.objectId).isEqualTo("planet/jupiter")
        assertThat(tile.time).isEqualTo("t")
    }

    @Test
    fun `a shower under a dark Moon says dark skies and otherwise gives its date`() {
        val dark = card(listOf(shower(0.1)))!!.tiles.single()
        assertThat(dark.time).isEqualTo("TONIGHT_DARK_SKIES()")
        assertThat(dark.imageRef).isNull()
        assertThat(card(listOf(shower(0.9)))!!.tiles.single().time).isEqualTo("2024-08-12")
    }

    @Test
    fun `a pass just under the bar is dropped and one just over stays`() {
        assertThat(card(listOf(pass(0.54)))!!.tiles).isEmpty()
        val kept = card(listOf(pass(0.56)))!!.tiles.single()
        assertThat(kept.kind).isEqualTo(ShareTileKind.SATELLITE)
        assertThat(kept.name).isEqualTo("SATELLITE_NAME_ISS()")
    }

    @Test
    fun `the next event shows on a dull night and with fewer than two tiles counting the Moon`() {
        val busy = listOf(planet(SolarSystemBody.JUPITER, 0.66))
        assertThat(card(busy, comingUp = listOf(row))!!.next).isNull()
        assertThat(card(busy, dull = true, comingUp = listOf(row))!!.next).isEqualTo(row)
        assertThat(card(emptyList(), comingUp = listOf(row))!!.next).isEqualTo(row)
    }

    private companion object {
        val LONDON = LatLong(51.51, -0.13)
        val SYDNEY = LatLong(-33.87, 151.21)
        val PERSEIDS =
            MeteorShower(
                id = CelestialObjectId("shower/perseids"),
                name = "Perseids",
                radiant = RaDec(46.2, 57.4),
                activeFrom = MonthDay(7, 17),
                peak = MonthDay(8, 12),
                activeTo = MonthDay(8, 24),
                peakZhr = 100,
            )
    }
}
