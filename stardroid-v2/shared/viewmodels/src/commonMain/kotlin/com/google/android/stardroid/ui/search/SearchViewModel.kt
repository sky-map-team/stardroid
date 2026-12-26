/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.analytics.trackLayerToggled
import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SkyModel
import com.google.android.stardroid.astronomy.SkyTime
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.anchor
import com.google.android.stardroid.astronomy.horizonAltitudeDeg
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.CoordinateParser
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.SatelliteIds
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.catalog.toSearchHit
import com.google.android.stardroid.data.satellites.ElementFreshness
import com.google.android.stardroid.events.tonightSky
import com.google.android.stardroid.layers.CatalogLayers
import com.google.android.stardroid.layers.LayerRegistry
import com.google.android.stardroid.layers.MeteorShowerLayer
import com.google.android.stardroid.layers.SatelliteLayer
import com.google.android.stardroid.layers.SolarSystemLayer
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.math.angularSeparationDeg
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.satellites.SatelliteUiStatus
import com.google.android.stardroid.satellites.TrackedSatellite
import com.google.android.stardroid.search.SearchEntry
import com.google.android.stardroid.search.SearchEntryStore
import com.google.android.stardroid.settings.HiddenObjects
import com.google.android.stardroid.settings.PinnedExtent
import com.google.android.stardroid.settings.PinnedObject
import com.google.android.stardroid.settings.SearchPin
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.surfaces.targetObjectId
import com.google.android.stardroid.surfaces.tonightFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The active search target: a **static celestial snapshot**, exactly as v1's `SearchHelper`
 * copied the target on activation, except a satellite ([trackedId]) or a solar-system [body]
 * whose [direction] is refreshed while the search lasts, so the ring stays on it as time
 * travels; a card-only moon follows its parent planet, and a band [extent] (the Milky Way) aims
 * at its brightest well-up stretch, which moves with the sky. [fovDeg] is the catalog's
 * `search_level`, `null` for coordinates and objects without one. [objectId] is the catalog
 * entry the target came from, so the search bar can open its card; `null` for coordinates and
 * ids the catalog doesn't know. [session] tells one search from the next, even for the same
 * object, and survives [direction] updates, so the guide ring can key on it; 0 until a search
 * engages the target. [highlighted] is set when the map marks the [extent] itself, so the guide
 * draws no ring.
 */
data class SearchTarget(
    val name: String,
    val direction: Vector3,
    val fovDeg: Double?,
    val trackedId: CelestialObjectId? = null,
    val objectId: CelestialObjectId? = null,
    val session: Int = 0,
    val body: SolarSystemBody? = null,
    val extent: Extent? = null,
    /** Set by the view model, as the UI can't see the experiment flag [extent] is gated by. */
    val highlighted: Boolean = false,
)

/**
 * Query → ranked hits, target selection/resolution, and search-mode state
 * (layers-and-app.md). Ports v1's `doSearchWithIntent`: coordinates parse first
 * ([CoordinateParser]), then the catalog's ranked prefix search — which replaces v1's
 * per-layer `PrefixStore` tries and visibility gating; the FTS query spans the whole catalog.
 *
 * Solar-system hits are position-less in the DB (the `planet/` rows and their moons are
 * card-only), so resolution falls through to the [ephemeris] at the shared clock's [now] —
 * matching v1, where `SearchResult.coords()` read the renderable's live location at search
 * time. Resolution is topocentric for the observer's location (D54), so the search arrow
 * aims at the Moon where the layer draws it, not up to ~1° away.
 */
