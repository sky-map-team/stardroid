/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.testing.assertThat
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SkyPatchTest {
    private val triangle = FloatArray(3 * SkyPatchMesh.FLOATS_PER_VERTEX)

    private fun patch(drawOverCamera: Boolean) =
        SkyPatchPrimitive(
            mesh = SkyPatchMesh(triangle, intArrayOf(0, 1, 2)),
            image = ImageRef("test/patch"),
            tint = Rgba.WHITE,
            opacity = 1.0,
            drawOverCamera = drawOverCamera,
        )

    @Test
    fun mesh_countsVertices() {
        assertThat(SkyPatchMesh(triangle, intArrayOf(0, 1, 2)).vertexCount).isEqualTo(3)
    }

    @Test
    fun mesh_rejectsPartialVertex() {
        assertFailsWith<IllegalArgumentException> {
            SkyPatchMesh(FloatArray(14), intArrayOf(0, 1, 1))
        }
    }

    @Test
    fun mesh_rejectsPartialTriangle() {
        assertFailsWith<IllegalArgumentException> { SkyPatchMesh(triangle, intArrayOf(0, 1)) }
    }

    @Test
    fun mesh_rejectsOutOfRangeIndices() {
        assertFailsWith<IllegalArgumentException> { SkyPatchMesh(triangle, intArrayOf(0, 1, 3)) }
        assertFailsWith<IllegalArgumentException> { SkyPatchMesh(triangle, intArrayOf(-1, 1, 2)) }
    }

    @Test
    fun drawnOpacity_halvesInNightMode() {
        assertThat(SkyPatch.drawnOpacity(0.8, nightMode = false)).isEqualTo(0.8)
        assertThat(SkyPatch.drawnOpacity(0.8, nightMode = true)).isEqualTo(0.4)
        assertThat(SkyPatch.drawnOpacity(0.2, nightMode = true)).isEqualTo(0.1)
    }

    @Test
    fun drawnOpacity_clampsBeforeHalving() {
        assertThat(SkyPatch.drawnOpacity(1.5, nightMode = false)).isEqualTo(1.0)
        assertThat(SkyPatch.drawnOpacity(-0.5, nightMode = false)).isEqualTo(0.0)
        assertThat(SkyPatch.drawnOpacity(1.5, nightMode = true)).isEqualTo(0.5)
    }

    @Test
    fun isDrawn_skipsOptedOutPatchOnlyOverTheCamera() {
        val sky = RenderState()
        val camera = RenderState(transparentBackground = true)

        assertThat(SkyPatch.isDrawn(patch(drawOverCamera = false), sky)).isTrue()
        assertThat(SkyPatch.isDrawn(patch(drawOverCamera = false), camera)).isFalse()
        assertThat(SkyPatch.isDrawn(patch(drawOverCamera = true), camera)).isTrue()
    }

    @Test
    fun layerScene_hasNoPatchesByDefault() {
        assertThat(LayerScene(depth = 0).patches).isEmpty()
    }
}
