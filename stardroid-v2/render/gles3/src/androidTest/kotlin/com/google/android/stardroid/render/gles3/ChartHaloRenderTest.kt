/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import android.opengl.GLES30
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ChartHalo
import com.google.android.stardroid.render.api.FirstMagnitudeGlow
import com.google.android.stardroid.render.api.Ground
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.LinePrimitive
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyGradient
import com.google.android.stardroid.render.api.StellarRamps
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The chart halo (sky-legibility.md §2.2) through the whole GLES3 renderer: a line in a shallow
 * layer passing under a star in a deeper one stops short of it. Also the first-magnitude glow
 * (§2.3), which shares the point sprite. The Metal counterpart is in MetalRenderTest.
 */
@RunWith(AndroidJUnit4::class)
class ChartHaloRenderTest {
    private var gl: OffscreenGlContext? = null
    private var fbo = 0
    private var texture = 0

    // GLSurfaceView.Renderer takes a GL10 it never uses here: every call goes through GLES30.
    private val gl10 =
        Proxy.newProxyInstance(GL10::class.java.classLoader, arrayOf(GL10::class.java)) { _, _, _ ->
            null
        } as GL10

    @Before
    fun setUp() {
        gl = OffscreenGlContext.createOrNull()
        assumeTrue("No GL ES 3.0 context available on this device", gl != null)
        texture = genTexture()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            SIZE,
            SIZE,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null,
        )
        val names = IntArray(1)
        GLES30.glGenFramebuffers(1, names, 0)
        fbo = names[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            texture,
            0,
        )
    }

    @After
    fun tearDown() {
        if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        if (texture != 0) deleteTextures(GlState(), intArrayOf(texture))
        gl?.release()
        gl = null
    }

    @Test
    fun aLinePassingUnderAStarStopsShortOfIt() {
        for (magnitude in listOf(1.0, 3.0, 5.0)) {
            val frame = renderLineUnderStar(RenderState(), stellar(magnitude))
            val row = lineRow(frame)
            val far = frame.green(FAR_COLUMN, row)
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
            val far = frame.green(FAR_COLUMN, row)
            val ringAlpha = ChartHalo.ALPHA * StellarRamps.magnitudeAlpha(magnitude, limit)
            assertThat(frame.green(200 + offset, row).toDouble())
                .isWithin(0.03 * far)
                .of(far * (1.0 - ringAlpha))
        }
    }

    @Test
    fun aSatelliteDotHasNoRing() {
        val sizeDp = 4.0
        val frame = renderLineUnderStar(RenderState(), PointAppearance.Fixed(Rgba.WHITE, sizeDp))
        val row = lineRow(frame)
        val far = frame.green(FAR_COLUMN, row)
        val column = 200 + haloOffsetPx(sizeDp.toFloat())
        assertThat(frame.green(column, row).toDouble()).isWithin(0.05 * far).of(far.toDouble())
    }

    @Test
    fun theHaloGapSurvivesNightMode() {
        val frame = renderLineUnderStar(RenderState(nightMode = true), stellar(3.0))
        assertFullRingInNightMode(frame)
    }

    @Test
    fun overTheCameraTheHaloIsADarkRing() {
        val frame = renderLineUnderStar(RenderState(transparentBackground = true), stellar(3.0))
        assertFullRingOverTheCamera(frame)
    }

    @Test
    fun onALitSkyNightModeKeepsTheFullRing() {
        // The dome is skipped in night mode, so the ring is over black whatever the Sun does.
        val state = RenderState(skyGradient = sky(30.0), nightMode = true)
        val frame = renderLineUnderStar(state, stellar(3.0))
        assertFullRingInNightMode(frame)
    }

    @Test
    fun onALitSkyTheCameraKeepsTheFullRing() {
        val state = RenderState(skyGradient = sky(30.0), transparentBackground = true)
        val frame = renderLineUnderStar(state, stellar(3.0))
        assertFullRingOverTheCamera(frame)
    }

    private fun assertFullRingInNightMode(frame: Frame) {
        val row = (150 until 250).maxBy { frame.red(FAR_COLUMN, it) }
        val far = frame.red(FAR_COLUMN, row)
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
        val far = frame.green(FAR_COLUMN, row)
        assertThat(frame.green(200 + offset, row)).isLessThan((far * 0.45).toInt())
        // GL rows count up from the bottom; the star is symmetric either way.
        val offLine = 200 + offset
        val expectedAlpha = 255.0 * ChartHalo.ALPHA * ChartHalo.ALPHA
        assertThat(frame.alpha(200, offLine).toDouble()).isWithin(4.0).of(expectedAlpha)
        assertThat(frame.red(200, offLine) + frame.green(200, offLine)).isAtMost(3)
        assertThat(frame.alpha(200, offLine + 20)).isEqualTo(0)
    }

    @Test
    fun theRingIsDrawnOnADarkSkyAndFadesThroughTwilight() {
        val offset = haloOffsetPx(StellarRamps.starSizeDp(3.0))
        for (sunAltitude in listOf(-20.0, -9.0)) {
            val state = RenderState(skyGradient = sky(sunAltitude))
            val frame = renderLineUnderStar(state, stellar(3.0))
            val row = lineRow(frame)
            val far = frame.green(FAR_COLUMN, row)
            val ringAlpha = ChartHalo.ALPHA * ChartHalo.strength(sunAltitude)
            assertThat(ringAlpha).isGreaterThan(0.3f)
            assertThat(frame.green(200 + offset, row).toDouble())
                .isWithin(0.03 * far)
                .of(far * (1.0 - ringAlpha))
        }
    }

    @Test
    fun theRingIsGoneWithTheSunUp() {
        val frame = renderLineUnderStar(RenderState(skyGradient = sky(30.0)), stellar(3.0))
        val row = lineRow(frame)
        val far = frame.green(FAR_COLUMN, row)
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
        val state = RenderState(skyGradient = sky(30.0))
        val star = renderLineUnderStar(state, stellar(magnitude), withLine = false)
        val reference = renderLineUnderStar(state, unhaloed, withLine = false)
        // The sky's dither is seeded per frame, so allow it a couple of levels.
        var worst = 0
        for (y in 170 until 230) {
            for (x in 170 until 230) {
                for (channel in 0..3) {
                    val diff = star.channel(x, y, channel) - reference.channel(x, y, channel)
                    worst = maxOf(worst, abs(diff))
                }
            }
        }
        assertThat(worst).isAtMost(3)
        assertThat(star.red(200, 200)).isGreaterThan(100)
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

    @Test
    fun aFirstMagnitudeStarGlowsWhenTheSwitchIsOn() {
        val on = renderLineUnderStar(RenderState(firstMagnitudeGlow = true), stellar(0.0), false)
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
        assertThat(frame.red(200, 200)).isAtMost(2)
        val edge = (StellarRamps.starSizeDp(magnitude) * DENSITY / 2).toInt()
        assertThat(frame.red(200 + edge, 200).toDouble())
            .isWithin(4.0)
            .of(255.0 * glowAlphaAt(magnitude, edge))
    }

    /** The glow's alpha [px] right of a centred point, at that pixel's centre. */
    private fun glowAlphaAt(
        magnitude: Double,
        px: Int,
    ): Double {
        val discPx = StellarRamps.starSizeDp(magnitude) * DENSITY
        val spritePx = FirstMagnitudeGlow.DIAMETER_RATIO * discPx
        val d = (px + 0.5f) / (spritePx / 2)
        return FirstMagnitudeGlow.profile(FirstMagnitudeGlow.ALPHA, d, discPx / spritePx).toDouble()
    }

    /** A sky with the Sun [altitudeDeg] up, its zenith straight ahead and the Sun out of frame. */
    private fun sky(altitudeDeg: Double): SkyGradient {
        val alt = altitudeDeg * DEGREES_TO_RADIANS
        return SkyGradient(
            sunDirection = Vector3(cos(alt), sin(alt), 0.0),
            zenithDirection = Vector3(0.0, 1.0, 0.0),
            ground = Ground(nightColor = Rgba.BLACK, dayColor = Rgba.WHITE),
        )
    }

    private fun stellar(magnitude: Double) = PointAppearance.Stellar(magnitude)

    private fun lineRow(frame: Frame) = (150 until 250).maxBy { frame.green(FAR_COLUMN, it) }

    private fun renderLineUnderStar(
        state: RenderState,
        appearance: PointAppearance,
        withLine: Boolean = true,
        fovDeg: Double = 45.0,
    ): Frame {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val renderer = GLES3SkyRenderer(assets, DENSITY, imageLoader = { null })
        renderer.onSurfaceCreated(gl10, null)
        renderer.onSurfaceChanged(gl10, SIZE, SIZE)
        // Looking at RA 6h, Dec 0, so the celestial equator crosses the frame's middle.
        renderer.setCamera(SkyCamera(Vector3(0.0, 1.0, 0.0), Vector3(0.0, 0.0, 1.0), fovDeg))
        renderer.setRenderState(state)
        val equator =
            LinePrimitive(
                (0..36).map { i ->
                    val ra = i * 10.0 * DEGREES_TO_RADIANS
                    Vector3(cos(ra), sin(ra), 0.0)
                },
                Rgba(0f, 1f, 0f),
                widthDp = 2.0,
            )
        if (withLine) renderer.submit(LayerId("lines"), LayerScene(10, lines = listOf(equator)))
        val point = PointPrimitive(Vector3(0.0, 1.0, 0.0), appearance)
        renderer.submit(LayerId("stars"), LayerScene(30, points = listOf(point)))
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        renderer.onDrawFrame(gl10)

        val pixels = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, SIZE, SIZE, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
        return Frame(pixels)
    }

    /** Pixels from the point's centre to the middle of where its ring is (or would be). */
    private fun haloOffsetPx(discSizeDp: Float): Int {
        val discRadiusPx = discSizeDp * DENSITY / 2
        return (discRadiusPx + ChartHalo.WIDTH_DP * DENSITY / 2).toInt()
    }

    /** An RGBA8 readback, bottom row first. */
    private class Frame(private val rgba: ByteBuffer) {
        fun red(
            x: Int,
            y: Int,
        ) = channel(x, y, 0)

        fun green(
            x: Int,
            y: Int,
        ) = channel(x, y, 1)

        fun alpha(
            x: Int,
            y: Int,
        ) = channel(x, y, 3)

        fun count(predicate: (r: Int, g: Int, b: Int) -> Boolean): Int {
            var n = 0
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    if (predicate(channel(x, y, 0), channel(x, y, 1), channel(x, y, 2))) n++
                }
            }
            return n
        }

        fun channel(
            x: Int,
            y: Int,
            offset: Int,
        ) = rgba.get((y * SIZE + x) * 4 + offset).toInt() and 0xFF
    }

    private companion object {
        const val SIZE = 400
        const val DENSITY = 3f

        /** On the equator, well clear of the star at the frame centre. */
        const val FAR_COLUMN = 120

        /** Outside a magnitude-0 star's ring, inside its glow (radius 24 px at this density). */
        const val GLOW_SAMPLE_PX = 17
    }
}
