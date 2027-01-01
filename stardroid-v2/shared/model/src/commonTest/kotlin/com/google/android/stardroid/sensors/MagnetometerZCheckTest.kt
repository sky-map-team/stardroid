/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.sensors

import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.sensors.MagnetometerZCheck.Verdict
import com.google.android.stardroid.testing.assertThat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

class MagnetometerZCheckTest {
    private val check = MagnetometerZCheck()
    private val flat = Vector3(0.0, 0.0, 9.81)
    private val upright = Vector3(0.0, 9.81, 0.0)

    /** A 50 µT field dipping [dipDeg], seen by a phone lying flat with its top to the north. */
    private fun fieldWhenFlat(dipDeg: Double): Vector3 {
        val dip = dipDeg * PI / 180.0
        return Vector3(0.0, 50.0 * cos(dip), -50.0 * sin(dip))
    }

    /** Gravity and field with the top of the phone raised [tiltDeg] from flat. */
    private fun tilted(tiltDeg: Double): Vector3 {
        val tilt = tiltDeg * PI / 180.0
        return Vector3(0.0, 9.81 * sin(tilt), 9.81 * cos(tilt))
    }

    private fun tiltedField(
        tiltDeg: Double,
        dipDeg: Double,
    ): Vector3 {
        val tilt = tiltDeg * PI / 180.0
        val flatField = fieldWhenFlat(dipDeg)
        return Vector3(
            flatField.x,
            flatField.y * cos(tilt) + flatField.z * sin(tilt),
            flatField.z * cos(tilt) - flatField.y * sin(tilt),
        )
    }

    private fun feed(
        acceleration: Vector3,
        field: Vector3,
        expectedDip: Double,
        times: Int = 10,
    ): Verdict? {
        var verdict: Verdict? = null
        repeat(times) { verdict = check.add(acceleration, field, expectedDip, 50.0) }
        return verdict
    }

    private fun Vector3.flipZ() = Vector3(x, y, -z)

    @Test
    fun `a healthy magnetometer is normal in either hemisphere`() {
        assertThat(feed(flat, fieldWhenFlat(60.0), 60.0)).isEqualTo(Verdict.NORMAL)
        assertThat(feed(flat, fieldWhenFlat(-60.0), -60.0)).isEqualTo(Verdict.NORMAL)
    }

    @Test
    fun `a backwards Z axis is reversed`() {
        val field = fieldWhenFlat(60.0).flipZ()
        feed(flat, field, 60.0, times = 5)
        assertThat(feed(tilted(45.0), tiltedField(45.0, 60.0).flipZ(), 60.0, times = 5))
            .isEqualTo(Verdict.REVERSED)
    }

    @Test
    fun `one pose alone cannot say reversed`() {
        assertThat(feed(flat, fieldWhenFlat(60.0).flipZ(), 60.0, times = 30)).isNull()
    }

    @Test
    fun `a tilted healthy phone is normal even at the equator`() {
        assertThat(feed(tilted(45.0), tiltedField(45.0, 0.0), 0.0)).isEqualTo(Verdict.NORMAL)
    }

    @Test
    fun `no verdict when readings disagree`() {
        feed(flat, fieldWhenFlat(60.0).flipZ(), 60.0, times = 3)
        assertThat(feed(flat, fieldWhenFlat(60.0), 60.0, times = 7)).isNull()
    }

    @Test
    fun `no verdict from too few readings`() {
        assertThat(feed(flat, fieldWhenFlat(60.0), 60.0, times = 9)).isNull()
    }

    @Test
    fun `no verdict when Z does not matter`() {
        // Held upright facing north, the dip comes from Y alone.
        val field = Vector3(0.0, -50.0 * sin(PI / 3), -50.0 * cos(PI / 3))
        assertThat(feed(upright, field, 60.0)).isNull()
    }

    @Test
    fun `no verdict from a flat phone near the magnetic equator`() {
        assertThat(feed(flat, fieldWhenFlat(5.0), 5.0)).isNull()
    }

    @Test
    fun `interference and movement are ignored`() {
        val field = fieldWhenFlat(60.0)
        val strong = Vector3(field.x * 2, field.y * 2, field.z * 2)
        assertThat(feed(flat, strong, 60.0)).isNull()
        assertThat(feed(Vector3(0.0, 0.0, 14.0), field, 60.0)).isNull()
        assertThat(feed(flat, fieldWhenFlat(20.0), 60.0)).isNull()
    }
}
