/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.MeeusEphemeris
import com.google.android.stardroid.astronomy.RiseSetIndicator
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.astronomy.dayOfCycle
import com.google.android.stardroid.astronomy.illuminationPercent
import com.google.android.stardroid.astronomy.moonWidgetModel
import com.google.android.stardroid.astronomy.nextLunarEclipse
import com.google.android.stardroid.astronomy.nextLunarPhaseEvent
import com.google.android.stardroid.astronomy.nextRiseSetTime
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.SatelliteIds
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.catalog.toSearchHit
import com.google.android.stardroid.events.EventTarget
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.events.upcomingEvents
import com.google.android.stardroid.layers.CatalogLayers
import com.google.android.stardroid.layers.LayerRegistry
import com.google.android.stardroid.layers.MeteorShowerLayer
import com.google.android.stardroid.layers.MilkyWayBand
import com.google.android.stardroid.layers.MilkyWayLayer
import com.google.android.stardroid.layers.SolarSystemLayer
import com.google.android.stardroid.layers.utcMonthDay
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.HorizonDimming
import com.google.android.stardroid.render.api.LabelDeclutterer
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.satellites.TrackedSatellite
import com.google.android.stardroid.search.SearchEntry
import com.google.android.stardroid.search.SearchEntryStore
import com.google.android.stardroid.settings.HiddenObjects
import com.google.android.stardroid.settings.PinnedObject
import com.google.android.stardroid.settings.Settings
import com.google.android.stardroid.settings.SkySettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.coroutines.CoroutineContext
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The card's rise/set line (D51): the next horizon crossings after the map's current time at
 * the observer's location, or the two no-crossing cases the solver folds into null.
 */
sealed interface RiseSetState {
    /** The next rise and set; either alone may be null if only one converged. */
    data class Times(val rise: Instant?, val set: Instant?) : RiseSetState

    /** Circumpolar at this location — never sets. */
    data object AlwaysAbove : RiseSetState

    /** Never clears the horizon at this location. */
    data object AlwaysBelow : RiseSetState
}

/** What the Moon and Sun cards' add-a-widget row shows; see [ObjectInfoViewModel.widgetPromo]. */
enum class WidgetPromo {
    /** Not on the Moon's or Sun's card, or the widget experiment is off. */
    HIDDEN,

    /** No moon widget yet: the full pitch. */
    OFFER,

    /** A moon widget exists: just a quiet "Add widget" line, for a second one. */
    PLACED,
}

private val SUN_CARD_ID = SolarSystemIds.idFor(SolarSystemBody.SUN)

/** The cards that offer the moon and sun widget. */
private val WIDGET_PROMO_CARD_IDS = setOf(SolarSystemIds.idFor(SolarSystemBody.MOON), SUN_CARD_ID)

/**
 * Card content per id + locale, see-also links, tap-to-identify hit results
 * (layers-and-app.md). Ports v1's `education/`: `ObjectInfoRegistry` is the catalog's
 * `objectInfo` (the card rows shipped in the DB replace v1's JSON + string-resource join),
 * `CelestialHitTester` is [IdentifyGeometry] over everything labelled or carded, and
 * `ObjectInfoTapHandler`'s preference gates carry over — tap-to-identify is on by default,
 * including in the sensor frame (both gates default on; either can be switched off in
 * settings — the D45 opt-in became an opt-out on user feedback).
 */
