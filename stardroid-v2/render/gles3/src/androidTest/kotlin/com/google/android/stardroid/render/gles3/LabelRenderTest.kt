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
import com.google.android.stardroid.render.api.LabelFader
import com.google.android.stardroid.render.api.LabelPrimitive
import com.google.android.stardroid.render.api.LabelSize
import com.google.android.stardroid.render.api.LabelStyle
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyProjection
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
 * Sky labels through the whole GLES3 renderer: sizes, colours, the info-card underline and the
 * dimmer card-less label, the halo, the sky limit, night mode, the font-size preference, and
 * enough labels to fill many atlas pages.
 *
 * Each frame's SHA-256 is logged under [TAG], so a change meant to leave labels untouched can be
 * checked byte for byte against the build before it (`adb logcat -s LabelRenderTest`).
 */
@RunWith(AndroidJUnit4::class)
class LabelRenderTest {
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
    fun labelsDrawInTheirColoursAndACardlessOneIsDimmer() {
        val frame = render("mixed", RenderState(), mixedScene())
        assertThat(frame.peak(WHITE_CARDED, 1)).isGreaterThan(240)
        assertThat(frame.peak(GREEN_MINOR, 1)).isGreaterThan(200)
        // The halo is not quite black, so "none" allows it.
        assertThat(frame.peak(GREEN_MINOR, 0)).isLessThan(HALO_TRACE)
        // No info card: drawn at NO_DETAIL_ALPHA.
        assertThat(frame.peak(RED_CARDLESS, 0).toDouble()).isWithin(12.0).of(255 * 0.7)
        assertThat(frame.peak(RED_CARDLESS, 1)).isLessThan(HALO_TRACE)
        assertThat(frame.peak(BLUE_LIMITED, 2)).isGreaterThan(200)
    }

    @Test
    fun theHaloOutlinesALabelOverABrightBackground() {
        val frame = render("mixed", RenderState(), mixedScene())
        // White text on the white icon would vanish; the halo is what is left of it. The box stays
        // inside the icon, so the dark pixels can only be halo.
        val insideIcon =
            frame.count(
                OVER_ICON,
                halfWidthPx = INSIDE_ICON_PX,
                heightPx = INSIDE_ICON_PX,
            ) { r, _, _ -> r < 128 }
        assertThat(insideIcon).isGreaterThan(20)
    }

    @Test
    fun aLabelPastTheSkyLimitIsNotDrawn() {
        val frame = render("limit", RenderState(magnitudeLimit = 4.0), mixedScene())
        assertThat(frame.peak(BLUE_LIMITED, 2)).isLessThan(HALO_TRACE)
        assertThat(frame.peak(WHITE_CARDED, 1)).isGreaterThan(240)
    }

    @Test
    fun nightModeTakesTheGreenAndBlueOutOfLabels() {
        val frame = render("night", RenderState(nightMode = true), mixedScene(withIcon = false))
        // The clear colour is black and nothing but the labels is drawn.
        assertThat(frame.count { _, g, b -> g > HALO_TRACE || b > HALO_TRACE }).isEqualTo(0)
        assertThat(frame.peak(WHITE_CARDED, 0)).isGreaterThan(0)
    }

    @Test
    fun aLargerFontPreferenceDrawsLargerText() {
        val normal = render("plain", RenderState(), mixedScene(withIcon = false))
        val large =
            render("large", RenderState(labelScaleFactor = 1.5), mixedScene(withIcon = false))
        // The minor label, small enough to stay inside its box at both sizes.
        assertThat(large.count(GREEN_MINOR) { _, g, _ -> g > 128 })
            .isGreaterThan(normal.count(GREEN_MINOR) { _, g, _ -> g > 128 } * 3 / 2)
    }

    @Test
    fun labelsOnTheFirstAndLastOfManyAtlasPagesDraw() {
        // Title-size labels fill a page every hundred or so; only the first and last are in view.
        val behind = Vector3(0.0, -1.0, 0.0)
        val labels =
            (0 until PAGE_FILLER_LABELS).map { i ->
                val pos =
                    when (i) {
                        0 -> FIRST_PAGE
                        PAGE_FILLER_LABELS - 1 -> LAST_PAGE
                        else -> behind
                    }
                label(pos, "L$i", LabelSize.TITLE, Rgba.WHITE, hasDetail = true)
            }
        val frame = render("pages", RenderState(), labels)
        assertThat(frame.peak(FIRST_PAGE, 1)).isGreaterThan(240)
        assertThat(frame.peak(LAST_PAGE, 1)).isGreaterThan(240)
    }

    private fun mixedScene(
        withIcon: Boolean = true,
    ): Pair<List<LabelPrimitive>, List<PointPrimitive>> {
        val labels =
            listOf(
                label(WHITE_CARDED, "Sirius", LabelSize.TITLE, Rgba.WHITE, hasDetail = true),
                label(
                    RED_CARDLESS,
                    "Vega",
                    LabelSize.STANDARD,
                    Rgba(1f, 0f, 0f),
                    hasDetail = false,
                ),
                label(GREEN_MINOR, "Mizar", LabelSize.MINOR, Rgba(0f, 1f, 0f), hasDetail = true),
                label(
                    BLUE_LIMITED,
                    "Faint",
                    LabelSize.STANDARD,
                    Rgba(0f, 0f, 1f),
                    hasDetail = true,
                    skyLimitMagnitude = 5.0,
                ),
                label(OVER_ICON, "Over", LabelSize.STANDARD, Rgba.WHITE, hasDetail = false),
            )
        val icons =
            if (withIcon) {
                listOf(
                    PointPrimitive(
                        OVER_ICON.normalized(),
                        PointAppearance.Icon(SOLID, ICON_DP, Rgba.WHITE, magnitude = null),
                    ),
                )
            } else {
                emptyList()
            }
        return labels to icons
    }

