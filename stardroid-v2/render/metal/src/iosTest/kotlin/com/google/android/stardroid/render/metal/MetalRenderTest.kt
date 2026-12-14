/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.metal

import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ChartHalo
import com.google.android.stardroid.render.api.FirstMagnitudeGlow
import com.google.android.stardroid.render.api.Ground
import com.google.android.stardroid.render.api.GroundFrame
import com.google.android.stardroid.render.api.GroundRamp
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.LinePrimitive
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SceneFrame
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyGradient
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.testscene.TestScene
import platform.Metal.MTLPixelFormatBGRA8Unorm
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

/**
 * The Metal backend rendered offscreen on the simulator's GPU, and sampled. Each test pins one
 * thing the port could get wrong; every frame is also written to build/reports/metal-renders so
 * a person can look at what the assertions only sample.
 */
class MetalRenderTest {
    private val device = metalDevice()
    private val testCamera =
        SkyCamera(TestScene.CAMERA_LOS, TestScene.CAMERA_UP, TestScene.CAMERA_FOV_DEG)

    @Test
    fun everyPipelineCompiles() {
        // Throws, naming the program, if any shader or pipeline fails to build.
        MetalPipelines(device, MTLPixelFormatBGRA8Unorm)
    }

    @Test
    fun testSceneDrawsStarsAndGrid() {
        val renderer = MetalSkyRenderer(device, density = 2f)
        renderer.setCamera(testCamera)
        renderer.submit(TestScene.STARS_LAYER, TestScene.buildStarsScene())
        renderer.submit(TestScene.GRID_LAYER, TestScene.buildGridScene())
        val frame = renderOffscreen(device, renderer, 720, 1280)
        frame.savePng("testscene-stars-grid")

        val brightStars = frame.count { r, g, b -> r > 200 && g > 200 && b > 200 }
        val grid = frame.count { r, g, b -> b > 120 && b > r + 40 && b > g + 20 }
        assertThat(brightStars).isGreaterThan(50)
        // The equator, the central meridian and the ±30° parallels cross this view.
        assertThat(grid).isGreaterThan(2000)
    }

    @Test
    fun lineIsAsWideAsItsWidth() {
        // A white equator seen edge-on through the test camera: a horizontal line through the
        // middle of the frame. Its brightness summed down a column is its width in pixels, which
        // is what the mitered strip and its one-pixel feather have to add up to.
        val renderer = MetalSkyRenderer(device, density = 1f)
        renderer.setCamera(testCamera)
        renderer.submit(LayerId("line"), LayerScene(0, lines = listOf(equator(widthDp = 4.0))))
        val frame = renderOffscreen(device, renderer, 400, 400)
        frame.savePng("line-4dp")

        val column = 100
        val coverage = (150 until 250).sumOf { frame.red(column, it) } / 255.0
        assertThat(coverage).isWithin(0.5).of(4.0)
        val brightestRow = (150 until 250).maxBy { frame.red(column, it) }
        assertThat(brightestRow).isAtLeast(197)
        assertThat(brightestRow).isAtMost(202)
    }

    @Test
    fun nightModeDrawsOnlyRed() {
        val renderer = MetalSkyRenderer(device, density = 2f)
        renderer.setCamera(testCamera)
        renderer.setRenderState(RenderState(nightMode = true))
        renderer.submit(TestScene.STARS_LAYER, TestScene.buildStarsScene())
        renderer.submit(TestScene.GRID_LAYER, TestScene.buildGridScene())
        val frame = renderOffscreen(device, renderer, 360, 640)
        frame.savePng("testscene-night")

        assertThat(frame.count { _, g, b -> g > 0 || b > 0 }).isEqualTo(0)
        assertThat(frame.count { r, _, _ -> r > 50 }).isGreaterThan(100)
    }

