/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.render.api

import com.google.android.stardroid.math.Vector3

/**
 * One frame's magnitude limit, resolved once from the state and camera so every drawer shares it
 * (sky-legibility §1.1) instead of re-deriving the limit and the zenith per layer.
 */
class FrameLimit(
    /** [RenderState.revealedLimit] at this frame's field of view; null for no limit. */
    val limit: Double?,
    /** [HorizonDimming.activeZenith]: unit length, or null when the horizon term is off. */
    val zenith: Vector3?,
) {
    /** The limit in [direction], lowered toward the horizon. */
    fun at(direction: Vector3): Double? = HorizonDimming.limit(limit, direction, zenith)

    /** [ObjectFade.alpha] for an object of [magnitude] at [direction]. */
    fun fade(
        magnitude: Double?,
        direction: Vector3,
    ): Float = ObjectFade.alpha(magnitude, direction, limit, zenith)

    companion object {
        val NONE = FrameLimit(null, null)

        fun of(
            state: RenderState,
            fovDeg: Double,
        ) = FrameLimit(state.revealedLimit(fovDeg), HorizonDimming.activeZenith(state))
    }
}
