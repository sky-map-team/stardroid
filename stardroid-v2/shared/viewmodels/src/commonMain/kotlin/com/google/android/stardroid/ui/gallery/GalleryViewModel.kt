/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.astronomy.SpaceStations
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.GalleryItem
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.SatelliteIds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The image-gallery grid content: every catalog object with a photo, name-sorted for the
 * requested locale (v1's `ImageGalleryActivity` over `ObjectInfoRegistry.getAllWithImages`).
 * Tapping a tile opens the object's info card, owned by `ObjectInfoViewModel` — this view
 * model only lists. Satellite tiles are labelled here, as the catalog holds no names for them.
 */
class GalleryViewModel(
    private val catalog: suspend () -> CatalogRepository,
    private val locale: StateFlow<LocaleSpec>,
) : ViewModel() {
    private val _items = MutableStateFlow<List<GalleryItem>>(emptyList())
    val items: StateFlow<List<GalleryItem>> = _items.asStateFlow()

    // Re-listed on a language change: the view model outlives the activity recreation the
    // switch triggers, so a once-only load would keep showing the old language's names.
    init {
        viewModelScope.launch {
            locale.collectLatest { _items.value = withSatelliteLabels(catalog().galleryItems(it)) }
        }
    }

    // Satellite catalog rows have no names (see SatelliteIds), so the repository leaves them
    // blank. Stopgap: English acronyms, untranslated;
    // see issue 1352.
    private fun withSatelliteLabels(items: List<GalleryItem>): List<GalleryItem> =
        items
            .map { item ->
                val label = SATELLITE_LABELS[SatelliteIds.noradIdFor(item.id)]
                if (item.name.isEmpty() && label != null) item.copy(name = label) else item
            }
            .sortedWith(compareBy(NaturalOrder) { it.name })

    private companion object {
        val SATELLITE_LABELS =
            mapOf(
                SpaceStations.ISS_NORAD_ID to "ISS",
                SpaceStations.TIANGONG_NORAD_ID to "CSS",
            )
    }
}

// Compares runs of digits by value, so M2 sorts before M10 and M101 (issue 792).
internal object NaturalOrder : Comparator<String> {
    override fun compare(
        a: String,
        b: String,
    ): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i].isAsciiDigit() && b[j].isAsciiDigit()) {
                val aEnd = digitRunEnd(a, i)
                val bEnd = digitRunEnd(b, j)
                val aRun = a.substring(i, aEnd).trimStart('0')
                val bRun = b.substring(j, bEnd).trimStart('0')
                val byValue = compareValuesBy(aRun, bRun, { it.length }, { it })
                if (byValue != 0) return byValue
                i = aEnd
                j = bEnd
            } else {
                val byChar = a[i].compareTo(b[j])
                if (byChar != 0) return byChar
                i++
                j++
            }
        }
        val aLeft = a.length - i
        val bLeft = b.length - j
        if (aLeft != bLeft) return aLeft.compareTo(bLeft)
        // Equal by value: only leading zeros differ, so fall back to plain order.
        return a.compareTo(b)
    }

    private fun digitRunEnd(
        s: String,
        start: Int,
    ): Int {
        var end = start
        while (end < s.length && s[end].isAsciiDigit()) end++
        return end
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'
}
