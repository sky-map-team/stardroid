/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.testscene

import com.google.android.stardroid.testing.assertThat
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
}