    @Test
    fun magnitudeLimitHidesFaintStars() {
        val renderer = MetalSkyRenderer(device, density = 2f)
        renderer.setCamera(testCamera)
        renderer.submit(TestScene.STARS_LAYER, TestScene.buildStarsScene())
        val lit = { frame: Frame -> frame.count { r, g, b -> r + g + b > 30 } }

        val unlimited = lit(renderOffscreen(device, renderer, 360, 640))
        renderer.setRenderState(RenderState(magnitudeLimit = 2.0))
        val limited = lit(renderOffscreen(device, renderer, 360, 640))
        assertThat(limited).isGreaterThan(0)
        // Only ~16% of the scene's stars survive, but the size ramp draws them largest, so they
        // keep about two thirds of the lit area.
        assertThat(limited).isLessThan(unlimited * 3 / 4)
    }

    @Test
    fun aLinePassingUnderAStarStopsShortOfIt() {
        // sky-legibility.md §2.2: a green line in a shallow layer, a star on it at frame centre.
        for (magnitude in listOf(1.0, 3.0, 5.0)) {
            val frame = renderLineUnderStar(RenderState(), stellar(magnitude))
            frame.savePng("halo-line-gap-mag$magnitude")
            val row = lineRow(frame)
            val far = frame.green(HALO_FAR_COLUMN, row)
            assertThat(far).isGreaterThan(200)
            val offset = haloOffsetPx(StellarRamps.starSizeDp(magnitude))
            for (column in listOf(200 + offset, 199 - offset)) {
                assertThat(frame.green(column, row).toDouble())
                    .isWithin(0.03 * far)
                    .of(far * (1.0 - ChartHalo.ALPHA))
            }
            assertThat(frame.red(200, row)).isGreaterThan(100)
        }
    }

    @Test
    fun theRingFadesWithAStarPastTheMagnitudeLimit() {
        val magnitude = 3.0
        val offset = haloOffsetPx(StellarRamps.starSizeDp(magnitude))
        // Half-way through the fade, and past it.
        for (limit in listOf(2.75, 2.0)) {
            val frame = renderLineUnderStar(RenderState(magnitudeLimit = limit), stellar(magnitude))
            val row = lineRow(frame)
            val far = frame.green(HALO_FAR_COLUMN, row)
            val ringAlpha = ChartHalo.ALPHA * StellarRamps.magnitudeAlpha(magnitude, limit)
            assertThat(frame.green(200 + offset, row).toDouble())
                .isWithin(0.03 * far)
                .of(far * (1.0 - ringAlpha))
        }
    }

    @Test
    fun aSatelliteDotHasNoRing() {
        // Fixed points (satellite trails and markers) carry no magnitude and are not haloed.
        val sizeDp = 4.0
        val dot = PointAppearance.Fixed(Rgba.WHITE, sizeDp)
        val frame = renderLineUnderStar(RenderState(), dot)
        frame.savePng("halo-satellite-dot")
        val row = lineRow(frame)
        val far = frame.green(HALO_FAR_COLUMN, row)
        val column = 200 + haloOffsetPx(sizeDp.toFloat())
        assertThat(frame.green(column, row).toDouble()).isWithin(0.05 * far).of(far.toDouble())
    }

    @Test
    fun theHaloGapSurvivesNightMode() {
        val frame = renderLineUnderStar(RenderState(nightMode = true), stellar(3.0))
        frame.savePng("halo-line-gap-night")
        assertFullRingInNightMode(frame)
    }

    @Test
    fun overTheCameraTheHaloIsADarkRing() {
        val frame = renderLineUnderStar(RenderState(transparentBackground = true), stellar(3.0))
        frame.savePng("halo-line-gap-camera")
        assertFullRingOverTheCamera(frame)
    }

    @Test
    fun onALitSkyNightModeKeepsTheFullRing() {
        // The dome is skipped in night mode, so the ring is over black whatever the Sun does.
        val state = RenderState(skyGradient = haloSky(30.0), nightMode = true)
        val frame = renderLineUnderStar(state, stellar(3.0))
        frame.savePng("halo-lit-sky-night")
        assertFullRingInNightMode(frame)
    }