    private fun label(
        pos: Vector3,
        text: String,
        size: LabelSize,
        color: Rgba,
        hasDetail: Boolean,
        skyLimitMagnitude: Double? = null,
    ) = LabelPrimitive(
        pos = pos.normalized(),
        text = text,
        style = LabelStyle(size, color),
        priority = 0,
        hasDetail = hasDetail,
        skyLimitMagnitude = skyLimitMagnitude,
    )

    private fun render(
        name: String,
        state: RenderState,
        scene: Pair<List<LabelPrimitive>, List<PointPrimitive>>,
    ): Frame = render(name, state, scene.first, scene.second)

    /** Draws frames, as the app would, until every label has finished fading in. */
    private fun render(
        name: String,
        state: RenderState,
        labels: List<LabelPrimitive>,
        icons: List<PointPrimitive> = emptyList(),
    ): Frame {
        var animating = true
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val renderer =
            GLES3SkyRenderer(
                assets,
                DENSITY,
                imageLoader = ::bitmapFor,
                onAnimating = { animating = true },
            )
        renderer.onSurfaceCreated(gl10, null)
        renderer.onSurfaceChanged(gl10, SIZE, SIZE)
        renderer.setCamera(camera)
        renderer.setRenderState(state)
        renderer.submit(LayerId("labels"), LayerScene(30, points = icons, labels = labels))
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        var frames = 0
        while (animating) {
            check(frames++ < MAX_FRAMES) { "labels were still fading after $MAX_FRAMES frames" }
            animating = false
            renderer.onDrawFrame(gl10)
            if (animating) Thread.sleep(FRAME_GAP_MS)
        }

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

    private fun bitmapFor(ref: ImageRef): Bitmap? =
        if (ref == SOLID) {
            Bitmap.createBitmap(IMAGE_PX, IMAGE_PX, Bitmap.Config.ARGB_8888).apply {
                eraseColor(-1)
            }
        } else {
            null
        }

    private inner class Frame(private val rgba: ByteBuffer) {
        /** The brightest [channel] in the box a label anchored at [pos] is drawn in. */
        fun peak(
            pos: Vector3,
            channel: Int,
        ): Int {
            var max = 0
            forEachIn(
                pos,
                BOX_HALF_WIDTH_PX,
                BOX_HEIGHT_PX,
            ) { i -> max = maxOf(max, byte(i + channel)) }
            return max
        }

        fun count(
            pos: Vector3,
            halfWidthPx: Int = BOX_HALF_WIDTH_PX,
            heightPx: Int = BOX_HEIGHT_PX,
            predicate: (r: Int, g: Int, b: Int) -> Boolean,
        ): Int {
            var n = 0
            forEachIn(pos, halfWidthPx, heightPx) { i ->
                if (predicate(byte(i), byte(i + 1), byte(i + 2))) n++
            }
            return n
        }

        fun count(predicate: (r: Int, g: Int, b: Int) -> Boolean): Int {
            var n = 0
            for (i in 0 until SIZE * SIZE) {
                if (predicate(byte(i * 4), byte(i * 4 + 1), byte(i * 4 + 2))) n++
            }
            return n
        }

        /** Labels hang just below their anchor: scan a box from the anchor down. */
        private fun forEachIn(
            pos: Vector3,
            halfWidthPx: Int,
            heightPx: Int,
            visit: (byteIndex: Int) -> Unit,
        ) {
            val screen = projection.worldToScreen(pos.normalized())!!
            val x = floor(screen.xPx).toInt()
            // Readback rows count up from the bottom.
            val y = floor(SIZE - screen.yPx).toInt()
            for (row in maxOf(0, y - heightPx) until y) {
                for (col in maxOf(0, x - halfWidthPx) until minOf(SIZE, x + halfWidthPx)) {
                    visit((row * SIZE + col) * 4)
                }
            }
        }

        private fun byte(index: Int) = rgba.get(index).toInt() and 0xFF
    }

    private companion object {
        const val TAG = "LabelRenderTest"
        const val SIZE = 400
        const val DENSITY = 3f
        const val ICON_DP = 30.0
        const val IMAGE_PX = 16
        const val MAX_FRAMES = 40

        /** Past LabelFader's largest step, so each frame advances the fade fully. */
        const val FRAME_GAP_MS = LabelFader.MAX_STEP_MILLIS + 6

        /** A box this far each side of the icon's centre, and down from it, is inside the icon. */
        const val INSIDE_ICON_PX = (ICON_DP * DENSITY / 2).toInt() - 5
        const val BOX_HALF_WIDTH_PX = 50
        const val BOX_HEIGHT_PX = 70
        const val PAGE_FILLER_LABELS = 1500

        /** The halo colour's own channels (`LabelFrame.HALO_COLOR`, about 5 of 255) and some. */
        const val HALO_TRACE = 16

        val SOLID = ImageRef("icon/solid")

        val WHITE_CARDED = Vector3(-0.2, 1.0, 0.15)
        val RED_CARDLESS = Vector3(0.2, 1.0, 0.15)
        val GREEN_MINOR = Vector3(-0.2, 1.0, -0.15)
        val BLUE_LIMITED = Vector3(0.2, 1.0, -0.15)
        val OVER_ICON = Vector3(0.0, 1.0, 0.0)
        val FIRST_PAGE = Vector3(-0.2, 1.0, 0.0)
        val LAST_PAGE = Vector3(0.2, 1.0, 0.0)
    }
}
