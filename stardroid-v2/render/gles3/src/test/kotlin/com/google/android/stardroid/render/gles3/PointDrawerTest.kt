/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.PointVertices
import com.google.android.stardroid.render.api.Rgba
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** The layout itself is pinned by `:render:api`'s VertexBuildersTest. */
class PointDrawerTest {
    @Test
    fun `builds exactly PointVertices in a direct buffer`() {
        val points =
            listOf(
                PointPrimitive(Vector3.UNIT_X, PointAppearance.Stellar(2.0, colorIndex = 1.5)),
                PointPrimitive(Vector3.UNIT_Y, PointAppearance.Icon(ImageRef("icon"), 12.0)),
                PointPrimitive(Vector3.UNIT_Z, PointAppearance.Fixed(Rgba.WHITE, sizeDp = 4.0)),
                PointPrimitive(Vector3.UNIT_Y, PointAppearance.Glow(magnitude = -2.5)),
            )
        val built = PointDrawer.build(points)
        val expected = PointVertices.build(points)

        assertThat(built.vertexCount).isEqualTo(expected.vertexCount)
        assertThat(built.glowCount).isEqualTo(expected.glowCount)
        assertThat(built.data.isDirect).isTrue()
        assertThat(built.data.position()).isEqualTo(0)
        val actual = FloatArray(built.data.remaining()).also { built.data.get(it) }
        assertThat(actual).isEqualTo(expected.data)
    }
}
