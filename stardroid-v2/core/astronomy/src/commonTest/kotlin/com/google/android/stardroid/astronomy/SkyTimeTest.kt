/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.astronomy

import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

class SkyTimeTest {
    private val shown = utc(2026, 12, 18, 22)

    // meanSiderealTimeDeg reads whole milliseconds: 4e-6° of the Earth's turn.
    private val tolerance = 1e-5

    @Test
    fun `off whole-day playback the rotation is the instant`() {
        assertThat(SkyTime.holdingTimeOfDay(shown, shown).rotation).isEqualTo(shown)
        assertThat(SkyTime(shown).rotation).isEqualTo(shown)
    }

    @Test
    fun `between whole days the rotation only creeps by the sidereal drift`() {
        val held = SkyTime.holdingTimeOfDay(shown, shown + 0.4.days)
        assertThat(held.instant).isEqualTo(shown + 0.4.days)
        assertThat(turnDeg(shown, held.rotation)).isWithin(tolerance).of(0.4 * 0.98564737)
    }

    @Test
    fun `sidereal time is continuous when the day shown moves on`() {
        val before = SkyTime.holdingTimeOfDay(shown, shown + 0.5.days - 1.milliseconds)
        val after = SkyTime.holdingTimeOfDay(shown + 1.days, shown + 0.5.days + 1.milliseconds)
        assertThat(turnDeg(before.rotation, after.rotation)).isWithin(tolerance).of(0.0)
    }

    @Test
    fun `sidereal time is continuous when backward playback moves the day shown back`() {
        val before = SkyTime.holdingTimeOfDay(shown, shown - 0.5.days + 1.milliseconds)
        val after = SkyTime.holdingTimeOfDay(shown - 1.days, shown - 0.5.days - 1.milliseconds)
        assertThat(turnDeg(before.rotation, after.rotation)).isWithin(tolerance).of(0.0)
    }

    @Test
    fun `the held rotation lands on the true sky at each whole day`() {
        val held = SkyTime.holdingTimeOfDay(shown + 3.days, shown + 3.days)
        assertThat(turnDeg(shown + 3.days, held.rotation)).isWithin(1e-9).of(0.0)
    }

    @Test
    fun `the observer has the held rotation's local sidereal time at the instant`() {
        val held = SkyTime.holdingTimeOfDay(shown, shown + 0.3.days)
        val location = LatLong(51.5, -0.1)
        val observer = held.observerFor(location)
        assertThat(observer.latitudeDeg).isEqualTo(location.latitudeDeg)
        val atInstant = meanSiderealTimeDeg(held.instant, observer.longitudeDeg)
        val atRotation = meanSiderealTimeDeg(held.rotation, location.longitudeDeg)
        assertThat(signedDeg(atInstant - atRotation)).isWithin(tolerance).of(0.0)
    }

    @Test
    fun `off whole-day playback the observer is unmoved`() {
        val location = LatLong(51.5, -0.1)
        assertThat(SkyTime(shown).observerFor(location)).isEqualTo(location)
    }

    private fun turnDeg(
        from: Instant,
        to: Instant,
    ) = signedDeg(meanSiderealTimeDeg(to, 0.0) - meanSiderealTimeDeg(from, 0.0))

    private fun signedDeg(deg: Double) = ((deg % 360.0) + 540.0) % 360.0 - 180.0
}
