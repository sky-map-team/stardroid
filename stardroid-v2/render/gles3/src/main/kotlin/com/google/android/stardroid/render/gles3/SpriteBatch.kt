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
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.SpriteInstances
import java.nio.FloatBuffer

/**
 * Draws the screen-space quads of a [SpriteInstances] (icons, label glyphs and their underlines)
 * with one instanced call per run, that is per texture. The quad's corners come from
 * `gl_VertexID`, so there is no per-quad vertex data.
 *
 * Instances are rebuilt every frame, so the buffer is `GL_DYNAMIC_DRAW` and grows to a high-water
 * mark rather than allocating in the draw loop (audit-2026-08 M2).
 *
 * GL-thread-only.
 */
class SpriteBatch(private val program: ShaderProgram) {
    private var data: FloatBuffer = directFloatBuffer(INITIAL_CAPACITY * FLOATS_PER_INSTANCE)
    private var capacity = INITIAL_CAPACITY
    private var vao = 0
    private var vbo = 0

    /**
     * Draws [instances] one run at a time, each with the texture [textureId] gives its run's
     * texture index and that texture's [texelSize], which the halo taps step by. A run whose
     * texture is 0 (an unavailable image, D24) is skipped.
     *
     * GL ES 3.0 has no base-instance draw, so each run's slice is copied into this batch's buffer
     * and uploaded on its own.
     */
    @Suppress("LongParameterList")
    fun drawRuns(
        gl: GlState,
        instances: SpriteInstances,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        nightMode: Boolean,
        haloColor: Rgba,
        haloTexels: Float,
        textureId: RunTexture,
        texelSize: (Int) -> FloatArray,
    ) {
        if (instances.size == 0) return
        begin(gl, viewportWidthPx, viewportHeightPx, nightMode, haloColor, haloTexels)
        for (run in 0 until instances.runCount) {
            val texture = instances.runTexture[run]
            val id = textureId.of(texture)
            if (id == 0) continue
            val count = instances.runSize[run]
            reserve(count)
            data.clear()
            data.put(
                instances.data,
                instances.runFirst[run] * FLOATS_PER_INSTANCE,
                count * FLOATS_PER_INSTANCE,
            )
            drawBuffered(gl, id, texelSize(texture), count)
        }
    }

    /** The GL texture for a run's texture index, or 0 to skip the run. A primitive return. */
    fun interface RunTexture {
        fun of(texture: Int): Int
    }

    /** Room for [count] instances; what the buffer held is not kept. */
    private fun reserve(count: Int) {
        if (count <= capacity) return
        capacity = maxOf(count, capacity * 2)
        data = directFloatBuffer(capacity * FLOATS_PER_INSTANCE)
    }

    @Suppress("LongParameterList")
    private fun begin(
        gl: GlState,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        nightMode: Boolean,
        haloColor: Rgba,
        haloTexels: Float,
    ) {
        ensureVao(gl)
        gl.useProgram(program)
        gl.blend(GlState.BlendMode.ALPHA)
        GLES30.glUniform2f(program.uniform("uViewportPx"), viewportWidthPx, viewportHeightPx)
        GLES30.glUniform1i(program.uniform("uNightMode"), if (nightMode) 1 else 0)
        GLES30.glUniform4f(
            program.uniform("uHaloColor"),
            haloColor.r,
            haloColor.g,
            haloColor.b,
            haloColor.a,
        )
        GLES30.glUniform1f(program.uniform("uHaloTexels"), haloTexels)
        GLES30.glUniform1i(program.uniform("uTexture"), 0)
    }

    /** Uploads the first [count] instances in [data] and draws them with [textureId] bound. */
    private fun drawBuffered(
        gl: GlState,
        textureId: Int,
        texelSize: FloatArray,
        count: Int,
    ) {
        GLES30.glUniform2f(program.uniform("uTexelSize"), texelSize[0], texelSize[1])
        gl.bindTexture(textureId)
        data.position(0)
        data.limit(count * FLOATS_PER_INSTANCE)
        gl.bindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            count * FLOATS_PER_INSTANCE * FLOAT_BYTES,
            data,
            GLES30.GL_DYNAMIC_DRAW,
        )
        data.limit(data.capacity())
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, count)
    }

    // Binds through gl rather than raw GL calls — see PointDrawer.upload's KDoc for why. This
    // runs once ever (guarded by `vao != 0`) but still mid-frame, so the same hazard applies.
    private fun ensureVao(gl: GlState) {
        if (vao != 0) return
        vao = Mesh.genVertexArray()
        vbo = Mesh.genBuffers(1)[0]
        gl.bindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        // Every attribute advances once per instance, not once per vertex: the four vertices of
        // the quad are gl_VertexID arithmetic and read no buffer at all.
        Mesh.floatAttrib(program.attrib("aCenterPx"), 2, FLOATS_PER_INSTANCE, 0, divisor = 1)
        Mesh.floatAttrib(program.attrib("aSizePx"), 2, FLOATS_PER_INSTANCE, 2, divisor = 1)
        Mesh.floatAttrib(program.attrib("aUv0"), 2, FLOATS_PER_INSTANCE, 4, divisor = 1)
        Mesh.floatAttrib(program.attrib("aUv1"), 2, FLOATS_PER_INSTANCE, 6, divisor = 1)
        Mesh.floatAttrib(program.attrib("aTint"), 4, FLOATS_PER_INSTANCE, 8, divisor = 1)
        Mesh.floatAttrib(program.attrib("aMode"), 1, FLOATS_PER_INSTANCE, 12, divisor = 1)
        gl.bindVertexArray(0)
    }

    /** Forgets the GL objects after EGL context loss; the CPU-side instance buffer is kept. */
    fun onContextLost() {
        vao = 0
        vbo = 0
    }

    companion object {
        /** Centre 2, size 2, uv0 2, uv1 2, tint 4, mode 1, as [SpriteInstances] lays them out. */
        const val FLOATS_PER_INSTANCE = SpriteInstances.FLOATS_PER_INSTANCE
        private const val INITIAL_CAPACITY = 128

        /** For runs drawn without a halo (icons), whose taps then never step. */
        val NO_TEXEL = floatArrayOf(0f, 0f)
    }
}
