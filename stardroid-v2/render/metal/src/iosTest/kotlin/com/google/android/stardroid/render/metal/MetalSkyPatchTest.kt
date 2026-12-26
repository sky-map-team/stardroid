/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.metal

import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ImagePrimitive
import com.google.android.stardroid.render.api.ImageRef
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
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.testscene.TestImageRef
import com.google.android.stardroid.testscene.TestScene
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.kCGBitmapByteOrder32Big
import platform.UIKit.UIImage
import kotlin.test.Test

/**
 * Sky patches through the Metal backend: the draw contract on [SkyPatchPrimitive]. The camera
 * looks at the middle of a 20° square patch that covers about half the frame's width, so the
 * centre pixel is patch and the corners are not.
 */
class MetalSkyPatchTest {
    private val device = metalDevice()
    private val camera =
        SkyCamera(TestScene.CAMERA_LOS, TestScene.CAMERA_UP, TestScene.CAMERA_FOV_DEG)
    private val size = 200
    private val middle = size / 2
    private val layer = LayerId("patch")
    private val full = ImageRef("test/full")
    private val mesh = squareMesh()

    private fun renderer(
        loader: (ImageRef) -> UIImage? = { if (it == full) solid(255, 255, 255) else null },
    ) = MetalSkyRenderer(device, density = 1f, imageLoader = loader)
        .also { it.setCamera(camera) }

    private fun patch(
        mesh: SkyPatchMesh = this.mesh,
        tint: Rgba = Rgba.WHITE,
        opacity: Double = 1.0,
        drawOverCamera: Boolean = false,
    ) = SkyPatchPrimitive(mesh, full, tint, opacity, drawOverCamera)

    private fun render(
        scene: LayerScene,
        state: RenderState = RenderState(),
        renderer: MetalSkyRenderer = renderer(),
    ): Frame {
        renderer.setRenderState(state)
        renderer.submit(layer, scene)
        return renderOffscreen(device, renderer, size, size)
    }

    private fun render(
        patch: SkyPatchPrimitive,
        state: RenderState = RenderState(),
        renderer: MetalSkyRenderer = renderer(),
    ): Frame = render(LayerScene(0, patches = listOf(patch)), state, renderer)

    private fun Frame.assertMiddle(
        red: Int,
        green: Int,
        blue: Int,
    ) {
        assertThat(red(middle, middle).toDouble()).isWithin(2.0).of(red.toDouble())
        assertThat(green(middle, middle).toDouble()).isWithin(2.0).of(green.toDouble())
        assertThat(blue(middle, middle).toDouble()).isWithin(2.0).of(blue.toDouble())
    }

    private fun Frame.litPixels() = count { r, g, b -> r + g + b > 0 }

    @Test
    fun aPatchIsDrawnInItsTintWhereItsMeshIs() {
        val frame = render(patch(tint = Rgba(1f, 0.5f, 0.25f)))
        frame.savePng("patch-tint")
        frame.assertMiddle(255, 128, 64)
        assertThat(frame.red(5, 5)).isEqualTo(0)
        // 20° of a 45° field: tan(10°) / tan(22.5°) of the frame's width.
        val width = (0 until size).count { frame.red(it, middle) > 128 }
        assertThat(width.toDouble()).isWithin(3.0).of(85.0)
    }

    @Test
    fun opacityAndTintAlphaScaleThePatch() {
        render(patch(opacity = 0.5)).assertMiddle(128, 128, 128)
        render(patch(tint = Rgba(1f, 1f, 1f, 0.5f), opacity = 0.5)).assertMiddle(64, 64, 64)
        render(patch(opacity = 1.5)).assertMiddle(255, 255, 255)
        assertThat(render(patch(opacity = 0.0)).litPixels()).isEqualTo(0)
    }

    @Test
    fun nightModeDrawsInRedAtTheSameOpacity() {
        render(patch(opacity = 0.8), RenderState(nightMode = true)).assertMiddle(204, 0, 0)
    }

    @Test
    fun overTheCameraOnlyAnOptedInPatchIsDrawn() {
        val camera = RenderState(transparentBackground = true)
        val hidden = render(patch(drawOverCamera = false), camera)
        assertThat(hidden.litPixels()).isEqualTo(0)
        assertThat(hidden.alpha(middle, middle)).isEqualTo(0)
        render(patch(drawOverCamera = true), camera).assertMiddle(255, 255, 255)
    }

