/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import android.graphics.Bitmap
import android.opengl.GLES30
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyProjection
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.render.api.Viewport
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import javax.microedition.khronos.opengles.GL10
import kotlin.math.floor

/**
 * Icon points through the whole GLES3 renderer: texture, tint, orientation, the magnitude fade,
 * an unavailable image, and enough icons to span several runs and grow the instance buffer.
 *
 * Each frame's SHA-256 is logged under [TAG], so a change meant to leave icons untouched can be
 * checked byte for byte against the build before it (`adb logcat -s IconRenderTest`).
 */
@RunWith(AndroidJUnit4::class)
class IconRenderTest {
    private var gl: OffscreenGlContext? = null
    private var fbo = 0
    private var texture = 0

    private val gl10 =
        Proxy.newProxyInstance(GL10::class.java.classLoader, arrayOf(GL10::class.java)) { _, _, _ ->
            null
        } as GL10

    private val camera = SkyCamera(Vector3.UNIT_Y, Vector3.UNIT_Z, 45.0)
    private val projection = SkyProjection(camera, Viewport(SIZE, SIZE, DENSITY))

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
    fun anIconDrawsItsImageTintedAndTheRightWayUp() {
        val frame = render("mixed", RenderState(), mixedScene())
        // HALF is opaque in its top half only, so only the upper half of its quad is lit.
        assertThat(frame.above(RED_HALF, 0)).isGreaterThan(200)
        assertThat(frame.below(RED_HALF, 0)).isEqualTo(0)
        assertThat(frame.above(BLUE_HALF, 2)).isGreaterThan(200)
        assertThat(frame.above(BLUE_HALF, 0)).isEqualTo(0)
        assertThat(frame.at(GREEN_SOLID, 1)).isGreaterThan(200)
        assertThat(frame.at(GREEN_SOLID, 0)).isEqualTo(0)
    }

    @Test
    fun anUnavailableImageSkipsOnlyItsOwnIcons() {
        val frame = render("mixed", RenderState(), mixedScene())
        for (channel in 0..2) assertThat(frame.at(MISSING, channel)).isEqualTo(0)
        // Its image is the scene's first, so its run is skipped before both others are drawn.
        assertThat(frame.at(WHITE_FADING, 1)).isGreaterThan(200)
        assertThat(frame.above(BLUE_HALF, 2)).isGreaterThan(200)
    }

    @Test
    fun iconsFadeAndVanishPastTheMagnitudeLimit() {
        val limit = 2.75
        val frame = render("limit", RenderState(magnitudeLimit = limit), mixedScene())
        val expected = 255.0 * StellarRamps.magnitudeAlpha(FADING_MAGNITUDE, limit)
        assertThat(expected).isLessThan(230.0)
        assertThat(frame.at(WHITE_FADING, 1).toDouble()).isWithin(6.0).of(expected)
        assertThat(frame.at(WHITE_GONE, 1)).isEqualTo(0)
        // An icon with no magnitude is never faded.
        assertThat(frame.at(GREEN_SOLID, 1)).isGreaterThan(200)
    }

    @Test
    fun nightModeTakesTheGreenAndBlueOutOfIcons() {
        val frame = render("night", RenderState(nightMode = true), mixedScene())
        // The clear colour is black and nothing but the icons is drawn.
        assertThat(frame.count { _, g, b -> g > 0 || b > 0 }).isEqualTo(0)
        assertThat(frame.at(GREEN_SOLID, 0)).isGreaterThan(0)
    }

    @Test
    fun manyIconsAcrossImagesAllDraw() {
        // One image has more icons than SpriteBatch starts with room for, so drawRuns must grow.
        val positions = (0 until GRID * GRID).map(::gridPosition)
        val icons =
            positions.indices.map {
                icon(
                    positions[it],
                    gridImage(it),
                    Rgba.WHITE,
                    sizeDp = GRID_ICON_DP,
                )
            }
        assertThat(positions.indices.count { gridImage(it) == SOLID }).isGreaterThan(128)
        val frame = render("many", RenderState(), icons)
        for (i in GRID * GRID / 2 until GRID * GRID / 2 + 4) {
            val pos = positions[i]
            when (gridImage(i)) {
                HALF -> {
                    assertThat(frame.above(pos, 1, GRID_QUARTER_PX)).isGreaterThan(200)
                    assertThat(frame.below(pos, 1, GRID_QUARTER_PX)).isEqualTo(0)
                }
                else -> assertThat(frame.at(pos, 1)).isGreaterThan(200)
            }
        }
        assertThat(frame.at(positions.first(), 1)).isGreaterThan(200)
        assertThat(frame.at(positions.last(), 1)).isGreaterThan(200)
    }

    /** Far enough apart that neighbouring icons do not overlap. */
    private fun gridPosition(i: Int) =
        Vector3((i % GRID - GRID / 2) * GRID_STEP, 1.0, (i / GRID - GRID / 2) * GRID_STEP)

    /** Half the grid is SOLID; HALF and SOLID_SMALL take a quarter each. */
    private fun gridImage(i: Int) =
        when {
            i % 2 == 0 -> SOLID
            i % 4 == 1 -> HALF
            else -> SOLID_SMALL
        }