    @Test
    fun onALitSkyTheCameraKeepsTheFullRing() {
        val state = RenderState(skyGradient = haloSky(30.0), transparentBackground = true)
        val frame = renderLineUnderStar(state, stellar(3.0))
        frame.savePng("halo-lit-sky-camera")
        assertFullRingOverTheCamera(frame)
    }

    private fun assertFullRingInNightMode(frame: Frame) {
        val row = (150 until 250).maxBy { frame.red(HALO_FAR_COLUMN, it) }
        val far = frame.red(HALO_FAR_COLUMN, row)
        assertThat(far).isGreaterThan(100)
        val column = 200 + haloOffsetPx(StellarRamps.starSizeDp(3.0))
        assertThat(frame.red(column, row).toDouble())
            .isWithin(0.03 * far)
            .of(far * (1.0 - ChartHalo.ALPHA))
        assertThat(frame.count { _, g, b -> g > 0 || b > 0 }).isEqualTo(0)
    }

    private fun assertFullRingOverTheCamera(frame: Frame) {
        // Off the line the ring is black; its alpha is blended with SRC_ALPHA too, so ALPHA².
        val offset = haloOffsetPx(StellarRamps.starSizeDp(3.0))
        val row = lineRow(frame)
        val far = frame.green(HALO_FAR_COLUMN, row)
        assertThat(frame.green(200 + offset, row)).isLessThan((far * 0.45).toInt())
        val offLine = 199 - offset
        val expectedAlpha = 255.0 * ChartHalo.ALPHA * ChartHalo.ALPHA
        assertThat(frame.alpha(200, offLine).toDouble()).isWithin(4.0).of(expectedAlpha)
        assertThat(frame.red(200, offLine) + frame.green(200, offLine)).isAtMost(3)
        assertThat(frame.alpha(200, offLine - 20)).isEqualTo(0)
    }

    @Test
    fun theRingIsDrawnOnADarkSkyAndFadesThroughTwilight() {
        val offset = haloOffsetPx(StellarRamps.starSizeDp(3.0))
        for (sunAltitude in listOf(-20.0, -9.0)) {
            val state = RenderState(skyGradient = haloSky(sunAltitude))
            val frame = renderLineUnderStar(state, stellar(3.0))
            frame.savePng("halo-sun$sunAltitude")
            val row = lineRow(frame)
            val far = frame.green(HALO_FAR_COLUMN, row)
            val ringAlpha = ChartHalo.ALPHA * ChartHalo.strength(sunAltitude)
            assertThat(ringAlpha).isGreaterThan(0.3f)
            assertThat(frame.green(200 + offset, row).toDouble())
                .isWithin(0.03 * far)
                .of(far * (1.0 - ringAlpha))
        }
    }

    @Test
    fun theRingIsGoneWithTheSunUp() {
        val frame = renderLineUnderStar(RenderState(skyGradient = haloSky(30.0)), stellar(3.0))
        frame.savePng("halo-sun-up")
        val row = lineRow(frame)
        val far = frame.green(HALO_FAR_COLUMN, row)
        val offset = haloOffsetPx(StellarRamps.starSizeDp(3.0))
        for (column in listOf(200 + offset, 199 - offset)) {
            assertThat(frame.green(column, row).toDouble()).isWithin(0.03 * far).of(far.toDouble())
        }
    }

