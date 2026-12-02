/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.render.api.LabelPrimitive
import com.google.android.stardroid.render.api.LabelSize
import com.google.android.stardroid.render.api.LabelStyle
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.settings.HiddenObjects
import com.google.android.stardroid.settings.PinnedStar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Draws the star being searched for when the magnitude limit would hide it, with its label, so
 * the search arrow never leads to empty sky (sky-legibility.md §1.9: search always wins). Empty
 * otherwise; the Stars layer draws the star itself whenever it is within the limit.
 *
 * Not user-toggleable: it is a part of search, not a layer of the sky.
 */
class SearchPinLayer(
    private val star: Flow<PinnedStar?>,
    private val magnitudeLimit: Flow<Double?>,
) : SkyLayer {
    override val id: LayerId = LAYER_ID
    override val depth: Int = DEPTH

    override fun scenes(): Flow<LayerScene> =
        combine(star, magnitudeLimit) { pinned, limit -> sceneFor(pinned, limit) }

    internal fun sceneFor(
        pinned: PinnedStar?,
        limit: Double?,
    ): LayerScene {
        if (pinned == null || limit == null) return LayerScene(depth = DEPTH)
        if (!HiddenObjects.isHidden(LayerKind.STARS, pinned.magnitude, limit)) {
            return LayerScene(depth = DEPTH)
        }
        return LayerScene(
            depth = DEPTH,
            // Drawn as the faintest star the limit still shows: full alpha, ordinary size.
            points =
                listOf(
                    PointPrimitive(
                        pinned.direction,
                        PointAppearance.Stellar(
                            magnitude = limit,
                            colorIndex = pinned.colorIndex,
                        ),
                    ),
                ),
            labels =
                listOf(
                    LabelPrimitive(
                        pos = pinned.direction,
                        text = pinned.name,
                        style = LabelStyle(LabelSize.STANDARD, SkyColors.STAR_LABEL),
                        priority = PRIORITY,
                        // Exempt from the zoom-dependent label depth gate: search wins.
                        magnitudeForThresholding = null,
                    ),
                ),
        )
    }

    companion object {
        val LAYER_ID = LayerId("search/pin")

        // Over the Stars layer (30), under the horizon furniture.
        private const val DEPTH = 35
        private const val PRIORITY = 100
    }
}
