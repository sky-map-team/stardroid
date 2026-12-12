/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ScreenPoint
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyProjection
import com.google.android.stardroid.render.api.Viewport
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The pure math behind the search ring (search.md, layers-and-app.md): the arrow's screen
 * bearing, the tint's distance, and when the ring may leave the centre or must come back,
 * derived from the same [SkyCamera] the renderer projects with.
 */
object SearchGeometry {
    /**
     * Bearing from screen center toward [target], radians in **screen space**: 0 points right,
     * positive turns clockwise (y grows downward). Defined for every direction except the exact
     * look-direction axis — v1's `SearchArrow` phi/theta difference plus camera roll collapses
     * to exactly this: the target's components along the camera's right and up axes.
     */
    fun screenBearingRad(
        camera: SkyCamera,
        target: Vector3,
    ): Double {
        // gluLookAt's s-axis: the camera's screen-right direction.
        val right = (camera.lineOfSight cross camera.up).normalized()
        val dx = target dot right
        val dy = target dot camera.up
        return atan2(-dy, dx)
    }

    /**
     * Where [target] lands on a [bounds]-sized screen, or null when it is at or behind the eye
     * plane. The same projection the GL backend draws with (D21).
     */
    fun project(
        camera: SkyCamera,
        target: Vector3,
        bounds: GuidanceBounds,
    ): ScreenPoint? {
        if (bounds.widthPx <= 0 || bounds.heightPx <= 0) return null
        return SkyProjection(camera, Viewport(bounds.widthPx, bounds.heightPx, bounds.density))
            .worldToScreen(target)
    }

    /**
     * Whether the ring may leave the centre for [point]: inside a box smaller than the screen
     * (search.md, "Clearly in view"), so a target near an edge is still pointed at.
     */
    fun isClearlyInView(
        point: ScreenPoint?,
        bounds: GuidanceBounds,
    ): Boolean {
        if (point == null) return false
        val w = bounds.widthPx.toFloat()
        val h = bounds.heightPx.toFloat()
        val left = w * CLEAR_SIDE_FRACTION
        val top = h * CLEAR_TOP_FRACTION
        val bottom =
            h - bounds.bottomInsetPx - CLEAR_BOTTOM_GAP_DP * bounds.density -
                h * CLEAR_BOTTOM_FRACTION
        return point.xPx > left && point.xPx < w - left && point.yPx > top && point.yPx < bottom
    }

    /**
     * Whether a landed ring has lost [point]: judged against the whole screen, not the
     * [isClearlyInView] box, so a target drifting outwards doesn't make the ring flicker.
     */
    fun isLost(
        point: ScreenPoint?,
        bounds: GuidanceBounds,
    ): Boolean {
        if (point == null) return true
        val margin = ON_SCREEN_MARGIN_DP * bounds.density
        val w = bounds.widthPx.toFloat()
        val bottom = bounds.heightPx - bounds.bottomInsetPx - margin
        return point.xPx < margin || point.xPx > w - margin || point.yPx < margin ||
            point.yPx > bottom
    }

    /**
     * Great-circle angle from the look direction to [target], degrees: 0 dead ahead, 180 behind.
     * v1 tinted its arrow by a phi/theta metric instead, with the same endpoints.
     */
    fun separationDeg(
        camera: SkyCamera,
        target: Vector3,
    ): Double =
        acos((camera.lineOfSight.normalized() dot target.normalized()).coerceIn(-1.0, 1.0)) *
            RADIANS_TO_DEGREES

    /**
     * How far along the ring's amber (near) → blue (far) tint [separationDeg] is, 0..1: all
     * amber within 20°, all blue past 130° (the mockup's tint()).
     */
    fun tintFraction(separationDeg: Double): Float =
        ((separationDeg - TINT_NEAR_DEG) / TINT_SPAN_DEG).coerceIn(0.0, 1.0).toFloat()

