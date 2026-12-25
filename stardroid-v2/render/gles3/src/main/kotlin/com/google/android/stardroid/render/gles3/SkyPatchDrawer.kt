/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.gles3

import android.opengl.GLES30
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.SkyPatch
import com.google.android.stardroid.render.api.SkyPatchMesh
import com.google.android.stardroid.render.api.SkyPatchPrimitive

/** One layer's sky patches, their uploaded meshes, and the texture claims held for them. */
class SkyPatchGpuData(
    val patches: List<SkyPatchPrimitive>,
    val meshes: Map<SkyPatchMesh, Mesh>,
)

/**
 * Images too large for a flat quad, draped over a mesh on the celestial sphere
 * (sky-legibility.md §6.4). The draw contract is on [SkyPatchPrimitive].
 */
object SkyPatchDrawer {
    /**
     * Uploads the meshes [previous] does not already hold, claims the textures, and releases what
     * [previous] held that [patches] no longer uses. [previous] must not be used afterwards.
     * Must be called on the GL thread.
     */
    fun build(
        gl: GlState,
        program: ShaderProgram,
        patches: List<SkyPatchPrimitive>,
        cache: TextureCache,
        previous: SkyPatchGpuData?,
    ): SkyPatchGpuData {
        // Claimed before the old claims go, so a texture both use is never unreferenced.
        for (patch in patches) cache.retain(patch.image)
        previous?.patches?.forEach { cache.release(it.image) }
        val meshes =
            reuseMeshes(
                patches,
                previous?.meshes.orEmpty(),
                upload = { upload(gl, program, it) },
                release = { it.release(gl) },
            )
        return SkyPatchGpuData(patches, meshes)
    }

    /**
     * Pure: one [T] per distinct mesh in [patches], taken from [previous] where it is there and
     * from [upload] where not. Whatever is left in [previous] goes to [release].
     *
     * [SkyPatchMesh] has no `equals`, so its map keys compare by identity.
     */
    fun <T> reuseMeshes(
        patches: List<SkyPatchPrimitive>,
        previous: Map<SkyPatchMesh, T>,
        upload: (SkyPatchMesh) -> T,
        release: (T) -> Unit,
    ): Map<SkyPatchMesh, T> {
        val meshes = HashMap<SkyPatchMesh, T>()
        for (patch in patches) {
            meshes.getOrPut(patch.mesh) { previous[patch.mesh] ?: upload(patch.mesh) }
        }
        for ((mesh, uploaded) in previous) if (mesh !in meshes) release(uploaded)
        return meshes
    }

    private fun upload(
        gl: GlState,
        program: ShaderProgram,
        mesh: SkyPatchMesh,
    ): Mesh {
        val vao = Mesh.genVertexArray()
        val buffers = Mesh.genBuffers(2)
        gl.bindVertexArray(vao)
        val vertices = directFloatBuffer(mesh.vertices.size).put(mesh.vertices)
        Mesh.uploadFloats(buffers[0], vertices, mesh.vertices.size)
        val stride = SkyPatchMesh.FLOATS_PER_VERTEX
        Mesh.floatAttrib(program.attrib("aPos"), 3, stride, 0)
        Mesh.floatAttrib(program.attrib("aUv"), 2, stride, 3)
        val indices = directIntBuffer(mesh.indices.size).put(mesh.indices)
        Mesh.uploadIndices(buffers[1], indices, mesh.indices.size)
        gl.bindVertexArray(0)
        return Mesh(vao, buffers, mesh.indices.size)
    }

    /** Must be called on the GL thread. */
    fun draw(
        gl: GlState,
        program: ShaderProgram,
        gpu: SkyPatchGpuData,
        cache: TextureCache,
        viewProj: FloatArray,
        state: RenderState,
    ) {
        if (gpu.patches.isEmpty()) return
        gl.useProgram(program)
        gl.blend(GlState.BlendMode.ALPHA)
        GLES30.glUniformMatrix4fv(program.uniform("uViewProj"), 1, false, viewProj, 0)
        GLES30.glUniform1i(program.uniform("uNightMode"), if (state.nightMode) 1 else 0)
        GLES30.glUniform1i(program.uniform("uTexture"), 0)
        for (i in gpu.patches.indices) {
            val patch = gpu.patches[i]
            if (!SkyPatch.isDrawn(patch, state)) continue
            val opacity = SkyPatch.drawnOpacity(patch.opacity, state.nightMode).toFloat()
            val mesh = gpu.meshes[patch.mesh]
            val textureId = cache.textureId(patch.image)
            if (opacity <= 0f || mesh == null || textureId == 0) continue
            val tint = patch.tint
            GLES30.glUniform4f(program.uniform("uTint"), tint.r, tint.g, tint.b, tint.a)
            GLES30.glUniform1f(program.uniform("uOpacity"), opacity)
            gl.bindTexture(textureId)
            gl.bindVertexArray(mesh.vao)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.count, GLES30.GL_UNSIGNED_INT, 0)
        }
    }

    /** Frees the meshes and drops the texture claims. Must be called on the GL thread. */
    fun release(
        gl: GlState,
        cache: TextureCache,
        gpu: SkyPatchGpuData,
    ) {
        for (patch in gpu.patches) cache.release(patch.image)
        for (mesh in gpu.meshes.values) mesh.release(gl)
    }
}
