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
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.FrameLimit
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.PointVertices
import com.google.android.stardroid.render.api.PointVertices.Companion.FLOATS_PER_VERTEX
import java.nio.FloatBuffer

/** One layer's points in a direct buffer, laid out as [PointVertices] describes. */
class PointBuffers(
    val data: FloatBuffer,
    val vertexCount: Int,
    /** Glow-only points, first in [data]; see [PointVertices]. */
    val glowCount: Int,
)

/**
 * Stars and other point sources: one buffer, **one draw call** per layer.
 *
 * The GLES1 backend has to sort points into runs of equal size and issue a draw call per run,
 * because `glPointSize` is per-draw-call state there. Here size is a per-vertex shader output,
 * so the runs are gone.
 *
 * The vertices come from [PointVertices], which Metal draws too; its KDoc says what is baked and
 * what is a uniform. Baking only scene-dependent style is why this buffer survives a
 * magnitude-limit change or a night-mode toggle that would rebuild every GLES1 point buffer.
 *
 * Also gone with the fixed-function pipeline: `GL_POINT_SMOOTH`, which GL ES is permitted to
 * ignore. A field report on 2026-09-18 had a real Samsung device drawing hard-edged squares
 * instead of stars for exactly that reason (the D31 TODO). The fragment shader computes coverage
 * itself, so the disc is the same shape on every device.
 */
object PointDrawer {
    /** Pure: [PointVertices.build] copied into a direct buffer. No GL. */
    fun build(allPoints: List<PointPrimitive>): PointBuffers {
        val vertices = PointVertices.build(allPoints)
        val data = directFloatBuffer(vertices.data.size)
        data.put(vertices.data).rewind()
        return PointBuffers(data, vertices.vertexCount, vertices.glowCount)
    }

    /**
     * Uploads [buffers] into a VAO. Must be called on the GL thread.
     *
     * Binds through [gl], not raw `GLES30` calls. This runs mid-frame (from `cachedMesh`, between
     * other layers' draws) and leaves VAO 0 bound. [gl] skips a bind it believes is redundant, so
     * a raw bind here would leave it believing a previous layer's VAO is still bound, and that
     * layer's next draw would skip its bind and draw against the wrong state.
     */
    fun upload(
        gl: GlState,
        buffers: PointBuffers,
        program: ShaderProgram,
    ): Mesh {
        val vao = Mesh.genVertexArray()
        val vbo = Mesh.genBuffers(1)
        gl.bindVertexArray(vao)
        Mesh.uploadFloats(vbo[0], buffers.data, buffers.vertexCount * FLOATS_PER_VERTEX)
        Mesh.floatAttrib(program.attrib("aPos"), 3, FLOATS_PER_VERTEX, 0)
        Mesh.floatAttrib(program.attrib("aColor"), 4, FLOATS_PER_VERTEX, 3)
        Mesh.floatAttrib(program.attrib("aSizeDp"), 1, FLOATS_PER_VERTEX, 7)
        Mesh.floatAttrib(program.attrib("aMagnitude"), 1, FLOATS_PER_VERTEX, 8)
        gl.bindVertexArray(0)
        return Mesh(vao, vbo, buffers.vertexCount)
    }

    /** Draws vertices [first] until [first] + [count]. Must be called on the GL thread. */
    fun draw(
        gl: GlState,
        program: ShaderProgram,
        mesh: Mesh,
        viewProj: FloatArray,
        density: Float,
        limit: FrameLimit,
        nightMode: Boolean,
        haloStrength: Float,
        glowStrength: Float,
        first: Int = 0,
        count: Int = mesh.count,
    ) {
        if (count <= 0) return
        gl.useProgram(program)
        gl.blend(GlState.BlendMode.ALPHA)
        GLES30.glUniformMatrix4fv(program.uniform("uViewProj"), 1, false, viewProj, 0)
        GLES30.glUniform1f(program.uniform("uDensity"), density)
        GLES30.glUniform1f(
            program.uniform("uMagnitudeLimit"),
            limit.limit?.toFloat() ?: PointVertices.NO_MAGNITUDE_LIMIT,
        )
        GLES30.glUniform1i(program.uniform("uNightMode"), if (nightMode) 1 else 0)
        GLES30.glUniform1f(program.uniform("uHaloStrength"), haloStrength)
        GLES30.glUniform1f(program.uniform("uGlowStrength"), glowStrength)
        val zenith = limit.zenith ?: Vector3.ZERO
        GLES30.glUniform3f(
            program.uniform("uZenith"),
            zenith.x.toFloat(),
            zenith.y.toFloat(),
            zenith.z.toFloat(),
        )
        val dimming = if (limit.zenith != null) 1f else 0f
        GLES30.glUniform1f(program.uniform("uHorizonDimming"), dimming)
        gl.bindVertexArray(mesh.vao)
        GLES30.glDrawArrays(GLES30.GL_POINTS, first, count)
    }
}
