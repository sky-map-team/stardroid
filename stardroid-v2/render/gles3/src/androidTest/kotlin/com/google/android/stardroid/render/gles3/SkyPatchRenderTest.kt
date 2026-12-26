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
import android.graphics.Color
import android.opengl.GLES30
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ImagePrimitive
import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.LabelPrimitive
import com.google.android.stardroid.render.api.LabelSize
import com.google.android.stardroid.render.api.LabelStyle
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.LinePrimitive
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyPatchMesh
import com.google.android.stardroid.render.api.SkyPatchPrimitive
import com.google.android.stardroid.render.api.SkyProjection
import com.google.android.stardroid.render.api.Viewport
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor

/** Sky patches (sky-legibility.md §6.4) through the whole GLES3 renderer, over a black sky. */
@RunWith(AndroidJUnit4::class)
class SkyPatchRenderTest {
    @get:Rule val target = OffscreenTarget(SIZE, SIZE)

    private val projection = SkyProjection(CAMERA, Viewport(SIZE, SIZE, DENSITY))
    private var animating = false
    private val renderer by lazy {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        GLES3SkyRenderer(
            assets,
            DENSITY,
            imageLoader = ::bitmapFor,
            onAnimating = { animating = true },
        ).also {
            it.onSurfaceCreated(target.gl10, null)
            it.onSurfaceChanged(target.gl10, SIZE, SIZE)
            it.setCamera(CAMERA)
        }
    }

    @Test
    fun coverageScalesTheTintAndTheImageIsTheRightWayUp() {
        val frame = render(patch(SPLIT))
        // SPLIT is full red in its top half and half red in its bottom half; its green and blue
        // are full throughout and must not count.
        assertPixel(frame.at(UP), TINT, alpha = 1.0)
        assertPixel(frame.at(DOWN), TINT, alpha = 128 / 255.0)
        assertPixel(frame.at(OUTSIDE), TINT, alpha = 0.0)
    }

    @Test
    fun opacityAndTintAlphaScaleThePatch() {
        assertPixel(render(patch(opacity = 0.5)).at(UP), TINT, alpha = 0.5)
        assertPixel(render(patch(opacity = 0.25)).at(UP), TINT, alpha = 0.25)
        val translucent = TINT.copy(a = 0.5f)
        assertPixel(render(patch(tint = translucent, opacity = 0.5)).at(UP), TINT, alpha = 0.25)
    }

    @Test
    fun zeroOpacityDrawsNothing() {
        assertThat(render(patch(opacity = 0.0)).litPixels()).isEqualTo(0)
    }

    @Test
    fun anUnavailableImageSkipsOnlyItsOwnPatch() {
        val frame = render(patch(ImageRef("patch/missing"), WEST), patch(SOLID, EAST))
        assertPixel(frame.at(AT_WEST), TINT, alpha = 0.0)
        assertPixel(frame.at(AT_EAST), TINT, alpha = 1.0)
    }

    @Test
    fun nightModeShiftsToRedWithoutDimmingTheOpacity() {
        val state = RenderState(nightMode = true)
        val luminance = 0.299 * TINT.r + 0.587 * TINT.g + 0.114 * TINT.b
        for (opacity in listOf(1.0, 0.5)) {
            val (r, g, b) = render(patch(opacity = opacity), state = state).at(UP)
            assertThat(r.toDouble()).isWithin(TOLERANCE).of(255 * luminance * opacity)
            assertThat(g).isEqualTo(0)
            assertThat(b).isEqualTo(0)
        }
    }

    @Test
    fun overTheCameraOnlyAPatchThatOptsInIsDrawn() {
        val patches =
            arrayOf(
                patch(mesh = WEST, drawOverCamera = true),
                patch(mesh = EAST, drawOverCamera = false),
            )
        val overCamera = render(*patches, state = RenderState(transparentBackground = true))
        assertPixel(overCamera.at(AT_WEST), TINT, alpha = 1.0)
        assertPixel(overCamera.at(AT_EAST), TINT, alpha = 0.0)
        assertPixel(render(*patches).at(AT_EAST), TINT, alpha = 1.0)
    }

