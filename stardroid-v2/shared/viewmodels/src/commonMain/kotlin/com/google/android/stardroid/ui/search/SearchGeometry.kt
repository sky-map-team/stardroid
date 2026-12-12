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
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyProjection
import com.google.android.stardroid.render.api.Viewport
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The pure math behind the search overlay (layers-and-app.md): the arrow's screen bearing and
 * the seeking-color distance, derived from the same [SkyCamera] the renderer projects with. The
 * on-screen/off-screen decision itself uses `SkyProjection.worldToScreen` in the overlay — this
 * object covers the directions that projection can't give (targets beside or behind the eye).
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
     * Great-circle angle between the look direction and the target, normalized to 0..1 (0 =
     * dead ahead, 1 = directly behind). Drives v1's red-near → blue-far arrow tint; v1 used a
     * phi/theta metric normalized by √2·π — same endpoints, and monotonic like this one.
     */
    fun normalizedSeparation(
        camera: SkyCamera,
        target: Vector3,
    ): Double =
        acos((camera.lineOfSight.normalized() dot target.normalized()).coerceIn(-1.0, 1.0)) /
            PI

    /**
     * v1 `SearchHelper.targetInFocusRadiusImpl`: found when the target projects within half of
     * the focus radius — `min(W, H) − 20` px — of screen center; behind the eye is never found.
     */
    fun isTargetFound(
        camera: SkyCamera,
        widthPx: Int,
        heightPx: Int,
        target: Vector3,
    ): Boolean {
        if (widthPx <= 0 || heightPx <= 0) return false
        // Density only scales dp-sized primitives; the projection matrix ignores it.
        val point =
            SkyProjection(camera, Viewport(widthPx, heightPx, density = 1f))
                .worldToScreen(target)
                ?: return false
        val dx = point.xPx - widthPx / 2f
        val dy = point.yPx - heightPx / 2f
        val focusRadius = min(widthPx, heightPx) - FOCUS_RADIUS_INSET_PX
        val threshold = 0.5f * focusRadius
        return dx * dx + dy * dy < threshold * threshold
    }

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
        val separationDeg = normalizedSeparation(camera, t) * 180.0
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

    /** v1 `OverlayManager.resize`: the focus radius is the short screen side less this inset. */
    const val FOCUS_RADIUS_INSET_PX = 20f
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
