/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.search

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.FakeAnalytics
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SkyModel
import com.google.android.stardroid.astronomy.SkyTime
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.Tle
import com.google.android.stardroid.astronomy.anchor
import com.google.android.stardroid.astronomy.meanSiderealTimeDeg
import com.google.android.stardroid.catalog.CatalogObject
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.Figure
import com.google.android.stardroid.catalog.GalleryItem
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.SatelliteIds
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.data.satellites.ElementFreshness
import com.google.android.stardroid.layers.CatalogLayers
import com.google.android.stardroid.layers.SatelliteLayer
import com.google.android.stardroid.layers.SolarSystemLayer
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.satellites.SatelliteUiStatus
import com.google.android.stardroid.satellites.TrackedSatellite
import com.google.android.stardroid.search.FakeSearchEntryStore
import com.google.android.stardroid.search.RECENT_SEARCHES_LIMIT
import com.google.android.stardroid.search.SearchEntry
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.SearchPin
import com.google.android.stardroid.settings.SkyCheck
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val testScope = TestScope(dispatcher)
    private val repository = FakeSearchRepository()
    private val settings = FakeSettings()
    private val timeSource = TestTimeSource()

    // The clock bus, as `TimeController.skyTimes` replays its latest tick.
    private val clock = MutableStateFlow(SkyTime(NOW))

    private val locations = MutableStateFlow(TEST_OBSERVER)

    private class FakeSearchRepository : CatalogRepository {
        var hits = listOf<SearchHit>()
        val infos = mutableMapOf<CelestialObjectId, ObjectInfo>()
        var lastPrefix: String? = null
        var searchCount = 0

        /** Overrides [hits] when set, so a test can vary the results by locale. */
        var hitsFor: ((LocaleSpec) -> List<SearchHit>)? = null

        /** Set to simulate a Room/SQLite failure (issue #1003) instead of returning [hits]. */
        var throwOnSearch: (() -> Throwable)? = null

        val layers = mutableMapOf<LayerKind, List<CatalogObject>>()

        override fun layerObjects(
            kind: LayerKind,
            locale: LocaleSpec,
        ): Flow<List<CatalogObject>> = flowOf(layers[kind].orEmpty())

        override fun figures(
            kind: LayerKind,
            culture: String,
        ): Flow<List<Figure>> = emptyFlow()

        override suspend fun searchByPrefix(
            prefix: String,
            locale: LocaleSpec,
            limit: Int,
        ): List<SearchHit> {
            lastPrefix = prefix
            searchCount++
            throwOnSearch?.let { throw it() }
            return (hitsFor?.invoke(locale) ?: hits)
                .filter { it.name.startsWith(prefix, ignoreCase = true) }
        }

        override suspend fun didYouMean(
            query: String,
            locale: LocaleSpec,
            limit: Int,
        ): List<SearchHit> = emptyList()

        override suspend fun objectInfo(
            id: CelestialObjectId,
            locale: LocaleSpec,
        ): ObjectInfo? = infos[id]

        override suspend fun infoCardObjectIds(): Set<CelestialObjectId> = infos.keys

        override suspend fun extents(): Map<CelestialObjectId, Extent> =
            infos.values
                .mapNotNull { info -> info.extent?.let { info.id to it } }
                .toMap()

        var showers = listOf<MeteorShower>()

        override fun meteorShowers(locale: LocaleSpec): Flow<List<MeteorShower>> = flowOf(showers)

        override suspend fun galleryItems(locale: LocaleSpec): List<GalleryItem> = emptyList()

        override suspend fun featuredCandidates(locale: LocaleSpec): List<FeaturedCandidate> =
            emptyList()
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val createdViewModels = mutableListOf<SearchViewModel>()

    private val analytics = FakeAnalytics()

    private var manualMode = false

    private var trackedSatellites = listOf<TrackedSatellite>()
    private var satelliteLookups = 0

    private var aliases = mapOf(25544 to listOf("International Space Station"))

    private var satelliteFailure: (() -> Throwable)? = null

    private var passes = listOf<SatellitePass>()

    // No limit unless a test sets one, as when Faintest object is off.
    private var skyLimit: Double? = null

    private val locale = MutableStateFlow(LocaleSpec("en"))

    private val searchPin = SearchPin()

    private val recentSearches = FakeSearchEntryStore(RECENT_SEARCHES_LIMIT)

    private val savedObjects = FakeSearchEntryStore()

    private var catalogFailure: (() -> Throwable)? = null

    private var satellitesFlag = false

    private var milkyWayFlag = true

    private var tonightPassList = listOf<SatellitePass>()

    private val satelliteStatus = MutableStateFlow<SatelliteUiStatus?>(null)

    private var stationNamesFail = false

    private val stationNames =
        mapOf(
            SatelliteLayer.ISS_NORAD_ID to listOf("International Space Station", "ISS"),
            SatelliteLayer.TIANGONG_NORAD_ID to listOf("Tiangong Space Station", "CSS"),
        )

    private fun viewModel(skyTimes: Flow<SkyTime> = clock): SearchViewModel =
        SearchViewModel(
            catalog = {
                catalogFailure?.let { throw it() }
                repository
            },
            locale = locale,
            ephemeris = KeplerianEphemeris,
            now = { NOW },
            skyTimes = skyTimes,
            skyNow = { clock.value },
            locations = locations,
            settings = settings,
            logError = { _, _ -> },
            analytics = analytics,
            isManualMode = { manualMode },
            milkyWayEnabled = { milkyWayFlag },
            searchPin = searchPin,
            timeSource = timeSource,
            satelliteAliases = { aliases[it].orEmpty() },
            satellites = {
                satelliteLookups++
                satelliteFailure?.let { throw it() }
                trackedSatellites
            },
            satellitePasses = { passes },
            limitsToward = { _, _ -> { skyLimit } },
            recentSearches = recentSearches,
            savedObjects = savedObjects,
            satellitesEnabled = { satellitesFlag },
            tonightPasses = { tonightPassList },
            satelliteStatus = satelliteStatus,
            stationNames = {
                if (stationNamesFail) error("no resources")
                stationNames[it].orEmpty()
            },
            zone = { TimeZone.UTC },
            computeContext = EmptyCoroutineContext,
        ).also { createdViewModels += it }

    private fun SearchViewModel.hits() = results.value.rows.map { it.hit }

    /** Types [query] and waits out the debounce, with the results collected. */
    private fun TestScope.search(
        vm: SearchViewModel,
        query: String,
    ): SearchResults {
        backgroundScope.launch { vm.results.collect {} }
        runCurrent()
        vm.setQuery(query)
        advanceTimeBy(debounceSettle)
        runCurrent()
        return vm.results.value
    }

    @Test
    fun `a result says whether it can be seen at the map's time`() =
        testScope.runCurrentTest {
            // On the meridian, 10° north of the zenith for an observer at (0, 0): up, high.
            val up = SIRIUS_HIT.copy(position = RaDec(MERIDIAN_RA, 10.0))
            // Twelve hours round: under the observer's feet, rising in about six hours.
            val down =
                SIRIUS_HIT.copy(
                    id = CelestialObjectId("star/down"),
                    name = "Siriusdown",
                    position = RaDec(MERIDIAN_RA + 180.0, 0.0),
                )
            repository.hits = listOf(up, down)
            val results = search(viewModel(), "sir")

            assertThat(results.query).isEqualTo("sir")
            assertThat(results.at).isEqualTo(NOW)
            assertThat(results.rows.map { it.visibility })
                .containsExactly(
                    Visibility.Up(SkyCheck.Compass.NORTH, Visibility.Height.OVERHEAD),
                    SearchVisibility.of({ down.position!! }, NOW, LatLong(0.0, 0.0)),
                ).inOrder()
            assertThat(results.rows[1].visibility).isInstanceOf(Visibility.Rises::class)
        }

    @Test
    fun `an up star past the sky's limit is too faint - a bright one is not`() =
        testScope.runCurrentTest {
            val faint =
                SIRIUS_HIT.copy(
                    position = RaDec(MERIDIAN_RA, 10.0),
                    layerKind = LayerKind.STARS,
                    magnitude = 5.0,
                )
            val bright =
                faint.copy(id = CelestialObjectId("star/bright"), name = "Sirib", magnitude = 1.0)
            repository.hits = listOf(faint, bright)
            skyLimit = 3.5

            val results = search(viewModel(), "sir")

            assertThat(results.rows[0].visibility).isEqualTo(Visibility.TooFaint)
            assertThat(results.rows[1].visibility).isInstanceOf(Visibility.Up::class)
        }

    @Test
    fun `a satellite result says when it next passes`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val start = NOW + 2.hours
            passes =
                listOf(
                    SatellitePass(
                        satelliteName = "ISS (ZARYA)",
                        noradId = 25544,
                        start = start,
                        culmination = start + 3.minutes,
                        end = start + 6.minutes,
                        maxAltitudeDeg = 60.0,
                        startAzimuthDeg = 300.0,
                        endAzimuthDeg = 120.0,
                        peakMagnitude = -3.0,
                        shadowEntry = null,
                    ),
                )

            val results = search(viewModel(), "iss")

            assertThat(results.rows.single().visibility)
                .isEqualTo(Visibility.Passes(start, withinDay = true))
        }

    @Test
    fun `Earth has no visibility line`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SearchHit(SolarSystemIds.EARTH_ID, "Earth", null, null, null))
            val results = search(viewModel(), "ear")
            assertThat(results.rows.single().visibility).isNull()
        }

    @Test
    fun `typed coordinates become a result with the named objects near them - nearest first`() =
        testScope.runCurrentTest {
            val target = RaDec(83.8, -5.4)
            val m42 = catalogObject("dso/m42", LayerKind.DEEP_SKY, RaDec(83.82, -5.39))
            val hatysa = catalogObject("star/hatysa", LayerKind.STARS, RaDec(83.86, -5.91))
            val far = catalogObject("star/far", LayerKind.STARS, RaDec(100.0, -5.4))
            val nameless =
                catalogObject("star/j053512", LayerKind.STARS, RaDec(83.8, -5.4)).copy(name = "")
            repository.layers[LayerKind.DEEP_SKY] = listOf(m42)
            repository.layers[LayerKind.STARS] = listOf(far, hatysa, nameless)
            for (obj in listOf(m42, hatysa, far)) {
                repository.infos[obj.id] =
                    starInfo(obj.id, obj.layerKind, 4.0)
                        .copy(name = obj.name, position = obj.position)
            }

            val results = search(viewModel(), "5h35m12s -5 24")

            val coordinates = results.coordinates!!
            assertThat(coordinates.raDec.raDeg).isWithin(0.01).of(target.raDeg)
            assertThat(coordinates.label).isEqualTo(SearchViewModel.formatRaDec(coordinates.raDec))
            assertThat(results.rows).isEmpty()
            assertThat(
                results.nearThere.map { it.hit.id },
            ).containsExactly(m42.id, hatysa.id).inOrder()
            assertThat(results.nearThere[0].separationDeg!!).isWithin(0.05).of(0.02)
            assertThat(results.nearThere[0].hit.layerKind).isEqualTo(LayerKind.DEEP_SKY)
        }

    @Test
    fun `picking in the search view logs where - elsewhere logs no source`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(SIRIUS_HIT, SearchSource.TYPED)
            runCurrent()
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_SOURCE, AnalyticsEvents.SEARCH_SOURCE_TYPED)

            analytics.events.clear()
            vm.select(SIRIUS_HIT)
            runCurrent()
            assertThat(analytics.events[0].params).doesNotContainKey(AnalyticsEvents.SEARCH_SOURCE)
        }

    @Test
    fun `picking typed coordinates logs the source too`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.selectCoordinates(RaDec(83.8, -5.4), SearchSource.TYPED)
            runCurrent()
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_SOURCE, AnalyticsEvents.SEARCH_SOURCE_TYPED)
            assertThat(
                vm.target.value?.name,
            ).isEqualTo(SearchViewModel.formatRaDec(RaDec(83.8, -5.4)))
        }

    @Test
    fun `the keyboard's search action passes its source through`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT)
            val vm = viewModel()
            vm.setQuery("Sirius")
            vm.submit(SearchSource.TYPED)
            runCurrent()
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_SOURCE, AnalyticsEvents.SEARCH_SOURCE_TYPED)
        }

    @Test
    fun `results track the query`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT, JUPITER_HIT)
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            runCurrent()

            vm.setQuery("sir")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.hits()).containsExactly(SIRIUS_HIT)

            // Clearing skips the debounce: emptying the field blanks the list at once.
            vm.setQuery("")
            runCurrent()
            assertThat(vm.hits()).isEmpty()
        }

    @Test
    fun `results re-run in the new language when the app language changes`() =
        testScope.runCurrentTest {
            val spanish = SIRIUS_HIT.copy(name = "Sirio")
            repository.hitsFor = { if (it.tag == "es") listOf(spanish) else listOf(SIRIUS_HIT) }
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            runCurrent()

            vm.setQuery("sir")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.hits()).containsExactly(SIRIUS_HIT)

            // The view model outlives the activity recreation a language switch triggers.
            locale.value = LocaleSpec("es")
            advanceTimeBy(debounceSettle)
            runCurrent()

            assertThat(vm.hits()).containsExactly(spanish)
        }

    @Test
    fun `typing a word issues one search - not one per keystroke`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT, JUPITER_HIT)
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            runCurrent()
            repository.searchCount = 0

            for (prefix in listOf("s", "si", "sir", "siri", "siriu", "sirius")) {
                vm.setQuery(prefix)
                // Faster than the debounce window, i.e. an ordinary typing cadence.
                advanceTimeBy(40)
                runCurrent()
            }
            assertThat(repository.searchCount).isEqualTo(0)

            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(repository.searchCount).isEqualTo(1)
            assertThat(repository.lastPrefix).isEqualTo("sirius")
            assertThat(vm.hits()).containsExactly(SIRIUS_HIT)
        }

    @Test
    fun `selecting a positioned hit snapshots its direction and search FOV`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()

            val target = vm.target.value!!
            assertThat(target.name).isEqualTo("Sirius")
            assertThat(
                target.direction.distanceTo(SIRIUS_POSITION.toGeocentricVector()),
            ).isLessThan(TOL)
            assertThat(target.fovDeg).isEqualTo(20.0)
        }

    @Test
    fun `searching for a star pins it so the map can draw it past the limit`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] =
                starInfo(SIRIUS_HIT.id, LayerKind.STARS, magnitude = 7.5)
            val vm = viewModel()

            vm.select(SIRIUS_HIT)
            runCurrent()

            val pinned = searchPin.pinned.value!!
            assertThat(pinned.name).isEqualTo("Sirius")
            assertThat(pinned.magnitude).isEqualTo(7.5)
            assertThat(pinned.direction).isEqualTo(vm.target.value!!.direction)
        }

    @Test
    fun `the pin carries the star colour and clearing the view model drops it`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] =
                starInfo(SIRIUS_HIT.id, LayerKind.STARS, magnitude = 7.5).copy(colorIndex = 1.4)
            val store = ViewModelStore()
            val vm =
                ViewModelProvider.create(
                    store,
                    viewModelFactory { initializer { viewModel() } },
                )[SearchViewModel::class]
            vm.select(SIRIUS_HIT)
            runCurrent()
            assertThat(searchPin.pinned.value!!.colorIndex).isEqualTo(1.4)

            store.clear()

            assertThat(searchPin.pinned.value).isNull()
        }

    @Test
    fun `cancelling the search or searching for a non-star clears the pin`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] =
                starInfo(SIRIUS_HIT.id, LayerKind.STARS, magnitude = 7.5)
            repository.infos[IO_ID] = starInfo(IO_ID, LayerKind.CONSTELLATIONS, magnitude = 7.5)
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()
            vm.cancelSearch()
            assertThat(searchPin.pinned.value).isNull()

            vm.select(SIRIUS_HIT)
            runCurrent()
            vm.select(SIRIUS_HIT.copy(id = IO_ID))
            runCurrent()
            assertThat(searchPin.pinned.value).isNull()
        }

    @Test
    fun `searching for a deep-sky object pins it and a planet pins its body`() =
        testScope.runCurrentTest {
            repository.infos[IO_ID] = starInfo(IO_ID, LayerKind.DEEP_SKY, magnitude = 11.0)
            val vm = viewModel()
            vm.select(SIRIUS_HIT.copy(id = IO_ID))
            runCurrent()
            assertThat(searchPin.pinned.value?.layerKind).isEqualTo(LayerKind.DEEP_SKY)
            assertThat(searchPin.body.value).isNull()

            vm.select(JUPITER_HIT)
            runCurrent()
            assertThat(searchPin.pinned.value).isNull()
            assertThat(searchPin.body.value).isEqualTo(SolarSystemBody.JUPITER)
        }

    @Test
    fun `satellites are found by name word and alias even though they are not in the catalog`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            runCurrent()

            for (query in listOf("iss", "ISS (Z", "zarya", "international sp", "space stat")) {
                vm.setQuery(query)
                advanceTimeBy(debounceSettle)
                runCurrent()
                assertThat(vm.hits().map { it.name }).containsExactly("ISS (ZARYA)")
            }

            vm.setQuery("tian")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.hits()).isEmpty()
        }

    @Test
    fun `selecting a satellite aims at its fresh position and re-enables its layer`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            settings.setLayerEnabled(SatelliteLayer.LAYER_ID, enabled = false)
            val vm = viewModel()
            val stale = ISS_HIT.copy(position = RaDec(0.0, 0.0))
            vm.select(stale)
            runCurrent()

            val target = vm.target.value!!
            assertThat(target.name).isEqualTo("ISS (ZARYA)")
            assertThat(
                target.direction.distanceTo(ISS_POSITION.toGeocentricVector()),
            ).isLessThan(TOL)
            assertThat(settings.layerEnabled(SatelliteLayer.LAYER_ID).first()).isTrue()
            // Live satellites have no catalog row, but their card still opens.
            assertThat(repository.infos).doesNotContainKey(ISS_HIT.id)
            assertThat(target.objectId).isEqualTo(ISS_HIT.id)
        }

    @Test
    fun `a selected satellite target follows the satellite until the search is cancelled`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val vm = viewModel()
            vm.select(ISS_HIT)
            runCurrent()

            val moved = RaDec(250.0, 10.0)
            trackedSatellites = listOf(ISS.copy(position = moved))
            advanceTimeBy(2_000)
            assertThat(
                vm.target.value!!.direction.distanceTo(moved.toGeocentricVector()),
            ).isLessThan(TOL)

            vm.cancelSearch()
            val lookups = satelliteLookups
            advanceTimeBy(5_000)
            assertThat(satelliteLookups).isEqualTo(lookups)
            assertThat(vm.target.value).isNull()
        }

    @Test
    fun `replacing a satellite target with a star stops tracking`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val vm = viewModel()
            vm.select(ISS_HIT)
            runCurrent()
            vm.select(SIRIUS_HIT)
            runCurrent()
            val lookups = satelliteLookups
            advanceTimeBy(5_000)
            assertThat(satelliteLookups).isEqualTo(lookups)
            assertThat(vm.target.value!!.trackedId).isNull()
        }

    @Test
    fun `a star target stays a static snapshot`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()
            val before = vm.target.value
            advanceTimeBy(5_000)
            assertThat(vm.target.value).isEqualTo(before)
            assertThat(before!!.trackedId).isNull()
        }

    @Test
    fun `selecting a satellite that is no longer tracked falls back to the hit position`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(ISS_HIT)
            runCurrent()

            val target = vm.target.value!!
            assertThat(
                target.direction.distanceTo(ISS_POSITION.toGeocentricVector()),
            ).isLessThan(TOL)
        }

    @Test
    fun `a failing satellite lookup does not blank catalog results or crash select`() =
        testScope.runCurrentTest {
            repository.hits = listOf(ISS_LIKE_HIT)
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            runCurrent()
            satelliteFailure = { IllegalStateException("boom") }

            vm.setQuery("iss")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.hits()).containsExactly(ISS_LIKE_HIT)

            vm.select(ISS_HIT)
            runCurrent()
            assertThat(vm.target.value).isNotNull()
        }

    @Test
    fun `submitting a satellite name selects the sole hit`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val vm = viewModel()
            vm.setQuery("iss")
            vm.submit()
            runCurrent()

            assertThat(vm.target.value?.name).isEqualTo("ISS (ZARYA)")
        }

    @Test
    fun `satellite aliases come from the injected localized provider`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            aliases = mapOf(25544 to listOf("Estación Espacial Internacional"))
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            runCurrent()

            vm.setQuery("estación esp")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.hits().map { it.name }).containsExactly("ISS (ZARYA)")

            vm.setQuery("international")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.hits()).isEmpty()
        }

    @Test
    fun `a separator-only query matches no satellite`() {
        for (q in listOf("(", ")", "-", "( )")) {
            assertThat(SearchViewModel.matchesWordPrefix("ISS (ZARYA)", q)).isFalse()
        }
    }

    @Test
    fun `an engaged search logs the query and the lock with the frame mode`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT)
            manualMode = true
            val vm = viewModel()
            vm.setQuery("sir")
            vm.select(SIRIUS_HIT)
            runCurrent()

            assertThat(analytics.eventNames())
                .containsExactly(
                    AnalyticsEvents.SEARCH_EVENT,
                    AnalyticsEvents.OBJECT_LOCKED_EVENT,
                ).inOrder()
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_TERM, "sirius")
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_QUERY, "sir")
            assertThat(analytics.events[1].params)
                .containsEntry(
                    AnalyticsEvents.OBJECT_LOCKED_MODE,
                    AnalyticsEvents.OBJECT_LOCKED_MODE_MANUAL,
                )
        }

    @Test
    fun `reaching the target logs once per search with the seconds since the pick`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT)
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()
            timeSource += 7.seconds + 600.milliseconds
            vm.targetReached()
            // Looking away and landing again is the same search.
            timeSource += 3.seconds
            vm.targetReached()

            val reached =
                analytics.events.filter {
                    it.name == AnalyticsEvents.SEARCH_TARGET_REACHED_EVENT
                }
            assertThat(reached).hasSize(1)
            assertThat(reached[0].params)
                .containsExactly(
                    AnalyticsEvents.OBJECT_LOCKED_NAME,
                    "Sirius",
                    AnalyticsEvents.OBJECT_LOCKED_MODE,
                    AnalyticsEvents.OBJECT_LOCKED_MODE_AUTO,
                    AnalyticsEvents.SEARCH_TARGET_REACHED_SECONDS,
                    "7",
                )

            // A new search counts again, timed from its own pick.
            val firstSession = vm.target.value!!.session
            manualMode = true
            vm.select(SIRIUS_HIT)
            runCurrent()
            assertThat(vm.target.value!!.session).isNotEqualTo(firstSession)
            timeSource += 2.seconds
            vm.targetReached()
            val again =
                analytics.events.filter {
                    it.name == AnalyticsEvents.SEARCH_TARGET_REACHED_EVENT
                }
            assertThat(again).hasSize(2)
            assertThat(again[1].params)
                .containsEntry(AnalyticsEvents.SEARCH_TARGET_REACHED_SECONDS, "2")
            assertThat(again[1].params)
                .containsEntry(
                    AnalyticsEvents.OBJECT_LOCKED_MODE,
                    AnalyticsEvents.OBJECT_LOCKED_MODE_MANUAL,
                )
        }

    @Test
    fun `reaching nothing logs nothing`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT)
            val vm = viewModel()
            vm.targetReached()
            vm.select(SIRIUS_HIT)
            runCurrent()
            vm.cancelSearch()
            vm.targetReached()

            assertThat(analytics.eventNames())
                .doesNotContain(AnalyticsEvents.SEARCH_TARGET_REACHED_EVENT)
        }

    @Test
    fun `haptic feedback follows the setting`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            runCurrent()
            assertThat(vm.hapticFeedback.value).isTrue()
            settings.setHapticFeedback(false)
            runCurrent()
            assertThat(vm.hapticFeedback.value).isFalse()
        }

    @Test
    fun `picking Earth says so instead of failing`() =
        testScope.runCurrentTest {
            val earth = SearchHit(SolarSystemIds.EARTH_ID, "Earth", null, null, null)
            repository.hits = listOf(earth)
            val vm = viewModel()
            vm.setQuery("earth")
            vm.submit()
            runCurrent()

            assertThat(vm.standingOnEarth.value).isTrue()
            assertThat(vm.noResults.value).isFalse()
            assertThat(vm.target.value).isNull()
            assertThat(analytics.eventNames()).isEmpty()

            vm.setQuery("mars")
            assertThat(vm.standingOnEarth.value).isFalse()
        }

    @Test
    fun `a typed query is normalised in search query on success`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT)
            val vm = viewModel()
            vm.setQuery("  SIR  ")
            vm.select(SIRIUS_HIT)
            runCurrent()

            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_QUERY, "sir")
        }

    @Test
    fun `a tap through with no typed query logs an empty search query`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT)
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()

            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_TERM, "sirius")
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_QUERY, "")
        }

    @Test
    fun `a failed search term is normalised before logging`() =
        testScope.runCurrentTest {
            repository.hits = emptyList()
            val vm = viewModel()
            vm.setQuery("  TON   618 ")
            vm.submit()
            runCurrent()

            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_TERM, "ton 618")
        }

    @Test
    fun `a submit with no hits logs the failure`() =
        testScope.runCurrentTest {
            repository.hits = emptyList()
            val vm = viewModel()
            vm.setQuery("xyzzy")
            vm.submit()
            runCurrent()

            assertThat(vm.noResults.value).isTrue()
            assertThat(analytics.eventNames())
                .containsExactly(AnalyticsEvents.SEARCH_FAILED_EVENT)
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_TERM, "xyzzy")
            assertThat(analytics.events[0].params)
                .containsEntry(
                    AnalyticsEvents.SEARCH_FAIL_REASON,
                    AnalyticsEvents.SEARCH_FAIL_NO_HITS,
                )
        }

    @Test
    fun `a catalog exception while typing is caught - not thrown`() =
        testScope.runCurrentTest {
            repository.throwOnSearch = { IllegalStateException("boom") }
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            runCurrent()

            vm.setQuery("sir")
            advanceTimeBy(debounceSettle)
            runCurrent()

            assertThat(vm.hits()).isEmpty()
            assertThat(analytics.eventNames())
                .containsExactly(AnalyticsEvents.SEARCH_QUERY_ERROR_EVENT)
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_QUERY_ERROR_TYPE, "IllegalStateException")
        }

    @Test
    fun `a catalog exception on submit reports no results instead of crashing`() =
        testScope.runCurrentTest {
            repository.throwOnSearch = { IllegalStateException("boom") }
            val vm = viewModel()
            vm.setQuery("sir")
            vm.submit()
            runCurrent()

            assertThat(vm.target.value).isNull()
            assertThat(vm.noResults.value).isTrue()
            // The caught exception yields an empty hit list, which submit() then reports as an
            // ordinary no-results failure on top of the error event — the user sees one dialog,
            // not a crash, but two signals reach analytics.
            assertThat(analytics.eventNames())
                .containsExactly(
                    AnalyticsEvents.SEARCH_QUERY_ERROR_EVENT,
                    AnalyticsEvents.SEARCH_FAILED_EVENT,
                ).inOrder()
        }

    @Test
    fun `a planet hit resolves through the ephemeris at the shared clock`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(JUPITER_HIT)
            runCurrent()

            val expected =
                KeplerianEphemeris
                    .geocentricPosition(SolarSystemBody.JUPITER, NOW)
                    .toGeocentricVector()
            assertThat(vm.target.value!!.direction.distanceTo(expected)).isLessThan(TOL)
        }

    @Test
    fun `a planet target follows the clock as time travels`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(JUPITER_HIT)
            runCurrent()
            val session = vm.target.value!!.session

            val travelled = NOW - 37.days
            clock.value = SkyTime(travelled)
            runCurrent()

            val expected =
                KeplerianEphemeris
                    .geocentricPosition(SolarSystemBody.JUPITER, travelled)
                    .toGeocentricVector()
            val target = vm.target.value!!
            assertThat(target.direction.distanceTo(expected)).isLessThan(TOL)
            // The same search, so the map isn't re-aimed.
            assertThat(target.session).isEqualTo(session)
        }

    @Test
    fun `a card-only moon follows its parent planet as time travels`() =
        testScope.runCurrentTest {
            repository.infos[IO_HIT.id] =
                objectInfo(IO_HIT.id, parent = CelestialObjectId("planet/jupiter"))
            val vm = viewModel()
            vm.select(IO_HIT)
            runCurrent()

            val travelled = NOW + 90.days
            clock.value = SkyTime(travelled)
            runCurrent()

            val expected =
                KeplerianEphemeris
                    .geocentricPosition(SolarSystemBody.JUPITER, travelled)
                    .toGeocentricVector()
            assertThat(vm.target.value!!.direction.distanceTo(expected)).isLessThan(TOL)
        }

    @Test
    fun `the Moon target follows the sky's gliding time in whole-day playback`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(MOON_HIT)
            runCurrent()

            val shown = NOW + 10.days
            val sky = midGlide(shown)
            clock.value = sky
            runCurrent()

            val direction = vm.target.value!!.direction
            assertThat(direction.distanceTo(moonAsDrawn(sky))).isLessThan(TOL)
            // Not stepping with the time on screen, as before...
            assertThat(direction.distanceTo(moonAt(shown, TEST_OBSERVER))).isGreaterThan(0.01)
            // ...and the parallax is for the held rotation, not the real observer.
            assertThat(direction.distanceTo(moonAt(sky.instant, TEST_OBSERVER)))
                .isGreaterThan(1e-3)
        }

    @Test
    fun `a Moon search made mid-glide aims at the Moon as drawn`() =
        testScope.runCurrentTest {
            val sky = midGlide(NOW + 10.days)
            clock.value = sky
            // No ticks, so only the activation's own direction is seen.
            val vm = viewModel(skyTimes = emptyFlow())
            vm.select(MOON_HIT)
            runCurrent()

            assertThat(vm.target.value!!.direction.distanceTo(moonAsDrawn(sky))).isLessThan(TOL)
        }

    @Test
    fun `a Moon target moves with the observer while the clock stands still`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(MOON_HIT)
            runCurrent()

            locations.value = SOUTH
            runCurrent()

            val direction = vm.target.value!!.direction
            assertThat(direction.distanceTo(moonAt(NOW, SOUTH))).isLessThan(TOL)
            assertThat(direction.distanceTo(moonAt(NOW, TEST_OBSERVER))).isGreaterThan(1e-3)
        }

    // The screen shows the whole day, the sky is 8 h past it.
    private fun midGlide(shown: Instant) = SkyTime.holdingTimeOfDay(shown, shown + 8.hours)

    private fun moonAsDrawn(sky: SkyTime) = moonAt(sky.instant, sky.observerFor(TEST_OBSERVER))

    private fun moonAt(
        time: Instant,
        observer: LatLong,
    ) = KeplerianEphemeris
        .topocentricPosition(SolarSystemBody.MOON, time, observer)
        .toGeocentricVector()

    @Test
    fun `a planet target stops following the clock once replaced`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(JUPITER_HIT)
            runCurrent()
            vm.select(SIRIUS_HIT)
            runCurrent()
            val star = vm.target.value

            clock.value = SkyTime(NOW + 90.days)
            runCurrent()

            assertThat(vm.target.value).isEqualTo(star)
            assertThat(star!!.body).isNull()
        }

    @Test
    fun `a cancelled planet search stops following the clock`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(JUPITER_HIT)
            runCurrent()
            vm.cancelSearch()

            clock.value = SkyTime(NOW + 90.days)
            runCurrent()

            assertThat(vm.target.value).isNull()
        }

    @Test
    fun `a satellite target is not moved by the clock`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val vm = viewModel()
            vm.selectById(ISS_HIT.id)
            runCurrent()
            val before = vm.target.value

            clock.value = SkyTime(NOW + 90.days)
            runCurrent()

            assertThat(before!!.body).isNull()
            assertThat(vm.target.value).isEqualTo(before)
        }

    @Test
    fun `a band target aims at its anchor - not its catalog position`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)

            val target = vm.target.value!!
            assertThat(target.direction.distanceTo(bandAnchor(NOW))).isLessThan(TOL)
            assertThat(target.direction.distanceTo(GALACTIC_CENTRE.toGeocentricVector()))
                .isGreaterThan(0.1)
            assertThat(target.fovDeg).isEqualTo(90.0)
            assertThat(target.objectId).isEqualTo(MILKY_WAY_HIT.id)
        }

    @Test
    fun `a band's brightness profile reaches the anchor`() =
        testScope.runCurrentTest {
            val profile = List(72) { if (it == 16) 1.0 else 0.01 }
            val vm = viewModel()
            selectBand(vm, profile)

            val direction = vm.target.value!!.direction
            assertThat(direction.distanceTo(bandAnchor(NOW, profile))).isLessThan(TOL)
            assertThat(direction.distanceTo(bandAnchor(NOW))).isGreaterThan(0.1)
        }

    @Test
    fun `a band target follows the clock across hours`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)
            val session = vm.target.value!!.session
            var previous = vm.target.value!!.direction

            for (later in listOf(NOW + 4.hours, NOW + 9.hours, NOW + 15.hours)) {
                clock.value = SkyTime(later)
                runCurrent()

                val target = vm.target.value!!
                assertThat(target.direction.distanceTo(bandAnchor(later))).isLessThan(TOL)
                assertThat(target.direction.distanceTo(previous)).isGreaterThan(0.01)
                assertThat(target.session).isEqualTo(session)
                previous = target.direction
            }
        }

    @Test
    fun `a band target is not re-emitted while its best stretch stays put`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)
            val emitted = mutableListOf<SearchTarget?>()
            backgroundScope.launch { vm.target.collect { emitted += it } }
            runCurrent()

            clock.value = SkyTime(NOW + 1.seconds)
            runCurrent()

            assertThat(emitted).hasSize(1)
        }

    @Test
    fun `a band target uses the sky's rotation when the time of day is held`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)

            val sky = midGlide(NOW + 10.days)
            clock.value = sky
            runCurrent()

            val direction = vm.target.value!!.direction
            assertThat(direction.distanceTo(bandAnchor(sky.rotation))).isLessThan(TOL)
            assertThat(direction.distanceTo(bandAnchor(sky.instant))).isGreaterThan(0.01)
        }

    @Test
    fun `a band target made mid-glide aims in the drawn horizon`() =
        testScope.runCurrentTest {
            val sky = midGlide(NOW + 10.days)
            clock.value = sky
            // No ticks, so only the activation's own direction is seen.
            val vm = viewModel(skyTimes = emptyFlow())
            selectBand(vm)

            val direction = vm.target.value!!.direction
            assertThat(direction.distanceTo(bandAnchor(sky.rotation))).isLessThan(TOL)
        }

    @Test
    fun `a band target moves with the observer while the clock stands still`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)
            val before = vm.target.value!!.direction

            locations.value = SOUTH
            runCurrent()

            val direction = vm.target.value!!.direction
            assertThat(direction.distanceTo(bandAnchor(NOW, observer = SOUTH))).isLessThan(TOL)
            assertThat(direction.distanceTo(before)).isGreaterThan(0.1)
        }

    @Test
    fun `a band target is not re-emitted when the observer barely moves`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)
            val emitted = mutableListOf<SearchTarget?>()
            backgroundScope.launch { vm.target.collect { emitted += it } }
            runCurrent()

            locations.value = LatLong(0.0001, 0.0)
            runCurrent()

            assertThat(emitted).hasSize(1)
        }

    @Test
    fun `a band's result row says where its anchor is - not its catalog position`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)
            // The galactic centre is under the horizon 12 hours from now.
            val later = NOW + 12.hours
            clock.value = SkyTime(later)
            repository.hits = listOf(MILKY_WAY_HIT)

            val row = search(vm, "milky").rows.single()

            val frame = SkyModel.localFrame(later, TEST_OBSERVER)
            val anchor = anchor(GALACTIC_POLE, null, frame)
            assertThat(row.visibility)
                .isEqualTo(SearchVisibility.ofBand(anchor, later, TEST_OBSERVER))
            assertThat(row.visibility).isInstanceOf(Visibility.Up::class)
        }

    @Test
    fun `replacing or cancelling a band target stops following the clock`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)
            assertThat(clock.subscriptionCount.value).isEqualTo(1)
            vm.select(SIRIUS_HIT)
            runCurrent()
            assertThat(clock.subscriptionCount.value).isEqualTo(0)
            val star = vm.target.value
            clock.value = SkyTime(NOW + 9.hours)
            runCurrent()
            assertThat(vm.target.value).isEqualTo(star)
            assertThat(star!!.extent).isNull()

            selectBand(vm)
            vm.cancelSearch()
            runCurrent()
            assertThat(clock.subscriptionCount.value).isEqualTo(0)
        }

    @Test
    fun `a band target is highlighted on the map and pinned by its extent`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)

            assertThat(vm.target.value!!.highlighted).isTrue()
            val pinned = searchPin.extent.value!!
            assertThat(pinned.id).isEqualTo(MILKY_WAY_HIT.id)
            assertThat(pinned.name).isEqualTo(MILKY_WAY_HIT.name)
            assertThat(pinned.band).isEqualTo(Extent.Band(GALACTIC_POLE, 10.0))
            assertThat(searchPin.pinned.value).isNull()
        }

    @Test
    fun `with the Milky Way experiment off a band keeps the ring and pins nothing`() =
        testScope.runCurrentTest {
            milkyWayFlag = false
            val vm = viewModel()
            selectBand(vm)

            assertThat(vm.target.value!!.highlighted).isFalse()
            assertThat(vm.target.value!!.extent).isNotNull()
            assertThat(searchPin.extent.value).isNull()
        }

    @Test
    fun `a point target is not highlighted and replaces the band pin`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)

            vm.select(SIRIUS_HIT)
            runCurrent()

            assertThat(vm.target.value!!.highlighted).isFalse()
            assertThat(searchPin.extent.value).isNull()
        }

    @Test
    fun `cancelling and typed coordinates clear the band pin`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            selectBand(vm)
            vm.cancelSearch()
            assertThat(searchPin.extent.value).isNull()

            selectBand(vm)
            vm.selectCoordinates(RaDec(10.0, 10.0))
            runCurrent()
            assertThat(searchPin.extent.value).isNull()
        }

    private fun TestScope.selectBand(
        vm: SearchViewModel,
        profile: List<Double>? = null,
    ) {
        repository.infos[MILKY_WAY_HIT.id] =
            objectInfo(MILKY_WAY_HIT.id, parent = null, name = "Milky Way")
                .copy(
                    type = TypeCode("galaxy.spiral"),
                    position = GALACTIC_CENTRE,
                    extent = Extent.Band(GALACTIC_POLE, 10.0, profile),
                )
        vm.select(MILKY_WAY_HIT)
        runCurrent()
    }

    private fun bandAnchor(
        time: Instant,
        profile: List<Double>? = null,
        observer: LatLong = TEST_OBSERVER,
    ) = anchor(
        GALACTIC_POLE,
        profile?.toDoubleArray(),
        SkyModel.localFrame(time, observer),
    ).toGeocentricVector()

    @Test
    fun `a card-only moon resolves to its parent planet's position`() =
        testScope.runCurrentTest {
            repository.infos[IO_HIT.id] =
                objectInfo(IO_HIT.id, parent = CelestialObjectId("planet/jupiter"))
            val vm = viewModel()
            vm.select(IO_HIT)
            runCurrent()

            val expected =
                KeplerianEphemeris
                    .geocentricPosition(SolarSystemBody.JUPITER, NOW)
                    .toGeocentricVector()
            assertThat(vm.target.value!!.name).isEqualTo("Io")
            assertThat(vm.target.value!!.direction.distanceTo(expected)).isLessThan(TOL)
        }

    @Test
    fun `a target carries its catalog id so the search bar can open its card`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] = objectInfo(SIRIUS_HIT.id, parent = null)
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()

            assertThat(vm.target.value!!.objectId).isEqualTo(SIRIUS_HIT.id)
        }

    @Test
    fun `a hit the catalog has no card for carries no card id`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()

            assertThat(vm.target.value!!.objectId).isNull()
        }

    @Test
    fun `a coordinate target has no card`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.setQuery("12h 30m, +45")
            vm.submit()
            runCurrent()

            assertThat(vm.target.value!!.objectId).isNull()
        }

    @Test
    fun `an unresolvable hit reports no results instead of a target`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(IO_HIT)
            runCurrent()

            assertThat(vm.target.value).isNull()
            assertThat(vm.noResults.value).isTrue()
        }

    @Test
    fun `submitting coordinates targets them directly`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.setQuery("12h 30m, +45")
            vm.submit()
            runCurrent()

            val target = vm.target.value!!
            assertThat(target.name).isEqualTo("12h 30m, +45.0°")
            assertThat(
                target.direction.distanceTo(RaDec(187.5, 45.0).toGeocentricVector()),
            ).isLessThan(TOL)
            assertThat(target.fovDeg).isNull()
        }

    @Test
    fun `submitting an exact name wins over other prefix hits`() =
        testScope.runCurrentTest {
            val mizar =
                SearchHit(CelestialObjectId("star/mizar"), "Mizar", null, SIRIUS_POSITION, null)
            val mizarB =
                SearchHit(
                    CelestialObjectId("star/mizar_b"),
                    "Mizar B",
                    null,
                    SIRIUS_POSITION,
                    null,
                )
            repository.hits = listOf(mizarB, mizar)
            val vm = viewModel()
            vm.setQuery("mizar")
            vm.submit()
            runCurrent()

            assertThat(vm.target.value!!.name).isEqualTo("Mizar")
        }

    @Test
    fun `submitting an unknown name reports no results - cleared by typing`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.setQuery("xyzzy")
            vm.submit()
            runCurrent()
            assertThat(vm.noResults.value).isTrue()
            assertThat(vm.target.value).isNull()

            vm.setQuery("xyzz")
            assertThat(vm.noResults.value).isFalse()
        }

    @Test
    fun `resolving a query names the sole hit without selecting it`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT)
            val vm = viewModel()
            assertThat(vm.resolveObjectId("sir")).isEqualTo(SIRIUS_HIT.id)
            assertThat(vm.target.value).isNull()
        }

    @Test
    fun `resolving names nothing for no hits - several hits or coordinates`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            assertThat(vm.resolveObjectId("xyzzy")).isNull()
            assertThat(vm.resolveObjectId("   ")).isNull()

            repository.hits =
                listOf(
                    SearchHit(CelestialObjectId("star/a"), "Alpha One", null, null, null),
                    SearchHit(CelestialObjectId("star/b"), "Alpha Two", null, null, null),
                )
            assertThat(vm.resolveObjectId("alpha")).isNull()

            repository.hits = listOf(SIRIUS_HIT)
            assertThat(vm.resolveObjectId("12h 30m +45")).isNull()
        }

    @Test
    fun `resolving prefers an exact name over other hits`() =
        testScope.runCurrentTest {
            repository.hits =
                listOf(
                    SearchHit(CelestialObjectId("star/b"), "Mizar B", null, null, null),
                    SearchHit(CelestialObjectId("star/a"), "Mizar", null, null, null),
                )
            assertThat(viewModel().resolveObjectId("mizar")).isEqualTo(CelestialObjectId("star/a"))
        }

    @Test
    fun `several inexact hits leave the list standing without a target`() =
        testScope.runCurrentTest {
            val one =
                SearchHit(CelestialObjectId("star/a"), "Alpha One", null, SIRIUS_POSITION, null)
            val two =
                SearchHit(CelestialObjectId("star/b"), "Alpha Two", null, SIRIUS_POSITION, null)
            repository.hits = listOf(one, two)
            val vm = viewModel()
            vm.setQuery("alpha")
            vm.submit()
            runCurrent()

            assertThat(vm.target.value).isNull()
            assertThat(vm.noResults.value).isFalse()
        }

    @Test
    fun `selectById aims at the catalog card's object like a search`() =
        testScope.runCurrentTest {
            // The time-travel presets' path: a stable id, no user query. The position-less
            // planet row resolves through the ephemeris.
            val sunId = CelestialObjectId("planet/sun")
            repository.infos[sunId] = objectInfo(sunId, parent = null, name = "Sun")
            val vm = viewModel()
            vm.selectById(sunId)
            runCurrent()

            val target = vm.target.value!!
            assertThat(target.name).isEqualTo("Sun")
            val expected =
                KeplerianEphemeris
                    .geocentricPosition(SolarSystemBody.SUN, NOW)
                    .toGeocentricVector()
            assertThat(target.direction.distanceTo(expected)).isLessThan(TOL)
        }

    @Test
    fun `an announced id the catalog knows is found whatever the name says`() =
        testScope.runCurrentTest {
            // The device's language names the Sun something the English query doesn't match.
            val sunId = CelestialObjectId("planet/sun")
            repository.infos[sunId] = objectInfo(sunId, parent = null, name = "Soleil")
            val vm = viewModel()
            assertThat(vm.resolveAnnounced("planet/sun", "Sun")).isEqualTo(sunId)

            vm.findAnnounced("planet/sun", "Sun")
            runCurrent()
            assertThat(vm.target.value!!.name).isEqualTo("Soleil")
        }

    @Test
    fun `an announced id the catalog lacks falls back to searching the name`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT)
            val vm = viewModel()
            assertThat(vm.resolveAnnounced("star/newer_than_this_build", "Sirius"))
                .isEqualTo(SIRIUS_HIT.id)
            assertThat(vm.resolveAnnounced(null, "Sirius")).isEqualTo(SIRIUS_HIT.id)

            vm.findAnnounced("star/newer_than_this_build", "Sirius")
            runCurrent()
            assertThat(vm.target.value!!.name).isEqualTo("Sirius")
        }

    @Test
    fun `an announced satellite is aimed at only while it is tracked`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val vm = viewModel()
            assertThat(vm.resolveAnnounced(ISS_HIT.id.value, "ISS")).isEqualTo(ISS_HIT.id)
            vm.findAnnounced(ISS_HIT.id.value, "ISS")
            runCurrent()
            assertThat(vm.target.value!!.trackedId).isEqualTo(ISS_HIT.id)

            // Untracked, it falls back to the name, and a miss logs the name, not the id.
            trackedSatellites = emptyList()
            vm.cancelSearch()
            vm.findAnnounced(ISS_HIT.id.value, "ISS")
            runCurrent()
            assertThat(vm.noResults.value).isTrue()
            assertThat(analytics.events.last().params)
                .containsEntry(AnalyticsEvents.SEARCH_TERM, "iss")
        }

    @Test
    fun `selectById with an unknown id stays quiet`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.selectById(CelestialObjectId("planet/vulcan"))
            runCurrent()

            assertThat(vm.target.value).isNull()
            assertThat(vm.noResults.value).isFalse()
        }

    @Test
    fun `selectById aims at a tracked satellite although it has no catalog row`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val vm = viewModel()
            vm.selectById(ISS_HIT.id)
            runCurrent()

            val target = vm.target.value!!
            assertThat(target.name).isEqualTo("ISS (ZARYA)")
            assertThat(target.trackedId).isEqualTo(ISS_HIT.id)
            assertThat(
                target.direction.distanceTo(ISS_POSITION.toGeocentricVector()),
            ).isLessThan(TOL)
        }

    @Test
    fun `selectById with a satellite that is not tracked reports no results`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.selectById(ISS_HIT.id)
            runCurrent()

            assertThat(vm.target.value).isNull()
            assertThat(vm.noResults.value).isTrue()
        }

    @Test
    fun `selecting a hit re-enables its hidden layer`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] =
                objectInfo(SIRIUS_HIT.id, parent = null, layerKind = LayerKind.STARS)
            settings.setLayerEnabled(CatalogLayers.STARS_LAYER_ID, enabled = false)
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()

            assertThat(vm.target.value).isNotNull()
            assertThat(settings.layerEnabled(CatalogLayers.STARS_LAYER_ID).first()).isTrue()
        }

    @Test
    fun `selecting a planet re-enables the solar-system layer`() =
        testScope.runCurrentTest {
            settings.setLayerEnabled(SolarSystemLayer.LAYER_ID, enabled = false)
            val vm = viewModel()
            vm.select(JUPITER_HIT)
            runCurrent()

            assertThat(vm.target.value).isNotNull()
            assertThat(settings.layerEnabled(SolarSystemLayer.LAYER_ID).first()).isTrue()
        }

    @Test
    fun `a coordinate target leaves layer toggles alone`() =
        testScope.runCurrentTest {
            settings.setLayerEnabled(CatalogLayers.STARS_LAYER_ID, enabled = false)
            val vm = viewModel()
            vm.setQuery("12h 30m, +45")
            vm.submit()
            runCurrent()

            assertThat(vm.target.value).isNotNull()
            assertThat(settings.layerEnabled(CatalogLayers.STARS_LAYER_ID).first()).isFalse()
        }

    @Test
    fun `cancel ends search mode`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            vm.select(SIRIUS_HIT)
            runCurrent()
            assertThat(vm.target.value).isNotNull()

            vm.cancelSearch()
            assertThat(vm.target.value).isNull()
        }

    @Test
    fun `a pick goes first in Recent under its catalog name - a preset doesn't`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] =
                starInfo(SIRIUS_HIT.id, LayerKind.STARS, -1.5).copy(name = "Sirius A")
            val other = CelestialObjectId("star/other")
            repository.infos[other] = starInfo(other, LayerKind.STARS, 2.0)
            val vm = viewModel()
            backgroundScope.launch { vm.recent.collect {} }
            val point = RaDec(83.8, -5.4)

            vm.selectCoordinates(point, SearchSource.TYPED)
            vm.select(SIRIUS_HIT, SearchSource.TYPED)
            runCurrent()
            vm.selectById(other, addToRecent = false)
            runCurrent()

            assertThat(vm.target.value?.objectId).isEqualTo(other)
            assertThat(vm.recent.value)
                .containsExactly(
                    RecentSearch(SearchEntry.Object(SIRIUS_HIT.id, "Sirius"), "Sirius A"),
                    RecentSearch(
                        SearchEntry.Coordinates(point),
                        SearchViewModel.formatRaDec(point),
                    ),
                ).inOrder()
        }

    @Test
    fun `a satellite in Recent keeps the name it was stored with`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)
            val vm = viewModel()
            backgroundScope.launch { vm.recent.collect {} }
            vm.select(ISS_HIT, SearchSource.TYPED)
            runCurrent()
            assertThat(vm.recent.value.map { it.label }).containsExactly("ISS (ZARYA)")
        }

    @Test
    fun `picking from Recent logs it and moves it to the front - Clear empties it`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] = starInfo(SIRIUS_HIT.id, LayerKind.STARS, -1.5)
            val sirius = SearchEntry.Object(SIRIUS_HIT.id, "Sirius")
            recentSearches.add(sirius)
            recentSearches.add(SearchEntry.Coordinates(RaDec(83.8, -5.4)))
            val vm = viewModel()
            backgroundScope.launch { vm.recent.collect {} }

            vm.selectRecent(sirius)
            runCurrent()

            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_SOURCE, AnalyticsEvents.SEARCH_SOURCE_RECENT)
            assertThat(vm.recent.value.first().entry.sameAs(sirius)).isTrue()

            vm.clearRecent()
            runCurrent()
            assertThat(vm.recent.value).isEmpty()
        }

    @Test
    fun `a Recent chip that can no longer be found is dropped`() =
        testScope.runCurrentTest {
            val gone = SearchEntry.Object(ISS_HIT.id, "ISS (ZARYA)")
            val kept = SearchEntry.Coordinates(RaDec(83.8, -5.4))
            recentSearches.add(kept)
            recentSearches.add(gone)
            val vm = viewModel()
            backgroundScope.launch { vm.recent.collect {} }

            vm.selectRecent(gone)
            runCurrent()

            assertThat(vm.noResults.value).isTrue()
            assertThat(vm.recent.value.map { it.entry }).containsExactly(kept)
        }

    @Test
    fun `the Satellites chip shows only while the flag is on`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            assertThat(vm.browseCategories()).doesNotContain(BrowseCategory.SATELLITES)
            satellitesFlag = true
            assertThat(vm.browseCategories()).containsExactlyElementsIn(BrowseCategory.entries)
        }

    @Test
    fun `a chip with nothing typed lists its category - up first and then brightest`() =
        testScope.runCurrentTest {
            val faintUp = dso("dso/faint_up", RaDec(MERIDIAN_RA, 10.0), 9.0)
            val brightDown = dso("dso/bright_down", RaDec(MERIDIAN_RA + 180.0, 0.0), 3.0)
            val brightUp = dso("dso/bright_up", RaDec(MERIDIAN_RA, -20.0), 4.0)
            repository.layers[LayerKind.DEEP_SKY] = listOf(faintUp, brightDown, brightUp)
            for (obj in repository.layers.getValue(LayerKind.DEEP_SKY)) {
                repository.infos[obj.id] =
                    starInfo(obj.id, LayerKind.DEEP_SKY, obj.magnitude!!)
                        .copy(name = obj.name, position = obj.position)
            }
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            runCurrent()

            vm.setCategory(BrowseCategory.DEEP_SKY)
            runCurrent()

            val results = vm.results.value
            assertThat(results.category).isEqualTo(BrowseCategory.DEEP_SKY)
            assertThat(results.query).isEmpty()
            assertThat(results.rows.map { it.hit.id.value })
                .containsExactly("dso/bright_up", "dso/faint_up", "dso/bright_down")
                .inOrder()
        }

    @Test
    fun `a chip narrows typed results to its category`() =
        testScope.runCurrentTest {
            val star =
                SIRIUS_HIT.copy(
                    id = CelestialObjectId("star/mx"),
                    name = "Mx star",
                    layerKind = LayerKind.STARS,
                )
            val cluster =
                SIRIUS_HIT.copy(
                    id = CelestialObjectId("dso/mx"),
                    name = "Mx cluster",
                    layerKind = LayerKind.DEEP_SKY,
                )
            repository.hits = listOf(star, cluster)
            val vm = viewModel()
            vm.setCategory(BrowseCategory.DEEP_SKY)

            val results = search(vm, "mx")

            assertThat(results.rows.map { it.hit.id }).containsExactly(cluster.id)
            assertThat(results.category).isEqualTo(BrowseCategory.DEEP_SKY)
        }

    @Test
    fun `the Planets chip lists every body but Earth`() =
        testScope.runCurrentTest {
            for (body in SolarSystemBody.entries) {
                val id = SolarSystemIds.idFor(body)
                repository.infos[id] = objectInfo(id, null, name = body.name)
            }
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            vm.setCategory(BrowseCategory.PLANETS)
            runCurrent()

            val rows = vm.results.value.rows
            assertThat(rows.map { it.hit.id }).hasSize(SolarSystemBody.entries.size - 1)
            assertThat(rows.map { it.hit.id }).doesNotContain(SolarSystemIds.EARTH_ID)
            // Within each group (up, then the rest) the brightest comes first.
            for (group in rows.groupBy { it.visibility?.dot }.values) {
                val magnitudes = group.map { it.hit.magnitude!! }
                assertThat(magnitudes).isEqualTo(magnitudes.sorted())
            }
        }

    @Test
    fun `the Meteor showers chip lists the next peak first`() =
        testScope.runCurrentTest {
            // All below the horizon, so only the peak orders them. NOW is 3 July.
            val radiant = RaDec(MERIDIAN_RA + 180.0, 0.0)
            repository.showers =
                listOf(
                    shower("shower/quadrantids", "12-28", "01-03", "01-12", radiant),
                    shower("shower/orionids", "10-02", "10-21", "11-07", radiant),
                    shower("shower/perseids", "07-17", "08-12", "08-24", radiant),
                )
            for (shower in repository.showers) {
                repository.infos[shower.id] =
                    starInfo(shower.id, LayerKind.METEOR_SHOWERS, 0.0)
                        .copy(position = radiant, magnitude = null)
            }
            val vm = viewModel()
            backgroundScope.launch { vm.results.collect {} }
            vm.setCategory(BrowseCategory.METEOR_SHOWERS)
            runCurrent()

            assertThat(vm.results.value.rows.map { it.hit.id.value })
                .containsExactly("shower/perseids", "shower/orionids", "shower/quadrantids")
                .inOrder()
        }

    @Test
    fun `picking a browsed row logs browse - and engaging a target clears the chip`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] = starInfo(SIRIUS_HIT.id, LayerKind.STARS, -1.5)
            val vm = viewModel()
            vm.setCategory(BrowseCategory.DEEP_SKY)
            vm.select(SIRIUS_HIT, SearchSource.BROWSE)
            runCurrent()
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_SOURCE, AnalyticsEvents.SEARCH_SOURCE_BROWSE)
            assertThat(vm.category.value).isNull()

            vm.setCategory(BrowseCategory.PLANETS)
            vm.clearView()
            assertThat(vm.category.value).isNull()
        }

    @Test
    fun `Up now lists Tonight's highlights - a pass outside the map's night is left out`() =
        testScope.runCurrentTest {
            trackedSatellites = listOf(ISS)

            fun pass(start: Instant) =
                SatellitePass(
                    satelliteName = "ISS (ZARYA)",
                    noradId = 25544,
                    start = start,
                    culmination = start + 3.minutes,
                    end = start + 6.minutes,
                    maxAltitudeDeg = 60.0,
                    startAzimuthDeg = 300.0,
                    endAzimuthDeg = 120.0,
                    peakMagnitude = -3.5,
                    shadowEntry = null,
                )
            tonightPassList = listOf(pass(NOW + 2.hours))
            val vm = viewModel()
            backgroundScope.launch { vm.upNow.collect {} }
            runCurrent()
            // The fake catalog has no planet cards, so the pass is the only row.
            assertThat(vm.upNow.value.map { it.hit.id }).containsExactly(ISS_HIT.id)

            tonightPassList = listOf(pass(NOW - 2.days))
            val later = viewModel()
            backgroundScope.launch { later.upNow.collect {} }
            runCurrent()
            assertThat(later.upNow.value).isEmpty()
        }

    @Test
    fun `Up now keeps one row per object and at most four`() =
        testScope.runCurrentTest {
            for (body in SolarSystemBody.entries) {
                val id = SolarSystemIds.idFor(body)
                repository.infos[id] = objectInfo(id, null, name = body.name)
            }
            val vm = viewModel()
            backgroundScope.launch { vm.upNow.collect {} }
            runCurrent()
            val ids = vm.upNow.value.map { it.hit.id }
            assertThat(ids.size).isAtMost(SearchViewModel.UP_NOW_LIMIT)
            assertThat(ids.distinct()).isEqualTo(ids)
        }

    @Test
    fun `Saved lists every saved object newest first - named in today's language`() =
        testScope.runCurrentTest {
            val vega = CelestialObjectId("star/vega")
            repository.infos[SIRIUS_HIT.id] =
                starInfo(SIRIUS_HIT.id, LayerKind.STARS, -1.5).copy(name = "Sirio")
            repository.infos[vega] = starInfo(vega, LayerKind.STARS, 0.0).copy(name = "Vega")
            val vm = viewModel()
            backgroundScope.launch { vm.saved.collect {} }
            runCurrent()
            // Read and empty, not unread: the view shows its how-to line for this.
            assertThat(vm.saved.value).isEmpty()

            savedObjects.add(SearchEntry.Object(SIRIUS_HIT.id, "Sirius"))
            savedObjects.add(SearchEntry.Object(vega, "Vega"))
            runCurrent()

            val rows = vm.saved.value.orEmpty()
            assertThat(rows.map { it.hit.name }).containsExactly("Vega", "Sirio").inOrder()
            assertThat(rows.all { it.visibility != null }).isTrue()
        }

    @Test
    fun `a saved satellite that isn't tracked keeps its row by its saved name`() =
        testScope.runCurrentTest {
            savedObjects.add(SearchEntry.Object(ISS_HIT.id, "ISS (ZARYA)"))
            val vm = viewModel()
            backgroundScope.launch { vm.saved.collect {} }
            runCurrent()
            assertThat(vm.saved.value.orEmpty().map { it.hit.name }).containsExactly("ISS (ZARYA)")

            trackedSatellites = listOf(ISS)
            val tracked = viewModel()
            backgroundScope.launch { tracked.saved.collect {} }
            runCurrent()
            assertThat(tracked.saved.value.orEmpty().single().hit.position).isEqualTo(ISS_POSITION)
        }

    @Test
    fun `Saved is null when the store can't be read - so the view shows no section`() =
        testScope.runCurrentTest {
            savedObjects.add(SearchEntry.Object(SIRIUS_HIT.id, "Sirius"))
            catalogFailure = { IllegalStateException("db") }
            val vm = viewModel()
            backgroundScope.launch { vm.saved.collect {} }
            runCurrent()
            assertThat(vm.saved.value).isNull()
        }

    @Test
    fun `picking a saved row logs saved`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] = starInfo(SIRIUS_HIT.id, LayerKind.STARS, -1.5)
            val vm = viewModel()
            vm.select(SIRIUS_HIT, SearchSource.SAVED)
            runCurrent()
            assertThat(analytics.events[0].params)
                .containsEntry(AnalyticsEvents.SEARCH_SOURCE, AnalyticsEvents.SEARCH_SOURCE_SAVED)
        }

    @Test
    fun `the All list closes on typing - a chip - or engaging a target`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_HIT.id] = starInfo(SIRIUS_HIT.id, LayerKind.STARS, -1.5)
            val vm = viewModel()
            vm.showAllSaved(true)
            assertThat(vm.allSavedShown.value).isTrue()
            vm.setQuery("si")
            assertThat(vm.allSavedShown.value).isFalse()

            vm.setQuery("")
            vm.showAllSaved(true)
            vm.setCategory(BrowseCategory.PLANETS)
            assertThat(vm.allSavedShown.value).isFalse()

            vm.setCategory(null)
            vm.showAllSaved(true)
            vm.select(SIRIUS_HIT, SearchSource.SAVED)
            runCurrent()
            assertThat(vm.allSavedShown.value).isFalse()
        }

    /** The flag on and nothing downloaded: search.md decision 14's starting point. */
    private fun noOrbitData() {
        satellitesFlag = true
        satelliteStatus.value = SatelliteUiStatus(ElementFreshness.ABSENT)
    }

    private fun TestScope.browse(
        vm: SearchViewModel,
        category: BrowseCategory,
    ): SearchResults {
        backgroundScope.launch { vm.results.collect {} }
        vm.setCategory(category)
        runCurrent()
        return vm.results.value
    }

    @Test
    fun `with no orbit data a station's name offers to turn satellites on`() =
        testScope.runCurrentTest {
            noOrbitData()

            val results = search(viewModel(), "iss")

            assertThat(results.satelliteOffers)
                .containsExactly(
                    SatelliteOffer(
                        SatelliteLayer.ISS_NORAD_ID,
                        "International Space Station",
                        downloading = false,
                    ),
                )
            assertThat(results.rows).isEmpty()
            assertThat(results.isEmpty).isFalse()
        }

    @Test
    fun `an offer matches every station a query names and no other query`() =
        testScope.runCurrentTest {
            noOrbitData()
            val vm = viewModel()

            assertThat(search(vm, "space").satelliteOffers.map { it.noradId })
                .containsExactly(SatelliteLayer.ISS_NORAD_ID, SatelliteLayer.TIANGONG_NORAD_ID)
                .inOrder()
            assertThat(search(vm, "sirius").satelliteOffers).isEmpty()
        }

    @Test
    fun `the satellites chip offers every station when there is no orbit data`() =
        testScope.runCurrentTest {
            noOrbitData()

            val results = browse(viewModel(), BrowseCategory.SATELLITES)

            assertThat(results.satelliteOffers.map { it.noradId })
                .containsExactly(SatelliteLayer.ISS_NORAD_ID, SatelliteLayer.TIANGONG_NORAD_ID)
            assertThat(results.isEmpty).isFalse()
        }

    @Test
    fun `another chip shows no offer`() =
        testScope.runCurrentTest {
            noOrbitData()
            val vm = viewModel()

            assertThat(browse(vm, BrowseCategory.PLANETS).satelliteOffers).isEmpty()
            assertThat(search(vm, "iss").satelliteOffers).isEmpty()
        }

    @Test
    fun `no offer with the flag off - or once orbit data is downloaded`() =
        testScope.runCurrentTest {
            noOrbitData()
            satellitesFlag = false
            assertThat(search(viewModel(), "iss").satelliteOffers).isEmpty()

            satellitesFlag = true
            satelliteStatus.value = SatelliteUiStatus(ElementFreshness.STALE)
            assertThat(search(viewModel(), "iss").satelliteOffers).isEmpty()
        }

    @Test
    fun `an offer waits for the download only with both the layer and consent on`() =
        testScope.runCurrentTest {
            noOrbitData()
            settings.setLayerEnabled(SatelliteLayer.LAYER_ID, enabled = true)
            val vm = viewModel()

            // Consent off: nothing will download, so the offer stays tappable.
            assertThat(search(vm, "iss").satelliteOffers.single().downloading).isFalse()

            settings.setSatelliteDataEnabled(true)
            runCurrent()
            assertThat(vm.results.value.satelliteOffers.single().downloading).isTrue()
        }

    @Test
    fun `taking the offer turns on the layer and consent and logs the layer switch`() =
        testScope.runCurrentTest {
            noOrbitData()
            val vm = viewModel()
            search(vm, "iss")

            vm.turnOnSatellites()
            runCurrent()

            assertThat(settings.satelliteDataEnabled.first()).isTrue()
            assertThat(settings.layerEnabled(SatelliteLayer.LAYER_ID, false).first()).isTrue()
            assertThat(vm.results.value.satelliteOffers.single().downloading).isTrue()
            val event = analytics.events.single()
            assertThat(event.name).isEqualTo(AnalyticsEvents.LAYER_TOGGLED_EVENT)
            assertThat(event.params)
                .containsExactly(
                    AnalyticsEvents.LAYER_TOGGLED_NAME,
                    SatelliteLayer.LAYER_ID.id,
                    AnalyticsEvents.LAYER_TOGGLED_ENABLED,
                    "true",
                )
        }

    @Test
    fun `with the flag off taking the offer changes and logs nothing`() =
        testScope.runCurrentTest {
            val vm = viewModel()

            vm.turnOnSatellites()
            runCurrent()

            assertThat(settings.satelliteDataEnabled.first()).isFalse()
            assertThat(settings.layerEnabled(SatelliteLayer.LAYER_ID, false).first()).isFalse()
            assertThat(analytics.events).isEmpty()
        }

    @Test
    fun `a failed name lookup drops the offer but not the results`() =
        testScope.runCurrentTest {
            noOrbitData()
            stationNamesFail = true

            val results = browse(viewModel(), BrowseCategory.SATELLITES)

            assertThat(results.satelliteOffers).isEmpty()
            assertThat(results.isEmpty).isTrue()
        }

    @Test
    fun `the data landing turns the offer into a result in place`() =
        testScope.runCurrentTest {
            noOrbitData()
            val vm = viewModel()
            assertThat(search(vm, "iss").satelliteOffers).hasSize(1)

            trackedSatellites = listOf(ISS)
            satelliteStatus.value = SatelliteUiStatus(ElementFreshness.FRESH)
            runCurrent()

            assertThat(vm.results.value.satelliteOffers).isEmpty()
            assertThat(vm.hits().map { it.id }).containsExactly(ISS_HIT.id)
            assertThat(vm.target.value).isNull()
        }

    /** Comfortably past SearchViewModel's 150 ms debounce window. */
    private val debounceSettle = 200L

    private fun TestScope.runCurrentTest(body: suspend TestScope.() -> Unit) =
        runTest {
            try {
                body()
            } finally {
                createdViewModels.forEach { it.viewModelScope.cancel() }
            }
        }

    private companion object {
        val NOW = Instant.parse("2026-07-03T21:00:00Z")
        const val TOL = 1e-9

        /** The right ascension on the meridian at [NOW] for an observer at (0, 0). */
        val MERIDIAN_RA = meanSiderealTimeDeg(NOW, 0.0)

        fun catalogObject(
            id: String,
            kind: LayerKind,
            position: RaDec,
        ) = CatalogObject(
            id = CelestialObjectId(id),
            layerKind = kind,
            type = TypeCode(if (kind == LayerKind.STARS) "star" else "nebula"),
            position = position,
            magnitude = 4.0,
            colorIndex = null,
            name = id.substringAfter('/'),
            nameIsPrimary = true,
            searchFovDeg = null,
        )

        fun dso(
            id: String,
            position: RaDec,
            magnitude: Double,
        ) = catalogObject(id, LayerKind.DEEP_SKY, position).copy(magnitude = magnitude)

        fun shower(
            id: String,
            from: String,
            peak: String,
            to: String,
            radiant: RaDec,
        ) = MeteorShower(
            id = CelestialObjectId(id),
            name = id.substringAfter('/'),
            radiant = radiant,
            activeFrom = MonthDay.parse(from),
            peak = MonthDay.parse(peak),
            activeTo = MonthDay.parse(to),
            peakZhr = 50,
        )

        val SIRIUS_POSITION = RaDec(101.287, -16.716)
        val GALACTIC_CENTRE = RaDec(266.4051, -28.93617)
        val GALACTIC_POLE = RaDec(192.859, 27.128)
        val SOUTH = LatLong(-60.0, 0.0)
        val MILKY_WAY_HIT =
            SearchHit(CelestialObjectId("dso/milky_way"), "Milky Way", null, GALACTIC_CENTRE, 90.0)
        val IO_ID = CelestialObjectId("moon/io")

        fun starInfo(
            id: CelestialObjectId,
            kind: LayerKind,
            magnitude: Double,
        ) = ObjectInfo(
            id = id,
            name = "Object",
            type = TypeCode("star"),
            layerKind = kind,
            position = SIRIUS_POSITION,
            parent = null,
            magnitude = magnitude,
            description = null,
            funFact = null,
            distance = null,
            size = null,
            mass = null,
            spectralClass = null,
            imageRef = null,
            imageCredit = null,
            searchSubtext = null,
        )

        val SIRIUS_HIT =
            SearchHit(CelestialObjectId("star/sirius"), "Sirius", "Star", SIRIUS_POSITION, 20.0)
        val JUPITER_HIT =
            SearchHit(CelestialObjectId("planet/jupiter"), "Jupiter", "Planet", null, 15.0)

        val TEST_OBSERVER = LatLong(0.0, 0.0)
        val MOON_HIT = SearchHit(CelestialObjectId("planet/moon"), "Moon", "Moon", null, 15.0)
        val ISS_POSITION = RaDec(210.0, 35.0)
        val ISS_TLE =
            Tle.parse(
                line1 = "1 25544U 98067A   26227.08368470  .00004985  00000+0  97076-4 0  9993",
                line2 = "2 25544  51.6331   8.6030 0007568  47.4901 312.6726 15.49446860580882",
                name = "ISS (ZARYA)",
            )
        val ISS =
            TrackedSatellite(
                tle = ISS_TLE,
                info = SatelliteIds.cardFor(ISS_TLE, ISS_POSITION, null),
                position = ISS_POSITION,
            )
        val ISS_HIT =
            SearchHit(SatelliteIds.idFor(25544), "ISS (ZARYA)", null, ISS_POSITION, null)
        val ISS_LIKE_HIT =
            SearchHit(CelestialObjectId("star/issa"), "Issa", "Star", SIRIUS_POSITION, 20.0)
        val IO_HIT = SearchHit(CelestialObjectId("moon/io"), "Io", "Orbits Jupiter", null, null)

        fun objectInfo(
            id: CelestialObjectId,
            parent: CelestialObjectId?,
            name: String = "Io",
            layerKind: LayerKind? = null,
        ) = ObjectInfo(
            id = id,
            name = name,
            type = TypeCode("moon"),
            layerKind = layerKind,
            position = null,
            parent = parent,
            magnitude = null,
            description = null,
            funFact = null,
            distance = null,
            size = null,
            mass = null,
            spectralClass = null,
            imageRef = null,
            imageCredit = null,
            searchSubtext = null,
        )
    }
}
