/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SkyPatchMesh
import com.google.android.stardroid.render.api.SkyPatchPrimitive
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class SkyPatchDrawerTest {
    private val uploads = mutableListOf<SkyPatchMesh>()
    private val released = mutableListOf<Int>()

    /** Stands in for the GPU mesh with its upload number. */
    private fun reuse(
        patches: List<SkyPatchPrimitive>,
        previous: Map<SkyPatchMesh, Int> = emptyMap(),
    ) = SkyPatchDrawer.reuseMeshes(
        patches,
        previous,
        upload = {
            uploads += it
            uploads.size
        },
        release = { released += it },
    )

    private fun mesh() = SkyPatchMesh(FloatArray(15), intArrayOf(0, 1, 2))

    private fun patch(
        mesh: SkyPatchMesh,
        opacity: Double = 1.0,
        tint: Rgba = Rgba.WHITE,
    ) = SkyPatchPrimitive(mesh, ImageRef("a"), tint, opacity, drawOverCamera = true)

    @Test
    fun `a new opacity and tint reuse the uploaded mesh`() {
        val mesh = mesh()
        val first = reuse(listOf(patch(mesh, opacity = 0.2)))
        val second = reuse(listOf(patch(mesh, opacity = 0.9, tint = Rgba(1f, 0f, 0f))), first)
        assertThat(second).isEqualTo(first)
        assertThat(uploads).containsExactly(mesh)
        assertThat(released).isEmpty()
    }

    @Test
    fun `an equal mesh in a new instance is uploaded and the old one released`() {
        val old = mesh()
        val new = mesh()
        val first = reuse(listOf(patch(old)))
        val second = reuse(listOf(patch(new)), first)
        assertThat(second.keys).containsExactly(new)
        assertThat(uploads).containsExactly(old, new).inOrder()
        assertThat(released).containsExactly(first.getValue(old))
    }

    @Test
    fun `patches sharing a mesh upload it once`() {
        val mesh = mesh()
        reuse(listOf(patch(mesh), patch(mesh, opacity = 0.5)))
        assertThat(uploads).containsExactly(mesh)
    }

    @Test
    fun `dropping one patch releases only its mesh`() {
        val kept = mesh()
        val dropped = mesh()
        val first = reuse(listOf(patch(kept), patch(dropped)))
        val second = reuse(listOf(patch(kept)), first)
        assertThat(second).containsExactly(kept, first.getValue(kept))
        assertThat(released).containsExactly(first.getValue(dropped))
    }
}