    @Test
    fun aPatchCoversLinesAndIsCoveredByGlowsAndImages() {
        val red = Rgba(1f, 0f, 0f)
        val green = Rgba(0f, 1f, 0f)
        val line = LinePrimitive(listOf(direction(80.0, 0.0), direction(100.0, 0.0)), green, 6.0)
        val patchOverLine =
            LayerScene(0, lines = listOf(line), patches = listOf(patch(tint = red)))
        render(patchOverLine).assertMiddle(255, 0, 0)

        val image = ImagePrimitive(Vector3.UNIT_Y, 5.0, 0.0, full)
        val imageOverPatch =
            LayerScene(0, images = listOf(image), patches = listOf(patch(tint = red)))
        render(imageOverPatch).assertMiddle(255, 255, 255)

        val glow = PointPrimitive(Vector3.UNIT_Y, PointAppearance.Glow(magnitude = -4.0))
        val glowOverPatch =
            LayerScene(0, points = listOf(glow), patches = listOf(patch(tint = red)))
        val frame = render(glowOverPatch, RenderState(firstMagnitudeGlow = true))
        assertThat(frame.count { _, g, _ -> g > 0 }).isGreaterThan(0)
    }

    @Test
    fun patchesDrawInListOrder() {
        val red = patch(tint = Rgba(1f, 0f, 0f))
        val blue = patch(tint = Rgba(0f, 0f, 1f))
        render(LayerScene(0, patches = listOf(red, blue))).assertMiddle(0, 0, 255)
    }

    @Test
    fun theFirstTexelOfTheFirstRowIsAtUvZero() {
        // One lit quadrant of the image, at the start of its first rows.
        val corner = image(64) { x, y -> if (x < 32 && y < 32) 0xFFFFFF else 0 }
        val frame = render(patch(), renderer = renderer { corner })
        frame.savePng("patch-orientation")
        // The mesh's u runs east, leftwards with north up, and its v south: the start is top right.
        val offset = 20
        assertThat(frame.red(middle + offset, middle - offset)).isEqualTo(255)
        assertThat(frame.red(middle - offset, middle + offset)).isEqualTo(0)
        assertThat(frame.red(middle + offset, middle + offset)).isEqualTo(0)
        assertThat(frame.red(middle - offset, middle - offset)).isEqualTo(0)
    }

    @Test
    fun onlyTheRedChannelIsCoverage() {
        render(patch(), renderer = renderer { solid(128, 0, 0) }).assertMiddle(128, 128, 128)
        val none = render(patch(), renderer = renderer { solid(0, 255, 255) })
        assertThat(none.litPixels()).isEqualTo(0)

        // Red 200 at half alpha, stored premultiplied as 100: coverage is still 200.
        val translucent = solid(100, 0, 0, alpha = 128)
        render(patch(), renderer = renderer { translucent }).assertMiddle(200, 200, 200)
        val transparent = render(patch(), renderer = renderer { solid(0, 0, 0, alpha = 0) })
        assertThat(transparent.litPixels()).isEqualTo(0)
    }

    @Test
    fun aPatchTextureTakesOneBytePerTexel() {
        val texture = MetalTextures(device).stageRedChannel(solid(255, 255, 255))!!
        assertThat(texture.byteSize).isEqualTo(16L)
    }

    @Test
    fun anUnavailableImageSkipsThePatch() {
        assertThat(render(patch(), renderer = renderer { null }).litPixels()).isEqualTo(0)
    }

    @Test
    fun aMeshIsUploadedOncePerInstance() {
        // Zeroing the array after the first frame (which producers must not do) collapses the
        // patch if, and only if, it is uploaded again.
        val renderer = renderer()
        val reused = squareMesh()
        render(patch(reused), renderer = renderer)
        reused.vertices.fill(0f)
        render(patch(reused, opacity = 0.5), renderer = renderer).assertMiddle(128, 128, 128)

        // A new instance must not be mistaken for the old one.
        val collapsed = SkyPatchMesh(reused.vertices, reused.indices)
        assertThat(render(patch(collapsed), renderer = renderer).litPixels()).isEqualTo(0)
    }

