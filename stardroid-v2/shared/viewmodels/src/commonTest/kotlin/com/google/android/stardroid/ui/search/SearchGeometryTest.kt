/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ScreenPoint
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyProjection
import com.google.android.stardroid.render.api.Viewport
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.ui.search.TargetStatus.Kind
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

class SearchGeometryTest {
    // Looking down +x with celestial north up; screen-right is then -y (gluLookAt's s-axis).
    private val camera = SkyCamera(Vector3(1.0, 0.0, 0.0), Vector3.UNIT_Z, 45.0)
    private val viewport = Viewport(1000, 2000, density = 1f)
    private val bounds = GuidanceBounds(1000, 2000, density = 1f, bottomInsetPx = 200)

    @Test
    fun `bearing points right for a target right of the view`() {
        val bearing = SearchGeometry.screenBearingRad(camera, Vector3(1.0, -0.2, 0.0))
        assertThat(bearing).isWithin(TOL).of(0.0)
    }

    @Test
    fun `bearing points up for a target above the view`() {
        // Screen y grows downward, so "up" is -π/2.
        val bearing = SearchGeometry.screenBearingRad(camera, Vector3(1.0, 0.0, 0.3))
        assertThat(bearing).isWithin(TOL).of(-PI / 2)
    }

    @Test
    fun `bearing agrees with the shared projection for on-screen targets`() {
        // The arrow must never contradict the drawn sky (D21): for any projectable target the
        // geometric bearing and the worldToScreen pixel delta from center must match.
        val projection = SkyProjection(camera, viewport)
        val targets =
            listOf(
                Vector3(1.0, -0.1, 0.05),
                Vector3(1.0, 0.15, -0.1),
                Vector3(1.0, 0.02, 0.2),
            )
        for (target in targets) {
            val point = projection.worldToScreen(target.normalized())!!
            val expected =
                atan2(
                    (point.yPx - viewport.heightPx / 2f).toDouble(),
                    (point.xPx - viewport.widthPx / 2f).toDouble(),
                )
            val bearing = SearchGeometry.screenBearingRad(camera, target.normalized())
            assertThat(bearing).isWithin(BEARING_TOL).of(expected)
        }
    }

    @Test
    fun `bearing is defined for a target behind the viewer`() {
        // Directly behind but slightly up: the arrow should point up, not crash or NaN.
        val bearing = SearchGeometry.screenBearingRad(camera, Vector3(-1.0, 0.0, 0.1))
        assertThat(bearing).isWithin(TOL).of(-PI / 2)
    }

    @Test
    fun `a target dead ahead projects to the centre and is clearly in view`() {
        val point = SearchGeometry.project(camera, Vector3(1.0, 0.0, 0.0), bounds)!!
        assertThat(point.xPx.toDouble()).isWithin(PX_TOL).of(500.0)
        assertThat(point.yPx.toDouble()).isWithin(PX_TOL).of(1000.0)
        assertThat(SearchGeometry.isClearlyInView(point, bounds)).isTrue()
        assertThat(SearchGeometry.isLost(point, bounds)).isFalse()
    }

    @Test
    fun `a target behind the viewer doesn't project and is lost`() {
        val point = SearchGeometry.project(camera, Vector3(-1.0, 0.0, 0.0), bounds)
        assertThat(point).isNull()
        assertThat(SearchGeometry.isClearlyInView(point, bounds)).isFalse()
        assertThat(SearchGeometry.isLost(point, bounds)).isTrue()
    }

    @Test
    fun `a zero-sized surface projects nothing`() {
        assertThat(SearchGeometry.project(camera, Vector3(1.0, 0.0, 0.0), GuidanceBounds(0, 0, 1f)))
            .isNull()
    }

    @Test
    fun `clearly in view is the middle 56 percent of the width`() {
        assertThat(SearchGeometry.isClearlyInView(at(230f, 1000f), bounds)).isTrue()
        assertThat(SearchGeometry.isClearlyInView(at(210f, 1000f), bounds)).isFalse()
        assertThat(SearchGeometry.isClearlyInView(at(770f, 1000f), bounds)).isTrue()
        assertThat(SearchGeometry.isClearlyInView(at(790f, 1000f), bounds)).isFalse()
    }

    @Test
    fun `clearly in view starts 15 percent below the top and stops clear of the bottom`() {
        assertThat(SearchGeometry.isClearlyInView(at(500f, 290f), bounds)).isFalse()
        assertThat(SearchGeometry.isClearlyInView(at(500f, 310f), bounds)).isTrue()
        // 2000 − 200 inset − 16 dp gap − 8% of the height = 1624.
        assertThat(SearchGeometry.isClearlyInView(at(500f, 1620f), bounds)).isTrue()
        assertThat(SearchGeometry.isClearlyInView(at(500f, 1630f), bounds)).isFalse()
    }

    @Test
    fun `the box scales its dp gap with density`() {
        val dense = bounds.copy(density = 3f)
        // 2000 − 200 − 48 − 160 = 1592.
        assertThat(SearchGeometry.isClearlyInView(at(500f, 1600f), dense)).isFalse()
        assertThat(SearchGeometry.isClearlyInView(at(500f, 1580f), dense)).isTrue()
    }