    @Test
    fun aPatchDrawsAfterItsLayersLinesAndBeforeItsImagesPointsAndLabels() {
        val green = Rgba(0f, 1f, 0f)
        val center = Vector3.UNIT_Y
        val red = patch(tint = Rgba(1f, 0f, 0f))
        val base = LayerScene(0, patches = listOf(red))

        val line = LinePrimitive(listOf(UP, DOWN), green, widthDp = 4.0)
        assertThat(render(LayerScene(0, lines = listOf(line))).at(center)[1]).isGreaterThan(200)
        assertThat(render(base.copy(lines = listOf(line))).at(center)[1]).isEqualTo(0)

        val image = ImagePrimitive(center, 4.0, 0.0, SOLID)
        assertThat(render(base.copy(images = listOf(image))).at(center)[1]).isGreaterThan(200)

        val point = PointPrimitive(center, PointAppearance.Fixed(green, 12.0))
        assertThat(render(base.copy(points = listOf(point))).at(center)[1]).isGreaterThan(200)

        val label = LabelPrimitive(center, "MMMM", LabelStyle(LabelSize.TITLE, green), 1)
        renderer.submit(LAYER, base.copy(labels = listOf(label)))
        assertThat(drawUntilSettled().count { it[1] > 200 }).isGreaterThan(0)
    }

    @Test
    fun resubmittingKeepsDrawingTheRightMeshesAndTextures() {
        // A texture uploaded mid-sequence must not be mistaken for the one last drawn with.
        val solid = patch(SOLID, WEST)
        render(solid)
        val both = render(solid, patch(HALF_RED, EAST))
        assertPixel(both.at(AT_WEST), TINT, alpha = 1.0)
        assertPixel(both.at(AT_EAST), TINT, alpha = 128 / 255.0)

        val moved = render(patch(SOLID, EAST, opacity = 0.5))
        assertPixel(moved.at(AT_WEST), TINT, alpha = 0.0)
        assertPixel(moved.at(AT_EAST), TINT, alpha = 0.5)

        renderer.submit(LAYER, null)
        assertThat(draw().litPixels()).isEqualTo(0)
        assertPixel(render(solid).at(AT_WEST), TINT, alpha = 1.0)
    }

    @Test
    fun patchesComeBackAfterContextLoss() {
        render(patch())
        target.recreateContext()
        renderer.onSurfaceCreated(target.gl10, null)
        renderer.onSurfaceChanged(target.gl10, SIZE, SIZE)
        assertPixel(draw().at(UP), TINT, alpha = 1.0)
    }

    private fun assertPixel(
        actual: IntArray,
        tint: Rgba,
        alpha: Double,
    ) {
        val expected = listOf(tint.r, tint.g, tint.b).map { 255 * it * alpha }
        for (i in 0..2) {
            assertThat(actual[i].toDouble()).isWithin(TOLERANCE).of(expected[i])
        }
    }

    private fun patch(
        image: ImageRef = SOLID,
        mesh: SkyPatchMesh = CENTRAL,
        tint: Rgba = TINT,
        opacity: Double = 1.0,
        drawOverCamera: Boolean = true,
    ) = SkyPatchPrimitive(mesh, image, tint, opacity, drawOverCamera)

    private fun render(
        vararg patches: SkyPatchPrimitive,
        state: RenderState = RenderState(),
    ) = render(LayerScene(0, patches = patches.toList()), state)

    private fun render(
        scene: LayerScene,
        state: RenderState = RenderState(),
    ): Frame {
        renderer.setRenderState(state)
        renderer.submit(LAYER, scene)
        return draw()
    }

    private fun draw(): Frame {
        target.bind()
        renderer.onDrawFrame(target.gl10)
        assertThat(GLES30.glGetError()).isEqualTo(GLES30.GL_NO_ERROR)
        val pixels = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, SIZE, SIZE, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
        return Frame(pixels)
    }