    @Test
    fun aPatchLeavesWithItsSceneAndItsImageStaysLoaded() {
        var loads = 0
        val renderer =
            renderer {
                loads++
                solid(255, 255, 255)
            }
        render(patch(), renderer = renderer).assertMiddle(255, 255, 255)
        assertThat(render(LayerScene(0), renderer = renderer).litPixels()).isEqualTo(0)
        render(patch(), renderer = renderer).assertMiddle(255, 255, 255)
        assertThat(loads).isEqualTo(1)
    }

    @Test
    fun aPatchRunningBehindTheViewerIsClippedCleanly() {
        // A band all the way round the equator, as the Milky Way's is.
        val band = render(patch(gridMesh(-180.0, 180.0, columns = 72)))
        band.savePng("patch-full-circle")
        for (x in 0 until size) assertThat(band.red(x, middle)).isEqualTo(255)
        assertThat(band.red(middle, 5)).isEqualTo(0)
        assertThat(band.red(middle, size - 5)).isEqualTo(0)
    }

    @Test
    fun theTestSceneDrawsBothPatchesExceptOverTheCamera() {
        val renderer = renderer { if (it == TestImageRef.PATCH) solid(255, 255, 255) else null }
        val both = render(TestScene.buildPatchScene(), renderer = renderer)
        both.savePng("testscene-patches")
        val overCamera =
            render(
                TestScene.buildPatchScene(),
                RenderState(transparentBackground = true),
                renderer,
            )
        assertThat(overCamera.litPixels()).isGreaterThan(0)
        assertThat(both.litPixels().toDouble() / overCamera.litPixels()).isWithin(0.1).of(2.0)
    }

    private fun direction(
        raDeg: Double,
        decDeg: Double,
    ): Vector3 = RaDec(raDeg, decDeg).toGeocentricVector()

    /** 20° across, centred on the test camera's RA 6h, Dec 0. */
    private fun squareMesh() = gridMesh(80.0, 100.0, columns = 4)

    /** Dec ±10° between two right ascensions; `u` runs east and `v` south. */
    private fun gridMesh(
        raStartDeg: Double,
        raEndDeg: Double,
        columns: Int,
    ): SkyPatchMesh {
        val vertices = ArrayList<Float>()
        val rows = 4
        for (row in 0..rows) {
            for (column in 0..columns) {
                val u = column.toDouble() / columns
                val v = row.toDouble() / rows
                val at = direction(raStartDeg + (raEndDeg - raStartDeg) * u, 10.0 - 20.0 * v)
                for (value in listOf(at.x, at.y, at.z, u, v)) vertices += value.toFloat()
            }
        }
        val indices = ArrayList<Int>()
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val a = row * (columns + 1) + column
                val b = a + columns + 1
                indices += listOf(a, b, a + 1, a + 1, b, b + 1)
            }
        }
        return SkyPatchMesh(vertices.toFloatArray(), indices.toIntArray())
    }

    private fun solid(
        red: Int,
        green: Int,
        blue: Int,
        alpha: Int = 255,
    ): UIImage = image(4, alpha) { _, _ -> (red shl 16) or (green shl 8) or blue }

    /** A [px]-square image from premultiplied 0xRRGGBB per pixel, first row at the top. */
    @OptIn(ExperimentalForeignApi::class)
    private fun image(
        px: Int,
        alpha: Int = 255,
        rgb: (x: Int, y: Int) -> Int,
    ): UIImage {
        val bytes = ByteArray(px * px * 4)
        for (y in 0 until px) {
            for (x in 0 until px) {
                val color = rgb(x, y)
                val at = (y * px + x) * 4
                bytes[at] = (color shr 16).toByte()
                bytes[at + 1] = (color shr 8).toByte()
                bytes[at + 2] = color.toByte()
                bytes[at + 3] = alpha.toByte()
            }
        }
        val colorSpace = CGColorSpaceCreateDeviceRGB()
        return bytes.usePinned { pinned ->
            val context =
                CGBitmapContextCreate(
                    pinned.addressOf(0),
                    px.toULong(),
                    px.toULong(),
                    8u,
                    (px * 4).toULong(),
                    colorSpace,
                    CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value or
                        kCGBitmapByteOrder32Big,
                )
            // Copies the pixels, so the image outlives the pinned array.
            val cgImage = CGBitmapContextCreateImage(context)
            val image = UIImage.imageWithCGImage(cgImage)
            CGImageRelease(cgImage)
            CGContextRelease(context)
            CGColorSpaceRelease(colorSpace)
            image
        }
    }
}
