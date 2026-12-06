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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * "Dim toward the horizon" (sky-legibility.md §10.2, W7) through the whole GLES3 renderer, on a
 * lone star. The Metal counterpart is in MetalRenderTest.
 */
@RunWith(AndroidJUnit4::class)
class HorizonDimmingRenderTest {
    private lateinit var target: OffscreenTarget

    private val gl10 get() = target.gl10

    @Before
    fun setUp() {
        target = OffscreenTarget.createOrSkip(SIZE, SIZE)
    }

    @After
    fun tearDown() {
        if (::target.isInitialized) target.release()
    }

    @Test
    fun dimTowardTheHorizonHidesALowStarTheLimitAloneKeeps() {
        // A magnitude 4 star under a 4.5 limit: on the horizon the limit drops to 3.0 and the
        // star fades out entirely; overhead nothing changes; with no limit the term is off.
        val onHorizon = Vector3(0.0, 0.0, 1.0)
        val overhead = Vector3(0.0, 1.0, 0.0)

        assertThat(centreRed(RenderState(magnitudeLimit = 4.5))).isGreaterThan(20)
        assertThat(centreRed(RenderState(magnitudeLimit = 4.5, horizonZenith = overhead)))
            .isGreaterThan(20)
        assertThat(centreRed(RenderState(magnitudeLimit = 4.5, horizonZenith = onHorizon)))
            .isEqualTo(0)
        assertThat(centreRed(RenderState(horizonZenith = onHorizon))).isGreaterThan(20)
    }

    /** Draws a magnitude 4 star at the frame centre and reads back its red channel there. */
    private fun centreRed(state: RenderState): Int {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val renderer = GLES3SkyRenderer(assets, DENSITY, imageLoader = { null })
        renderer.onSurfaceCreated(gl10, null)
        renderer.onSurfaceChanged(gl10, SIZE, SIZE)
        renderer.setCamera(SkyCamera(Vector3(0.0, 1.0, 0.0), Vector3(0.0, 0.0, 1.0), 45.0))
        renderer.setRenderState(state)
        val star = PointPrimitive(Vector3(0.0, 1.0, 0.0), PointAppearance.Stellar(4.0))
        renderer.submit(LayerId("stars"), LayerScene(30, points = listOf(star)))
        target.bind()
        renderer.onDrawFrame(gl10)

        val pixel = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(
            SIZE / 2,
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
    }
}
