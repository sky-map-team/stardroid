/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.DeepSkyVisibility
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Sky-legibility.md §1.9: which objects the magnitude limit hides. */
object HiddenObjects {
    /**
     * Stars by magnitude, deep-sky objects by [DeepSkyVisibility.effectiveMagnitude]. Solar-system
     * bodies have no catalog layer: pass their live magnitude to [isMagnitudeHidden].
     */
    fun isHidden(
        layerKind: LayerKind?,
        magnitude: Double?,
        magnitudeLimit: Double?,
        sizeArcmin: Double? = null,
    ): Boolean =
        when (layerKind) {
            LayerKind.STARS -> isMagnitudeHidden(magnitude, magnitudeLimit)
            LayerKind.DEEP_SKY ->
                isMagnitudeHidden(
                    DeepSkyVisibility.effectiveMagnitude(magnitude, sizeArcmin),
                    magnitudeLimit,
                )
            else -> false
        }

    fun isMagnitudeHidden(
        magnitude: Double?,
        magnitudeLimit: Double?,
    ): Boolean = magnitude != null && magnitudeLimit != null && magnitude > magnitudeLimit
}

/** A star being searched for, which the map must draw even when the limit would hide it. */
data class PinnedStar(
    val direction: Vector3,
    val name: String,
    val magnitude: Double,
    val colorIndex: Double? = null,
    /** Lets a tap on the pin open the star's card. */
    val id: CelestialObjectId? = null,
)

/** The searched-for star, shared between the search bar that sets it and the map layer. */
class SearchPin {
    private val _star = MutableStateFlow<PinnedStar?>(null)
    val star: StateFlow<PinnedStar?> = _star.asStateFlow()

    fun pin(star: PinnedStar?) {
        _star.value = star
    }
}
