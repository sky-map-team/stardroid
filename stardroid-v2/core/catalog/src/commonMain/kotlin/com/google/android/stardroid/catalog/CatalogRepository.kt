/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.catalog

import com.google.android.stardroid.math.RaDec
import kotlinx.coroutines.flow.Flow

/**
 * One search result / "see also" chip: everything the search UI and arrow need.
 *
 * [position] is the *resolved* sky position under the schema's independent-capabilities rule:
 * the object's own position if it has one, else its parent's (a moon shown at its planet), else
 * `null` — a card-only hit whose experience is the info card alone (catalog-and-schema.md).
 */
data class SearchHit(
    val id: CelestialObjectId,
    /** Display name for the requested locale: for a search, the name the query matched. */
    val name: String,
    /** Disambiguation line under the name ("Orbits Jupiter", "Galaxy in Andromeda"). */
    val subtext: String?,
    val position: RaDec?,
    /** Target FOV in degrees when navigating to this hit. */
    val searchFovDeg: Double?,
    /** The object's display name when [name] is another of its names ("α Orionis"); else null. */
    val primaryName: String? = null,
    val type: TypeCode? = null,
    /** Localized name of [type] ("Spiral galaxy"): what the object is, on a result row. */
    val typeName: String? = null,
    /** The layer that draws it, `null` for none (as [ObjectInfo.layerKind]). */
    val layerKind: LayerKind? = null,
    val magnitude: Double? = null,
)

/**
 * The localized info-card content for one object. Display strings ([distance], [size], [mass])
 * are pre-localized text, as in v1's `object_info.json`. [links] are the "see also" chips in
 * display order — [SearchHit]s, because tapping a chip re-aims the search arrow exactly like a
 * search (catalog-and-schema.md).
 */
data class ObjectInfo(
    val id: CelestialObjectId,
    val name: String,
    /**
     * The object's other searchable names in the locale chain — every alias except the [name]
     * shown as the card title, in display order. Populates the card's "also known as" section so
     * a user who searched a designation (say "M31") isn't confused when the card is titled with a
     * different primary name (catalog-and-schema.md's primary/secondary name split).
     */
    val otherNames: List<String> = emptyList(),
    val type: TypeCode,
    /** Localized name of [type] ("Spiral galaxy"), `null` when the catalog has none. */
    val typeName: String? = null,
    /** The layer that renders this object, `null` if none does (card-only rows). */
    val layerKind: LayerKind? = null,
    /** Resolved like [SearchHit.position]; `null` for card-only objects. */
    val position: RaDec?,
    /** Hierarchical parent (Jupiter for Io) — the info card's breadcrumb; usually `null`. */
    val parent: CelestialObjectId?,
    val magnitude: Double?,
    /** B–V where known (stars). */
    val colorIndex: Double? = null,
    val description: String?,
    val funFact: String?,
    val distance: String?,
    val size: String?,
    val mass: String?,
    val spectralClass: String?,
    /**
     * Info-card photo key (the schema's `image_ref`), an opaque `String` here: mapping to the
     * renderer's `ImageRef` is app-side so `:core:catalog` stays independent of `:render:api`.
     */
    val imageRef: String?,
    val imageCredit: String?,
    val searchSubtext: String?,
    val observingNote: String? = null,
    /** The pick pool's equipment, for the note's icon; null outside the pool. */
    val equipment: Equipment? = null,
    /** Resolved like [SearchHit.searchFovDeg] — lets the card re-aim exactly like a search. */
    val searchFovDeg: Double? = null,
    val links: List<SearchHit> = emptyList(),
    /** Deep-sky angular size in arcminutes, where known; not loaded from the catalog yet (issue 1428). */
    val sizeArcmin: Double? = null,
    val extent: Extent? = null,
)

/** This object as a search hit, as if found by its display name. */
fun ObjectInfo.toSearchHit(): SearchHit =
    SearchHit(
        id = id,
        name = name,
        subtext = searchSubtext,
        position = position,
        searchFovDeg = searchFovDeg,
        type = type,
        typeName = typeName,
        layerKind = layerKind,
        magnitude = magnitude,
    )

/**
 * One gallery thumbnail: an object with a photo, under its best locale-chain name. Tapping a
 * tile opens the full [ObjectInfo] card by [id].
 */
