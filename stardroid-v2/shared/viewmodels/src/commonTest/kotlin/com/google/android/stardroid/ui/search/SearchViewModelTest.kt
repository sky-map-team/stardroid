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
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.Tle
import com.google.android.stardroid.catalog.CatalogObject
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.Figure
import com.google.android.stardroid.catalog.GalleryItem
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.SatelliteIds
import com.google.android.stardroid.catalog.SearchHit
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.layers.CatalogLayers
import com.google.android.stardroid.layers.SatelliteLayer
import com.google.android.stardroid.layers.SolarSystemLayer
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.satellites.TrackedSatellite
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.SearchPin
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val testScope = TestScope(dispatcher)
    private val repository = FakeSearchRepository()
    private val settings = FakeSettings()
    private val timeSource = TestTimeSource()

    private class FakeSearchRepository : CatalogRepository {
        var hits = listOf<SearchHit>()
        val infos = mutableMapOf<CelestialObjectId, ObjectInfo>()
        var lastPrefix: String? = null
        var searchCount = 0

        /** Overrides [hits] when set, so a test can vary the results by locale. */
        var hitsFor: ((LocaleSpec) -> List<SearchHit>)? = null

        /** Set to simulate a Room/SQLite failure (issue #1003) instead of returning [hits]. */
        var throwOnSearch: (() -> Throwable)? = null

        override fun layerObjects(
            kind: LayerKind,
            locale: LocaleSpec,
        ): Flow<List<CatalogObject>> = emptyFlow()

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

        override fun meteorShowers(locale: LocaleSpec): Flow<List<MeteorShower>> = emptyFlow()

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

    private val locale = MutableStateFlow(LocaleSpec("en"))

    private val searchPin = SearchPin()

    private fun viewModel(): SearchViewModel =
        SearchViewModel(
            catalog = { repository },
            locale = locale,
            ephemeris = KeplerianEphemeris,
            now = { NOW },
            settings = settings,
            logError = { _, _ -> },
            analytics = analytics,
            isManualMode = { manualMode },
            searchPin = searchPin,
            timeSource = timeSource,
            satelliteAliases = { aliases[it].orEmpty() },
            satellites = {
                satelliteLookups++
                satelliteFailure?.let { throw it() }
                trackedSatellites
            },
        ).also { createdViewModels += it }

    @Test
    fun `suggestions track the query`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT, JUPITER_HIT)
            val vm = viewModel()
            backgroundScope.launch { vm.suggestions.collect {} }
            runCurrent()

            vm.setQuery("sir")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.suggestions.value).containsExactly(SIRIUS_HIT)

            // Clearing skips the debounce: emptying the field blanks the list at once.
            vm.setQuery("")
            runCurrent()
            assertThat(vm.suggestions.value).isEmpty()
        }

    @Test
    fun `suggestions re-run in the new language when the app language changes`() =
        testScope.runCurrentTest {
            val spanish = SIRIUS_HIT.copy(name = "Sirio")
            repository.hitsFor = { if (it.tag == "es") listOf(spanish) else listOf(SIRIUS_HIT) }
            val vm = viewModel()
            backgroundScope.launch { vm.suggestions.collect {} }
            runCurrent()

            vm.setQuery("sir")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.suggestions.value).containsExactly(SIRIUS_HIT)

            // The view model outlives the activity recreation a language switch triggers.
            locale.value = LocaleSpec("es")
            advanceTimeBy(debounceSettle)
            runCurrent()

            assertThat(vm.suggestions.value).containsExactly(spanish)
        }

    @Test
    fun `typing a word issues one search - not one per keystroke`() =
        testScope.runCurrentTest {
            repository.hits = listOf(SIRIUS_HIT, JUPITER_HIT)
            val vm = viewModel()
            backgroundScope.launch { vm.suggestions.collect {} }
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
            assertThat(vm.suggestions.value).containsExactly(SIRIUS_HIT)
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
            backgroundScope.launch { vm.suggestions.collect {} }
            runCurrent()

            for (query in listOf("iss", "ISS (Z", "zarya", "international sp", "space stat")) {
                vm.setQuery(query)
                advanceTimeBy(debounceSettle)
                runCurrent()
                assertThat(vm.suggestions.value.map { it.name }).containsExactly("ISS (ZARYA)")
            }

            vm.setQuery("tian")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.suggestions.value).isEmpty()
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
            backgroundScope.launch { vm.suggestions.collect {} }
            runCurrent()
            satelliteFailure = { IllegalStateException("boom") }

            vm.setQuery("iss")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.suggestions.value).containsExactly(ISS_LIKE_HIT)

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
            backgroundScope.launch { vm.suggestions.collect {} }
            runCurrent()

            vm.setQuery("estación esp")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.suggestions.value.map { it.name }).containsExactly("ISS (ZARYA)")

            vm.setQuery("international")
            advanceTimeBy(debounceSettle)
            runCurrent()
            assertThat(vm.suggestions.value).isEmpty()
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
        }

    @Test
    fun `a catalog exception while typing is caught - not thrown`() =
        testScope.runCurrentTest {
            repository.throwOnSearch = { IllegalStateException("boom") }
            val vm = viewModel()
            backgroundScope.launch { vm.suggestions.collect {} }
            runCurrent()

            vm.setQuery("sir")
            advanceTimeBy(debounceSettle)
            runCurrent()

            assertThat(vm.suggestions.value).isEmpty()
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

        val SIRIUS_POSITION = RaDec(101.287, -16.716)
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
