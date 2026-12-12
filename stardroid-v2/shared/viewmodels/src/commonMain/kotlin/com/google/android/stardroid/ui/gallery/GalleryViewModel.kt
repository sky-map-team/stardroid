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
import com.google.android.stardroid.catalog.NameNormalizer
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
 * model only lists. Satellite tiles are labelled by [satelliteLabel] (by NORAD id, null to leave
 * a tile unnamed), as the catalog holds no names for them; [satelliteSearchNames] are what they
 * are found by. Both are read on every re-list, so they follow a language switch.
 */
class GalleryViewModel(
    private val catalog: suspend () -> CatalogRepository,
    private val locale: StateFlow<LocaleSpec>,
    private val satelliteLabel: suspend (noradId: Int) -> String?,
    private val satelliteSearchNames: suspend (noradId: Int) -> List<String>,
) : ViewModel() {
    private val _items = MutableStateFlow<List<GalleryItem>>(emptyList())
    val items: StateFlow<List<GalleryItem>> = _items.asStateFlow()

    // Re-listed on a language change: the view model outlives the activity recreation the
    // switch triggers, so a once-only load would keep showing the old language's names.
    init {
        viewModelScope.launch {
            locale.collectLatest { _items.value = withSatelliteNames(catalog().galleryItems(it)) }
        }
    }

    // Satellite rows are nameless in the catalog (see SatelliteIds).
    private suspend fun withSatelliteNames(items: List<GalleryItem>): List<GalleryItem> =
        items
            .map { item ->
                val noradId = SatelliteIds.noradIdFor(item.id) ?: return@map item
                item.copy(
                    name = item.name.ifEmpty { satelliteLabel(noradId).orEmpty() },
                    searchNames = item.searchNames + satelliteSearchNames(noradId),
                )
            }
            .sortedWith(compareBy(NaturalOrder) { it.name })
}

/** A search result. [otherName] is the name that matched, when the item's own name didn't. */
data class GalleryMatch(
    val item: GalleryItem,
    val otherName: String? = null,
)

/**
 * Filters the gallery by name, by the word-start rule of [CatalogRepository.searchByPrefix]
 * (not its in-word matches): accent-blind, each typed word starting some word of one name.
 */
class GallerySearchIndex(private val items: List<GalleryItem>) {
    private class Name(val text: String) {
        val words = words(text)

        fun matches(terms: List<String>) = terms.all { term -> words.any { it.startsWith(term) } }
    }

    private class Entry(val item: GalleryItem) {
        val title = Name(item.name)

        // Shortest first: it fits a tile best.
        val others =
            item.searchNames
                .filter { it != item.name }
                .sortedWith(compareBy<String> { it.length }.thenBy { it })
                .map(::Name)
    }

    // Normalized once per list rather than per keystroke, and not until the first search.
    private val entries by lazy { items.map(::Entry) }

    /**
     * The items matching [query]: those matching by their own name, then those matching by another,
     * each in their existing order. A blank query keeps all.
     */
    fun matching(query: String): List<GalleryMatch> {
        val terms = words(query)
        if (terms.isEmpty()) return items.map { GalleryMatch(it) }
        return entries
            .mapNotNull { entry ->
                if (entry.title.matches(terms)) {
                    GalleryMatch(entry.item)
                } else {
                    entry.others
                        .firstOrNull { it.matches(terms) }
                        ?.let { GalleryMatch(entry.item, it.text) }
                }
            }.sortedBy { it.otherName != null }
    }
}

private fun words(text: String): List<String> =
    NameNormalizer.normalize(text).split(' ').filter { it.isNotEmpty() }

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
