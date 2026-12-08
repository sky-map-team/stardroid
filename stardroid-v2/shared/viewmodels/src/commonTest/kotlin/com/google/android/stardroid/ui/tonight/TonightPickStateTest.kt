/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.astronomy.azimuthDeg
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.PickReason
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.TonightPick
import com.google.android.stardroid.events.nightWindow
import com.google.android.stardroid.events.pickHistory
import com.google.android.stardroid.events.pickTonight
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.compassPointIndex
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.text.TextId
import com.google.android.stardroid.text.TextSource
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class TonightPickStateTest {
    private val text = NotificationText(TextSource { id, _ -> id.name }) { "t" }
    private val formatTime = { t: Instant -> t.toString() }

    @Test
    fun `before its window the card says where it starts and from when`() {
        val pick = pick(meridian = WINDOW.start + 3.hours)

        val card = pickCard(pick, WINDOW.start - 2.hours, LONDON, text, formatTime)

        assertThat(card.upNow).isFalse()
        assertThat(card.from).isEqualTo(WINDOW.start.toString())
        assertThat(card.best).isEqualTo((WINDOW.start + 3.hours).toString())
        assertThat(card.direction).isEqualTo(compassAt(WINDOW.start))
    }

    @Test
    fun `during its window the card says where it is now`() {
        val now = WINDOW.start + 1.hours

        val card = pickCard(pick(), now, LONDON, text, formatTime)

        assertThat(card.upNow).isTrue()
        assertThat(card.direction).isEqualTo(compassAt(now))
    }

    @Test
    fun `a meridian crossing outside the window is replaced by the window's middle`() {
        val card =
            pickCard(pick(meridian = WINDOW.end + 2.hours), WINDOW.start, LONDON, text, formatTime)

        assertThat(card.best).isEqualTo((WINDOW.start + 3.hours).toString())
    }

    @Test
    fun `the note falls back to the description`() {
        val noted = pickCard(pick(), WINDOW.start, LONDON, text, formatTime)
        val described =
            pickCard(
                pick(candidate = VEGA.copy(observingNote = null)),
                WINDOW.start,
                LONDON,
                text,
                formatTime,
            )

        assertThat(noted.note).isEqualTo("A blue-white jewel.")
        assertThat(described.note).isEqualTo("The fifth-brightest star.")
    }

    @Test
    fun `reasons carry what their chip needs`() {
        val minimum = WINDOW.start + 2.hours

        fun chip(reason: PickReason?) =
            pickCard(pick(reason = reason), WINDOW.start, LONDON, text, formatTime).reason

        assertThat(chip(PickReason.AlgolMinimum(minimum)))
            .isEqualTo(PickChip.AlgolMinimum(minimum.toString()))
        assertThat(chip(PickReason.ShowerRadiant(PERSEIDS)))
            .isEqualTo(PickChip.ShowerRadiant("Perseids"))
        assertThat(chip(PickReason.BrightMoon)).isEqualTo(PickChip.BrightMoon)
        assertThat(chip(null)).isNull()
    }

    @Test
    fun `the cache replays a block once and keeps the night's pick`() =
        runTest(timeout = CACHE_TIMEOUT) {
            val counts = Counts()
            val cache = counts.cache()
            val inputs = PickInputs(LONDON, listOf(VEGA), null, emptyList())

            val first = cache.pick(AUG_12, inputs)
            cache.pick(AUG_12, inputs)
            val next = cache.pick(AUG_13, inputs)

            assertThat(first).isNotNull()
            assertThat(next).isNotNull()
            assertThat(counts.replays).isEqualTo(1)
            assertThat(counts.picks).isEqualTo(2)
        }

    @Test
    fun `the cache replays again for a new location or a new pool`() =
        runTest(timeout = CACHE_TIMEOUT) {
            val counts = Counts()
            val cache = counts.cache()
            val inputs = PickInputs(LONDON, listOf(VEGA), null, emptyList())

            cache.pick(AUG_12, inputs)
            cache.pick(nightWindow(NOON_AUG_12, PARIS), inputs.copy(location = PARIS))
            cache.pick(
                nightWindow(NOON_AUG_12, PARIS),
                inputs.copy(location = PARIS, faintestLimit = 4.0),
            )

            assertThat(counts.replays).isEqualTo(3)
        }

    private class Counts {
        var replays = 0
        var picks = 0

        fun cache() =
            TonightPickCache(
                replay = { night, it ->
                    replays++
                    pickHistory(night, it.location, it.candidates, it.faintestLimit, it.showers)
                },
                choose = { night, it, history ->
                    picks++
                    pickTonight(
                        night,
                        it.location,
                        it.candidates,
                        it.faintestLimit,
                        it.showers,
                        history = history,
                    )
                },
            )
    }

    private fun compassAt(t: Instant) =
        TextId.compass(compassPointIndex(azimuthDeg(VEGA.position, t, LONDON))).name

    private fun pick(
        candidate: FeaturedCandidate = VEGA,
        meridian: Instant = WINDOW.start + 3.hours,
        reason: PickReason? = null,
    ) = TonightPick(candidate, WINDOW, 70.0, meridian, reason)

    private companion object {
        // Each replay takes seconds on the iOS simulator, more on a loaded machine.
        val CACHE_TIMEOUT = 5.minutes
        val LONDON = LatLong(51.51, -0.13)
        val PARIS = LatLong(48.86, 2.35)
        val NOON_AUG_12 = Instant.parse("2024-08-12T12:00:00Z")
        val AUG_12: NightWindow = nightWindow(NOON_AUG_12, LONDON)
        val AUG_13: NightWindow = nightWindow(Instant.parse("2024-08-13T12:00:00Z"), LONDON)
        val WINDOW =
            TimeSpan(Instant.parse("2024-08-12T21:00:00Z"), Instant.parse("2024-08-13T03:00:00Z"))
        val VEGA =
            FeaturedCandidate(
                id = CelestialObjectId("star/vega"),
                name = "Vega",
                position = RaDec(279.23, 38.78),
                kind = PickKind.STAR,
                magnitude = 0.03,
                equipment = Equipment.NAKED_EYE,
                interest = 0.8,
                needsDarkSky = false,
                imageRef = "stars/vega.webp",
                imageCredit = "NASA",
                observingNote = "A blue-white jewel.",
                description = "The fifth-brightest star.",
            )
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
