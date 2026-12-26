/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.data

import com.google.android.stardroid.catalog.CatalogObject
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.Figure
import com.google.android.stardroid.catalog.FuzzyMatch
import com.google.android.stardroid.catalog.FuzzyNameMatcher
import com.google.android.stardroid.catalog.GalleryItem
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.NameMatch
import com.google.android.stardroid.catalog.NameNormalizer
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.catalog.pickKind
import com.google.android.stardroid.math.RaDec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The Room-backed [CatalogRepository] (catalog-and-schema.md). SQL narrows to candidates
 * (FTS word-prefix match, then an in-word scan, locale-chain restriction); Kotlin resolves the
 * winners (best name per object along the fallback chain, search ranking) — see [CatalogDao].
 */
class RoomCatalogRepository(
    database: SkyMapDatabase,
    private val backgroundContext: CoroutineDispatcher = Dispatchers.Default,
) : CatalogRepository {
    private val dao = database.catalogDao()

    override fun layerObjects(
        kind: LayerKind,
        locale: LocaleSpec,
    ): Flow<List<CatalogObject>> =
        dao.layerObjectRows(kind.dbCode, locale.fallbackChain)
            .map { rows ->
                rows.groupBy { it.id }.map { (_, group) -> group.toCatalogObject(kind, locale) }
            }
            .distinctUntilChanged()

    override fun figures(
        kind: LayerKind,
        culture: String,
    ): Flow<List<Figure>> =
        dao.figureVertexRows(kind.dbCode, culture)
            .map { rows ->
                // Rows arrive ordered by (figure, stroke, seq); one Figure per figure id.
                rows.groupBy { it.figureId }.map { (_, vertices) ->
                    Figure(
                        owner = CelestialObjectId(vertices.first().ownerObjectId),
                        strokes =
                            vertices.groupBy { it.stroke }.map { (_, stroke) ->
                                stroke.map { RaDec(it.ra, it.dec) }
                            },
                    )
                }
            }
            .distinctUntilChanged()

    override fun meteorShowers(locale: LocaleSpec): Flow<List<MeteorShower>> =
        dao.meteorShowerRows(locale.fallbackChain)
            .map { rows ->
                rows.groupBy { it.id }.map { (_, group) ->
                    val row = group.first()
                    MeteorShower(
                        id = CelestialObjectId(row.id),
                        name = group.bestNameInChain(locale)?.name.orEmpty(),
                        radiant = RaDec(row.ra, row.dec),
                        activeFrom = MonthDay.parse(row.activeFrom),
                        peak = MonthDay.parse(row.peak),
                        activeTo = MonthDay.parse(row.activeTo),
                        peakZhr = row.peakZhr,
                        constellationIds =
                            group.filter { it.constellationId != null }
                                .distinctBy { it.constellationId }
                                .sortedBy { it.constellationSeq }
                                .map { CelestialObjectId(it.constellationId!!) },
                    )
                }
            }
            .distinctUntilChanged()

    override suspend fun searchByPrefix(
        prefix: String,
        locale: LocaleSpec,
        limit: Int,
    ): List<SearchHit> {
        val query = NameNormalizer.normalize(prefix)
        // The indexed text went through the same normalization, so these are exactly the words
        // the `simple` tokenizer stored. Only lowercase letters, marks and digits survive it, so
        // no FTS syntax — including the uppercase-only AND/OR/NOT keywords — can leak through.
        val terms = query.split(' ').filter { it.isNotEmpty() }
        if (terms.isEmpty() || limit <= 0) return emptyList()
        val ftsQuery = terms.joinToString(" ") { "$it*" }
        // Over-fetch relative to the display limit: the candidate set is name rows, several per
        // object across the locale chain, and the Kotlin ranking below still needs something to
        // rank (audit-2026-08 M3).
        val candidateLimit = limit * SEARCH_CANDIDATE_OVERFETCH
        val chain = locale.fallbackChain
        val wordStarts =
            rankByNameMatch(
                dao.searchNameRows(ftsQuery, chain, query, candidateLimit),
                query,
                locale,
            )
        // In-word matches only fill what the word-start ones leave, and always rank below them,
        // so the scan is skipped whenever it could not change the answer.
        val ranked =
            if (wordStarts.size >= limit) {
                wordStarts
            } else {
                val joinedQuery = NameMatch.joined(query)
                val found = wordStarts.mapTo(HashSet()) { it.row.objectId }
                val inner =
                    dao.searchJoinedNameRows(
                        joinedQuery,
                        anywhere = joinedQuery.length >= NameMatch.MIN_SUBSTRING_LENGTH,
                        locales = chain,
                        candidateLimit = candidateLimit,
                    ).filter { it.objectId !in found }
                // Re-sorted, not appended: under a tight candidate limit the scan can return a
                // name prefix that FTS cut.
                (wordStarts + rankByNameMatch(inner, query, locale)).sortedWith(rankedOrder())
            }
        return toSearchHits(ranked.take(limit).map { it.row }, locale)
    }

    /**
     * Each candidate object's best-matching name under [NameMatch], ranked. Rows that don't
     * match [query] at all are dropped.
     */
    private suspend fun rankByNameMatch(
        candidates: List<SearchNameRow>,
        query: String,
        locale: LocaleSpec,
    ): List<Scored<NameMatch>> {
        if (candidates.isEmpty()) return emptyList()
        // Whole-object locale fallback (D33): once an object is translated, only its winning
        // locale's names are searchable, so a request locale never matches — and so never
        // displays — the English rows that its own translation shadows. Universal designations
        // ("M31") stay matchable everywhere. The full row set decides the winner, not just the
        // matched rows: "Seven Sisters" must lose to a French translation that "sev" never hit.
        val winners =
            dao.namesFor(candidates.map { it.objectId }.distinct(), locale.fallbackChain)
                .groupBy { it.objectId }
                .mapValues { (_, names) -> names.winningLocale(locale) { it.locale } }
        return candidates
            .filter { it.isSearchable(winners) }
            .mapNotNull { row -> NameMatch.of(row.nameNormalized, query)?.let { Scored(row, it) } }
            .bestPerObject(locale)
    }

    override suspend fun didYouMean(
        query: String,
        locale: LocaleSpec,
        limit: Int,
    ): List<SearchHit> {
        val matcher = FuzzyNameMatcher(NameNormalizer.normalize(query))
        if (matcher.maxDistance < 0 || limit <= 0) return emptyList()
        val chain = locale.fallbackChain
        // Names only, no joins; full rows load for the closest objects alone.
        val keys = dao.nameKeysInChain(chain)
        val (winners, closestIds) =
            withContext(backgroundContext) {
                // Every chain name of each object is here, so this decides D33's winning locale
                // exactly as search's namesFor lookup does.
                val winners =
                    keys.groupBy { it.objectId }
                        .mapValues { (_, names) -> names.winningLocale(locale) { it.locale } }
                // The head of rankedOrder; the rest of it needs the full rows.
                val head =
                    compareBy<Pair<FuzzyMatch, Boolean>> { it.first }
                        .thenByDescending { it.second }
                val best = HashMap<String, Pair<FuzzyMatch, Boolean>>()
                for (key in keys) {
                    if (key.locale.isNotEmpty() && key.locale != winners[key.objectId]) continue
                    val candidate = (matcher.match(key.nameNormalized) ?: continue) to key.isPrimary
                    val previous = best[key.objectId]
                    if (previous == null || head.compare(candidate, previous) < 0) {
                        best[key.objectId] = candidate
                    }
                }
                // Keep everything tied with the limit-th object: the full order may reorder ties.
                val cutoff = best.values.sortedWith(head).getOrNull(limit - 1)
                winners to
                    best.filterValues { cutoff == null || head.compare(it, cutoff) <= 0 }.keys
            }
        if (closestIds.isEmpty()) return emptyList()
        val closest =
            closestIds.chunked(MAX_IDS_PER_QUERY)
                .flatMap { dao.nameRowsFor(it, chain) }
                .filter { it.isSearchable(winners) }
                .mapNotNull { row -> matcher.match(row.nameNormalized)?.let { Scored(row, it) } }
                .bestPerObject(locale)
                .take(limit)
        return toSearchHits(closest.map { it.row }, locale)
    }

    /** The whole-object rule of [rankByNameMatch]: winning locale or universal rows only. */
    private fun SearchNameRow.isSearchable(winners: Map<String, String?>): Boolean =
        locale.isEmpty() || locale == winners[objectId]

    /**
     * One row per object, its best-scoring name, ranked. The score leads both orders; then the
     * name that wins within an object is the primary, most specific locale one, and objects
     * rank as [rankedOrder] says.
     */
    private fun <S : Comparable<S>> List<Scored<S>>.bestPerObject(
        locale: LocaleSpec,
    ): List<Scored<S>> {
        val bestNameOrder =
            compareBy<Scored<S>> { it.score }
                .thenByDescending { it.row.isPrimary }
                .thenBy { locale.fallbackChain.indexOf(it.row.locale) }
                .thenBy { it.row.name }
        return groupBy { it.row.objectId }
            .map { (_, matches) -> matches.minWith(bestNameOrder) }
            .sortedWith(rankedOrder())
    }

    /**
     * Search's ranking: how well the name matched ([NameMatch] puts an exact name first, so "M1"
     * beats M10-M19 even when M1 has a primary common name), then primary-name status, then the
     * tiebreaks below.
     */
    private fun <S : Comparable<S>> rankedOrder(): Comparator<Scored<S>> =
        compareBy<Scored<S>> { it.score }
            .thenByDescending { it.row.isPrimary }
            // Unlayered objects (Sun, Moon, planets, non-Earth moons and black holes — none
            // rendered by any layer) outrank layered ones at equal match quality: they're
            // searched far more often than stars, yet rarely carry a fixed magnitude to sort
            // by (#1016).
            .thenByDescending { it.row.layerKind == null }
            // Brighter (smaller magnitude) first; unknown magnitude last.
            .thenBy { it.row.magnitude ?: Double.MAX_VALUE }
            .thenBy { it.row.name }

    private suspend fun toSearchHits(
        rows: List<SearchNameRow>,
        locale: LocaleSpec,
    ): List<SearchHit> {
        val ids = rows.map { it.objectId }
        val subtexts = resolveSearchSubtexts(ids, locale)
        // Each hit's display name, so a row matched by an alias can show it (search.md, frame 2).
        val allNames = dao.namesFor(ids, locale.fallbackChain).groupBy { it.objectId }
        val typeNames = rows.map { it.type }.distinct().associateWith { typeNameFor(it, locale) }
        return rows.map { row ->
            val displayName = allNames[row.objectId].bestName(locale)
            SearchHit(
                id = CelestialObjectId(row.objectId),
                name = row.name,
                subtext = subtexts[row.objectId],
                position = resolvePosition(row.ra, row.dec, row.parentRa, row.parentDec),
                searchFovDeg =
                    resolveSearchFov(
                        row.ra,
                        row.dec,
                        row.searchFov,
                        row.parentSearchFov,
                    ),
                primaryName =
                    displayName.takeIf {
                        it.isNotEmpty() && !it.equals(row.name, ignoreCase = true)
                    },
                type = TypeCode(row.type),
                typeName = typeNames[row.type],
                layerKind = LayerKind.entries.firstOrNull { it.dbCode == row.layerKind },
                magnitude = row.magnitude,
            )
        }
    }

    override suspend fun searchHits(
        ids: List<CelestialObjectId>,
        locale: LocaleSpec,
    ): List<SearchHit> {
        val chain = locale.fallbackChain
        val rows =
            ids.map { it.value }.distinct().chunked(MAX_IDS_PER_QUERY)
                .flatMap { dao.nameRowsFor(it, chain) }
                .groupBy { it.objectId }
        // Each object under its display name, picked as [objectInfo]'s title is.
        val display =
            ids.mapNotNull { id ->
                rows[id.value]
                    ?.sortedWith(
                        compareByDescending<SearchNameRow> { it.isPrimary }.thenBy { it.name },
                    )?.pickByChain(locale) { it.locale }
            }
        return toSearchHits(display, locale)
    }

    override suspend fun objectInfo(
        id: CelestialObjectId,
        locale: LocaleSpec,
    ): ObjectInfo? {
        val entity = dao.objectById(id.value) ?: return null
        val chain = locale.fallbackChain
        val linkRows = dao.linkRows(entity.id)
        val names =
            dao.namesFor(listOf(entity.id) + linkRows.map { it.id }, chain)
                .groupBy { it.objectId }
        val card = dao.infoCardsFor(listOf(entity.id), chain).pickByChain(locale) { it.locale }
        val typeName = typeNameFor(entity.type, locale)
        val parent = entity.parentObjectId?.let { dao.objectById(it) }
        val linkSubtexts = resolveSearchSubtexts(linkRows.map { it.id }, locale)
        val displayName = names[entity.id].bestName(locale)

        return ObjectInfo(
            id = id,
            name = displayName,
            otherNames = names[entity.id].otherNames(locale, displayName),
            type = TypeCode(entity.type),
            typeName = typeName,
            layerKind = LayerKind.entries.firstOrNull { it.dbCode == entity.layerKind },
            position = resolvePosition(entity.ra, entity.dec, parent?.ra, parent?.dec),
            parent = entity.parentObjectId?.let { CelestialObjectId(it) },
            magnitude = entity.magnitude,
            colorIndex = entity.colorIndex,
            description = card?.description,
            funFact = card?.funFact,
            distance = card?.distance,
            size = card?.size,
            mass = card?.mass,
            spectralClass = card?.spectralClass,
            imageRef = entity.imageRef,
            imageCredit = card?.imageCredit,
            searchSubtext = card?.searchSubtext,
            observingNote = card?.observingNote,
            equipment = entity.featuredEquipment?.toEquipment(),
            searchFovDeg =
                resolveSearchFov(entity.ra, entity.dec, entity.searchFov, parent?.searchFov),
            links =
                linkRows.map { link ->
                    SearchHit(
                        id = CelestialObjectId(link.id),
                        name = names[link.id].bestName(locale),
                        subtext = linkSubtexts[link.id],
                        position =
                            resolvePosition(
                                link.ra,
                                link.dec,
                                link.parentRa,
                                link.parentDec,
                            ),
                        searchFovDeg =
                            resolveSearchFov(
                                link.ra,
                                link.dec,
                                link.searchFov,
                                link.parentSearchFov,
                            ),
                    )
                },
            extent = entity.toExtent(),
        )
    }

    /** `null` for a kind this build doesn't know, or a row with a missing or unreadable field. */
    private fun CelestialObjectEntity.toExtent(): Extent? {
        if (extentKind != Extent.Band.KIND) return null
        return Extent.Band(
            pole = RaDec(extentPoleRa ?: return null, extentPoleDec ?: return null),
            halfWidthDeg = extentHalfWidth ?: return null,
            profile =
                extentProfile?.split(',')?.map { it.toDoubleOrNull() ?: return null },
        )
    }

    /** The type's name in the chain, else its nearest ancestor's ("galaxy.x" -> "Galaxy"). */
    private suspend fun typeNameFor(
        code: String,
        locale: LocaleSpec,
    ): String? {
        val seen = mutableSetOf<String>()
        var current: String? = code
        while (current != null && seen.add(current)) {
            val names = dao.typeNamesFor(current, locale.fallbackChain)
            names.pickByChain(locale) { it.locale }?.let { return it.name }
            current = dao.parentTypeCode(current)
        }
        return null
    }

    override suspend fun extents(): Map<CelestialObjectId, Extent> =
        dao
            .objectsWithExtent()
            .mapNotNull { row -> row.toExtent()?.let { CelestialObjectId(row.id) to it } }
            .toMap()

    override suspend fun infoCardObjectIds(): Set<CelestialObjectId> =
        dao.infoCardObjectIds().mapTo(mutableSetOf()) { CelestialObjectId(it) }

    override suspend fun galleryItems(locale: LocaleSpec): List<GalleryItem> {
        val rows = dao.galleryRows(locale.fallbackChain)
        return withContext(backgroundContext) {
            rows
                .groupBy { it.id }
                .map { (id, group) ->
                    val name = group.bestNameInChain(locale)?.name
                    GalleryItem(
                        id = CelestialObjectId(id),
                        name = name.orEmpty(),
                        imageRef = group.first().imageRef,
                        searchNames = group.mapNotNull { it.name }.distinct(),
                    )
                }
                // v1 getAllWithImages: sorted by display name.
                .sortedBy { it.name }
        }
    }

    override suspend fun featuredCandidates(locale: LocaleSpec): List<FeaturedCandidate> {
        val chain = locale.fallbackChain
        val rows = dao.featuredRows(chain).groupBy { it.id }
        if (rows.isEmpty()) return emptyList()
        val cards =
            dao.infoCardsFor(rows.keys.toList(), chain).groupBy { it.objectId }
                .mapValues { (_, candidates) -> candidates.pickByChain(locale) { it.locale } }
        return withContext(backgroundContext) {
            rows.mapNotNull { (id, group) ->
                val row = group.first()
                val kind = TypeCode(row.type).pickKind() ?: return@mapNotNull null
                val equipment = row.equipment.toEquipment() ?: return@mapNotNull null
                val name = group.bestNameInChain(locale)?.name ?: return@mapNotNull null
                val card = cards[id]
                FeaturedCandidate(
                    id = CelestialObjectId(id),
                    name = name,
                    position = RaDec(row.ra, row.dec),
                    kind = kind,
                    magnitude = row.magnitude,
                    equipment = equipment,
                    interest = row.interest,
                    needsDarkSky = row.needsDarkSky,
                    imageRef = row.imageRef,
                    imageCredit = card?.imageCredit,
                    observingNote = card?.observingNote,
                    description = card?.description,
                )
            }.sortedBy { it.id.value }
        }
    }

    private fun String.toEquipment(): Equipment? =
        when (this) {
            "naked_eye" -> Equipment.NAKED_EYE
            "binoculars" -> Equipment.BINOCULARS
            "telescope" -> Equipment.TELESCOPE
            else -> null
        }

    /** Subtext per object: the locale-chain-best info card's `search_subtext`. */
    private suspend fun resolveSearchSubtexts(
        objectIds: List<String>,
        locale: LocaleSpec,
    ): Map<String, String?> =
        dao.infoCardsFor(objectIds, locale.fallbackChain)
            .groupBy { it.objectId }
            .mapValues { (_, cards) -> cards.pickByChain(locale) { it.locale }?.searchSubtext }

    private fun List<LayerObjectRow>.toCatalogObject(
        kind: LayerKind,
        locale: LocaleSpec,
    ): CatalogObject {
        val row = first()
        val nameRow = bestNameInChain(locale)
        return CatalogObject(
            id = CelestialObjectId(row.id),
            layerKind = kind,
            type = TypeCode(row.type),
            position = RaDec(row.ra, row.dec),
            magnitude = row.magnitude,
            colorIndex = row.colorIndex,
            // Objects are expected to carry at least a universal designation; an empty name is
            // the graceful floor for data that doesn't (layers just skip the label).
            name = nameRow?.name.orEmpty(),
            nameIsPrimary = nameRow?.isPrimary == true,
            searchFovDeg = row.searchFov,
        )
    }

    /**
     * The object's other names — every searchable alias except [displayName], the card title.
     * Restricted to the winning locale plus universal designations by the same whole-object rule
     * [searchByPrefix] applies, so a translated object's card never advertises the English names
     * its translation shadows. Primary before secondary, then alphabetical, and de-duplicated so
     * a name shared with the universal locale appears once. This stays exactly the set a search
     * in this locale could match without matching the title.
     */
    private fun List<ObjectNameEntity>?.otherNames(
        locale: LocaleSpec,
        displayName: String,
    ): List<String> {
        val rows = orEmpty()
        val winner = rows.winningLocale(locale) { it.locale }
        return rows
            .filter { it.locale.isEmpty() || it.locale == winner }
            .sortedWith(
                compareBy<ObjectNameEntity> {
                    val index = locale.fallbackChain.indexOf(it.locale)
                    if (index < 0) Int.MAX_VALUE else index
                }
                    .thenByDescending { it.isPrimary }
                    .thenBy { it.name },
            )
            .map { it.name }
            .distinct()
            .filter { it != displayName }
    }

    /**
     * The chain locale whose rows shadow every other language's for this object: the most
     * specific chain locale carrying any row. The universal locale is excluded — its
     * designations join the winner rather than competing with it — so this is null for an
     * object named only universally, leaving just those designations visible.
     */
    private fun <T> List<T>.winningLocale(
        locale: LocaleSpec,
        localeOf: (T) -> String,
    ): String? =
        map(localeOf)
            .filter { it.isNotEmpty() && it in locale.fallbackChain }
            .minByOrNull { locale.fallbackChain.indexOf(it) }

    private fun List<ObjectNameEntity>?.bestName(locale: LocaleSpec): String =
        orEmpty()
            .sortedWith(compareByDescending<ObjectNameEntity> { it.isPrimary }.thenBy { it.name })
            .pickByChain(locale) { it.locale }
            ?.name
            .orEmpty()

    /**
     * The locale-fallback name-picking idiom shared by [meteorShowers], [galleryItems], and
     * [toCatalogObject]: only rows with a name, primary-first then alphabetical for a
     * deterministic tie inside [pickByChain], then the chain's best locale.
     */
    private fun <T : NameCandidate> List<T>.bestNameInChain(locale: LocaleSpec): T? =
        filter { it.name != null }
            .sortedWith(compareByDescending<T> { it.isPrimary == true }.thenBy { it.name })
            .pickByChain(locale) { it.nameLocale.orEmpty() }

    /**
     * The locale fallback rule: the first chain locale with any candidate wins, whole-row —
     * fields never mix across locales, so cards stay coherent.
     */
    private fun <T> List<T>.pickByChain(
        locale: LocaleSpec,
        localeOf: (T) -> String,
    ): T? =
        minByOrNull {
            val index = locale.fallbackChain.indexOf(localeOf(it))
            if (index < 0) Int.MAX_VALUE else index
        }

    private fun resolvePosition(
        ra: Double?,
        dec: Double?,
        parentRa: Double?,
        parentDec: Double?,
    ): RaDec? =
        when {
            ra != null && dec != null -> RaDec(ra, dec)
            parentRa != null && parentDec != null -> RaDec(parentRa, parentDec)
            else -> null
        }

    /** Own FOV wins; the parent's applies only when the hit resolves to the parent's position. */
    private fun resolveSearchFov(
        ra: Double?,
        dec: Double?,
        searchFov: Double?,
        parentSearchFov: Double?,
    ): Double? = if (ra != null && dec != null) searchFov else searchFov ?: parentSearchFov

    private companion object {
        /**
         * How many name rows the SQL candidate set holds per requested hit. Each object can
         * contribute one row per locale in the chain, and the Kotlin ranking reorders within the
         * set, so a generous multiple keeps the answer identical to the unbounded query for any
         * realistic query while capping the worst case ("a" over the whole catalog) at a few
         * hundred rows.
         *
         * This also bounds the `namesFor` lookup that resolves each candidate's winning locale:
         * that query binds one variable per distinct candidate object, so `limit * OVERFETCH`
         * must stay clear of SQLite's 999-variable ceiling. At the app's limit of 20 the ceiling
         * is 400 — raise either number together with a chunked lookup, not on its own.
         */
        const val SEARCH_CANDIDATE_OVERFETCH = 20

        /** Ids per `IN` list, clear of SQLite's 999-variable ceiling with the locale chain. */
        const val MAX_IDS_PER_QUERY = 900
    }
}

/** The `celestial_object.layer_kind` / `figure.layer_kind` column value for this kind. */
internal val LayerKind.dbCode: String
    get() =
        when (this) {
            LayerKind.STARS -> "stars"
            LayerKind.DEEP_SKY -> "deep_sky"
            LayerKind.CONSTELLATIONS -> "constellations"
            LayerKind.METEOR_SHOWERS -> "meteor_showers"
        }

/** A candidate name row and how well it matched. */
private data class Scored<S : Comparable<S>>(
    val row: SearchNameRow,
    val score: S,
)
