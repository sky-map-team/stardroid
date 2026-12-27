/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.TypeCode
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

/** A star or deep-sky object being searched for, which the map draws even if the limit hides it. */
data class PinnedObject(
    val direction: Vector3,
    val name: String,
    val magnitude: Double,
    val colorIndex: Double? = null,
    /** Lets a tap on the pin open its card. */
    val id: CelestialObjectId? = null,
    /** [LayerKind.DEEP_SKY] pins draw a type icon ([type]) instead of a star. */
    val layerKind: LayerKind = LayerKind.STARS,
    val type: TypeCode? = null,
    val sizeArcmin: Double? = null,
)

/** An extended object being searched for, which the map highlights in place of a pin. */
data class PinnedExtent(
    val id: CelestialObjectId,
    val name: String,
    val band: Extent.Band,
)

/**
 * The searched-for object, shared between the search bar that sets it and the map layers: a star
 * or deep-sky object as a [PinnedObject], an extended one as a [PinnedExtent], or a solar-system
 * [body], which its own layer draws. [pin] replaces all three.
 */
class SearchPin {
    private val _pinned = MutableStateFlow<PinnedObject?>(null)
    val pinned: StateFlow<PinnedObject?> = _pinned.asStateFlow()
    private val _body = MutableStateFlow<SolarSystemBody?>(null)
    val body: StateFlow<SolarSystemBody?> = _body.asStateFlow()
    private val _extent = MutableStateFlow<PinnedExtent?>(null)
    val extent: StateFlow<PinnedExtent?> = _extent.asStateFlow()

    fun pin(
        pinned: PinnedObject?,
        body: SolarSystemBody? = null,
        extent: PinnedExtent? = null,
    ) {
        _pinned.value = pinned
        _body.value = body
        _extent.value = extent
    }
}
