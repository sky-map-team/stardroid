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
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.SkyCamera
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

/**
 * "Show hidden objects as faint outlines" (sky-legibility.md §10.2, W9) through the whole GLES3
 * renderer, on a lone point. The Metal counterpart is in MetalRenderTest.
 */
@RunWith(AndroidJUnit4::class)
class HiddenOutlinesRenderTest {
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
    fun hiddenOutlinesDrawAHollowRingForAStarPastTheLimit() {
        // Magnitude 4 under a limit of 3: the disc is gone and the ring is at full strength.
        val off = RenderState(magnitudeLimit = 3.0)
        val on = RenderState(magnitudeLimit = 3.0, hiddenOutlines = true)
        assertThat(red(off, PointAppearance.Stellar(4.0), RING_OFFSET)).isEqualTo(0)
        assertThat(red(on, PointAppearance.Stellar(4.0), 0)).isEqualTo(0)
        assertThat(red(on, PointAppearance.Stellar(4.0), RING_OFFSET)).isGreaterThan(40)
        assertThat(red(on, PointAppearance.Stellar(4.0), RING_OFFSET)).isLessThan(120)
        // Inside the limit nothing changes.
        val kept = RenderState(magnitudeLimit = 6.0, hiddenOutlines = true)
        assertThat(red(kept, PointAppearance.Stellar(4.0), RING_OFFSET)).isEqualTo(0)
        assertThat(red(kept, PointAppearance.Stellar(4.0), 0)).isGreaterThan(20)
    }

    @Test
    fun aRingPointDrawsWithoutAnyLimitOrSetting() {
        val ring = PointAppearance.Ring(10.0)
        assertThat(red(RenderState(), ring, 0)).isEqualTo(0)
        assertThat(red(RenderState(), ring, 13)).isGreaterThan(40)
    }

    /** Draws one point at the frame centre and reads back red [dx] pixels to its right. */
    private fun red(
        state: RenderState,
        appearance: PointAppearance,
        dx: Int,
    ): Int {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val renderer = GLES3SkyRenderer(assets, DENSITY, imageLoader = { null })
        renderer.onSurfaceCreated(gl10, null)
        renderer.onSurfaceChanged(gl10, SIZE, SIZE)
        renderer.setCamera(SkyCamera(Vector3(0.0, 1.0, 0.0), Vector3(0.0, 0.0, 1.0), 45.0))
        renderer.setRenderState(state)
        val star = PointPrimitive(Vector3(0.0, 1.0, 0.0), appearance)
        renderer.submit(LayerId("stars"), LayerScene(30, points = listOf(star)))
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        renderer.onDrawFrame(gl10)

        val pixel = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(
            SIZE / 2 + dx,
            SIZE / 2,
            1,
            1,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            pixel,
        )
        return pixel.get(0).toInt() and 0xFF
    }

    private companion object {
        const val SIZE = 400
        const val DENSITY = 3f

        /** Middle of the 1 dp stroke of a 7 dp ring at density 3. */
        const val RING_OFFSET = 9
    }
}
