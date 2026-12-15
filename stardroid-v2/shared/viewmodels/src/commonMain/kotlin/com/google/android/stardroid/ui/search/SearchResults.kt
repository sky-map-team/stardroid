/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.search.SearchEntry
import kotlinx.datetime.Instant

/**
 * What the search view lists for [query] (search.md, "Find"): name matches in [rows], or for
 * typed coordinates a [coordinates] row followed by the objects [nearThere]. With nothing typed
 * and a browse chip on, [rows] lists the [category]. Visibility is worked out for [at], the
 * map's time, so it follows time travel. [query] and [category] are what these answer, so the
 * view can tell "no matches" from "not searched yet".
 */
data class SearchResults(
    val query: String = "",
    val category: BrowseCategory? = null,
    val at: Instant? = null,
    val rows: List<SearchRow> = emptyList(),
    val coordinates: CoordinateRow? = null,
    val nearThere: List<SearchRow> = emptyList(),
    val satelliteOffers: List<SatelliteOffer> = emptyList(),
) {
    val isEmpty: Boolean get() = rows.isEmpty() && coordinates == null && satelliteOffers.isEmpty()
}

/**
 * A tracked station search can't list because no orbit data is downloaded (search.md, decision
 * 14). While [downloading], the layer and consent are on and the data is on its way; otherwise a
 * tap turns them on.
 */
data class SatelliteOffer(
    val noradId: Int,
    val name: String,
    val downloading: Boolean,
)

/** One result: the hit, whether it can be seen (null when unknown), and for Near there how far. */
data class SearchRow(
    val hit: SearchHit,
    val visibility: Visibility?,
    val separationDeg: Double? = null,
)

/** One of Recent's chips: the [entry] and its name in the current language. */
data class RecentSearch(
    val entry: SearchEntry,
    val label: String,
)

/** Typed coordinates as a result: [label] is what the chip will show. */
data class CoordinateRow(
    val raDec: RaDec,
    val label: String,
    val visibility: Visibility,
)

/**
 * Where in the search view a search was picked (search.md, decision 7), the `search` event's
 * `search_source`.
 */
enum class SearchSource(
    val analyticsValue: String,
) {
    TYPED(AnalyticsEvents.SEARCH_SOURCE_TYPED),
    RECENT(AnalyticsEvents.SEARCH_SOURCE_RECENT),
    BROWSE(AnalyticsEvents.SEARCH_SOURCE_BROWSE),
    UP_NOW(AnalyticsEvents.SEARCH_SOURCE_UP_NOW),
    SAVED(AnalyticsEvents.SEARCH_SOURCE_SAVED),
    DID_YOU_MEAN(AnalyticsEvents.SEARCH_SOURCE_DID_YOU_MEAN),
}
