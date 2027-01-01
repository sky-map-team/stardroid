/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import com.google.android.stardroid.camera.fullAngleDeg
import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.tan

/**
 * One lens of a virtual multi-lens camera: from zoom ratio [fromZoom] it supplies the picture,
 * and there the visible short half-side's tangent is [halfTan].
 */
data class ArLens(
    val fromZoom: Double,
    val halfTan: Double,
)

/**
 * What the physical camera can do, reported once it is up (camera-ar-mode.md/D64): the
 * short-side FOV that locks the map's zoom (null when the characteristics are unusable —
 * the map FOV then stays free), the digital zoom envelope, the AE-compensation range
 * (0..0 when unsupported — the exposure slider hides), and the manual-sensor envelope for
 * the temporary ISO/shutter dev controls (null when the device lacks `MANUAL_SENSOR`).
 */
data class ArCameraSpecs(
    val shortSideFovDeg: Double?,
    val zoomMin: Double,
    val zoomMax: Double,
    val exposureMin: Int,
    val exposureMax: Int,
    val isoRange: IntRange? = null,
    val exposureTimeRangeNs: LongRange? = null,
    val lenses: List<ArLens> = emptyList(),
) {
    /** The short-side FOV at zoom [ratio]: per lens where [lenses] says, else from one lens. */
    fun fovAtZoom(ratio: Double): Double? {
        val base = shortSideFovDeg ?: return null
        val lens =
            lenses.lastOrNull { ratio >= it.fromZoom } ?: lenses.firstOrNull()
                ?: return zoomedFovDeg(base, ratio)
        return fullAngleDeg(lens.halfTan * lens.fromZoom / ratio)
    }
}

/**
 * The FOV a lens of [baseFovDeg] shows at [zoomRatio]. Zoom magnifies the image plane, so it
 * divides the tangent of the half angle, not the angle.
 */
fun zoomedFovDeg(
    baseFovDeg: Double,
    zoomRatio: Double,
): Double = 2 * atan(tan(baseFovDeg / 2 * DEGREES_TO_RADIANS) / zoomRatio) * RADIANS_TO_DEGREES

/** A manual sensor exposure (AE off): what the hardware edge applies while set. */
data class ArManualExposure(
    val iso: Int,
    val exposureTimeNs: Long,
)

/**
 * The in-AR control panel's state, null while the camera layer is off. Scrim is the camera
 * dimmer the GL layer draws (`RenderState.cameraScrim`) — the value here is the user's
 * setting; night mode's ~65% floor applies downstream in the render state, not here, so the
 * slider stays where the user left it. [isoFraction]/[shutterFraction] are the temporary
 * manual-exposure dev sliders (0 = auto, log-scaled across the sensor's range).
 */
data class ArUiState(
    val scrim: Double,
    val exposureIndex: Int,
    val exposureMin: Int,
    val exposureMax: Int,
    val isoFraction: Double = 0.0,
    val shutterFraction: Double = 0.0,
    val manualExposureSupported: Boolean = false,
) {
    val exposureSupported: Boolean get() = exposureMin != 0 || exposureMax != 0

    /** Manual ISO/shutter is in control: the camera's AE is off, so the exposure slider is inert. */
    val manualActive: Boolean get() = isoFraction > 0.0 || shutterFraction > 0.0
}

/**
 * Slider-fraction ↔ sensor-value mapping for the temporary manual-exposure controls:
 * logarithmic, because both ISO and shutter time are perceived in stops. Fraction 0 means
 * "auto"; the usable scale starts just above it.
 */
object ArExposureMath {
    fun isoForFraction(
        range: IntRange,
        fraction: Double,
    ): Int = logInterpolate(range.first.toDouble(), range.last.toDouble(), fraction).roundToInt()

    fun exposureTimeForFraction(
        rangeNs: LongRange,
        fraction: Double,
    ): Long =
        logInterpolate(rangeNs.first.toDouble(), rangeNs.last.toDouble(), fraction)
            .roundToLong()

    private fun logInterpolate(
        min: Double,
        max: Double,
        fraction: Double,
    ): Double {
        val f = fraction.coerceIn(0.0, 1.0)
        return exp(ln(min) + (ln(max) - ln(min)) * f)
    }
}

/**
 * How much to dim the camera so it does not drown out the map, from the preview's mean
 * brightness. A dark sky needs none; a bright, lit or hazy view ramps up to a ceiling. The
 * constants are first guesses, tuned against the live readout on a device.
 */
object ArScrimMath {
    /** Mean preview luma (0–1) at or below which the camera never competes with the map. */
    const val CLEAR_LUMA = 0.30

    /** Mean preview luma at which the dimming reaches its ceiling. */
    const val FULL_LUMA = 0.60

    /** The most auto-dimming applies in day mode. */
    const val CEILING = 0.55

    /** Night mode's ceiling (D64's old fixed floor): protects dark adaptation when bright. */
    const val NIGHT_CEILING = 0.65

    /** Dimming comes in steps this size, so the GL layer is not redrawn for every wobble. */
    private const val STEP = 0.05

    fun autoScrim(
        luma: Double,
        night: Boolean,
    ): Double {
        val ramp = ((luma - CLEAR_LUMA) / (FULL_LUMA - CLEAR_LUMA)).coerceIn(0.0, 1.0)
        val raw = ramp * if (night) NIGHT_CEILING else CEILING
        return kotlin.math.round(raw / STEP) * STEP
    }
}
