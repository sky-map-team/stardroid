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
 *
 * [satelliteLabel] gives a tile label by NORAD id, or null to leave the tile unnamed. It is read
 * on every re-list, so the labels follow a language switch.
 */
class GalleryViewModel(
    private val catalog: suspend () -> CatalogRepository,
    private val locale: StateFlow<LocaleSpec>,
    private val satelliteLabel: suspend (noradId: Int) -> String? = { null },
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
    // blank and the platform supplies a localized label.
    private suspend fun withSatelliteLabels(items: List<GalleryItem>): List<GalleryItem> =
        items
            .map { item ->
                if (item.name.isNotEmpty()) return@map item
                val label = SatelliteIds.noradIdFor(item.id)?.let { satelliteLabel(it) }
                if (label != null) item.copy(name = label) else item
            }
            .sortedBy { it.name }
}