    /**
     * What the search chip says about [target], in words. Below the horizon wins, then in view
     * ([inView]: the caller's own test, so the ring slice can swap its stricter one in), then
     * which way to turn: a direction needs more than [DIRECTION_THRESHOLD_DEG] off-axis each
     * way, and past [BEHIND_DEG] it is just "behind you". [zenith] is the observer's up in the
     * same frame as [target]; null (unknown) never counts as below the horizon.
     */
    fun targetStatus(
        camera: SkyCamera,
        target: Vector3,
        zenith: Vector3?,
        inView: Boolean,
    ): TargetStatus {
        val t = target.normalized()
        if (zenith != null && (t dot zenith.normalized()) < 0.0) {
            return TargetStatus(TargetStatus.Kind.BELOW_HORIZON)
        }
        if (inView) return TargetStatus(TargetStatus.Kind.IN_VIEW)

        val forward = camera.lineOfSight.normalized()
        val right = (forward cross camera.up).normalized()
        val separationDeg = separationDeg(camera, t)
        val degrees = separationDeg.roundToInt()
        if (separationDeg > BEHIND_DEG) return TargetStatus(TargetStatus.Kind.BEHIND, degrees)

        val dx = t dot right
        val dy = t dot camera.up
        val dz = t dot forward
        val horizontalDeg = atan2(dx, dz) * RADIANS_TO_DEGREES
        val verticalDeg = atan2(dy, hypot(dx, dz)) * RADIANS_TO_DEGREES
        val rightward = horizontalDeg > DIRECTION_THRESHOLD_DEG
        val leftward = horizontalDeg < -DIRECTION_THRESHOLD_DEG
        val upward = verticalDeg > DIRECTION_THRESHOLD_DEG
        val downward = verticalDeg < -DIRECTION_THRESHOLD_DEG
        val kind =
            when {
                upward && leftward -> TargetStatus.Kind.UP_LEFT
                upward && rightward -> TargetStatus.Kind.UP_RIGHT
                downward && leftward -> TargetStatus.Kind.DOWN_LEFT
                downward && rightward -> TargetStatus.Kind.DOWN_RIGHT
                leftward -> TargetStatus.Kind.LEFT
                rightward -> TargetStatus.Kind.RIGHT
                upward -> TargetStatus.Kind.UP
                downward -> TargetStatus.Kind.DOWN
                else -> TargetStatus.Kind.ALMOST_THERE
            }
        return TargetStatus(kind, degrees)
    }

    /** Past this angle from the look direction the chip says "Behind you". */
    const val BEHIND_DEG = 135.0

    /** Off-axis angle, each way, before the chip names a direction. */
    const val DIRECTION_THRESHOLD_DEG = 10.0

    private const val TINT_NEAR_DEG = 20.0
    private const val TINT_SPAN_DEG = 110.0

    // The mockup's box (search.md): the middle 56% of the width, from 15% below the top to
    // clear of whatever owns the bottom edge.
    private const val CLEAR_SIDE_FRACTION = 0.22f
    private const val CLEAR_TOP_FRACTION = 0.15f
    private const val CLEAR_BOTTOM_FRACTION = 0.08f
    private const val CLEAR_BOTTOM_GAP_DP = 16f
    private const val ON_SCREEN_MARGIN_DP = 26f
}

/** The chip's status line: a [kind] and, for the kinds that carry one, the angle to the target. */
data class TargetStatus(
    val kind: Kind,
    val separationDeg: Int? = null,
) {
    enum class Kind {
        IN_VIEW,
        BELOW_HORIZON,
        BEHIND,
        UP_LEFT,
        UP_RIGHT,
        DOWN_LEFT,
        DOWN_RIGHT,
        LEFT,
        RIGHT,
        UP,
        DOWN,
        ALMOST_THERE,
    }
}

/**
 * The screen the ring guides across, px. [bottomInsetPx] is the strip owned by whatever sits on
 * the bottom edge (the search bar, the navigation bar under it); a target there counts as hidden.
 */
data class GuidanceBounds(
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    val bottomInsetPx: Int = 0,
)
