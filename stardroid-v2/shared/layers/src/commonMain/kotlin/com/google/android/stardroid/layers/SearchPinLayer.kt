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
import com.google.android.stardroid.render.api.LabelPrimitive
import com.google.android.stardroid.render.api.LabelSize
import com.google.android.stardroid.render.api.LabelStyle
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.settings.HiddenObjects
import com.google.android.stardroid.settings.PinnedObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Draws the star or deep-sky object being searched for, so the search arrow never leads to empty
 * sky (sky-legibility.md §1.9: search always wins). The point is drawn whenever a pin and a
 * limit exist, because horizon dimming and zoom reveals can fade an object the limit itself
 * still shows. It is labeled "too faint" only when the limit hides the object, so it is clear
 * why it vanishes when the search ends; otherwise the object's own layer supplies the label.
 * Empty without a pin or a limit.
 *
 * Not user-toggleable: it is a part of search, not a layer of the sky.
 */
class SearchPinLayer(
    private val pinned: Flow<PinnedObject?>,
    private val magnitudeLimit: Flow<Double?>,
    private val starColors: Flow<Boolean>,
    private val strings: Flow<LayerStrings>,
) : SkyLayer {
    override val id: LayerId = LAYER_ID
    override val depth: Int = DEPTH

    override fun scenes(): Flow<LayerScene> =
        combine(
            pinned,
            magnitudeLimit,
            starColors,
            strings,
        ) { target, limit, colors, str -> sceneFor(target, limit, colors, str) }
            // Each new scene rebuilds the backend's buffers and label atlas.
            .distinctUntilChanged()

    internal fun sceneFor(
        pinned: PinnedObject?,
        limit: Double?,
        starColors: Boolean,
        strings: LayerStrings,
    ): LayerScene {
        if (pinned == null || limit == null) return LayerScene(depth = DEPTH)
        val hidden =
            HiddenObjects.isHidden(pinned.layerKind, pinned.magnitude, limit, pinned.sizeArcmin)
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
                // Fixed carries no magnitude, so no backend fades it, horizon term included. This
                // draws over the Stars layer, so a visible star is drawn as the Stars layer
                // draws it (same colour and size) and only a hidden one is held at the limit.
                val drawn = minOf(pinned.magnitude, limit)
                val brightness = StellarRamps.starBrightness(drawn)
                val tint = StellarRamps.starTint(pinned.colorIndex.takeIf { starColors }, drawn)
                PointAppearance.Fixed(
                    Rgba(tint.r * brightness, tint.g * brightness, tint.b * brightness),
                    StellarRamps.starSizeDp(drawn).toDouble(),
                )
            }
        return LayerScene(
            depth = DEPTH,
            points = listOf(PointPrimitive(pinned.direction, appearance)),
            labels = if (hidden) listOf(tooFaintLabel(pinned, deepSky, strings)) else emptyList(),
        )
    }

    private fun tooFaintLabel(
        pinned: PinnedObject,
        deepSky: Boolean,
        strings: LayerStrings,
    ) = LabelPrimitive(
        pos = pinned.direction,
        text = strings.tooFaintLabel(pinned.name),
        style =
            if (deepSky) {
                LabelStyle(LabelSize.MINOR, SkyColors.DEEP_SKY_LABEL, offsetDp = LABEL_OFFSET_DP)
            } else {
                LabelStyle(LabelSize.STANDARD, SkyColors.STAR_LABEL, offsetDp = LABEL_OFFSET_DP)
            },
        priority = PRIORITY,
        // Exempt from the label gates: search wins.
        magnitudeForThresholding = null,
    )

    companion object {
        /** Clears the search reticle drawn over the object. */
        internal const val LABEL_OFFSET_DP = 24.0

        val LAYER_ID = LayerId("search/pin")

        // Over the Stars layer (30), under the horizon furniture.
        private const val DEPTH = 35
        private const val PRIORITY = 100
    }
}