    @Test
    fun withNoRingAStarDrawsAsItDidBeforeTheHalo() {
        // A Fixed point of the star's colour and size takes the shader's pre-halo path: no ring,
        // and a disc that fills an ungrown sprite.
        val magnitude = 3.0
        val shade = StellarRamps.starBrightness(magnitude)
        val tint = StellarRamps.starTint(null, magnitude)
        val unhaloed =
            PointAppearance.Fixed(
                Rgba(tint.r * shade, tint.g * shade, tint.b * shade),
                StellarRamps.starSizeDp(magnitude).toDouble(),
            )
        val state = RenderState(skyGradient = haloSky(30.0))
        val star = renderLineUnderStar(state, stellar(magnitude), withLine = false)
        val reference = renderLineUnderStar(state, unhaloed, withLine = false)
        // The sky's dither is seeded per frame, so allow it a couple of levels.
        var worst = 0
        for (y in 170 until 230) {
            for (x in 170 until 230) {
                worst = maxOf(worst, abs(star.red(x, y) - reference.red(x, y)))
                worst = maxOf(worst, abs(star.green(x, y) - reference.green(x, y)))
                worst = maxOf(worst, abs(star.blue(x, y) - reference.blue(x, y)))
                worst = maxOf(worst, abs(star.alpha(x, y) - reference.alpha(x, y)))
            }
        }
        assertThat(worst).isAtMost(3)
        assertThat(star.red(200, 200)).isGreaterThan(100)
    }

    @Test
    fun aFirstMagnitudeStarGlowsWhenTheSwitchIsOn() {
        val on = renderLineUnderStar(RenderState(firstMagnitudeGlow = true), stellar(0.0), false)
        on.savePng("glow-on")
        val off = renderLineUnderStar(RenderState(), stellar(0.0), withLine = false)
        val expected = 255.0 * glowAlphaAt(0.0, GLOW_SAMPLE_PX)
        assertThat(expected).isGreaterThan(5.0)
        assertThat(on.red(200 + GLOW_SAMPLE_PX, 200).toDouble()).isWithin(4.0).of(expected)
        assertThat(off.red(200 + GLOW_SAMPLE_PX, 200)).isAtMost(1)
    }

    @Test
    fun theGlowIsOffInNightModeAndForFainterStars() {
        val night = RenderState(firstMagnitudeGlow = true, nightMode = true)
        val nightFrame = renderLineUnderStar(night, stellar(0.0), withLine = false)
        assertThat(nightFrame.red(200 + GLOW_SAMPLE_PX, 200)).isAtMost(1)
        val faint = renderLineUnderStar(RenderState(firstMagnitudeGlow = true), stellar(2.0), false)
        assertThat(faint.red(200 + GLOW_SAMPLE_PX, 200)).isAtMost(1)
    }

    @Test
    fun aGlowPointIsClearAtItsCentreAndGlowsAtTheDiscEdge() {
        val magnitude = -2.5
        val frame =
            renderLineUnderStar(
                RenderState(firstMagnitudeGlow = true),
                PointAppearance.Glow(magnitude),
                withLine = false,
            )
        frame.savePng("glow-point")
        assertThat(frame.red(200, 200)).isAtMost(2)
        val edge = (StellarRamps.starSizeDp(magnitude) * HALO_DENSITY / 2).toInt()
        assertThat(frame.red(200 + edge, 200).toDouble())
            .isWithin(4.0)
            .of(255.0 * glowAlphaAt(magnitude, edge))
    }

    @Test
    fun aGlowFadesWithItsPlanetUnderAFaintestStarLimitBrighterThanIt() {
        // The image stays; only the glow follows the limit, like a star's would.
        val magnitude = -2.5
        val edge = (StellarRamps.starSizeDp(magnitude) * HALO_DENSITY / 2).toInt()
        val state = RenderState(firstMagnitudeGlow = true, magnitudeLimit = -4.0)
        val frame = renderLineUnderStar(state, PointAppearance.Glow(magnitude), withLine = false)
        assertThat(frame.red(200 + edge, 200)).isAtMost(1)
    }

    /** The glow's alpha [px] right of a centred point, at that pixel's centre. */
    private fun glowAlphaAt(
        magnitude: Double,
        px: Int,
    ): Double {
        val discPx = StellarRamps.starSizeDp(magnitude) * HALO_DENSITY
        val spritePx = FirstMagnitudeGlow.DIAMETER_RATIO * discPx
        val d = (px + 0.5f) / (spritePx / 2)
        return FirstMagnitudeGlow.profile(FirstMagnitudeGlow.ALPHA, d, discPx / spritePx).toDouble()
    }