    @Test
    fun `lost is judged against the whole screen and not the clear box`() {
        // Between the two: not clear enough to land, not far enough out to lose.
        for (point in listOf(at(100f, 1000f), at(500f, 100f), at(500f, 1700f))) {
            assertThat(SearchGeometry.isClearlyInView(point, bounds)).isFalse()
            assertThat(SearchGeometry.isLost(point, bounds)).isFalse()
        }
        assertThat(SearchGeometry.isLost(at(20f, 1000f), bounds)).isTrue()
        assertThat(SearchGeometry.isLost(at(980f, 1000f), bounds)).isTrue()
        assertThat(SearchGeometry.isLost(at(500f, 20f), bounds)).isTrue()
        // Under whatever owns the bottom edge counts as off screen: 2000 − 200 − 26 = 1774.
        assertThat(SearchGeometry.isLost(at(500f, 1770f), bounds)).isFalse()
        assertThat(SearchGeometry.isLost(at(500f, 1780f), bounds)).isTrue()
    }

    @Test
    fun `the tint runs amber within 20 degrees to blue past 130`() {
        assertThat(SearchGeometry.tintFraction(0.0).toDouble()).isWithin(TOL).of(0.0)
        assertThat(SearchGeometry.tintFraction(20.0).toDouble()).isWithin(TOL).of(0.0)
        assertThat(SearchGeometry.tintFraction(75.0).toDouble()).isWithin(1e-6).of(0.5)
        assertThat(SearchGeometry.tintFraction(130.0).toDouble()).isWithin(TOL).of(1.0)
        assertThat(SearchGeometry.tintFraction(180.0).toDouble()).isWithin(TOL).of(1.0)
    }

    @Test
    fun `separation runs from 0 ahead to 180 behind`() {
        assertThat(SearchGeometry.separationDeg(camera, Vector3(1.0, 0.0, 0.0)))
            .isWithin(1e-9)
            .of(0.0)
        assertThat(SearchGeometry.separationDeg(camera, Vector3.UNIT_Z)).isWithin(1e-9).of(90.0)
        assertThat(SearchGeometry.separationDeg(camera, Vector3(-1.0, 0.0, 0.0)))
            .isWithin(1e-9)
            .of(180.0)
    }

    private fun at(
        x: Float,
        y: Float,
    ) = ScreenPoint(x, y, depth = 0.5f)

    // Offsets from the look direction (+x): right is -y, up is +z.
    private fun offset(
        rightDeg: Double,
        upDeg: Double,
    ): Vector3 {
        val h = rightDeg * PI / 180.0
        val v = upDeg * PI / 180.0
        return Vector3(cos(v) * cos(h), -cos(v) * sin(h), sin(v))
    }

    private fun status(
        target: Vector3,
        zenith: Vector3? = Vector3.UNIT_Z,
        inView: Boolean = false,
    ) = SearchGeometry.targetStatus(camera, target, zenith, inView)

    @Test
    fun `status names the direction and rounds the angle`() {
        val s = status(offset(rightDeg = -50.0, upDeg = 50.0))
        assertThat(s.kind).isEqualTo(Kind.UP_LEFT)
        // acos(cos 50° · cos 50°) ≈ 66.4°.
        assertThat(s.separationDeg).isEqualTo(66)
    }

    @Test
    fun `status covers the diagonals and the axes`() {
        assertThat(status(offset(40.0, 40.0)).kind).isEqualTo(Kind.UP_RIGHT)
        assertThat(status(offset(-40.0, 0.0)).kind).isEqualTo(Kind.LEFT)
        assertThat(status(offset(60.0, 0.0)).kind).isEqualTo(Kind.RIGHT)
        assertThat(status(offset(0.0, 45.0)).kind).isEqualTo(Kind.UP)
        // No zenith, so nothing here counts as below the horizon.
        assertThat(status(offset(0.0, -45.0), zenith = null).kind).isEqualTo(Kind.DOWN)
        assertThat(status(offset(30.0, -45.0), zenith = null).kind).isEqualTo(Kind.DOWN_RIGHT)
        assertThat(status(offset(-30.0, -45.0), zenith = null).kind).isEqualTo(Kind.DOWN_LEFT)
    }

    @Test
    fun `status within ten degrees each way is almost there`() {
        assertThat(status(offset(5.0, 5.0)).kind).isEqualTo(Kind.ALMOST_THERE)
        assertThat(status(offset(0.0, 0.0)).separationDeg).isEqualTo(0)
    }

    @Test
    fun `status says behind you past 135 degrees`() {
        val behind = offset(160.0, 0.0)
        assertThat(status(behind).kind).isEqualTo(Kind.BEHIND)
        assertThat(status(behind).separationDeg).isEqualTo(160)
        assertThat(status(offset(130.0, 0.0)).kind).isEqualTo(Kind.RIGHT)
    }

    @Test
    fun `status in view beats direction but carries no angle`() {
        val s = status(offset(5.0, 5.0), inView = true)
        assertThat(s.kind).isEqualTo(Kind.IN_VIEW)
        assertThat(s.separationDeg).isNull()
    }

    @Test
    fun `status below the horizon wins over in view and direction`() {
        val target = offset(-50.0, 20.0)
        // The zenith is behind the viewer, so the target (ahead) is on the far side of it.
        val belowZenith = Vector3(-1.0, 0.0, 0.0)
        assertThat(status(target, zenith = belowZenith).kind).isEqualTo(Kind.BELOW_HORIZON)
        assertThat(status(target, zenith = belowZenith, inView = true).kind)
            .isEqualTo(Kind.BELOW_HORIZON)
        assertThat(status(target, zenith = Vector3.UNIT_Z).kind).isEqualTo(Kind.UP_LEFT)
    }

    @Test
    fun `status with an unknown zenith is never below the horizon`() {
        assertThat(status(Vector3(0.0, 0.0, -1.0), zenith = null).kind)
            .isEqualTo(Kind.DOWN)
    }

    private companion object {
        const val TOL = 1e-9
        const val BEARING_TOL = 1e-6
        const val PX_TOL = 1e-3
    }
}
