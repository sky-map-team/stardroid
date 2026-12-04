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
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.ImageRef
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
 * Draws the star or deep-sky object being searched for when the magnitude limit would hide it,
 * so the search arrow never leads to empty sky (sky-legibility.md §1.9: search always wins). It
 * is ringed and labeled "too faint", so it is clear why it vanishes when the search ends. Empty
 * otherwise; the Stars layer draws the star itself whenever it is within the limit.
 *
 * Not user-toggleable: it is a part of search, not a layer of the sky.
 */
class SearchPinLayer(
    private val pinned: Flow<PinnedStar?>,
    private val magnitudeLimit: Flow<Double?>,
    private val strings: Flow<LayerStrings>,
) : SkyLayer {
    override val id: LayerId = LAYER_ID
    override val depth: Int = DEPTH

    override fun scenes(): Flow<LayerScene> =
        combine(
            pinned,
            magnitudeLimit,
            strings,
        ) { target, limit, str -> sceneFor(target, limit, str) }

    internal fun sceneFor(
        pinned: PinnedStar?,
        limit: Double?,
        strings: LayerStrings,
    ): LayerScene {
        if (pinned == null || limit == null ||
            !HiddenObjects.isHidden(pinned.layerKind, pinned.magnitude, limit, pinned.sizeArcmin)
        ) {
            return LayerScene(depth = DEPTH)
        }
        val deepSky = pinned.layerKind == LayerKind.DEEP_SKY
        val appearance =
            if (deepSky) {
                // No magnitude: drawn at full strength, whatever the limit.
                PointAppearance.Icon(
                    CatalogLayers.iconFor(pinned.type ?: TypeCode("")),
                    CatalogLayers.DSO_ICON_SIZE_DP,
                    tint = SkyColors.DEEP_SKY_ICON,
                )
            } else {
                // Drawn as the faintest star the limit still shows: full alpha, ordinary size.
                PointAppearance.Stellar(magnitude = limit, colorIndex = pinned.colorIndex)
            }
        return LayerScene(
            depth = DEPTH,
            points = listOf(PointPrimitive(pinned.direction, appearance), ringAt(pinned.direction)),
            labels =
                listOf(
                    LabelPrimitive(
                        pos = pinned.direction,
                        text = strings.tooFaintLabel(pinned.name),
                        style =
                            if (deepSky) {
                                LabelStyle(
                                    LabelSize.MINOR,
                                    SkyColors.DEEP_SKY_LABEL,
                                    offsetDp = LABEL_OFFSET_DP,
                                )
                            } else {
                                LabelStyle(
                                    LabelSize.STANDARD,
                                    SkyColors.STAR_LABEL,
                                    offsetDp = LABEL_OFFSET_DP,
                                )
                            },
                        priority = PRIORITY,
                        // Exempt from the label gates: search wins.
                        magnitudeForThresholding = null,
                    ),
                ),
        )
    }

    companion object {
        /** The ring drawn round a pinned object the limit hides (search_ring.webp, 80 dp). */
        internal val RING_IMAGE = ImageRef("icon/search_ring")
        internal const val RING_SIZE_DP = 80.0

        /** Ring diameter is 0.9 of the icon (72 dp): clears the reticle and a planet disc. Label sits below it. */
        internal const val LABEL_OFFSET_DP = RING_SIZE_DP * 0.45 + 4.0

        internal fun ringAt(direction: Vector3) =
            PointPrimitive(
                direction,
                PointAppearance.Icon(RING_IMAGE, RING_SIZE_DP, tint = SkyColors.SEARCH_RING),
            )

        val LAYER_ID = LayerId("search/pin")

        // Over the Stars layer (30), under the horizon furniture.
        private const val DEPTH = 35
        private const val PRIORITY = 100
    }
}