    @Test
    fun dimTowardTheHorizonHidesALowStarTheLimitAloneKeeps() {
        // A magnitude 4 star under a 4.5 limit. On the horizon the limit drops to 3.0 and the
        // star fades out entirely; overhead nothing changes; with no limit the term is off.
        val onHorizon = TestScene.CAMERA_UP
        val overhead = TestScene.CAMERA_LOS
        val star = stellar(4.0)

        fun centre(state: RenderState) =
            renderLineUnderStar(state, star, withLine = false).red(200, 200)
        assertThat(centre(RenderState(magnitudeLimit = 4.5))).isGreaterThan(20)
        assertThat(centre(RenderState(magnitudeLimit = 4.5, horizonZenith = overhead)))
            .isGreaterThan(20)
        assertThat(centre(RenderState(magnitudeLimit = 4.5, horizonZenith = onHorizon)))
            .isEqualTo(0)
        assertThat(centre(RenderState(horizonZenith = onHorizon))).isGreaterThan(20)
    }

    @Test
    fun zoomRevealsShowsAStarTheLimitAloneHidesOnlyWhenZoomedIn() {
        // A magnitude 3 star under a 2.0 limit is hidden. Zoomed to 3 deg the limit rises 1.5, to
        // 3.5, and it shows; at the 45 deg default, or with the switch off, it stays hidden.
        val star = stellar(3.0)

        fun centre(
            state: RenderState,
            fovDeg: Double,
        ) = renderLineUnderStar(state, star, withLine = false, fovDeg = fovDeg).red(200, 200)
        val on = RenderState(magnitudeLimit = 2.0, zoomReveals = true)
        assertThat(centre(on, fovDeg = 45.0)).isEqualTo(0)
        assertThat(centre(on, fovDeg = 3.0)).isGreaterThan(20)
        assertThat(centre(RenderState(magnitudeLimit = 2.0), fovDeg = 3.0)).isEqualTo(0)
        assertThat(centre(RenderState(zoomReveals = true), fovDeg = 3.0)).isGreaterThan(20)
    }

    /** A sky with the Sun [altitudeDeg] up, its zenith straight ahead and the Sun out of frame. */
    private fun haloSky(altitudeDeg: Double): SkyGradient {
        val alt = altitudeDeg * DEGREES_TO_RADIANS
        return SkyGradient(
            sunDirection = Vector3(cos(alt), sin(alt), 0.0),
            zenithDirection = TestScene.CAMERA_LOS,
            ground = testGround,
        )
    }

    @Test
    fun betelgeuseIsOrangeAndStaysRedSafeAtNight() {
        // sky-legibility.md §3. Catalogue values; the centre of the disc is fully covered.
        val betelgeuse = PointAppearance.Stellar(0.45, colorIndex = 1.85)
        val day = renderStar(RenderState(), betelgeuse)
        day.savePng("star-colour-betelgeuse")
        val expected = StellarRamps.starTint(1.85, 0.45)
        val shade = StellarRamps.starBrightness(0.45)
        assertThat(day.red(200, 200).toDouble()).isWithin(3.0).of(255.0 * expected.r * shade)
        assertThat(day.green(200, 200).toDouble()).isWithin(3.0).of(255.0 * expected.g * shade)
        assertThat(day.blue(200, 200).toDouble()).isWithin(3.0).of(255.0 * expected.b * shade)
        assertThat(day.blue(200, 200)).isLessThan(day.red(200, 200) * 3 / 4)

        val night = renderStar(RenderState(nightMode = true), betelgeuse)
        val white = renderStar(RenderState(nightMode = true), stellar(0.45))
        night.savePng("star-colour-betelgeuse-night")
        assertThat(night.count { _, g, b -> g > 0 || b > 0 }).isEqualTo(0)
        // Night mode keeps the tint's luminance, never more than a white star's.
        val ratio = night.red(200, 200).toDouble() / white.red(200, 200)
        assertThat(ratio).isWithin(0.03).of(StellarRamps.luminance(expected).toDouble())
    }

