/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

/**
 * A triangle mesh on the celestial sphere. [vertices] is interleaved `x, y, z, u, v`, with
 * `x, y, z` a unit direction in the scene's [SceneFrame] and `(0, 0)` in `u, v` the first texel
 * of the image's first row. [indices] takes three per triangle, in either winding: backends do
 * not cull.
 *
 * The UVs are plain texture coordinates. How the image is oriented on the sphere is the
 * producer's choice; the primitive implies none.
 *
 * Deliberately not a data class: backends cache GPU buffers by the mesh's identity, so build it
 * once, reuse the instance, and do not write to the arrays afterwards: the indices are only
 * checked on construction.
 */
class SkyPatchMesh(val vertices: FloatArray, val indices: IntArray) {
    val vertexCount: Int get() = vertices.size / FLOATS_PER_VERTEX

    init {
        require(vertices.size % FLOATS_PER_VERTEX == 0) {
            "${vertices.size} vertex floats is not a multiple of $FLOATS_PER_VERTEX"
        }
        require(indices.size % 3 == 0) { "${indices.size} indices do not make whole triangles" }
        for (index in indices) {
            require(index in 0 until vertexCount) {
                "index $index is outside the $vertexCount vertices"
            }
        }
    }

    companion object {
        const val FLOATS_PER_VERTEX = 5
    }
}

/**
 * A single-channel image draped over a [SkyPatchMesh], for things too large for the flat quad of
 * [ImagePrimitive] (sky-legibility.md §6.4). GLES3 and Metal draw it; GLES1 ignores it.
 *
 * The contract every drawing backend follows:
 * - [image] is coverage in its **red channel**; other channels are ignored. Ship it opaque, as
 *   a decoder may premultiply red by alpha. Each pixel has [tint]'s colour (night-mode
 *   transformed like any other) and alpha
 *   `red * tint.a * opacity`, blended over what is already there;
 * - within a layer the order is lines → patches → glow-only points → images → points → labels,
 *   patches in list order;
 * - [SkyPatch.isDrawn] says whether it draws at all, and [SkyPatch.drawnOpacity] what [opacity]
 *   becomes in night mode;
 * - an unresolvable [image] skips the patch (D24).
 *
 * [opacity] is in `[0, 1]`, and clamped to it when drawn. It and [tint] may change on every
 * submission without the mesh being uploaded again.
 */
data class SkyPatchPrimitive(
    val mesh: SkyPatchMesh,
    val image: ImageRef,
    val tint: Rgba,
    val opacity: Double,
    val drawOverCamera: Boolean,
)

/** The draw-time rules of [SkyPatchPrimitive], shared so the backends cannot differ. */
object SkyPatch {
    /** Scales opacity in night mode: large bright areas cost dark adaptation. */
    const val NIGHT_OPACITY_FACTOR = 0.5

    /** Clamps before scaling, so out-of-range input cannot exceed the night-mode limit. */
    fun drawnOpacity(
        opacity: Double,
        nightMode: Boolean,
    ): Double {
        val clamped = opacity.coerceIn(0.0, 1.0)
        return if (nightMode) clamped * NIGHT_OPACITY_FACTOR else clamped
    }

    /** False only for a patch that opts out, when the sky is drawn over the camera feed. */
    fun isDrawn(
        patch: SkyPatchPrimitive,
        state: RenderState,
    ): Boolean = patch.drawOverCamera || !state.transparentBackground
}
