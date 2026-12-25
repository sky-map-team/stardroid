/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.testscene

import com.google.android.stardroid.math.DEGREES_TO_RADIANS
import com.google.android.stardroid.render.api.SkyPatchMesh
import com.google.android.stardroid.testing.assertThat
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test

class TestSceneTest {
    @Test
    fun patchScene_hasOnePatchOfEachCameraKind() {
        val patches = TestScene.buildPatchScene().patches

        assertThat(patches.map { it.drawOverCamera }).containsExactly(true, false).inOrder()
        for (patch in patches) {
            // 15° square in 5° cells: 4 x 4 vertices, 3 x 3 cells of two triangles.
            assertThat(patch.mesh.vertexCount).isEqualTo(16)
            assertThat(patch.mesh.indices.size / 3).isEqualTo(18)
        }
    }

    @Test
    fun patchScene_verticesAreUnitVectorsWithTheImageTopNorth() {
        for (patch in TestScene.buildPatchScene().patches) {
            val vertices =
                patch.mesh.vertices.toList().chunked(SkyPatchMesh.FLOATS_PER_VERTEX)
            for ((x, y, z) in vertices) {
                assertThat(sqrt(x * x + y * y + z * z)).isWithin(1e-6f).of(1f)
            }
            // z is sin(dec), and the patch spans Dec -20° to -5°.
            for (vertex in vertices.filter { it[4] == 0f }) {
                assertThat(vertex[2]).isWithin(1e-6f).of(sin(-5 * DEGREES_TO_RADIANS).toFloat())
            }
            for (vertex in vertices.filter { it[4] == 1f }) {
                assertThat(vertex[2]).isWithin(1e-6f).of(sin(-20 * DEGREES_TO_RADIANS).toFloat())
            }
            assertThat(vertices.count { it[4] == 0f }).isEqualTo(4)
            assertThat(vertices.count { it[4] == 1f }).isEqualTo(4)
        }
    }
}