    /** Labels fade in over several frames, however far apart those are. */
    private fun drawUntilSettled(): Frame {
        repeat(MAX_FRAMES) {
            animating = false
            val frame = draw()
            if (!animating) return frame
            Thread.sleep(FRAME_GAP_MS)
        }
        error("labels were still fading after $MAX_FRAMES frames")
    }

    private fun bitmapFor(ref: ImageRef): Bitmap? {
        if (ref != SOLID && ref != SPLIT && ref != HALF_RED) return null
        val bitmap = Bitmap.createBitmap(IMAGE_PX, IMAGE_PX, Bitmap.Config.ARGB_8888)
        for (y in 0 until IMAGE_PX) {
            val fullRed = ref == SOLID || (ref == SPLIT && y < IMAGE_PX / 2)
            val color = Color.rgb(if (fullRed) 255 else 128, 255, 255)
            for (x in 0 until IMAGE_PX) bitmap.setPixel(x, y, color)
        }
        return bitmap
    }

    private inner class Frame(private val rgba: ByteBuffer) {
        fun at(direction: Vector3): IntArray {
            val screen = projection.worldToScreen(direction.normalized())!!
            // Readback rows count up from the bottom.
            val row = floor(SIZE - screen.yPx).toInt()
            return pixel(row * SIZE + floor(screen.xPx).toInt())
        }

        fun count(predicate: (IntArray) -> Boolean) =
            (0 until SIZE * SIZE).count { predicate(pixel(it)) }

        fun litPixels() = count { rgb -> rgb.any { it > 0 } }

        private fun pixel(index: Int) = IntArray(3) { rgba.get(index * 4 + it).toInt() and 0xFF }
    }

    private companion object {
        const val SIZE = 400
        const val DENSITY = 2f

        /** Two 8-bit steps, for rounding differences between drivers. */
        const val TOLERANCE = 2.0

        /** Not a multiple of four, so a wrong unpack alignment would skew the rows. */
        const val IMAGE_PX = 18
        const val MAX_FRAMES = 100
        const val FRAME_GAP_MS = 20L

        val CAMERA = SkyCamera(Vector3.UNIT_Y, Vector3.UNIT_Z, 45.0)
        val LAYER = LayerId("patches")
        val TINT = Rgba(0.4f, 0.6f, 0.8f)

        val SOLID = ImageRef("patch/solid")
        val SPLIT = ImageRef("patch/split")
        val HALF_RED = ImageRef("patch/half-red")

        // West is towards +x with this camera, and only the names depend on it.
        val CENTRAL = quad(-0.2f, 0.2f)
        val WEST = quad(0.05f, 0.25f)
        val EAST = quad(-0.25f, -0.05f)
        val AT_WEST = Vector3(0.15, 1.0, 0.0)
        val AT_EAST = Vector3(-0.15, 1.0, 0.0)
        val UP = Vector3(0.0, 1.0, 0.1)
        val DOWN = Vector3(0.0, 1.0, -0.1)
        val OUTSIDE = Vector3(0.0, 1.0, 0.3)

        /** Spans `x0..x1` and ±0.2 in z, the image's top edge up. */
        fun quad(
            x0: Float,
            x1: Float,
        ): SkyPatchMesh {
            fun vertex(
                x: Float,
                z: Float,
                u: Float,
                v: Float,
            ): List<Float> {
                val d = Vector3(x.toDouble(), 1.0, z.toDouble()).normalized()
                return listOf(d.x.toFloat(), d.y.toFloat(), d.z.toFloat(), u, v)
            }
            val vertices =
                vertex(x0, -0.2f, 0f, 1f) + vertex(x1, -0.2f, 1f, 1f) +
                    vertex(x0, 0.2f, 0f, 0f) + vertex(x1, 0.2f, 1f, 0f)
            return SkyPatchMesh(vertices.toFloatArray(), intArrayOf(0, 1, 2, 1, 3, 2))
        }
    }
}