data class GalleryItem(
    val id: CelestialObjectId,
    val name: String,
    /** Photo key, same namespace as [ObjectInfo.imageRef] — never `null` here by definition. */
    val imageRef: String,
    /**
     * Names the gallery's filter matches besides [name]: aliases and, unlike catalog search, the
     * English names a translation shadows.
     */
    val searchNames: List<String> = emptyList(),
)

/**
 * The pure interface over the catalog store (`:data` implements it with Room). All methods are
 * locale-aware via [LocaleSpec]'s fallback chain; downloaded packs surface through the same
 * queries the moment their rows land (catalog-and-schema.md, data-layer.md).
 */
interface CatalogRepository {
    /** Render-ready snapshot per layer; re-emits on locale or catalog change. */
    fun layerObjects(
        kind: LayerKind,
        locale: LocaleSpec,
    ): Flow<List<CatalogObject>>

    /** The figures a layer draws (constellation stick figures for the given culture). */
    fun figures(
        kind: LayerKind,
        culture: String = "iau",
    ): Flow<List<Figure>>

    /**
     * Every shower with a radiant position and an activity-window sidecar row, for the
     * meteor-shower layer; re-emits on locale or catalog change like [layerObjects].
     */
    fun meteorShowers(locale: LocaleSpec): Flow<List<MeteorShower>>

    /**
     * Name search, filtered by the locale chain and ranked by [NameMatch]: exact name, whole-name
     * prefix, word prefix ("gal" matches "Andromeda Galaxy"), then matches that ignore word
     * breaks ("ton618") or sit inside a word ("geuse" matches "Betelgeuse"); within a
     * tier by primary-name status and magnitude. [SearchHit.name] is the name that matched.
     */
    suspend fun searchByPrefix(
        prefix: String,
        locale: LocaleSpec,
        limit: Int,
    ): List<SearchHit>

    /**
     * [ids] as search hits under their display names, in the order given; ids the catalog
     * doesn't know, or that have no name in the locale chain, are left out. For lists of known
     * objects (the search view's browse chips), where a card per row would be far slower.
     */
    suspend fun searchHits(
        ids: List<CelestialObjectId>,
        locale: LocaleSpec,
    ): List<SearchHit> = ids.mapNotNull { objectInfo(it, locale)?.toSearchHit() }

    /**
     * The extent of every object that has one, for lists of hits, which don't carry it. Only a
     * few objects do.
     */
    suspend fun extents(): Map<CelestialObjectId, Extent> = emptyMap()

    /**
     * "Did you mean": up to [limit] objects with a name in the locale chain that is a close
     * misspelling of [query] ("betelguese" for Betelgeuse), by [FuzzyNameMatcher]; closest
     * first, then ranked like [searchByPrefix]. For when that search finds nothing; empty for
     * queries too short to guess at. [SearchHit.name] is the name that came close.
     */
    suspend fun didYouMean(
        query: String,
        locale: LocaleSpec,
        limit: Int,
    ): List<SearchHit>

    /**
     * The info card for [id], or `null` if the object is unknown. An object with no stored card
     * content still yields an [ObjectInfo] (name, type, resolved position, breadcrumb) with
     * `null` card fields — the search-to-card flow works for every catalog entry.
     */
    suspend fun objectInfo(
        id: CelestialObjectId,
        locale: LocaleSpec,
    ): ObjectInfo?

    /**
     * Every id with curated info-card content in any locale. Tap-to-identify favors these over
     * uncarded neighbors, and offers them even where they have no label.
     */
    suspend fun infoCardObjectIds(): Set<CelestialObjectId>

    /**
     * Every object with a photo, sorted by display name — the image-gallery grid (v1's
     * `ObjectInfoRegistry.getAllWithImages`).
     */
    suspend fun galleryItems(locale: LocaleSpec): List<GalleryItem>

    /**
     * Tonight's-pick pool (tonight-sheet-redesign.md §6.2): every object flagged `featured`,
     * with its name and card text resolved for [locale]. Objects with no usable position or
     * a type that fits no [PickKind] are left out.
     */
    suspend fun featuredCandidates(locale: LocaleSpec): List<FeaturedCandidate>
}
