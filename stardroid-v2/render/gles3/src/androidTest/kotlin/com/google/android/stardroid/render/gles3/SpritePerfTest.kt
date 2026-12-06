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
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ImageRef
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
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * The CPU cost of drawing a frame of screen-space sprites, for comparing two builds of
 * `:render:gles3` on one device (sky-legibility audit X1). `RendererPerfTest`'s scene has no
 * icons, so it cannot see a change to them; labels are here too, with the atlas rebuild timed on
 * its own. Logs percentiles under [TAG].
 *
 * Opt-in, because CI's emulators have died under heavy GL load (D140): install this module's
 * test APK and run it with `-e glBenchmarks true`, alternating the two builds in one sitting.
 * `RendererPerfTest` is opt-out instead (`-PskipGlBenchmarks`), but that flag is `:app`'s and
 * never reaches this module's tests.
 */
@RunWith(AndroidJUnit4::class)
class SpritePerfTest {
    private var gl: OffscreenGlContext? = null
    private var fbo = 0
    private var texture = 0

    private val gl10 =
        Proxy.newProxyInstance(GL10::class.java.classLoader, arrayOf(GL10::class.java)) { _, _, _ ->
            null
        } as GL10

    @Before
    fun setUp() {
        assumeTrue(
            "GL benchmarks are opt-in: -e glBenchmarks true",
            InstrumentationRegistry.getArguments().getString("glBenchmarks") == "true",
        )
        gl = OffscreenGlContext.createOrNull()
        assumeTrue("No GL ES 3.0 context available on this device", gl != null)
        texture = genTexture()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            WIDTH,
            HEIGHT,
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
    fun iconFrames() {
        // A deep-sky layer's worth of icons over a handful of images, spread across the view.
        val icons =
            (0 until ICONS).map { i ->
                val ra = i * GOLDEN_ANGLE
                val dec = (i.toDouble() / ICONS - 0.5) * ICON_SPREAD_RAD
                val pos = Vector3(cos(dec) * sin(ra) * 0.5, 1.0, sin(dec))
                PointPrimitive(
                    pos.normalized(),
                    PointAppearance.Icon(
                        IMAGES[i % IMAGES.size],
                        12.0,
                        Rgba.WHITE,
                        magnitude = 6.0,
                    ),
                )
            }
        val renderer = renderer()
        renderer.setRenderState(RenderState(magnitudeLimit = 6.2))
        renderer.submit(LayerId("icons"), LayerScene(30, points = icons))
        report("icons", time(renderer))
    }

    @Test
    fun labelFrames() {
        val renderer = renderer()
        renderer.submit(LayerId("labels"), LayerScene(30, labels = labels(LABELS)))
        report("labels", time(renderer))
    }

    /** The first frame after a new label set: the atlas rebuild and upload, then one draw. */
    @Test
    fun labelRebuildLarge() = rebuild("rebuild-large", LABELS)

    @Test
    fun labelRebuildSmall() = rebuild("rebuild-small", SMALL_LABELS)

    private fun rebuild(
        label: String,
        count: Int,
    ) {
        val renderer = renderer()
        val labels = labels(count)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        val nanos =
            LongArray(WARMUP_REBUILDS + MEASURED_REBUILDS) {
                // A new scene instance, so the renderer cannot reuse the last atlas.
                renderer.submit(LayerId("labels"), LayerScene(30, labels = labels.toList()))
                val start = SystemClock.elapsedRealtimeNanos()
                renderer.onDrawFrame(gl10)
                GLES30.glFinish()
                SystemClock.elapsedRealtimeNanos() - start
            }
        report(
            label,
            nanos.copyOfRange(WARMUP_REBUILDS, nanos.size),
            sampleCount = MEASURED_REBUILDS,
        )
    }

    /** Star-name-like labels in the three sizes, half with info cards, spread across the view. */
    private fun labels(count: Int): List<LabelPrimitive> =
        (0 until count).map { i ->
            val ra = i * GOLDEN_ANGLE
            val dec = (i.toDouble() / count - 0.5) * ICON_SPREAD_RAD
            LabelPrimitive(
                pos = Vector3(cos(dec) * sin(ra) * 0.5, 1.0, sin(dec)).normalized(),
                text = "Star ${i * 7919 % 100_000}",
                style = LabelStyle(LabelSize.entries[i % LabelSize.entries.size], Rgba.WHITE),
                priority = i % 5,
                hasDetail = i % 2 == 0,
            )
        }

    private fun renderer(): GLES3SkyRenderer {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val renderer = GLES3SkyRenderer(assets, DENSITY, imageLoader = { bitmap() })
        renderer.onSurfaceCreated(gl10, null)
        renderer.onSurfaceChanged(gl10, WIDTH, HEIGHT)
        renderer.setCamera(SkyCamera(Vector3.UNIT_Y, Vector3.UNIT_Z, 60.0))
        return renderer
    }

    /** CPU time of each measured `onDrawFrame`, in nanoseconds; the GPU is drained in between. */
    private fun time(renderer: GLES3SkyRenderer): LongArray {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        repeat(WARMUP_FRAMES) {
            renderer.onDrawFrame(gl10)
            GLES30.glFinish()
        }
        return LongArray(MEASURED_FRAMES) {
            val start = SystemClock.elapsedRealtimeNanos()
            renderer.onDrawFrame(gl10)
            val elapsed = SystemClock.elapsedRealtimeNanos() - start
            GLES30.glFinish()
            elapsed
        }
    }

    private fun report(
        label: String,
        nanos: LongArray,
        sampleCount: Int = MEASURED_FRAMES,
    ) {
        assertThat(nanos).hasLength(sampleCount)
        val sorted = nanos.sorted()

        fun ms(fraction: Double) = sorted[((sorted.size - 1) * fraction).toInt()] / 1e6
        val mean = sorted.average() / 1e6
        Log.i(
            TAG,
            "$label: %d frames, mean %.3fms, p50 %.3fms, p90 %.3fms, p99 %.3fms"
                .format(sorted.size, mean, ms(0.5), ms(0.9), ms(0.99)),
        )
    }

    private fun bitmap(): Bitmap =
        Bitmap.createBitmap(IMAGE_PX, IMAGE_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }

    private companion object {
        const val TAG = "SpritePerfTest"
        const val WIDTH = 1080
        const val HEIGHT = 2400
        const val DENSITY = 3f
        const val ICONS = 2000
        const val IMAGE_PX = 32
        const val WARMUP_FRAMES = 60
        const val MEASURED_FRAMES = 300
        const val GOLDEN_ANGLE = 2.39996
        const val ICON_SPREAD_RAD = 1.2
        const val LABELS = 1500
        const val SMALL_LABELS = 10
        const val WARMUP_REBUILDS = 5
        const val MEASURED_REBUILDS = 30

        val IMAGES = (1..8).map { ImageRef("icon/$it") }
    }
}