    private fun mixedScene(): List<PointPrimitive> =
        // Images interleaved, so IconSprites has to group them into runs.
        listOf(
            icon(MISSING, ImageRef("icon/missing"), Rgba.WHITE),
            icon(RED_HALF, HALF, Rgba(1f, 0f, 0f)),
            icon(GREEN_SOLID, SOLID, Rgba(0f, 1f, 0f)),
            icon(BLUE_HALF, HALF, Rgba(0f, 0f, 1f)),
            icon(WHITE_FADING, SOLID, Rgba.WHITE, magnitude = FADING_MAGNITUDE),
            icon(WHITE_GONE, SOLID, Rgba.WHITE, magnitude = 5.0),
        )

    private fun icon(
        pos: Vector3,
        image: ImageRef,
        tint: Rgba,
        magnitude: Double? = null,
        sizeDp: Double = ICON_DP,
    ) = PointPrimitive(pos.normalized(), PointAppearance.Icon(image, sizeDp, tint, magnitude))

    private fun render(
        name: String,
        state: RenderState,
        icons: List<PointPrimitive>,
    ): Frame {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val renderer = GLES3SkyRenderer(assets, DENSITY, imageLoader = ::bitmapFor)
        renderer.onSurfaceCreated(gl10, null)
        renderer.onSurfaceChanged(gl10, SIZE, SIZE)
        renderer.setCamera(camera)
        renderer.setRenderState(state)
        renderer.submit(LayerId("icons"), LayerScene(30, points = icons))
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        renderer.onDrawFrame(gl10)

        val pixels = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, SIZE, SIZE, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
        val digest =
            MessageDigest.getInstance("SHA-256").digest(
                ByteArray(SIZE * SIZE * 4).also {
                    pixels.get(it)
                    pixels.rewind()
                },
            )
        Log.i(TAG, "$name sha256=${digest.joinToString("") { "%02x".format(it) }}")
        return Frame(pixels)
    }

    /** Test images: opaque white, or white in the top half and clear in the bottom. */
    private fun bitmapFor(ref: ImageRef): Bitmap? {
        val size =
            when (ref) {
                SOLID, HALF -> IMAGE_PX
                SOLID_SMALL -> IMAGE_PX / 2
                else -> return null
            }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            val opaque = ref != HALF || y < size / 2
            for (x in 0 until size) bitmap.setPixel(x, y, if (opaque) WHITE else CLEAR)
        }
        return bitmap
    }

    private inner class Frame(private val rgba: ByteBuffer) {
        /** [channel] at the icon's anchor. */
        fun at(
            pos: Vector3,
            channel: Int,
        ) = sample(pos, 0, channel)

        /** [channel] [px] above the icon's anchor, a quarter of a mixed-scene icon by default. */
        fun above(
            pos: Vector3,
            channel: Int,
            px: Int = QUARTER_ICON_PX,
        ) = sample(pos, px, channel)

        fun below(
            pos: Vector3,
            channel: Int,
            px: Int = QUARTER_ICON_PX,
        ) = sample(pos, -px, channel)

        fun count(predicate: (r: Int, g: Int, b: Int) -> Boolean): Int {
            var n = 0
            for (i in 0 until SIZE * SIZE) {
                if (predicate(byte(i * 4), byte(i * 4 + 1), byte(i * 4 + 2))) n++
            }
            return n
        }

        private fun sample(
            pos: Vector3,
            upPx: Int,
            channel: Int,
        ): Int {
            val screen = projection.worldToScreen(pos.normalized())!!
            val x = floor(screen.xPx).toInt()
            // Readback rows count up from the bottom.
            val y = floor(SIZE - screen.yPx).toInt() + upPx
            return byte((y * SIZE + x) * 4 + channel)
        }

        private fun byte(index: Int) = rgba.get(index).toInt() and 0xFF
    }

    private companion object {
        const val TAG = "IconRenderTest"
        const val SIZE = 400
        const val DENSITY = 3f
        const val ICON_DP = 20.0
        const val QUARTER_ICON_PX = (ICON_DP * DENSITY / 4).toInt()
        const val IMAGE_PX = 16
        const val GRID = 18
        const val GRID_ICON_DP = 6.0
        const val GRID_QUARTER_PX = (GRID_ICON_DP * DENSITY / 4).toInt()

        /**
         * About 20 px at this field of view, against 18 px icons; the grid then spans about 360 px,
         * so it only fits a [SIZE] of 400.
         */
        const val GRID_STEP = 0.042
        const val FADING_MAGNITUDE = 3.0
        const val WHITE = -0x1
        const val CLEAR = 0

        val SOLID = ImageRef("icon/solid")
        val HALF = ImageRef("icon/half")
        val SOLID_SMALL = ImageRef("icon/solid-small")

        val RED_HALF = Vector3(-0.2, 1.0, 0.1)
        val GREEN_SOLID = Vector3(0.2, 1.0, 0.1)
        val MISSING = Vector3(0.0, 1.0, 0.0)
        val BLUE_HALF = Vector3(-0.2, 1.0, -0.15)
        val WHITE_FADING = Vector3(0.2, 1.0, -0.15)
        val WHITE_GONE = Vector3(0.0, 1.0, 0.2)
    }
}