class SearchViewModel(
    private val catalog: suspend () -> CatalogRepository,
    private val locale: StateFlow<LocaleSpec>,
    private val ephemeris: Ephemeris,
    private val now: () -> Instant,
    private val skyTimes: Flow<SkyTime>,
    private val skyNow: () -> SkyTime,
    private val settings: Settings,
    // The platform log for a failed query (Android's Log.e). Shared code has no logger of its own.
    private val logError: (message: String, cause: Throwable) -> Unit,
    private val analytics: Analytics = NoOpAnalytics,
    private val isManualMode: () -> Boolean = { false },
    /** A target on the sky moves when this changes. */
    private val locations: StateFlow<LatLong>,
    /**
     * The satellites that can be searched, with their current sky positions. Satellites are not
     * in the bundled catalog (see [SatelliteIds]), so the catalog's FTS query can never find
     * them; they are matched here instead. Empty when the feature is off or nothing is cached.
     */
    private val satellites: suspend () -> List<TrackedSatellite> = { emptyList() },
    /**
     * Localized names to search a satellite by, beyond its element-set name (`ISS (ZARYA)`).
     * A function rather than a map because the view model outlives a language switch: it is
     * read on every search, so the names follow the current locale. Suspend because resource
     * lookups are.
     */
    private val satelliteAliases: suspend (noradId: Int) -> List<String> = { emptyList() },
    /** Holds the searched star so the map draws it even when the magnitude limit hides it. */
    private val searchPin: SearchPin,
    /** A satellite's next good visible passes, soonest first, for its row's visibility line. */
    private val satellitePasses: suspend (noradId: Int) -> List<SatellitePass> = { emptyList() },
    /** Whether the Milky Way flag is on, which brings its highlight in place of the ring. */
    private val milkyWayEnabled: () -> Boolean = { false },
    /**
     * The faintest magnitude the map draws toward each direction at a time and place, null for
     * no limit: `SkySettings.limitsToward`, so a row's "too faint" agrees with the map.
     */
    private val limitsToward: suspend (Instant, LatLong) -> (Vector3) -> Double? =
        { _, _ -> { null } },
    /** Recent searches, newest first (search.md, decision 6). */
    private val recentSearches: SearchEntryStore,
    /** The objects saved with an info card's bookmark, newest first. */
    private val savedObjects: SearchEntryStore,
    /**
     * Tonight's good satellite passes from the real now, or none when the satellites are off: Up
     * now's share of the Tonight highlights (decision 1), as the Tonight sheet gets them.
     */
    private val tonightPasses: suspend (LatLong) -> List<SatellitePass> = { emptyList() },
    /** Whether the satellites flag is on, which brings the Satellites chip (decision 4). */
    private val satellitesEnabled: () -> Boolean = { false },
    /**
     * How good the downloaded orbit data is, as the Layers sheet has it; null when unknown. With
     * none downloaded, search offers to turn Satellites on (search.md, decision 14).
     */
    private val satelliteStatus: Flow<SatelliteUiStatus?> = flowOf(null),
    /** A tracked station's names, its title first. Known without orbit data. */
    private val stationNames: suspend (noradId: Int) -> List<String> = { emptyList() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    // Where browsing and Up now work out each row's visibility: off the main thread.
    private val computeContext: CoroutineContext = Dispatchers.Default,
    // Times a search from pick to landing; not the sky clock, which time travel moves.
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** The browse chip that is on, if any (decision 4). */
    private val _category = MutableStateFlow<BrowseCategory?>(null)
    val category: StateFlow<BrowseCategory?> = _category.asStateFlow()

    /** Whether the view shows Saved's All list in place of the empty state. */
    private val _allSavedShown = MutableStateFlow(false)
    val allSavedShown: StateFlow<Boolean> = _allSavedShown.asStateFlow()

    /** True after a submit/selection that resolved nothing (v1's no-results dialog). */
    private val _noResults = MutableStateFlow(false)
    val noResults: StateFlow<Boolean> = _noResults.asStateFlow()

    /** True after Earth is picked: there is nothing to point at, the observer stands on it. */
    private val _standingOnEarth = MutableStateFlow(false)
    val standingOnEarth: StateFlow<Boolean> = _standingOnEarth.asStateFlow()

    /** Non-null while search mode is engaged (the overlay and control bar show). */
    private val _target = MutableStateFlow<SearchTarget?>(null)
    val target: StateFlow<SearchTarget?> = _target.asStateFlow()
    private var trackingJob: Job? = null
    private var activatedAt: TimeMark? = null
    private var reachedLogged = false
    private var sessions = 0

    // A browse chip's catalog lookups, kept while the view is open: a language pack can land
    // while the app runs, so the next opening reads the catalog again.
    private val layerHitsLock = Mutex()
    private val layerHitsCache = mutableMapOf<Pair<LayerKind, LocaleSpec>, List<SearchHit>>()

    /** Null unless the flag is on and no orbit data is downloaded (decision 14). */
    private val satelliteOfferState: Flow<OfferState?> =
        combine(
            satelliteStatus,
            LayerRegistry.layerEnabled(settings, SatelliteLayer.LAYER_ID),
            settings.satelliteDataEnabled,
        ) { status, layerOn, consented ->
            if (satellitesEnabled() && status?.freshness == ElementFreshness.ABSENT) {
                OfferState(downloading = layerOn && consented)
            } else {
                null
            }
        }.distinctUntilChanged()

    /** Whether to give haptic feedback, for the ring landing (the app-wide switch). */
    val hapticFeedback: StateFlow<Boolean> =
        settings.hapticFeedback.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /**
     * Ranked as-you-type results with their visibility, one query per typing pause rather than
     * one per keystroke.
     *
     * `mapLatest` alone was not enough: it cancels the stale *coroutine*, but a Room suspend
     * query is not cancellable mid-flight and runs to completion on the query executor anyway,
     * so typing "andromeda" fired nine full searches (audit-2026-08 M3). The debounce is what
     * actually stops them being issued; `mapLatest` still discards a result that a newer query
     * has overtaken.
     */
    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val results: StateFlow<SearchResults> =
        combine(
            _query.debounce { if (it.isBlank()) Duration.ZERO else SEARCH_DEBOUNCE },
            // A language switch leaves this view model alive, so a list already on screen would
            // otherwise keep the old language's names until the next keystroke.
            locale,
            _category,
            // The data landing turns an offer row into a result in place.
            satelliteOfferState,
        ) { q, spec, category, offer -> ResultsRequest(q.trim(), spec, category, offer) }
            .mapLatest { resultsFor(it.query, it.spec, it.category, it.offer) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SearchResults())

    /**
     * Recent's chips, newest first, named in the current language where the catalog knows the
     * object, else by the name stored with it (a satellite).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val recent: StateFlow<List<RecentSearch>> =
        combine(recentSearches.entries, locale) { entries, spec -> entries to spec }
            .mapLatest { (entries, spec) -> entries.map { RecentSearch(it, labelOf(it, spec)) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    /**
     * Up now: the Tonight highlights (D151, decision 1) at the map's time, one row per object,
     * at most [UP_NOW_LIMIT]. Worked out again each time the view opens, and not replayed from
     * the last opening meanwhile: its lines would be for another time.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val upNow: StateFlow<List<SearchRow>> =
        locale
            .mapLatest { upNowRows(it) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(replayExpirationMillis = 0),
                emptyList(),
            )

    /**
     * Every saved object as a result row, newest first, with its visibility at the map's time;
     * the empty state shows the first [SAVED_PREVIEW_LIMIT]. Null until the store is read, or if
     * reading it failed, so the view doesn't flash the none-saved hint.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val saved: StateFlow<List<SearchRow>?> =
        combine(savedObjects.entries, locale) { entries, spec -> entries to spec }
            .mapLatest { (entries, spec) -> savedRows(entries, spec) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** The browse chips to show: Satellites only while the flag is on. */
    fun browseCategories(): List<BrowseCategory> =
        BrowseCategory.entries.filter { it != BrowseCategory.SATELLITES || satellitesEnabled() }

    private suspend fun resultsFor(
        query: String,
        spec: LocaleSpec,
        category: BrowseCategory?,
        offer: OfferState?,
    ): SearchResults {
        if (query.isEmpty() && category == null) return SearchResults()
        // One time and place for every row, so they cannot disagree.
        val at = now()
        val observer = locations.value
        if (query.isEmpty()) {
            val browsed = category?.let { browseRows(it, spec, at, observer) }.orEmpty()
            val offers =
                if (category == BrowseCategory.SATELLITES) satelliteOffers(offer) else emptyList()
            return SearchResults(
                category = category,
                at = at,
                rows = browsed,
                satelliteOffers = offers,
            )
        }
        CoordinateParser.parseCoordinates(query)?.let { raDec ->
            val visibility = SearchVisibility.of({ raDec }, at, observer)
            // Coordinates are no category: the chip doesn't hide them.
            return SearchResults(
                query = query,
                category = category,
                at = at,
                coordinates = CoordinateRow(raDec, formatRaDec(raDec), visibility),
                nearThere = nearThere(raDec, spec, at, observer),
            )
        }
        val hits = hitsFor(query, spec, category)
        val offers =
            if (category == null || category == BrowseCategory.SATELLITES) {
                satelliteOffers(offer, query)
            } else {
                emptyList()
            }
        return SearchResults(
            query = query,
            category = category,
            at = at,
            rows = rowsFor(hits, at, observer),
            satelliteOffers = offers,
        )
    }

    /** The tracked stations to offer, those [query] matches when there is one (decision 14). */
    private suspend fun satelliteOffers(
        offer: OfferState?,
        query: String? = null,
    ): List<SatelliteOffer> {
        if (offer == null) return emptyList()
        return try {
            SatelliteLayer.TRACKED_NORAD_IDS.mapNotNull { noradId ->
                val names = stationNames(noradId)
                val name = names.firstOrNull() ?: return@mapNotNull null
                if (query != null && names.none { matchesWordPrefix(it, query) }) {
                    return@mapNotNull null
                }
                SatelliteOffer(noradId, name, offer.downloading)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("Satellite offer lookup failed", e)
            emptyList()
        }
    }

    /** An offer row's tap. The row says it downloads, so the tap is the opt-in (decision 14). */
    fun turnOnSatellites() {
        // The flag is never on for F-Droid, so this must not write consent there, whoever calls.
        if (!satellitesEnabled()) return
        analytics.trackLayerToggled(SatelliteLayer.LAYER_ID.id, enabled = true)
        viewModelScope.launch {
            if (!settings.satelliteDataEnabled.first()) settings.setSatelliteDataEnabled(true)
            settings.setLayerEnabled(SatelliteLayer.LAYER_ID, enabled = true)
        }
    }

    /** The ranked hits for [query], narrowed to [category] when a chip is on. */
    private suspend fun hitsFor(
        query: String,
        spec: LocaleSpec,
        category: BrowseCategory?,
    ): List<SearchHit> {
        if (category == null) return searchByPrefixSafely(query, spec, SUGGESTION_LIMIT)
        // Ask for more, so a category isn't left empty by other kinds ranking above it.
        return searchByPrefixSafely(query, spec, FILTERED_SEARCH_LIMIT)
            .filter { SearchBrowse.contains(category, it) }
            .take(SUGGESTION_LIMIT)
    }

    /**
     * A browse chip's list with nothing typed (decision 4): what is up now first, then by
     * brightness (planets, deep sky), name (constellations, satellites) or the next peak
     * (meteor showers).
     */
    private suspend fun browseRows(
        category: BrowseCategory,
        spec: LocaleSpec,
        at: Instant,
        observer: LatLong,
    ): List<SearchRow> =
        try {
            withContext(computeContext) {
                val hits =
                    when (category) {
                        BrowseCategory.PLANETS -> planetHits(spec, at)
                        // By code point: common Kotlin has no collator, so an accented first
                        // letter sorts after z. A JVM Collator would not build for iOS.
                        BrowseCategory.CONSTELLATIONS ->
                            layerHits(LayerKind.CONSTELLATIONS, spec)
                                .sortedBy { it.name.lowercase() }
                        BrowseCategory.DEEP_SKY ->
                            layerHits(LayerKind.DEEP_SKY, spec).sortedBy(::brightness)
                        BrowseCategory.SATELLITES ->
                            satellitesSafely().map { it.toHit() }.sortedBy { it.name.lowercase() }
                        BrowseCategory.METEOR_SHOWERS -> showerHits(spec, at)
                    }
                SearchBrowse.upFirst(rowsFor(hits, at, observer))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("Browse failed", e)
            emptyList()
        }

    private fun brightness(hit: SearchHit): Double = hit.magnitude ?: Double.MAX_VALUE

    /** Every body the Solar system layer draws, brightest first, as they are now. */
    private suspend fun planetHits(
        spec: LocaleSpec,
        at: Instant,
    ): List<SearchHit> {
        val repo = catalog()
        return SolarSystemBody.entries
            .filter { it != SolarSystemBody.EARTH }
            .mapNotNull { body ->
                hitFor(repo, SolarSystemIds.idFor(body), spec)
                    ?.copy(magnitude = ephemeris.magnitude(body, at))
            }.sortedBy(::brightness)
    }

    private suspend fun layerHits(
        kind: LayerKind,
        spec: LocaleSpec,
    ): List<SearchHit> =
        layerHitsLock.withLock {
            layerHitsCache.getOrPut(kind to spec) {
                val repo = catalog()
                val ids = repo.layerObjects(kind, spec).first().map { it.id }.distinct()
                repo.searchHits(ids, spec)
            }
        }

    private suspend fun hitFor(
        repo: CatalogRepository,
        id: CelestialObjectId,
        spec: LocaleSpec,
    ): SearchHit? = repo.objectInfo(id, spec)?.toSearchHit()

    /** A satellite has no catalog row: its hit comes from the tracked satellites. */
    private suspend fun trackedSatelliteHit(id: CelestialObjectId): SearchHit? =
        satellitesSafely().firstOrNull { it.info.id == id }?.toHit()

    /** The showers by how soon they peak, from the map's date: the next one first. */
    private suspend fun showerHits(
        spec: LocaleSpec,
        at: Instant,
    ): List<SearchHit> {
        val repo = catalog()
        val date = at.toLocalDateTime(zone()).date
        val today = MonthDay(date.monthNumber, date.dayOfMonth)
        return repo
            .meteorShowers(spec)
            .first()
            .sortedBy { it.peak.daysSince(today) }
            .let { showers -> repo.searchHits(showers.map { it.id }, spec) }
    }

    private suspend fun upNowRows(spec: LocaleSpec): List<SearchRow> =
        try {
            val at = now()
            val observer = locations.value
            withContext(computeContext) {
                val repo = catalog()
                // Passes come from the real now: while travelling, only those that fall in the
                // travelled night are kept, which is none unless the trip is short.
                val passes = tonightPasses(observer).tonightFrom(at)
                val sky =
                    tonightSky(
                        at,
                        observer,
                        repo.meteorShowers(spec).first(),
                        zone = zone(),
                        passes = passes,
                        // The Moon can be the target of several highlights: ask for enough to
                        // fill the rows with different objects.
                        limit = UP_NOW_LIMIT * 2,
                    )
                sky.highlights
                    .map { CelestialObjectId(it.targetObjectId) }
                    .distinct()
                    .mapNotNull { id ->
                        if (SatelliteIds.noradIdFor(id) != null) {
                            trackedSatelliteHit(id)
                        } else {
                            hitFor(repo, id, spec)
                        }
                    }.take(UP_NOW_LIMIT)
                    .let { rowsFor(it, at, observer) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Up now is an extra: the rest of the empty state stands without it.
            logError("Up now failed", e)
            emptyList()
        }

    private suspend fun savedRows(
        entries: List<SearchEntry>,
        spec: LocaleSpec,
    ): List<SearchRow>? =
        try {
            val at = now()
            val observer = locations.value
            withContext(computeContext) {
                val objects = entries.filterIsInstance<SearchEntry.Object>()
                val (satellites, catalogued) =
                    objects.partition { SatelliteIds.noradIdFor(it.id) != null }
                // One query for the catalog's objects, and the satellites read once, not per row.
                val byId =
                    catalog().searchHits(catalogued.map { it.id }, spec).associateBy { it.id } +
                        if (satellites.isEmpty()) {
                            emptyMap()
                        } else {
                            satellitesSafely().associate { it.info.id to it.toHit() }
                        }
                rowsFor(objects.map { byId[it.id] ?: storedHit(it) }, at, observer)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("Saved lookup failed", e)
            null
        }

    // An object that can't be found now (a satellite with the feature off or its elements dropped)
    // keeps its row, by the name it was saved under: it is still saved.
    private fun storedHit(entry: SearchEntry.Object) =
        SearchHit(
            id = entry.id,
            name = entry.name,
            subtext = null,
            position = null,
            searchFovDeg = null,
        )

    private suspend fun labelOf(
        entry: SearchEntry,
        spec: LocaleSpec,
    ): String =
        when (entry) {
            is SearchEntry.Coordinates -> formatRaDec(entry.raDec)
            is SearchEntry.Object ->
                try {
                    catalog().objectInfo(entry.id, spec)?.name ?: entry.name
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logError("Recent name lookup failed", e)
                    entry.name
                }
        }

    private suspend fun rowsFor(
        hits: List<SearchHit>,
        at: Instant,
        observer: LatLong,
    ): List<SearchRow> {
        val limits = limitsToward(at, observer)
        val extents = if (hits.isEmpty()) emptyMap() else extentsSafely()
        return hits.map { SearchRow(it, visibility(it, at, observer, limits, extents)) }
    }

    // A failed lookup costs a band its own visibility line, not the results.
    private suspend fun extentsSafely(): Map<CelestialObjectId, Extent> =
        try {
            catalog().extents()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("Extent lookup failed", e)
            emptyMap()
        }

    /**
     * Whether [hit] can be seen at [at]: a satellite by its passes, a solar-system body by the
     * ephemeris, a band at the anchor a search aims at, everything else at its catalog position.
     * Null when there is nothing to say: no position (Earth, an untimed satellite) or a failed
     * lookup.
     */
    private suspend fun visibility(
        hit: SearchHit,
        at: Instant,
        observer: LatLong,
        limits: (Vector3) -> Double?,
        extents: Map<CelestialObjectId, Extent>,
    ): Visibility? {
        SatelliteIds.noradIdFor(hit.id)?.let { norad ->
            val passes =
                try {
                    satellitePasses(norad)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logError("Satellite pass lookup failed", e)
                    emptyList()
                }
            return SearchVisibility.ofSatellite(hit.position, passes, at, observer)
        }
        if (hit.id == SolarSystemIds.EARTH_ID) return null
        (extents[hit.id] as? Extent.Band)?.let { band ->
            val rotation = skyNow().rotation
            return SearchVisibility.ofBand(
                bandAnchor(band, rotation, observer),
                rotation,
                observer,
            )
        }
        val body = bodyOf(hit)
        if (body != null) {
            return SearchVisibility.of(
                position = { ephemeris.topocentricPosition(body, it, observer) },
                at = at,
                observer = observer,
                horizonDeg = horizonAltitudeDeg(body),
                tooFaint = { position ->
                    // Only the body itself. A moon has no magnitude of its own and isn't drawn:
                    // its line says where its planet is, which is where Find goes.
                    SolarSystemIds.bodyFor(hit.id) != null &&
                        HiddenObjects.isMagnitudeHidden(
                            ephemeris.magnitude(body, at),
                            limits(position.toGeocentricVector()),
                        )
                },
            )
        }
        val fixed = hit.position ?: return null
        return SearchVisibility.of(
            position = { fixed },
            at = at,
            observer = observer,
            tooFaint = { position ->
                HiddenObjects.isHidden(
                    hit.layerKind,
                    hit.magnitude,
                    limits(position.toGeocentricVector()),
                )
            },
        )
    }

    /** The body that places [hit], reading its catalog row only for a position-less moon. */
    private suspend fun bodyOf(hit: SearchHit): SolarSystemBody? {
        if (hit.position != null) return null
        return SolarSystemIds.bodyFor(hit.id)
            ?: bodyOf(hit, catalog().objectInfo(hit.id, locale.value))
    }

    /**
     * The named stars and deep-sky objects within [NEAR_THERE_RADIUS_DEG] of typed
     * coordinates, nearest first (search.md, frame 4).
     */
    private suspend fun nearThere(
        raDec: RaDec,
        spec: LocaleSpec,
        at: Instant,
        observer: LatLong,
    ): List<SearchRow> =
        try {
            val repo = catalog()
            val limits = limitsToward(at, observer)
            val extents = extentsSafely()
            NEAR_THERE_KINDS
                .flatMap { repo.layerObjects(it, spec).first() }
                // A third of the stars have no name at all: a row would be a blank line.
                .filter { it.name.isNotBlank() }
                .map { it to angularSeparationDeg(raDec, it.position) }
                .filter { (_, separation) -> separation <= NEAR_THERE_RADIUS_DEG }
                .sortedBy { (_, separation) -> separation }
                .take(NEAR_THERE_LIMIT)
                .mapNotNull { (obj, separation) ->
                    val info = repo.objectInfo(obj.id, spec) ?: return@mapNotNull null
                    val hit = info.toSearchHit()
                    SearchRow(hit, visibility(hit, at, observer, limits, extents), separation)
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Near there is an extra: the coordinates row still stands without it.
            logError("Near-there lookup failed", e)
            emptyList()
        }

    /** The time on screen, which time travel moves: what the results' visibility is for. */
    fun shownTime(): Instant = now()

    fun setQuery(text: String) {
        _query.value = text
        if (text.isNotBlank()) _allSavedShown.value = false
        _noResults.value = false
        _standingOnEarth.value = false
    }

    fun setCategory(category: BrowseCategory?) {
        _category.value = category
        _allSavedShown.value = false
        _noResults.value = false
    }

    fun clearView() {
        setQuery("")
        _category.value = null
        _allSavedShown.value = false
        viewModelScope.launch { layerHitsLock.withLock { layerHitsCache.clear() } }
    }

    /** Saved's All list, shown until Back, a chip or typing. */
    fun showAllSaved(shown: Boolean) {
        _allSavedShown.value = shown
    }

    /** Goes to one of Recent's entries again, which moves it to the front. */
    fun selectRecent(entry: SearchEntry) {
        when (entry) {
            is SearchEntry.Object -> selectById(entry.id, SearchSource.RECENT)
            is SearchEntry.Coordinates -> selectCoordinates(entry.raDec, SearchSource.RECENT)
        }
    }

    fun clearRecent() {
        viewModelScope.launch { guardedStore("Clearing recent searches") { clear() } }
    }

    /**
     * Aims by catalog id: a time-travel preset, Tonight's Find, or a Recent chip. An unknown id
     * does nothing, and a satellite that isn't tracked reports no results; either way a Recent
     * chip for it is dropped, as it can never work. A preset passes [addToRecent] false: nobody
     * searched for it.
     */
    fun selectById(
        id: CelestialObjectId,
        source: SearchSource? = null,
        addToRecent: Boolean = true,
    ) {
        viewModelScope.launch {
            val hit = knownHit(id)
            if (hit != null) {
                select(hit, source, addToRecent)
                return@launch
            }
            if (source == SearchSource.RECENT) {
                guardedStore("Dropping a dead recent search") { remove(SearchEntry.Object(id, "")) }
            }
            if (SatelliteIds.noradIdFor(id) != null) {
                searchFailed(id.value, AnalyticsEvents.SEARCH_FAIL_SATELLITE_UNTRACKED)
            }
        }
    }

    /**
     * The user picked a hit: from the search view, where [source] says which part (decision 7),
     * or elsewhere (an info card's Find), with no source. Either way it goes in Recent, unless
     * [addToRecent] is false.
     */
    fun select(
        picked: SearchHit,
        source: SearchSource? = null,
        addToRecent: Boolean = true,
    ) {
        if (picked.id == SolarSystemIds.EARTH_ID) {
            _standingOnEarth.value = true
            return
        }
        viewModelScope.launch {
            // A satellite moves ~1° every few seconds, so the position the list was built with
            // may be stale by now: take a fresh one.
            val isSatellite = SatelliteIds.noradIdFor(picked.id) != null
            val hit =
                if (isSatellite) {
                    satellitePosition(picked.id)?.let { picked.copy(position = it) } ?: picked
                } else {
                    picked
                }
            val info = catalog().objectInfo(hit.id, locale.value)
            val body = bodyOf(hit, info)
            val direction = resolveDirection(hit, info, body)
            if (direction != null) {
                // Search spans hidden layers (D43); re-enable the hit's layer so the arrow
                // never guides the user to empty sky (PR #23 review).
                layerIdFor(hit, info)?.let { settings.setLayerEnabled(it, enabled = true) }
                val trackedId = hit.id.takeIf { isSatellite }
                // A live satellite has a card even with no catalog row.
                val objectId = hit.id.takeIf { isSatellite || info != null }
                val band =
                    (info?.extent as? Extent.Band)
                        ?.takeIf { milkyWayEnabled() }
                        ?.let { PinnedExtent(info.id, hit.name, it) }
                activate(
                    SearchTarget(
                        hit.name,
                        direction,
                        hit.searchFovDeg,
                        trackedId,
                        objectId,
                        body = body,
                        extent = info?.extent,
                        highlighted = band != null,
                    ),
                    source,
                )
                if (addToRecent && objectId != null) {
                    recordRecent(SearchEntry.Object(objectId, hit.primaryName ?: hit.name))
                }
                val pinned =
                    info?.let { row ->
                        val kind = row.layerKind.takeIf { it in PINNABLE_KINDS } ?: return@let null
                        val magnitude = row.magnitude ?: return@let null
                        PinnedObject(
                            direction,
                            hit.name,
                            magnitude,
                            row.colorIndex,
                            row.id,
                            kind,
                            row.type,
                            row.sizeArcmin,
                        )
                    }
                searchPin.pin(
                    pinned,
                    SolarSystemIds.bodyFor(hit.id),
                    band,
                )
            } else {
                searchFailed(hit.name, AnalyticsEvents.SEARCH_FAIL_NO_POSITION)
            }
        }
    }

    /**
     * The keyboard search action: coordinates win ([CoordinateParser], as in v1), then an
     * exact-name hit, then a sole prefix hit. Several inexact hits leave the results standing.
     * [source] is null for a search from outside the search view (a deep link).
     */
    fun submit(source: SearchSource? = null) {
        val q = _query.value.trim()
        if (q.isEmpty()) return
        CoordinateParser.parseCoordinates(q)?.let { raDec ->
            selectCoordinates(raDec, source)
            return
        }
        viewModelScope.launch {
            val hits = hitsFor(q, locale.value, _category.value)
            val chosen = chooseHit(hits, q)
            if (chosen != null) {
                select(chosen, source)
            } else if (hits.isEmpty()) {
                searchFailed(q, AnalyticsEvents.SEARCH_FAIL_NO_HITS)
            }
        }
    }

    /** Goes to typed coordinates: the coordinates row, or the keyboard's search action. */
    fun selectCoordinates(
        raDec: RaDec,
        source: SearchSource? = null,
    ) {
        activate(SearchTarget(formatRaDec(raDec), raDec.toGeocentricVector(), null), source)
        recordRecent(SearchEntry.Coordinates(raDec))
        searchPin.pin(null)
    }

    /**
     * Puts a search first in Recent. A held target is therefore always first there, so the
     * Search button can reopen the view empty (decision 2).
     */
    private fun recordRecent(entry: SearchEntry) {
        viewModelScope.launch { guardedStore("Saving a recent search") { add(entry) } }
    }

    // Recent is on-device bookkeeping: a failed write must not take a search down with it.
    private suspend fun guardedStore(
        what: String,
        block: suspend SearchEntryStore.() -> Unit,
    ) {
        try {
            recentSearches.block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("$what failed", e)
        }
    }

    /**
     * An announcement's search: its [objectId] where this build can find it, so the user's
     * language doesn't matter, else a search for [query], its English name.
     */
    fun findAnnounced(
        objectId: String?,
        query: String,
    ) {
        viewModelScope.launch {
            val hit = objectId?.let { knownHit(CelestialObjectId(it)) }
            if (hit != null) {
                select(hit)
            } else {
                setQuery(query)
                submit()
            }
        }
    }

    /** The id [findAnnounced] would aim at, else the one [query] resolves to, else null. */
    suspend fun resolveAnnounced(
        objectId: String?,
        query: String,
    ): CelestialObjectId? =
        objectId?.let { knownHit(CelestialObjectId(it))?.id } ?: resolveObjectId(query)

    // Satellites have no catalog rows: only a tracked one can be aimed at.
    private suspend fun knownHit(id: CelestialObjectId): SearchHit? =
        try {
            catalog().objectInfo(id, locale.value)?.toSearchHit()
                ?: SatelliteIds.noradIdFor(id)?.let {
                    satellitesSafely().firstOrNull { it.info.id == id }?.toHit()
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("Object lookup failed", e)
            null
        }

    /** The object [submit] would select for [query], without selecting it; else null. */
    suspend fun resolveObjectId(query: String): CelestialObjectId? {
        val q = query.trim()
        if (q.isEmpty() || CoordinateParser.parseCoordinates(q) != null) return null
        return chooseHit(searchByPrefixSafely(q, locale.value, SUGGESTION_LIMIT), q)?.id
    }

    private fun chooseHit(
        hits: List<SearchHit>,
        query: String,
    ): SearchHit? =
        hits.firstOrNull { it.name.equals(query, ignoreCase = true) } ?: hits.singleOrNull()

    override fun onCleared() {
        searchPin.pin(null)
    }

    /** v1 `cancelSearch`: fired by the cancel button or BACK. */
    fun cancelSearch() {
        trackingJob?.cancel()
        _target.value = null
        searchPin.pin(null)
    }

    /** Engaging a target starts a fresh session: the view reopens with an empty query. */
    private fun activate(
        target: SearchTarget,
        source: SearchSource? = null,
    ) {
        analytics.trackEvent(
            AnalyticsEvents.SEARCH_EVENT,
            buildMap {
                put(AnalyticsEvents.SEARCH_TERM, normalizeTerm(target.name))
                put(AnalyticsEvents.SEARCH_QUERY, normalizeTerm(_query.value))
                put(AnalyticsEvents.SEARCH_SUCCESS, "true")
                source?.let { put(AnalyticsEvents.SEARCH_SOURCE, it.analyticsValue) }
            },
        )
        analytics.trackEvent(
            AnalyticsEvents.OBJECT_LOCKED_EVENT,
            mapOf(
                AnalyticsEvents.OBJECT_LOCKED_NAME to target.name,
                AnalyticsEvents.OBJECT_LOCKED_MODE to frameMode(),
            ),
        )
        activatedAt = timeSource.markNow()
        reachedLogged = false
        trackingJob?.cancel()
        _target.value = target.copy(session = ++sessions)
        trackingJob = keepOnTarget(target)
        clearView()
    }

    /** The job that moves [target] while the search lasts, `null` if it never moves. */
    private fun keepOnTarget(target: SearchTarget): Job? {
        val id = target.trackedId
        val body = target.body
        val band = target.extent as? Extent.Band
        return when {
            id != null -> viewModelScope.launch { track(id) }
            body != null ->
                viewModelScope.launch {
                    follow({ it.body == body }) { sky, place -> bodyDirection(body, sky, place) }
                }
            band != null ->
                viewModelScope.launch {
                    follow({ it.extent == band }) { sky, place -> bandDirection(band, sky, place) }
                }
            else -> null
        }
    }

    /**
     * The guide ring has landed on the target. Logged once per search: looking away and
     * landing again doesn't count, a new search does.
     */
    fun targetReached() {
        val target = _target.value ?: return
        val since = activatedAt ?: return
        if (reachedLogged) return
        reachedLogged = true
        analytics.trackEvent(
            AnalyticsEvents.SEARCH_TARGET_REACHED_EVENT,
            mapOf(
                AnalyticsEvents.OBJECT_LOCKED_NAME to target.name,
                AnalyticsEvents.OBJECT_LOCKED_MODE to frameMode(),
                AnalyticsEvents.SEARCH_TARGET_REACHED_SECONDS to
                    since.elapsedNow().inWholeSeconds.toString(),
            ),
        )
    }

    private fun frameMode(): String =
        if (isManualMode()) {
            AnalyticsEvents.OBJECT_LOCKED_MODE_MANUAL
        } else {
            AnalyticsEvents.OBJECT_LOCKED_MODE_AUTO
        }

    private suspend fun track(id: CelestialObjectId) {
        while (true) {
            delay(TRACK_INTERVAL)
            val position = satellitePosition(id) ?: continue
            _target.update {
                if (it?.trackedId == id) it.copy(direction = position.toGeocentricVector()) else it
            }
        }
    }

    private suspend fun follow(
        isFollowed: (SearchTarget) -> Boolean,
        directionAt: (SkyTime, LatLong) -> Vector3,
    ) {
        combine(skyTimes, locations) { sky, place -> directionAt(sky, place) }
            .flowOn(computeContext)
            .collect { direction ->
                _target.update {
                    if (it != null && isFollowed(it)) it.copy(direction = direction) else it
                }
            }
    }

    /**
     * The catalog query is a Room/SQLite call we do not fully control (issue #1003: reports
     * from two unrelated OEMs crashing on ordinary queries like "sun"/"moon", cause unconfirmed
     * — possibly a third-party IME/Compose interop bug upstream of this call, possibly a Room
     * failure). Whichever it is, a failed lookup should degrade to "no results" rather than take
     * the app down. [CancellationException] is rethrown so `mapLatest` can still cancel a
     * superseded query.
     */
    private suspend fun searchByPrefixSafely(
        query: String,
        spec: LocaleSpec,
        limit: Int,
    ): List<SearchHit> =
        try {
            satelliteHits(query) + catalog().searchByPrefix(query, spec, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No Crashlytics wired up (D92's satellite-fetch events are the closest precedent):
            // this aggregate event, not a stack trace, is how we'd notice a systemic bug is loose
            // in production. `adb logcat` still has the full exception for anyone who can repro.
            logError("Search query failed", e)
            val errorType = e::class.simpleName ?: "unknown"
            analytics.trackEvent(
                AnalyticsEvents.SEARCH_QUERY_ERROR_EVENT,
                mapOf(AnalyticsEvents.SEARCH_QUERY_ERROR_TYPE to errorType),
            )
            emptyList()
        }

    /**
     * Satellites whose name (or well-known alias) has a word starting with [query] — "iss",
     * "zarya" and "international space" all find the ISS. Listed ahead of catalog hits: there
     * are only ever a couple, and a user typing "iss" is not after anything else.
     */
    private suspend fun satelliteHits(query: String): List<SearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return satellitesSafely()
            .filter { sat ->
                (listOf(sat.info.name) + satelliteAliases(sat.tle.noradId)).any {
                    matchesWordPrefix(it, q)
                }
            }.map { it.toHit() }
    }

    private fun TrackedSatellite.toHit() =
        SearchHit(
            id = info.id,
            name = info.name,
            subtext = null,
            position = position,
            searchFovDeg = null,
            type = info.type,
            typeName = info.typeName,
        )

    /**
     * Satellites are an optional extra: a failed lookup (entry point, repository I/O, SGP4)
     * must not blank the catalog results or crash [select], so it degrades to "none".
     */
    private suspend fun satellitesSafely(): List<TrackedSatellite> =
        try {
            satellites()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("Satellite lookup failed", e)
            emptyList()
        }

    private suspend fun satellitePosition(id: CelestialObjectId): RaDec? =
        satellitesSafely().firstOrNull { it.info.id == id }?.position

    // Trim, collapse whitespace and lower-case so "Moon " and "moon" count as one GA4 term.
    private fun normalizeTerm(term: String): String =
        term.trim().replace(WHITESPACE, " ").lowercase()

    private fun searchFailed(
        term: String,
        reason: String,
    ) {
        analytics.trackEvent(
            AnalyticsEvents.SEARCH_FAILED_EVENT,
            mapOf(
                AnalyticsEvents.SEARCH_TERM to normalizeTerm(term),
                AnalyticsEvents.SEARCH_FAIL_REASON to reason,
            ),
        )
        _noResults.value = true
    }

    /**
     * A band aims at its anchor. Anything else: the hit's own position, else the ephemeris for a
     * `planet/` id, else the parent's (`moon/io` → Jupiter).
     */
    private fun resolveDirection(
        hit: SearchHit,
        info: ObjectInfo?,
        body: SolarSystemBody?,
    ): Vector3? {
        (info?.extent as? Extent.Band)?.let { return bandDirection(it, skyNow(), locations.value) }
        hit.position?.let { return it.toGeocentricVector() }
        body?.let { return bodyDirection(it, skyNow(), locations.value) }
        return info?.position?.toGeocentricVector()
    }

    /** The body whose ephemeris places [hit]: its own, or a card-only moon's parent's. */
    private fun bodyOf(
        hit: SearchHit,
        info: ObjectInfo?,
    ): SolarSystemBody? =
        if (hit.position != null) {
            null
        } else {
            SolarSystemIds.bodyFor(hit.id) ?: info?.parent?.let(SolarSystemIds::bodyFor)
        }

    /** The toggleable layer that draws [hit], `null` for coordinate-only/card-only targets. */
    private fun layerIdFor(
        hit: SearchHit,
        info: ObjectInfo?,
    ): LayerId? =
        when {
            SatelliteIds.noradIdFor(hit.id) != null -> SatelliteLayer.LAYER_ID
            SolarSystemIds.bodyFor(hit.id) != null -> SolarSystemLayer.LAYER_ID
            info?.parent?.let(SolarSystemIds::bodyFor) != null -> SolarSystemLayer.LAYER_ID
            else ->
                when (info?.layerKind) {
                    LayerKind.STARS -> CatalogLayers.STARS_LAYER_ID
                    LayerKind.DEEP_SKY -> CatalogLayers.DEEP_SKY_LAYER_ID
                    LayerKind.CONSTELLATIONS -> CatalogLayers.CONSTELLATIONS_LAYER_ID
                    LayerKind.METEOR_SHOWERS -> MeteorShowerLayer.LAYER_ID
                    null -> null
                }
        }

    // As SolarSystemLayer draws it: the gliding instant, with the observer moved for the held
    // rotation (the Moon's parallax).
    private fun bodyDirection(
        body: SolarSystemBody,
        sky: SkyTime,
        place: LatLong,
    ): Vector3 =
        ephemeris
            .topocentricPosition(body, sky.instant, sky.observerFor(place))
            .toGeocentricVector()

    private fun bandDirection(
        band: Extent.Band,
        sky: SkyTime,
        place: LatLong,
    ): Vector3 = bandAnchor(band, sky.rotation, place).toGeocentricVector()

    // Callers pass the sky's rotation, not the time on screen: the horizon the map draws.
    private fun bandAnchor(
        band: Extent.Band,
        rotation: Instant,
        place: LatLong,
    ): RaDec =
        anchor(band.pole, band.profile?.toDoubleArray(), SkyModel.localFrame(rotation, place))

    companion object {
        private val PINNABLE_KINDS = setOf(LayerKind.STARS, LayerKind.DEEP_SKY)

        private val WHITESPACE = Regex("\\s+")

        private fun words(text: String): List<String> =
            text.split(' ', '(', ')', '-').filter { it.isNotEmpty() }

        /**
         * True when every word of [q] is the start of some word of [name] ("zarya" finds
         * "ISS (ZARYA)", "space station" finds "International Space Station").
         */
        internal fun matchesWordPrefix(
            name: String,
            q: String,
        ): Boolean {
            val tokens = words(q)
            // A separator-only query ("(", "-") has no tokens; `all` would match everything.
            if (tokens.isEmpty()) return false
            val nameWords = words(name)
            return tokens.all { token ->
                nameWords.any { it.startsWith(token, ignoreCase = true) }
            }
        }

        /** How often a tracked satellite is re-resolved (it moves ~1° every few seconds). */
        private val TRACK_INTERVAL = 1.seconds

        /** Ranked-list length; v1's suggestion cursor was unbounded, the FTS query is not. */
        private const val SUGGESTION_LIMIT = 20

        /** How many hits to rank before a browse chip narrows them to [SUGGESTION_LIMIT]. */
        private const val FILTERED_SEARCH_LIMIT = 200

        /** Saved's rows in the empty state, before its All link. */
        const val SAVED_PREVIEW_LIMIT = 3

        /** Up now's rows: "about four" (search.md, decision 1). */
        internal const val UP_NOW_LIMIT = 4

        private const val NEAR_THERE_RADIUS_DEG = 5.0
        private const val NEAR_THERE_LIMIT = 5
        private val NEAR_THERE_KINDS = listOf(LayerKind.DEEP_SKY, LayerKind.STARS)

        /**
         * How long typing has to pause before a search is issued. Short enough to feel
         * immediate (below the ~200 ms where a UI response starts reading as lag), long enough
         * that a normal typing cadence collapses a word into one query. A cleared query skips
         * the wait — emptying the field should blank the list at once.
         */
        private val SEARCH_DEBOUNCE = 150.milliseconds

        /**
         * The target label for a coordinate search (v1 `search_target_ra_dec_format`), e.g.
         * `"12h 30m, +45.0°"`. Locale-independent: it's a coordinate, not prose.
         */
        internal fun formatRaDec(raDec: RaDec): String {
            val totalMinutes = (raDec.raDeg / 15.0 * 60.0).roundToInt()
            val h = (totalMinutes / 60) % 24
            val m = totalMinutes % 60
            return formatRaDecLabel(h, m, raDec.decDeg)
        }
    }
}

/**
 * `"%dh %02dm, %+.1f°"` of [hours], [minutes] and [decDeg], in no locale (`.` decimal point) —
 * Android's own `String.format`, so its rounding stays exactly as it was.
 */
internal expect fun formatRaDecLabel(
    hours: Int,
    minutes: Int,
    decDeg: Double,
): String

private data class OfferState(
    val downloading: Boolean,
)

private data class ResultsRequest(
    val query: String,
    val spec: LocaleSpec,
    val category: BrowseCategory?,
    val offer: OfferState?,
)