    private fun renderStar(
        state: RenderState,
        appearance: PointAppearance,
    ): Frame {
        val renderer = MetalSkyRenderer(device, density = HALO_DENSITY)
        renderer.setCamera(testCamera)
        renderer.setRenderState(state)
        val point = PointPrimitive(TestScene.CAMERA_LOS, appearance)
        renderer.submit(LayerId("stars"), LayerScene(30, points = listOf(point)))
        return renderOffscreen(device, renderer, 400, 400)
    }

    private fun stellar(magnitude: Double) = PointAppearance.Stellar(magnitude)

    private fun lineRow(frame: Frame) = (150 until 250).maxBy { frame.green(HALO_FAR_COLUMN, it) }

    private fun renderLineUnderStar(
        state: RenderState,
        appearance: PointAppearance,
        withLine: Boolean = true,
        fovDeg: Double = TestScene.CAMERA_FOV_DEG,
    ): Frame {
        val renderer = MetalSkyRenderer(device, density = HALO_DENSITY)
        renderer.setCamera(testCamera.copy(fovDeg = fovDeg))
        renderer.setRenderState(state)
        val green = Rgba(0f, 1f, 0f)
        if (withLine) {
            renderer.submit(
                LayerId("lines"),
                LayerScene(10, lines = listOf(equator(widthDp = 2.0).copy(color = green))),
            )
        }
        val point = PointPrimitive(TestScene.CAMERA_LOS, appearance)
        renderer.submit(LayerId("stars"), LayerScene(30, points = listOf(point)))
        return renderOffscreen(device, renderer, 400, 400)
    }

    /** Pixels from the point's centre to the middle of where its ring is (or would be). */
    private fun haloOffsetPx(discSizeDp: Float): Int {
        val discRadiusPx = discSizeDp * HALO_DENSITY / 2
        return (discRadiusPx + ChartHalo.WIDTH_DP * HALO_DENSITY / 2).toInt()
    }

    @Test
    fun daytimeSkyIsBlueOverhead() {
        val renderer = MetalSkyRenderer(device, density = 2f)
        // Looking straight up, with the sun 45° above the horizon.
        renderer.setCamera(SkyCamera(Vector3.UNIT_Z, Vector3.UNIT_Y, fovDeg = 60.0))
        renderer.setRenderState(
            RenderState(
                skyGradient =
                    SkyGradient(
                        sunDirection = Vector3(1.0, 0.0, 1.0).normalized(),
                        zenithDirection = Vector3.UNIT_Z,
                        ground = testGround,
                    ),
            ),
        )
        val frame = renderOffscreen(device, renderer, 360, 640)
        frame.savePng("sky-day-zenith")

        assertThat(frame.blue(180, 320)).isGreaterThan(frame.red(180, 320) + 30)
    }

    @Test
    fun twilightGlowsWarmTowardTheSetSun() {
        val renderer = MetalSkyRenderer(device, density = 2f)
        // Sun 4° below the horizon due +X; looking toward it, 5° above the horizon.
        renderer.setCamera(SkyCamera(altAz(5.0), Vector3.UNIT_Z, fovDeg = 60.0))
        renderer.setRenderState(
            RenderState(
                skyGradient =
                    SkyGradient(
                        sunDirection = altAz(-4.0),
                        zenithDirection = Vector3.UNIT_Z,
                        ground = testGround,
                    ),
            ),
        )
        val frame = renderOffscreen(device, renderer, 640, 360)
        frame.savePng("sky-twilight-west")

        assertThat(frame.red(320, 180)).isGreaterThan(frame.blue(320, 180))
    }

