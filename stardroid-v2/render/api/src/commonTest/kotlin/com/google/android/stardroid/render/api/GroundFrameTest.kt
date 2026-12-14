/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.Matrix3
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.testing.assertThat
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertFailsWith

class GroundFrameTest {
    // An observer frame tilted off every celestial axis, so no component lines up by accident.
    private val up = Vector3(0.3, -0.5, 0.8).normalized()
    private val trueNorth = (Vector3(0.0, 0.0, 1.0) - up * up.z).normalized()
    private val trueEast = trueNorth cross up
    private val groundToSky = GroundFrame.groundToSky(trueNorth, trueEast, up)

    private val lineOfSight = Vector3(1.0, 1.0, 0.2).normalized()
    private val camera =
        SkyCamera(
            lineOfSight = lineOfSight,
            up = orthogonalUp(lineOfSight, Vector3(-0.1, 0.1, 1.0)),
            fovDeg = 60.0,
            groundToSky = groundToSky,
        )

    private val viewport = Viewport(1080, 1920, 2.0f)

    @Test
    fun `the ground basis maps onto the observer's frame - and is a rotation`() {
        assertThat((groundToSky * GroundFrame.EAST).distanceTo(trueEast)).isLessThan(TOL)
        assertThat((groundToSky * GroundFrame.NORTH).distanceTo(trueNorth)).isLessThan(TOL)
        assertThat((groundToSky * GroundFrame.ZENITH).distanceTo(up)).isLessThan(TOL)
        assertThat(groundToSky.determinant).isWithin(TOL).of(1.0)
        assertThat(camera.zenith!!.distanceTo(up)).isLessThan(TOL)
    }

    @Test
    fun `direction measures azimuth east of north and altitude up from the horizon`() {
        assertThat(GroundFrame.direction(0.0, 0.0).distanceTo(GroundFrame.NORTH)).isLessThan(TOL)
        assertThat(GroundFrame.direction(0.0, 90.0).distanceTo(GroundFrame.EAST)).isLessThan(TOL)
        assertThat(GroundFrame.direction(90.0, 123.0).distanceTo(GroundFrame.ZENITH))
            .isLessThan(TOL)
        val ne = GroundFrame.direction(45.0, 45.0)
        assertThat(ne.distanceTo(Vector3(0.5, 0.5, sqrt(0.5)))).isLessThan(TOL)
    }

    @Test
    fun `a ground-frame point projects where its sky direction does`() {
        val views = SceneViews(camera, viewport, FrameLimit.NONE)
        val ground = views.ground!!
        for (alt in listOf(-30.0, 0.0, 20.0)) {
            for (az in listOf(0.0, 40.0, 75.0)) {
                val v = GroundFrame.direction(alt, az)
                val viaGround = ground.projection.worldToScreen(v)
                val viaSky = views.sky.projection.worldToScreen(groundToSky * v)
                if (viaSky == null) {
                    assertThat(viaGround).isNull()
                    continue
                }
                assertThat(viaGround!!.xPx).isWithin(PX_TOL).of(viaSky.xPx)
                assertThat(viaGround.yPx).isWithin(PX_TOL).of(viaSky.yPx)
            }
        }
    }

    @Test
    fun `scenes pick their view by frame - and ground scenes wait for a ground frame`() {
        val sky = LayerScene(depth = 1)
        val ground = LayerScene(depth = 2, frame = SceneFrame.GROUND)
        val views = SceneViews(camera, viewport, FrameLimit.NONE)
        assertThat(views.forScene(sky) === views.sky).isTrue()
        assertThat(views.forScene(ground) === views.ground).isTrue()

        val bare = SceneViews(camera.copy(groundToSky = null), viewport, FrameLimit.NONE)
        assertThat(bare.forScene(ground)).isNull()
    }

    @Test
    fun `the horizon-dimming zenith moves into the ground frame with the camera`() {
        val limit = FrameLimit(5.0, up)
        val ground = SceneViews(camera, viewport, limit).ground!!
        assertThat(ground.limit.limit).isEqualTo(5.0)
        assertThat(ground.limit.zenith!!.distanceTo(GroundFrame.ZENITH)).isLessThan(TOL)
    }

    @Test
    fun `the sky gradient takes the camera's zenith`() {
        val gradient =
            SkyGradient(
                sunDirection = Vector3(1.0, 0.0, 0.0),
                zenithDirection = Vector3(0.0, 0.0, 1.0),
                ground = Ground(Rgba.TRANSPARENT, Rgba.TRANSPARENT),
            )
        assertThat(gradient.alignedWith(camera).zenithDirection.distanceTo(up)).isLessThan(TOL)
        assertThat(gradient.alignedWith(camera.copy(groundToSky = null)) === gradient).isTrue()
    }

    @Test
    fun `a reflected ground basis is rejected`() {
        // North-east-up is left-handed: it would mirror every ground scene.
        val reflected = Matrix3.fromVectors(trueNorth, trueEast, up)
        assertFailsWith<IllegalArgumentException> { camera.copy(groundToSky = reflected) }
    }

    @Test
    fun `a ground basis that scales is rejected even with determinant one`() {
        val stretched = Matrix3(2.0, 0.0, 0.0, 0.0, 0.5, 0.0, 0.0, 0.0, 1.0)
        assertFailsWith<IllegalArgumentException> { camera.copy(groundToSky = stretched) }
    }

    private fun orthogonalUp(
        los: Vector3,
        up: Vector3,
    ): Vector3 = (up - los * (up dot los)).normalized()

    private companion object {
        const val TOL = 1e-12
        const val PX_TOL = 1e-3f
    }
}
