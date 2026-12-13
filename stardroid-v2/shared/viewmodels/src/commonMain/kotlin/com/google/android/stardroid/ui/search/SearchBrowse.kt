/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.SatelliteIds
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.catalog.TypeCode

/**
 * The search view's browse chips (search.md, decision 4), in the order they show. A chip is a
 * filter: with nothing typed it lists its category, with text typed it narrows the results.
 */
enum class BrowseCategory {
    /** The Sun, the Moon, the planets and Pluto: what the Solar system layer draws. */
    PLANETS,

    /**
     * The constellations; a typed query also finds the asterisms no layer draws (the Summer
     * Triangle). Those drawn as deep-sky objects (M73, the Coathanger) stay under Deep sky.
     */
    CONSTELLATIONS,

    /** The deep-sky layer: the Messier objects and the curated ones. */
    DEEP_SKY,

    /** Shown only while the satellites flag is on. */
    SATELLITES,
    METEOR_SHOWERS,
}

object SearchBrowse {
    private val ASTERISM = TypeCode("asterism")

    /** Whether [hit] belongs under [category], for narrowing typed results. */
    fun contains(
        category: BrowseCategory,
        hit: SearchHit,
    ): Boolean =
        when (category) {
            BrowseCategory.PLANETS -> SolarSystemIds.bodyFor(hit.id) != null
            BrowseCategory.CONSTELLATIONS ->
                hit.layerKind == LayerKind.CONSTELLATIONS ||
                    (hit.layerKind == null && hit.type?.isA(ASTERISM) == true)
            BrowseCategory.DEEP_SKY -> hit.layerKind == LayerKind.DEEP_SKY
            BrowseCategory.SATELLITES -> SatelliteIds.noradIdFor(hit.id) != null
            BrowseCategory.METEOR_SHOWERS -> hit.layerKind == LayerKind.METEOR_SHOWERS
        }

    /**
     * What is up now first, then a pass coming, then the rest, each group keeping the order
     * [rows] came in (by brightness, name or next peak, as the category sorts).
     */
    fun upFirst(rows: List<SearchRow>): List<SearchRow> =
        rows.sortedBy { (it.visibility?.dot ?: Visibility.Dot.NOT_UP).ordinal }
}