    @Test
    fun theSkyEndsAtTheHorizon() {
        // No ground (opacity 0), so below the horizon there is nothing but black.
        val frame = renderDay(ground = testGround.copy(opacity = 0.0))
        frame.savePng("sky-ends-at-horizon")
        assertThat(frame.blue(320, 150)).isGreaterThan(100)
        assertThat(frame.red(320, 220) + frame.green(320, 220) + frame.blue(320, 220)).isAtMost(3)
    }

    @Test
    fun theGroundMatchesItsKotlinRamp() {
        // GroundRamp is the golden reference, as for GLES3's conformance test. Below the horizon
        // the sky writes black, so a ground pixel is its day colour times GroundRamp.alpha.
        val frame = renderDay(ground = testGround)
        frame.savePng("ground-day")
        val row = 235
        // The pixel centre's altitude: the camera is level, and its FOV spans the 360 px height.
        val ndcY = 1.0 - 2.0 * (row + 0.5) / 360.0
        val altitudeDeg =
            kotlin.math.atan(ndcY * kotlin.math.tan(30.0 * DEGREES_TO_RADIANS)) / DEGREES_TO_RADIANS
        val alpha = GroundRamp.alpha(altitudeDeg, testGround.opacity)
        assertThat(
            frame.red(320, row).toDouble(),
        ).isWithin(3.0).of(255 * testGround.dayColor.r * alpha)
        assertThat(
            frame.green(320, row).toDouble(),
        ).isWithin(3.0).of(255 * testGround.dayColor.g * alpha)
    }

    @Test
    fun theGroundCoversShallowLayersButNotTheHorizonLayer() {
        // Two white lines 10° below the horizon: one in an ordinary layer, which the ground washes
        // over, and one at GROUND_DEPTH, where the horizon layer lives, drawn on top of it.
        val renderer = MetalSkyRenderer(device, density = 2f)
        renderer.setCamera(SkyCamera(altAz(0.0), Vector3.UNIT_Z, fovDeg = 60.0))
        renderer.setRenderState(RenderState(skyGradient = daySky(testGround)))
        renderer.submit(LayerId("shallow"), LayerScene(10, lines = listOf(belowHorizonLine(-20.0))))
        renderer.submit(
            LayerId("horizon"),
            LayerScene(LayerScene.GROUND_DEPTH, lines = listOf(belowHorizonLine(20.0))),
        )
        val frame = renderOffscreen(device, renderer, 640, 360)
        frame.savePng("ground-depth-order")
        // Looking along +X with +Z up, screen-right is -Y: the shallow line (azimuth -20°) sits
        // right of centre, near x = 320 + 311.8 tan 20° ≈ 433, and the horizon-layer line left of
        // it, near x ≈ 207.
        val horizonColumn = 207
        val shallowColumn = 433
        assertThat(frame.red(horizonColumn, frame.brightestRow(horizonColumn))).isGreaterThan(250)
        assertThat(frame.red(shallowColumn, frame.brightestRow(shallowColumn))).isLessThan(235)
    }

