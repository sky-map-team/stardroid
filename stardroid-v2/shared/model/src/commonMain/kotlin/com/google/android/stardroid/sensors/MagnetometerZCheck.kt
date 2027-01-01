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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.sqrt

/**
 * Looks for a magnetometer whose Z axis is backwards. The angle between gravity and the magnetic
 * field (the dip) doesn't depend on how the phone is held, so each reading can be compared with
 * the geomagnetic model both as reported and with Z negated.
 *
 * Only readings that can tell the two apart count, and readings matching neither (interference,
 * acceleration, bad calibration) are dropped. A steel desk or magnetic case can mimic a backwards
 * axis while the phone sits still, so REVERSED also needs readings from different poses.
 */
class MagnetometerZCheck {
    enum class Verdict { NORMAL, REVERSED }

    private var normal = 0
    private var reversed = 0
    private var firstReversedUp: Vector3? = null
    private var reversedPoseVaried = false

    /**
     * [acceleration] (m/s², pointing up at rest) and [magneticField] (µT) are in the same device
     * frame. [expectedDipDeg] is positive downwards. Returns a verdict once there is one.
     */
    fun add(
        acceleration: Vector3,
        magneticField: Vector3,
        expectedDipDeg: Double,
        expectedStrengthMicroTesla: Double,
    ): Verdict? {
        val gravity = acceleration.length()
        val strength = magneticField.length()
        if (abs(gravity - STANDARD_GRAVITY) > GRAVITY_TOLERANCE) return null
        val strengthError = abs(strength - expectedStrengthMicroTesla)
        if (strengthError > STRENGTH_TOLERANCE * expectedStrengthMicroTesla) return null

        val horizontal = acceleration.x * magneticField.x + acceleration.y * magneticField.y
        val vertical = acceleration.z * magneticField.z
        val reported = dipDeg(horizontal + vertical, gravity * strength)
        val flipped = dipDeg(horizontal - vertical, gravity * strength)
        if (abs(reported - flipped) < MIN_SEPARATION_DEG) return null
        when {
            abs(reported - expectedDipDeg) <= DIP_TOLERANCE_DEG -> normal++
            abs(flipped - expectedDipDeg) <= DIP_TOLERANCE_DEG -> {
                reversed++
                val first = firstReversedUp ?: acceleration.also { firstReversedUp = it }
                if (angleDeg(first, acceleration) >= MIN_POSE_CHANGE_DEG) reversedPoseVaried = true
            }
            else -> return null
        }

        val total = normal + reversed
        return when {
            total < MIN_READINGS -> null
            normal >= MAJORITY * total -> Verdict.NORMAL
            reversed >= MAJORITY * total && reversedPoseVaried -> Verdict.REVERSED
            else -> null
        }
    }

    private fun dipDeg(
        dotWithUp: Double,
        magnitudes: Double,
    ) = asin((-dotWithUp / magnitudes).coerceIn(-1.0, 1.0)) * 180.0 / PI

    private fun angleDeg(
        a: Vector3,
        b: Vector3,
    ): Double {
        val cosine = (a.x * b.x + a.y * b.y + a.z * b.z) / (a.length() * b.length())
        return acos(cosine.coerceIn(-1.0, 1.0)) * 180.0 / PI
    }

    private fun Vector3.length() = sqrt(x * x + y * y + z * z)

    private companion object {
        const val STANDARD_GRAVITY = 9.81

        // Untested on hardware: loose enough for a phone's calibration error and the model's
        // local error, tight enough to reject acceleration and nearby metal.
        const val GRAVITY_TOLERANCE = 0.5
        const val STRENGTH_TOLERANCE = 0.2
        const val DIP_TOLERANCE_DEG = 12.0

        // Nearly three tolerances, so no reading is close to matching both.
        const val MIN_SEPARATION_DEG = 35.0

        // More than a phone wobbles while resting on the same surface.
        const val MIN_POSE_CHANGE_DEG = 30.0

        // About 10 s of agreement, given one reading a second.
        const val MIN_READINGS = 10
        const val MAJORITY = 0.8
    }
}
