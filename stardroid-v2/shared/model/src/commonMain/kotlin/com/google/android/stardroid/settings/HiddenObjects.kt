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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Sky-legibility.md §1.9: which objects the magnitude limit hides. */
object HiddenObjects {
    /**
     * Only stars are hidden by the limit. Planets, the Moon and the Sun are drawn as images the
     * limit never touches, and deep-sky objects follow surface brightness (a later task).
     */
    fun isHidden(
        layerKind: LayerKind?,
        magnitude: Double?,
        magnitudeLimit: Double?,
    ): Boolean =
        layerKind == LayerKind.STARS &&
            magnitude != null &&
            magnitudeLimit != null &&
            magnitude > magnitudeLimit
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