    @Test
    fun aGroundFrameSceneDrawsWhereItsSkyDirectionsWould() {
        // A tilted observer frame (#1586): the same horizon drawn as a ground-frame scene placed by
        // the camera, and as sky-frame geometry rotated by hand, must land on the same pixels.
        val up = Vector3(0.2, 0.1, 1.0).normalized()
        val north = (Vector3(-0.3, 1.0, 0.0) - up * (Vector3(-0.3, 1.0, 0.0) dot up)).normalized()
        val groundToSky = GroundFrame.groundToSky(north, north cross up, up)
        // Looking a little below due north-east, so the line crosses the frame on a slant.
        val los = groundToSky * GroundFrame.direction(-5.0, 30.0)
        val camera =
            SkyCamera(
                los,
                (up - los * (up dot los)).normalized(),
                fovDeg = 60.0,
                groundToSky = groundToSky,
            )
        val horizon = (0..36).map { GroundFrame.direction(0.0, it * 10.0) }

        fun render(scene: LayerScene): Frame {
            val renderer = MetalSkyRenderer(device, density = 2f)
            renderer.setCamera(camera)
            renderer.submit(LayerId("horizon"), scene)
            return renderOffscreen(device, renderer, 640, 360)
        }
        val ground =
            render(
                LayerScene(
                    90,
                    lines = listOf(LinePrimitive(horizon, Rgba.WHITE, 2.0)),
                    frame = SceneFrame.GROUND,
                ),
            )
        val sky =
            render(
                LayerScene(
                    90,
                    lines =
                        listOf(
                            LinePrimitive(horizon.map { groundToSky * it }, Rgba.WHITE, 2.0),
                        ),
                ),
            )
        ground.savePng("ground-frame-horizon")
        for (column in listOf(100, 320, 540)) {
            val row = sky.brightestRow(column)
            assertThat(sky.red(column, row)).isGreaterThan(200)
            assertThat(abs(ground.brightestRow(column) - row)).isAtMost(1)
        }
    }

    private companion object {
        const val HALO_DENSITY = 3f

        /** Outside a magnitude-0 star's ring, inside its glow (radius 24 px at this density). */
        const val GLOW_SAMPLE_PX = 17

        /** On the equator, well clear of the star at the frame centre. */
        const val HALO_FAR_COLUMN = 120
    }

    /** The test ground: the app's own palette (SkyColors), at the default opacity. */
    private val testGround =
        Ground(
            nightColor = Rgba(0x59 / 255f, 0x7c / 255f, 0x4a / 255f),
            dayColor = Rgba(0x9c / 255f, 0xb4 / 255f, 0x8a / 255f),
        )

    private fun daySky(ground: Ground) =
        SkyGradient(
            sunDirection = Vector3(1.0, 0.0, 1.0).normalized(),
            zenithDirection = Vector3.UNIT_Z,
            ground = ground,
        )

    /** A level view toward +X with the Sun 45° up ahead of it. */
    private fun renderDay(ground: Ground): Frame {
        val renderer = MetalSkyRenderer(device, density = 2f)
        renderer.setCamera(SkyCamera(altAz(0.0), Vector3.UNIT_Z, fovDeg = 60.0))
        renderer.setRenderState(RenderState(skyGradient = daySky(ground)))
        return renderOffscreen(device, renderer, 640, 360)
    }

    /** A short level line 10° below the horizon, centred [azimuthDeg] from +X toward +Y. */
    private fun belowHorizonLine(azimuthDeg: Double): LinePrimitive {
        val alt = -10.0 * DEGREES_TO_RADIANS
        return LinePrimitive(
            listOf(azimuthDeg - 3.0, azimuthDeg + 3.0).map { az ->
                val a = az * DEGREES_TO_RADIANS
                Vector3(cos(alt) * cos(a), cos(alt) * sin(a), sin(alt))
            },
            Rgba.WHITE,
            widthDp = 3.0,
        )
    }

    private fun Frame.brightestRow(column: Int): Int = (0 until height).maxBy { red(column, it) }

    /** The celestial equator, which the test camera (looking at RA 6h, Dec 0) sees edge-on. */
    private fun equator(widthDp: Double) =
        LinePrimitive(
            (0..36).map { i ->
                val ra = i * 10.0 * DEGREES_TO_RADIANS
                Vector3(cos(ra), sin(ra), 0.0)
            },
            Rgba.WHITE,
            widthDp,
        )

    /** The direction [altitudeDeg] above the horizon toward +X, for a zenith of +Z. */
    private fun altAz(altitudeDeg: Double): Vector3 {
        val alt = altitudeDeg * DEGREES_TO_RADIANS
        return Vector3(cos(alt), 0.0, sin(alt))
    }
}
