/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.math.Matrix3
import com.google.android.stardroid.math.Vector3
import kotlin.math.cos
import kotlin.math.sin

/**
 * The observer's ground frame (#1586): x east, y north (true north), z up. East-north-up rather
 * than north-east-up because it is right-handed, so [SkyCamera.groundToSky] is a rotation and a
 * camera moved into this frame does not mirror the screen.
 */
object GroundFrame {
    val EAST = Vector3(1.0, 0.0, 0.0)
    val NORTH = Vector3(0.0, 1.0, 0.0)
    val ZENITH = Vector3(0.0, 0.0, 1.0)

    /**
     * The [SkyCamera.groundToSky] for a local frame given as celestial unit vectors. Takes north
     * first, as `LocalFrame` does, but the columns are east-north-up: that reorder is the trap.
     */
    fun groundToSky(
        trueNorth: Vector3,
        trueEast: Vector3,
        up: Vector3,
    ): Matrix3 = Matrix3.fromVectors(trueEast, trueNorth, up)

    /** The ground-frame unit vector at [altDeg] above the horizon, [azDeg] east of north. */
    fun direction(
        altDeg: Double,
        azDeg: Double,
    ): Vector3 {
        val alt = altDeg * DEGREES_TO_RADIANS
        val az = azDeg * DEGREES_TO_RADIANS
        val cosAlt = cos(alt)
        return Vector3(cosAlt * sin(az), cosAlt * cos(az), sin(alt))
    }
}

/**
 * This gradient with its zenith taken from [camera], so the ground's edge and the dome's horizon
 * terms sit on the same horizon as the [SceneFrame.GROUND] scenes drawn with that camera.
 */
fun SkyGradient.alignedWith(camera: SkyCamera): SkyGradient {
    val zenith = camera.zenith ?: return this
    return if (zenith == zenithDirection) this else copy(zenithDirection = zenith)
}

/**
 * One frame's camera, projection and limit for each [SceneFrame], all from a single camera
 * snapshot. A backend builds this once per frame and draws each scene with [forScene].
 */
class SceneViews(
    camera: SkyCamera,
    viewport: Viewport,
    limit: FrameLimit,
) {
    class View(
        val camera: SkyCamera,
        val projection: SkyProjection,
        val limit: FrameLimit,
    )

    val sky = View(camera, SkyProjection(camera, viewport), limit)

    /**
     * [camera] with its look and up directions expressed in the ground frame. Projecting a
     * ground-frame vertex with it lands exactly where projecting that vertex's celestial direction
     * with [camera] would, so a [SceneFrame.GROUND] scene draws by swapping views, with no change
     * to geometry or shaders.
     */
    val ground: View? =
        camera.skyToGround?.let { skyToGround ->
            val groundCamera =
                SkyCamera(skyToGround * camera.lineOfSight, skyToGround * camera.up, camera.fovDeg)
            View(
                groundCamera,
                SkyProjection(groundCamera, viewport),
                FrameLimit(limit.limit, limit.zenith?.let { skyToGround * it }),
            )
        }

    /** The view [scene] draws with, or null when it cannot be placed this frame. */
    fun forScene(scene: LayerScene): View? =
        when (scene.frame) {
            SceneFrame.SKY -> sky
            SceneFrame.GROUND -> ground
        }
}