class ObjectInfoViewModel(
    private val catalog: suspend () -> CatalogRepository,
    private val locale: StateFlow<LocaleSpec>,
    private val ephemeris: Ephemeris,
    private val now: () -> Instant,
    private val settings: Settings,
    /** The limit as drawn (stars past it can't be tapped) and the search pin drawn past it. */
    private val skySettings: SkySettings,
    private val analytics: Analytics = NoOpAnalytics,
    private val location: () -> LatLong = { LatLong(0.0, 0.0) },
    private val computeContext: CoroutineContext = Dispatchers.Default,
    private val moonWidgetPlaced: () -> Boolean = { false },
    /**
     * The satellites currently drawn, with their sky positions — the tap targets and the source
     * of the synthesized card. Empty when the feature is off or nothing is cached.
     */
    private val satellites: suspend () -> List<TrackedSatellite> = { emptyList() },
    /** The next good visible passes for a tapped satellite, soonest first. */
    private val upcomingPasses: suspend (Int) -> List<SatellitePass> = { emptyList() },
    /**
     * Whether the cached element sets are fresh enough to time a pass honestly.
     *
     * Separate from [upcomingPasses] because an empty list means two different things: "nothing is coming,
     * which is normal" versus "we could tell you, but it would be wrong". The card says which.
     */
    private val passTimesReliable: suspend () -> Boolean = { true },
    /** The objects bookmarked on their cards: search's Saved list (search.md, decision 9). */
    private val savedObjects: SearchEntryStore,
    // The platform log for a failed write (Android's Log.e). Shared code has no logger of its own.
    private val logError: (message: String, cause: Throwable) -> Unit = { _, _ -> },
    /** Wall time for the post-dismiss tap guard; [now] is map time, which time travel moves. */
    private val timeSource: TimeSource = TimeSource.Monotonic,
    /** `Experiment.MILKY_WAY`: with it off there are no Milky Way names to tap. */
    private val milkyWayEnabled: Boolean,
) : ViewModel() {
    /** The card being shown, `null` when no card is up. */
    private val _card = MutableStateFlow<ObjectInfo?>(null)
    val card: StateFlow<ObjectInfo?> = _card.asStateFlow()

    /** Live facts and upcoming events for the shown card; `null` when no card is up. */
    private val _live = MutableStateFlow<CardLive?>(null)
    val live: StateFlow<CardLive?> = _live.asStateFlow()

    /**
     * The add-a-widget row on the Moon's and the Sun's cards (D75 discovery): the same widget
     * serves both. Never dismissed, but it recedes to [WidgetPromo.PLACED] once one exists.
     */
    val widgetPromo: StateFlow<WidgetPromo> =
        _card
            .map { card ->
                when {
                    card?.id !in WIDGET_PROMO_CARD_IDS -> WidgetPromo.HIDDEN
                    // A Binder call to system_server: keep it off the main thread.
                    withContext(computeContext) { moonWidgetPlaced() } -> WidgetPromo.PLACED
                    else -> WidgetPromo.OFFER
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WidgetPromo.HIDDEN)

    /** Whether the shown card is the Sun's, so the widget row pitches the sun. */
    val widgetPromoIsSun: StateFlow<Boolean> =
        _card
            .map { it?.id == SUN_CARD_ID }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * Whether the shown card's object is in Saved, for the header's bookmark. Eager, so it is
     * already right when a card opens and a saved object's bookmark never draws outlined first.
     */
    val saved: StateFlow<Boolean> =
        combine(_card, savedObjects.entries) { card, entries ->
            card != null && entries.any { it.sameAs(SearchEntry.Object(card.id, card.name)) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // One toggle at a time, so a double tap reads the store after the first one wrote it.
    private val toggling = Mutex()

    /** The header's bookmark: adds the shown card's object to Saved, or removes it. */
    fun toggleSaved() {
        val info = _card.value ?: return
        val entry = SearchEntry.Object(info.id, info.name)
        viewModelScope.launch {
            toggling.withLock {
                val on =
                    try {
                        val wasSaved = savedObjects.entries.first().any { it.sameAs(entry) }
                        if (wasSaved) savedObjects.remove(entry) else savedObjects.add(entry)
                        !wasSaved
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // The button shows the store, so a failed write just leaves it as it was.
                        logError("Saving a bookmark failed", e)
                        return@withLock
                    }
                analytics.trackEvent(
                    AnalyticsEvents.BOOKMARK_SET_EVENT,
                    mapOf(
                        AnalyticsEvents.OBJECT_LOCKED_NAME to info.name,
                        AnalyticsEvents.BOOKMARK_SET_ON to on.toString(),
                    ),
                )
            }
        }
    }

    /** Opens [id]'s card — a see-also chip tap, v1's `onSeeAlsoClicked`. */
    fun show(id: CelestialObjectId) {
        viewModelScope.launch {
            cardFor(id)?.let {
                analytics.trackEvent(
                    AnalyticsEvents.OBJECT_INFO_VIEWED_EVENT,
                    mapOf(AnalyticsEvents.OBJECT_INFO_ID to id.value),
                )
                openCard(it)
            }
        }
    }

    private var dismissedAt: TimeMark? = null

    fun dismiss() {
        // Only a real close arms the guard: dismiss() is also called defensively, card or not.
        if (_card.value != null) dismissedAt = timeSource.markNow()
        liveJob?.cancel()
        _card.value = null
        _live.value = null
    }

    /**
     * A sky tap (v1 `ObjectInfoTapHandler.handleTap`): if the feature gates allow, hit-test the
     * tap against every [candidates] object and open the card of the nearest within
     * [IdentifyGeometry.labelInclusiveTapThresholdDeg], favoring those with a curated card (see
     * [TapCandidate.carded]). Calls [onMiss] when no card opens, so the caller can give the tap
     * its other meaning (the chrome toggle) only then: a tap that opens a card is consumed by it.
     *
     * Ignored entirely for [DISMISS_TAP_GUARD] after a dismissal: it's usually the tail of the
     * closing gesture.
     *
     * [densityDpPerPx] lets the tolerance cover each object's label as well as the object,
     * which is what people actually aim at; see the threshold's own documentation.
     * [overCamera] says the sky is drawn over the camera feed, which leaves the Milky Way out.
     */
    fun onSkyTap(
        xPx: Float,
        yPx: Float,
        widthPx: Int,
        heightPx: Int,
        camera: SkyCamera,
        sensorFrame: Boolean,
        densityDpPerPx: Float,
        overCamera: Boolean,
        onMiss: () -> Unit = {},
    ) {
        // Not a miss either: the stray tap must not toggle the chrome instead.
        if (dismissedAt?.let { it.elapsedNow() < DISMISS_TAP_GUARD } == true) return
        if (widthPx <= 0 || heightPx <= 0) return onMiss()
        viewModelScope.launch {
            val opened =
                identify(
                    xPx,
                    yPx,
                    widthPx,
                    heightPx,
                    camera,
                    sensorFrame,
                    densityDpPerPx,
                    overCamera,
                )
            if (!opened) onMiss()
        }
    }

    private suspend fun identify(
        xPx: Float,
        yPx: Float,
        widthPx: Int,
        heightPx: Int,
        camera: SkyCamera,
        sensorFrame: Boolean,
        densityDpPerPx: Float,
        overCamera: Boolean,
    ): Boolean {
        if (!settings.tapToIdentify.first()) return false
        if (sensorFrame && !settings.tapToIdentifyInAutoMode.first()) return false
        val tapDirection =
            IdentifyGeometry.screenToDirection(camera, widthPx, heightPx, xPx, yPx)
        val shortSidePx = min(widthPx, heightPx)
        val labelScale = settings.fontSize.first().scale
        val threshold =
            IdentifyGeometry.labelInclusiveTapThresholdDeg(
                camera.fovDeg,
                shortSidePx,
                densityDpPerPx,
                labelScale,
            )
        val uncardedPenalty =
            IdentifyGeometry.labelReachDeg(
                camera.fovDeg,
                shortSidePx,
                densityDpPerPx,
                labelScale,
            )
        val hit =
            withContext(computeContext) {
                candidates(
                    camera.fovDeg,
                    skySettings.effectiveLimit.first(),
                    skySettings.horizonZenith(now(), location()),
                    skySettings.searchPin.pinned.first(),
                    skySettings.searchPin.body.first(),
                    overCamera,
                )
                    .map {
                        it to IdentifyGeometry.angularSeparationDeg(tapDirection, it.direction)
                    }
                    .filter { (_, separation) -> separation < threshold }
                    .minByOrNull { (candidate, separation) ->
                        if (candidate.carded) separation else separation + uncardedPenalty
                    }
                    ?.first
            } ?: return false
        val info = cardFor(hit.id) ?: return false
        openCard(info)
        return true
    }

    private var liveJob: Job? = null

    private fun openCard(info: ObjectInfo) {
        liveJob?.cancel()
        _live.value = null
        _card.value = info
        liveJob =
            viewModelScope.launch {
                val figure = async { figureFor(info) }
                // One map time for the whole card, so its sections cannot disagree.
                val time = now()
                // Now facts first: the upcoming search can take a moment.
                val facts = withContext(computeContext) { nowFactsFor(info, time) }
                _live.value = CardLive(facts, time = time, figure = figure.await())
                upcomingFor(info, time)?.let { upcoming ->
                    // The pass lambdas are caller-supplied and may not check for cancellation, so
                    // a card switched away from mid-search must not write under the new card.
                    ensureActive()
                    _live.update { it?.copy(upcoming = upcoming) }
                }
            }
    }

    private suspend fun nowFactsFor(
        info: ObjectInfo,
        time: Instant,
    ): List<CardFact> =
        buildList {
            val observer = location()
            val body = SolarSystemIds.bodyFor(info.id)
            val liveMagnitude = body?.let { ephemeris.magnitude(it, time) }
            // A planet's live position: its catalog one is stale.
            val direction =
                body?.let { ephemeris.topocentricPosition(it, time, observer) } ?: info.position
            val limit =
                if (direction != null) {
                    skySettings.limitToward(direction.toGeocentricVector(), time, observer)
                } else {
                    // Nowhere on the sky, so no horizon to lower the limit toward.
                    skySettings.effectiveLimit.first()
                }
            val hidden =
                if (liveMagnitude != null) {
                    HiddenObjects.isMagnitudeHidden(liveMagnitude, limit)
                } else {
                    HiddenObjects.isHidden(info.layerKind, info.magnitude, limit, info.sizeArcmin)
                }
            if (hidden) add(CardFact.TooFaint)
            if (liveMagnitude != null) add(CardFact.Magnitude(liveMagnitude))
            // Half of a band's great circle is always up, so it has no rise or set.
            if (info.extent !is Extent.Band) {
                riseSetFor(info, time)?.let { add(CardFact.RiseSet(it)) }
            }
            if (info.id == MOON_ID) {
                // The widget's own model, so the card and the widget cannot disagree.
                val moon = moonWidgetModel(time, location = null)
                val mirrored = location().latitudeDeg < 0.0
                add(
                    CardFact.MoonPhase(
                        moon.phase,
                        moon.illuminationPercent,
                        moon.waxing,
                        mirrored,
                    ),
                )
                add(CardFact.MoonAge(moon.dayOfCycle))
            }
        }

    private suspend fun figureFor(info: ObjectInfo): List<List<RaDec>> {
        if (info.layerKind != LayerKind.CONSTELLATIONS) return emptyList()
        return catalog()
            .figures(LayerKind.CONSTELLATIONS)
            .first()
            .firstOrNull { it.owner == info.id }
            ?.strokes
            .orEmpty()
    }

    /** The card's upcoming section, `null` for objects with no source of one (D141 §3.2). */
    private suspend fun upcomingFor(
        info: ObjectInfo,
        time: Instant,
    ): Upcoming? {
        val noradId = SatelliteIds.noradIdFor(info.id)
        return when {
            noradId != null -> upcomingPassesFor(noradId)
            // Before the target lookup, which would treat the Moon as a body with nothing to say.
            info.id == MOON_ID -> moonUpcoming(time)
            else -> eventTargetFor(info)?.let { upcomingForTarget(it, time) }
        }
    }

    private suspend fun eventTargetFor(info: ObjectInfo): EventTarget? {
        SolarSystemIds.bodyFor(info.id)?.let { return EventTarget.Body(it) }
        // Cheap guard: saves a catalog read on every star and deep-sky card.
        if (!info.id.value.startsWith(SHOWER_ID_PREFIX)) return null
        return catalog()
            .meteorShowers(locale.value)
            .first()
            .firstOrNull { it.id == info.id }
            ?.let { EventTarget.Shower(it) }
    }

    // Only a section when there is something to say: most planets are not well placed tonight,
    // and "not well placed" on every one of them would be noise.
    private suspend fun upcomingForTarget(
        target: EventTarget,
        time: Instant,
    ): Upcoming? =
        withContext(computeContext) {
            upcomingEvents(target, time, location(), TimeZone.currentSystemDefault(), ephemeris)
        }.takeIf { it.isNotEmpty() }?.let { Upcoming.Events(it) }

    // An empty pass list means "nothing coming" or "too stale to say", and the card says which.
    private suspend fun upcomingPassesFor(noradId: Int): Upcoming {
        if (!passTimesReliable()) return Upcoming.DataTooOld
        val passes = upcomingPasses(noradId)
        if (passes.isEmpty()) return Upcoming.NothingComing(UpcomingKind.SATELLITE_PASSES)
        return Upcoming.Events(passes.map { SkyEvent.SatellitePassTonight(it, UNRANKED) })
    }

    // The eclipse uses MeeusEphemeris, not [ephemeris]: its timing needs the accurate,
    // precession-consistent Sun/Moon frame (D84). The phases use the widget's ephemeris.
    private suspend fun moonUpcoming(time: Instant): Upcoming =
        withContext(computeContext) {
            val phases =
                listOf(LunarPhase.FULL, LunarPhase.NEW).map { phase ->
                    val at = nextLunarPhaseEvent(phase, time, ephemeris)
                    at to SkyEvent.MoonPhaseTonight(phase, at, UNRANKED)
                }
            val eclipse =
                nextLunarEclipse(time, MeeusEphemeris)?.let {
                    it.greatestEclipse to SkyEvent.LunarEclipseUpcoming(it, UNRANKED)
                }
            val soonestFirst = (phases + listOfNotNull(eclipse)).sortedBy { (at, _) -> at }
            Upcoming.Events(soonestFirst.map { (_, event) -> event })
        }

    /**
     * Rise/set for [info] after the map's current time at the observer's location (D51):
     * solar-system cards (position-less in the catalog, [SolarSystemIds]) track the ephemeris —
     * a moon rides its parent planet, well within the solver's tolerance — while everything
     * else sits fixed at its catalog position; card-only objects have no line at all. When
     * neither event converges, the current altitude tells circumpolar from never-up.
     */
    private fun riseSetFor(
        info: ObjectInfo,
        after: Instant,
    ): RiseSetState? {
        val observer = location()
        val position =
            objectSkyPosition(info.id, info.parent, info.position, observer, ephemeris)
                ?: return null
        val rise =
            nextRiseSetTime(
                position.at,
                after,
                observer,
                RiseSetIndicator.RISE,
                position.horizonDeg,
            )
        val set =
            nextRiseSetTime(position.at, after, observer, RiseSetIndicator.SET, position.horizonDeg)
        if (rise != null || set != null) return RiseSetState.Times(rise, set)
        return if (altitudeDeg(position.at(after), after, observer) > position.horizonDeg) {
            RiseSetState.AlwaysAbove
        } else {
            RiseSetState.AlwaysBelow
        }
    }

    /**
     * The card as a [SearchHit], for the Find action: a see-also chip carries exactly a search
     * hit's payload so the card can re-aim the search arrow exactly like a search (D33); the
     * position-less solar-system rows resolve through the ephemeris in `SearchViewModel`.
     */
    fun asSearchHit(info: ObjectInfo): SearchHit = info.toSearchHit()

    /** Whether Find can resolve a direction: an own/parent position or an ephemeris body. */
    fun isFindable(info: ObjectInfo): Boolean =
        info.position != null ||
            SolarSystemIds.bodyFor(info.id) != null ||
            info.parent?.let { SolarSystemIds.bodyFor(it) } != null

    private data class TapCandidate(
        val id: CelestialObjectId,
        val direction: Vector3,
        /**
         * An uncarded object has to be nearer the tap than a carded one by a label's reach to
         * win, so that a faint neighbor doesn't steal taps aimed at M42 or its name.
         */
        val carded: Boolean = true,
    )

    /**
     * What a tap can hit: anything on an enabled layer that is labeled at this zoom or has a
     * curated card, plus solar-system bodies, active shower radiants, satellites and the Milky
     * Way's names. What isn't drawn can't be tapped, except that a label dropped by the
     * declutterer still counts (only the renderer knows). Hidden is judged by [limit] lowered
     * toward [zenith], as the map draws it; the searched-for object stays tappable.
     */
    private suspend fun candidates(
        fovDeg: Double,
        limit: Double?,
        zenith: Vector3?,
        pinned: PinnedObject?,
        pinnedBody: SolarSystemBody?,
        overCamera: Boolean,
    ): List<TapCandidate> =
        coroutineScope {
            val repo = catalog()
            val cardedDeferred = async { repo.infoCardObjectIds() }
            val pinnedBodyId = pinnedBody?.let { SolarSystemIds.idFor(it) }
            val layerDeferreds =
                CATALOG_LAYER_KINDS.map { (layerId, kind) ->
                    async {
                        if (!settings.layerEnabled(layerId).first()) {
                            emptyList()
                        } else {
                            repo.layerObjects(kind, locale.value).first()
                        }
                    }
                }
            val showerDeferred =
                async {
                    if (!settings.layerEnabled(MeteorShowerLayer.LAYER_ID).first()) {
                        emptyList()
                    } else {
                        val today = utcMonthDay(now())
                        repo.meteorShowers(locale.value).first().filter { it.isActiveOn(today) }
                    }
                }
            val solarSystemDeferred =
                async {
                    if (!settings.layerEnabled(SolarSystemLayer.LAYER_ID).first()) {
                        emptyList()
                    } else {
                        val time = now()
                        // Topocentric (D54) so the tap target sits where the layer draws it.
                        val observer = location()
                        SolarSystemBody.entries.filter { it != SolarSystemBody.EARTH }.map { body ->
                            TapCandidate(
                                SolarSystemIds.idFor(body),
                                ephemeris
                                    .topocentricPosition(body, time, observer)
                                    .toGeocentricVector(),
                            ) to ephemeris.magnitude(body, time)
                        }.filterNot { (candidate, magnitude) ->
                            candidate.id != pinnedBodyId &&
                                HiddenObjects.isMagnitudeHidden(
                                    magnitude,
                                    HorizonDimming.limit(limit, candidate.direction, zenith),
                                )
                        }
                            .map { it.first }
                    }
                }
            val carded = cardedDeferred.await()
            val labelMagnitudeLimit = LabelDeclutterer.magnitudeThreshold(fovDeg)
            val catalogCandidates =
                layerDeferreds.awaitAll().flatten()
                    .filter { it.id in carded || CatalogLayers.isLabeled(it, labelMagnitudeLimit) }
                    // Stars and deep-sky objects past the limit are hidden or fading out, so
                    // their patch of sky finds nothing.
                    .mapNotNull {
                        val direction = it.position.toGeocentricVector()
                        val hidden =
                            HiddenObjects.isHidden(
                                it.layerKind,
                                it.magnitude,
                                HorizonDimming.limit(limit, direction, zenith),
                                it.sizeArcmin,
                            )
                        if (hidden) null else TapCandidate(it.id, direction, it.id in carded)
                    }
            val showerCandidates =
                showerDeferred.await().map {
                    TapCandidate(it.id, it.radiant.toGeocentricVector(), it.id in carded)
                }
            val satelliteCandidates =
                satellites().map { TapCandidate(it.info.id, it.position.toGeocentricVector()) }
            // A hidden object is drawn only as the pin, so the pin is tappable then. Otherwise the
            // object's own catalog candidate already is.
            val pinId = pinned?.id
            val pinCandidates =
                if (pinned != null && pinId != null &&
                    HiddenObjects.isHidden(
                        pinned.layerKind,
                        pinned.magnitude,
                        HorizonDimming.limit(limit, pinned.direction, zenith),
                        pinned.sizeArcmin,
                    )
                ) {
                    listOf(TapCandidate(pinId, pinned.direction, pinId in carded))
                } else {
                    emptyList()
                }
            catalogCandidates + showerCandidates + solarSystemDeferred.await() +
                satelliteCandidates + pinCandidates + milkyWayCandidates(limit, carded, overCamera)
        }

    /** One candidate per Milky Way name, while the layer draws them. */
    private suspend fun milkyWayCandidates(
        limit: Double?,
        carded: Set<CelestialObjectId>,
        overCamera: Boolean,
    ): List<TapCandidate> {
        val drawn =
            milkyWayEnabled &&
                !overCamera &&
                LayerRegistry.layerEnabled(settings, MilkyWayLayer.LAYER_ID).first() &&
                LayerRegistry.labelsEnabled(settings, MilkyWayLayer.LAYER_ID).first() &&
                MilkyWayLayer.namesDrawn(
                    MilkyWayLayer.opacity(limit),
                    MilkyWayLayer.name(catalog(), locale.value),
                )
        if (!drawn) return emptyList()
        val id = MilkyWayBand.OBJECT_ID
        return MilkyWayBand.LABEL_DIRECTIONS.map { TapCandidate(id, it, id in carded) }
    }

    /**
     * [id]'s card content in the current locale. A satellite's card is synthesized from its live
     * element set, with any catalog row for it supplying the prose and image. See [SatelliteIds].
     */
    private suspend fun cardFor(id: CelestialObjectId): ObjectInfo? {
        if (SatelliteIds.noradIdFor(id) == null) return catalog().objectInfo(id, locale.value)
        val live = satellites().firstOrNull { it.info.id == id }?.info ?: return null
        return SatelliteIds.withCatalogContent(live, catalog().objectInfo(id, locale.value))
    }

    // A language switch recreates the activity but not this view model, so a card left open
    // across one would keep the language it was opened in: look it up again in the new locale.
    // Last in the class body so every property it touches is initialized before it runs.
    init {
        viewModelScope.launch {
            locale.drop(1).collect {
                val open = _card.value ?: return@collect
                // The re-read suspends, so the user may have dismissed the card or opened a
                // different one meanwhile; reopening then would resurrect what they closed.
                cardFor(open.id)?.let { if (_card.value?.id == open.id) openCard(it) }
            }
        }
    }

    private companion object {
        // The card keeps its sources' order (soonest first) rather than the widget's ranking.
        const val UNRANKED = 0.0
        const val SHOWER_ID_PREFIX = "shower/"

        // Long enough to cover a closing tap's tail or a quick second tap.
        val DISMISS_TAP_GUARD = 400.milliseconds
        val MOON_ID: CelestialObjectId = SolarSystemIds.idFor(SolarSystemBody.MOON)
        val CATALOG_LAYER_KINDS: List<Pair<LayerId, LayerKind>> =
            listOf(
                CatalogLayers.STARS_LAYER_ID to LayerKind.STARS,
                CatalogLayers.DEEP_SKY_LAYER_ID to LayerKind.DEEP_SKY,
                CatalogLayers.CONSTELLATIONS_LAYER_ID to LayerKind.CONSTELLATIONS,
            )
    }
}
