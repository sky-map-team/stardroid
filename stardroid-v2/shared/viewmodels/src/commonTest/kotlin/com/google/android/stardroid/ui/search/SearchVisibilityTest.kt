/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.meanSiderealTimeDeg
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class SearchVisibilityTest {
    private val equator = LatLong(0.0, 0.0)

    /** The right ascension on the meridian at [NOW] for [equator]. */
    private val meridianRa = meanSiderealTimeDeg(NOW, 0.0)

    @Test
    fun `an object on the meridian at the zenith is overhead`() =
        runTest {
            // Straight up, any compass point is as good as another: only the height matters.
            val visibility = SearchVisibility.of({ RaDec(meridianRa, 0.0) }, NOW, equator)
            assertThat((visibility as Visibility.Up).height).isEqualTo(Visibility.Height.OVERHEAD)
        }

    @Test
    fun `an up object says which way to face and how high to look`() =
        runTest {
            // Due north of the zenith by 60°: 30° up in the north.
            val north = SearchVisibility.of({ RaDec(meridianRa, 60.0) }, NOW, equator)
            assertThat(north)
                .isEqualTo(Visibility.Up(SkyCheck.Compass.NORTH, Visibility.Height.MIDWAY))
            // 80° south of the zenith: 10° up in the south.
            val south = SearchVisibility.of({ RaDec(meridianRa, -80.0) }, NOW, equator)
            assertThat(south)
                .isEqualTo(Visibility.Up(SkyCheck.Compass.SOUTH, Visibility.Height.LOW))
        }

    @Test
    fun `a set object rising within a day gives its rise time`() =
        runTest {
            // Twelve hours of right ascension from the meridian: at the nadir, so rising in ~6 h.
            val position = RaDec(meridianRa + 180.0, 0.0)
            val visibility = SearchVisibility.of({ position }, NOW, equator)

            assertThat(visibility).isInstanceOf(Visibility.Rises::class)
            val rise = (visibility as Visibility.Rises).at
            assertThat((rise - NOW).inWholeMinutes.toDouble()).isWithin(10.0).of(6 * 60.0)
            assertThat(altitudeDeg(position, rise, equator)).isWithin(0.1).of(0.0)
        }

    @Test
    fun `an object that never rises here is below the horizon`() =
        runTest {
            val visibility =
                SearchVisibility.of({ RaDec(meridianRa, -80.0) }, NOW, LatLong(50.0, 0.0))
            assertThat(visibility).isEqualTo(Visibility.BelowHorizon)
        }

    @Test
    fun `an up object past the sky's limit is too faint - and only an up one is asked`() =
        runTest {
            var asked = 0
            val tooFaint: suspend (RaDec) -> Boolean = {
                asked++
                true
            }
            val up =
                SearchVisibility.of({ RaDec(meridianRa, 0.0) }, NOW, equator, tooFaint = tooFaint)
            assertThat(up).isEqualTo(Visibility.TooFaint)
            assertThat(asked).isEqualTo(1)

            val down =
                SearchVisibility.of(
                    { RaDec(meridianRa + 180.0, 0.0) },
                    NOW,
                    equator,
                    tooFaint = tooFaint,
                )
            assertThat(down).isInstanceOf(Visibility.Rises::class)
            assertThat(asked).isEqualTo(1)
        }

    @Test
    fun `the horizon allowance counts an object just under the line as up`() =
        runTest {
            // Just set in the west: half a degree below the geometric horizon.
            val position = RaDec(meridianRa - 90.5, 0.0)
            assertThat(SearchVisibility.of({ position }, NOW, equator))
                .isInstanceOf(Visibility.Rises::class)
            assertThat(SearchVisibility.of({ position }, NOW, equator, horizonDeg = -0.83))
                .isEqualTo(Visibility.Up(SkyCheck.Compass.WEST, Visibility.Height.LOW))
        }

    @Test
    fun `a satellite with a pass coming says when it starts`() {
        val soon = pass(start = NOW + 40.minutes)
        assertThat(SearchVisibility.ofSatellite(null, listOf(soon), NOW, equator))
            .isEqualTo(Visibility.Passes(soon.start, withinDay = true))

        val later = pass(start = NOW + 30.hours)
        assertThat(SearchVisibility.ofSatellite(null, listOf(later), NOW, equator))
            .isEqualTo(Visibility.Passes(later.start, withinDay = false))
    }

    @Test
    fun `a satellite mid-pass is up where it is now`() {
        val underway = pass(start = NOW - 2.minutes)
        val visibility =
            SearchVisibility.ofSatellite(RaDec(meridianRa, 0.0), listOf(underway), NOW, equator)
        assertThat((visibility as Visibility.Up).height).isEqualTo(Visibility.Height.OVERHEAD)
    }

    @Test
    fun `a satellite with no pass known has no visibility line - past passes don't count`() {
        assertThat(SearchVisibility.ofSatellite(null, emptyList(), NOW, equator)).isNull()
        val overhead = RaDec(meridianRa, 0.0)
        assertThat(SearchVisibility.ofSatellite(overhead, emptyList(), NOW, equator)).isNull()
        val over = pass(start = NOW - 20.minutes)
        assertThat(SearchVisibility.ofSatellite(null, listOf(over), NOW, equator)).isNull()
    }

    @Test
    fun `the soonest pass wins whatever order they come in`() {
        val first = pass(start = NOW + 1.hours)
        val second = pass(start = NOW + 3.hours)
        assertThat(SearchVisibility.ofSatellite(null, listOf(second, first), NOW, equator))
            .isEqualTo(Visibility.Passes(first.start, withinDay = true))
    }

    @Test
    fun `heights band by altitude`() {
        assertThat(SearchVisibility.heightOf(5.0)).isEqualTo(Visibility.Height.LOW)
        assertThat(SearchVisibility.heightOf(20.0)).isEqualTo(Visibility.Height.MIDWAY)
        assertThat(SearchVisibility.heightOf(50.0)).isEqualTo(Visibility.Height.HIGH)
        assertThat(SearchVisibility.heightOf(75.0)).isEqualTo(Visibility.Height.OVERHEAD)
    }

    @Test
    fun `the dot is green for up - amber for a pass coming - grey otherwise`() {
        assertThat(Visibility.Up(SkyCheck.Compass.EAST, Visibility.Height.LOW).dot)
            .isEqualTo(Visibility.Dot.UP)
        assertThat(Visibility.Passes(NOW, withinDay = true).dot).isEqualTo(Visibility.Dot.SOON)
        assertThat(Visibility.Rises(NOW).dot).isEqualTo(Visibility.Dot.NOT_UP)
        assertThat(Visibility.TooFaint.dot).isEqualTo(Visibility.Dot.NOT_UP)
        assertThat(Visibility.BelowHorizon.dot).isEqualTo(Visibility.Dot.NOT_UP)
    }

    private fun pass(start: Instant) =
        SatellitePass(
            satelliteName = "ISS (ZARYA)",
            noradId = 25544,
            start = start,
            culmination = start + 3.minutes,
            end = start + 6.minutes,
            maxAltitudeDeg = 60.0,
            startAzimuthDeg = 300.0,
            endAzimuthDeg = 120.0,
            peakMagnitude = -3.0,
            shadowEntry = null,
        )

    private companion object {
        val NOW = Instant.parse("2026-12-12T21:00:00Z")
    }
}
