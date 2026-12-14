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
import com.google.android.stardroid.render.api.GroundFrame
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.LinePrimitive
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SceneFrame
import com.google.android.stardroid.render.api.SkyCamera
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * #1586 through the whole GLES3 renderer: a horizon drawn as a ground-frame scene placed by the
 * camera, and as sky-frame geometry rotated by hand, must land on the same pixels. The Metal
 * counterpart is in MetalRenderTest.
 */
@RunWith(AndroidJUnit4::class)
class GroundFrameRenderTest {
    @get:Rule val target = OffscreenTarget(WIDTH, HEIGHT)

    // A tilted observer frame, so no ground axis lines up with a celestial one.
    private val up = Vector3(0.2, 0.1, 1.0).normalized()
    private val north =
        (Vector3(-0.3, 1.0, 0.0) - up * (Vector3(-0.3, 1.0, 0.0) dot up)).normalized()
    private val groundToSky = GroundFrame.groundToSky(north, north cross up, up)

    // Looking a little below north-east, so the line crosses the frame on a slant.
    private val los = groundToSky * GroundFrame.direction(-5.0, 30.0)
    private val camera =
        SkyCamera(los, (up - los * (up dot los)).normalized(), 60.0, groundToSky)
    private val horizon = (0..36).map { GroundFrame.direction(0.0, it * 10.0) }

    @Test
    fun aGroundFrameSceneDrawsWhereItsSkyDirectionsWould() {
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
        for (column in listOf(100, 320, 540)) {
            val row = sky.brightestRow(column)
            assertThat(sky.red(column, row)).isGreaterThan(200)
            assertThat(abs(ground.brightestRow(column) - row)).isAtMost(1)
        }
    }

    @Test
    fun aGroundFrameSceneIsNotDrawnWithoutAGroundFrame() {
        val frame =
            render(
                LayerScene(
                    90,
                    lines = listOf(LinePrimitive(horizon, Rgba.WHITE, 2.0)),
                    frame = SceneFrame.GROUND,
                ),
                camera.copy(groundToSky = null),
            )
        for (column in listOf(100, 320, 540)) {
            assertThat(frame.red(column, frame.brightestRow(column))).isEqualTo(0)
        }
    }

    private fun render(
        scene: LayerScene,
        camera: SkyCamera = this.camera,
    ): Frame {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val renderer = GLES3SkyRenderer(assets, DENSITY, imageLoader = { null })
        renderer.onSurfaceCreated(target.gl10, null)
        renderer.onSurfaceChanged(target.gl10, WIDTH, HEIGHT)
        renderer.setCamera(camera)
        renderer.submit(LayerId("horizon"), scene)
        target.bind()
        renderer.onDrawFrame(target.gl10)

        val pixels = ByteBuffer.allocateDirect(WIDTH * HEIGHT * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(
            0,
            0,
            WIDTH,
            HEIGHT,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            pixels,
        )
        return Frame(pixels)
    }

    /** RGBA readback; rows run bottom-up, which both renders share. */
    private class Frame(
        private val pixels: ByteBuffer,
    ) {
        fun red(
            column: Int,
            row: Int,
        ): Int = pixels.get((row * WIDTH + column) * 4).toInt() and 0xFF

        fun brightestRow(column: Int): Int = (0 until HEIGHT).maxBy { red(column, it) }
    }

    private companion object {
        const val WIDTH = 640
        const val HEIGHT = 360
        const val DENSITY = 2f
    }
}
