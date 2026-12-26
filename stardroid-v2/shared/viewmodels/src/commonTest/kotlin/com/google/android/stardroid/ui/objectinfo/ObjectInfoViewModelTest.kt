/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.FakeAnalytics
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.astronomy.SkyModel
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.astronomy.Tle
import com.google.android.stardroid.astronomy.dayOfCycle
import com.google.android.stardroid.astronomy.illuminationPercent
import com.google.android.stardroid.astronomy.moonWidgetModel
import com.google.android.stardroid.astronomy.nextLunarPhaseEvent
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
import com.google.android.stardroid.catalog.toSearchHit
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.layers.CatalogLayers
import com.google.android.stardroid.layers.LayerParameter
import com.google.android.stardroid.layers.MeteorShowerLayer
import com.google.android.stardroid.layers.MilkyWayBand
import com.google.android.stardroid.layers.MilkyWayLayer
import com.google.android.stardroid.layers.SolarSystemLayer
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.satellites.TrackedSatellite
import com.google.android.stardroid.search.FakeSearchEntryStore
import com.google.android.stardroid.search.SearchEntry
import com.google.android.stardroid.search.SearchEntryStore
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.PinnedObject
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class ObjectInfoViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val testScope = TestScope(dispatcher)
    private val repository = FakeObjectInfoRepository()
    private val settings = FakeSettings()

    private class FakeObjectInfoRepository : CatalogRepository {
        val objectsByKind =
            LayerKind.entries.associateWith { MutableStateFlow<List<CatalogObject>>(emptyList()) }
        val infos = mutableMapOf<CelestialObjectId, ObjectInfo>()
        var lastInfoLocale: LocaleSpec? = null

        /** Set to hold [objectInfo] mid-read, so a test can interleave a call against it. */
        var infoGate: CompletableDeferred<Unit>? = null
        val showers = MutableStateFlow<List<MeteorShower>>(emptyList())
        val figures = MutableStateFlow<List<Figure>>(emptyList())

        override fun layerObjects(
            kind: LayerKind,
            locale: LocaleSpec,
        ): Flow<List<CatalogObject>> = objectsByKind.getValue(kind)

        override fun figures(
            kind: LayerKind,
            culture: String,
        ): Flow<List<Figure>> = figures

        override suspend fun searchByPrefix(
            prefix: String,
            locale: LocaleSpec,
            limit: Int,
        ): List<SearchHit> = emptyList()

        override suspend fun didYouMean(
            query: String,
            locale: LocaleSpec,
            limit: Int,
        ): List<SearchHit> = emptyList()

        override suspend fun objectInfo(
            id: CelestialObjectId,
            locale: LocaleSpec,
        ): ObjectInfo? {
            lastInfoLocale = locale
            infoGate?.await()
            return infos[id]
        }

        /** Set when some of [infos] are sparse cards, with no curated content. */
        var cardedIds: Set<CelestialObjectId>? = null

        override suspend fun infoCardObjectIds(): Set<CelestialObjectId> = cardedIds ?: infos.keys

        override suspend fun extents(): Map<CelestialObjectId, Extent> = emptyMap()

        /** Objects with a card but no name to draw. */
        val unnamed = mutableSetOf<CelestialObjectId>()

        override suspend fun searchHits(
            ids: List<CelestialObjectId>,
            locale: LocaleSpec,
        ): List<SearchHit> = ids.filterNot { it in unnamed }.mapNotNull { infos[it]?.toSearchHit() }

        override fun meteorShowers(locale: LocaleSpec): Flow<List<MeteorShower>> = showers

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

    private val createdViewModels = mutableListOf<ObjectInfoViewModel>()

    private val locale = MutableStateFlow(LocaleSpec("en"))
    private val timeSource = TestTimeSource()
    private val analytics = FakeAnalytics()
    private var savedObjects: SearchEntryStore = FakeSearchEntryStore()
    private val loggedErrors = mutableListOf<String>()

    private fun viewModel(
        moonWidgetPlaced: () -> Boolean = { false },
        satellites: List<TrackedSatellite> = emptyList(),
        upcomingPasses: List<SatellitePass> = emptyList(),
        passTimesReliable: Boolean = true,
        passSearch: (suspend (Int) -> List<SatellitePass>)? = null,
        at: Instant = NOW,
        magnitudeLimit: Double? = null,
        searchPin: PinnedObject? = null,
        skySettings: SkySettings? = null,
        searchPinBody: SolarSystemBody? = null,
        observer: LatLong = LONDON,
        milkyWayEnabled: Boolean = true,
    ): ObjectInfoViewModel {
        require(skySettings == null || magnitudeLimit == null) { "set the limit on skySettings" }
        // Each view model gets its own limit; SkySettings reads 6.5 and fainter as no limit.
        // Dimming is off: CAMERA looks below London's horizon at NOW, and [limitOf] tests it.
        val sky =
            skySettings
                ?: SkySettings(
                    FakeSettings().also {
                        it.faintestStarState.value = magnitudeLimit
                        it.dimTowardHorizonState.value = false
                    },
                )
        sky.searchPin.pin(searchPin, searchPinBody)
        return ObjectInfoViewModel(
            catalog = { repository },
            locale = locale,
            ephemeris = KeplerianEphemeris,
            now = { at },
            settings = settings,
            skySettings = sky,
            location = { observer },
            computeContext = UnconfinedTestDispatcher(dispatcher.scheduler),
            moonWidgetPlaced = moonWidgetPlaced,
            satellites = { satellites },
            upcomingPasses = passSearch ?: { upcomingPasses },
            passTimesReliable = { passTimesReliable },
            savedObjects = savedObjects,
            logError = { message, _ -> loggedErrors += message },
            analytics = analytics,
            timeSource = timeSource,
            milkyWayEnabled = milkyWayEnabled,
        ).also { createdViewModels += it }
    }

    private fun ObjectInfoViewModel.riseSetState(): RiseSetState? =
        live.value?.now?.filterIsInstance<CardFact.RiseSet>()?.firstOrNull()?.state

    private fun pass() =
        SatellitePass(
            satelliteName = "ISS",
            noradId = 25544,
            start = NOW,
            culmination = NOW,
            end = NOW,
            maxAltitudeDeg = 60.0,
            startAzimuthDeg = 0.0,
            endAzimuthDeg = 0.0,
            peakMagnitude = -2.0,
            shadowEntry = null,
        )

    @Test
    fun `the bookmark saves the shown object and removes it again - logging each`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel()
            backgroundScope.launch { vm.saved.collect {} }
            vm.show(SIRIUS_ID)
            runCurrent()
            analytics.events.clear()
            assertThat(vm.saved.value).isFalse()

            vm.toggleSaved()
            runCurrent()
            assertThat(vm.saved.value).isTrue()
            assertThat(savedObjects.entries.first())
                .containsExactly(SearchEntry.Object(SIRIUS_ID, "Sirius"))

            vm.toggleSaved()
            runCurrent()
            assertThat(vm.saved.value).isFalse()
            assertThat(savedObjects.entries.first()).isEmpty()

            assertThat(analytics.events.map { it.name to it.params })
                .containsExactly(
                    AnalyticsEvents.BOOKMARK_SET_EVENT to
                        mapOf(
                            AnalyticsEvents.OBJECT_LOCKED_NAME to "Sirius",
                            AnalyticsEvents.BOOKMARK_SET_ON to "true",
                        ),
                    AnalyticsEvents.BOOKMARK_SET_EVENT to
                        mapOf(
                            AnalyticsEvents.OBJECT_LOCKED_NAME to "Sirius",
                            AnalyticsEvents.BOOKMARK_SET_ON to "false",
                        ),
                ).inOrder()
        }

    @Test
    fun `a double tap on the bookmark saves and unsaves - not saves twice`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel()
            vm.show(SIRIUS_ID)
            runCurrent()
            analytics.events.clear()

            vm.toggleSaved()
            vm.toggleSaved()
            runCurrent()

            assertThat(savedObjects.entries.first()).isEmpty()
            assertThat(analytics.events.map { it.params[AnalyticsEvents.BOOKMARK_SET_ON] })
                .containsExactly("true", "false")
                .inOrder()
        }

    @Test
    fun `a bookmark write that fails logs the error and no event`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            savedObjects =
                object : SearchEntryStore by FakeSearchEntryStore() {
                    override suspend fun add(entry: SearchEntry) =
                        throw IllegalStateException("disk")
                }
            val vm = viewModel()
            backgroundScope.launch { vm.saved.collect {} }
            vm.show(SIRIUS_ID)
            runCurrent()
            analytics.events.clear()

            vm.toggleSaved()
            runCurrent()

            assertThat(vm.saved.value).isFalse()
            assertThat(loggedErrors).hasSize(1)
            assertThat(analytics.events.map { it.name })
                .doesNotContain(AnalyticsEvents.BOOKMARK_SET_EVENT)
        }

    @Test
    fun `the bookmark follows the card shown and does nothing with no card`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            savedObjects.add(SearchEntry.Object(SIRIUS_ID, "Sirius"))
            val vm = viewModel()
            backgroundScope.launch { vm.saved.collect {} }
            vm.toggleSaved()
            runCurrent()
            assertThat(savedObjects.entries.first()).hasSize(1)
            assertThat(vm.saved.value).isFalse()

            vm.show(SIRIUS_ID)
            runCurrent()
            assertThat(vm.saved.value).isTrue()
            vm.dismiss()
            runCurrent()
            assertThat(vm.saved.value).isFalse()
        }

    @Test
    fun `show opens the card for an id and dismiss closes it`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel()

            vm.show(SIRIUS_ID)
            runCurrent()
            assertThat(vm.card.value?.name).isEqualTo("Sirius")

            vm.dismiss()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `show looks the card up in the language the app is in now`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel()
            vm.show(SIRIUS_ID)
            runCurrent()

            // A language switch recreates the activity but not the view model, so a captured
            // locale would keep every later card in the language the app started in.
            locale.value = LocaleSpec("es")
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirio")
            vm.dismiss()
            vm.show(SIRIUS_ID)
            runCurrent()

            assertThat(repository.lastInfoLocale).isEqualTo(LocaleSpec("es"))
            assertThat(vm.card.value?.name).isEqualTo("Sirio")
        }

    @Test
    fun `an open card re-reads itself when the app language changes`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel()
            vm.show(SIRIUS_ID)
            runCurrent()

            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirio")
            locale.value = LocaleSpec("es")
            runCurrent()

            assertThat(vm.card.value?.name).isEqualTo("Sirio")
        }

    @Test
    fun `a card dismissed while a language change re-reads it stays dismissed`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel()
            vm.show(SIRIUS_ID)
            runCurrent()

            val gate = CompletableDeferred<Unit>()
            repository.infoGate = gate
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirio")
            locale.value = LocaleSpec("es")
            runCurrent()

            // The re-read is suspended in the catalog; the user closes the card before it lands.
            vm.dismiss()
            repository.infoGate = null
            gate.complete(Unit)
            runCurrent()

            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `a language change with no card open opens nothing`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel()

            locale.value = LocaleSpec("es")
            runCurrent()

            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `show keeps the current card when the id is unknown`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel()
            vm.show(SIRIUS_ID)
            runCurrent()

            vm.show(CelestialObjectId("star/unknown"))
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `a tap on a carded star opens its card`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection()
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `a tap that opens a card is not a miss but one that finds nothing is`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection()
            val vm = viewModel()
            var misses = 0

            vm.tapAtCenter(onMiss = { misses++ })
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
            assertThat(misses).isEqualTo(0)

            settings.setTapToIdentify(false)
            vm.tapAtCenter(onMiss = { misses++ })
            runCurrent()
            assertThat(misses).isEqualTo(1)
        }

    @Test
    fun `a tap just after a dismissal is ignored entirely`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection()
            val vm = viewModel()
            vm.show(SIRIUS_ID)
            runCurrent()
            var misses = 0

            vm.dismiss()
            timeSource += 399.milliseconds
            vm.tapAtCenter(onMiss = { misses++ })
            runCurrent()
            assertThat(vm.card.value).isNull()
            assertThat(misses).isEqualTo(0)

            timeSource += 1.milliseconds
            vm.tapAtCenter(onMiss = { misses++ })
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
            assertThat(misses).isEqualTo(0)
        }

    @Test
    fun `dismissing with no card open does not swallow the next tap`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection()
            val vm = viewModel()

            vm.dismiss()
            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `a tap before the screen is measured is a miss`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            var misses = 0

            vm.onSkyTap(
                0f,
                0f,
                0,
                0,
                CAMERA,
                sensorFrame = false,
                densityDpPerPx = DENSITY,
                overCamera = false,
            ) {
                misses++
            }
            assertThat(misses).isEqualTo(1)
        }

    @Test
    fun `a tap beyond the threshold finds nothing`() =
        testScope.runCurrentTest {
            // 10° off the look direction; at 60° FOV the tolerance is 5·60/90 ≈ 3.3°.
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            repository.objectsByKind.getValue(LayerKind.STARS).value =
                listOf(catalogObject(SIRIUS_ID, RaDec(LOOK_RA + 10.0, LOOK_DEC)))
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `the nearest of several candidates wins`() =
        testScope.runCurrentTest {
            val rival = CelestialObjectId("star/rival")
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            repository.infos[rival] = objectInfo(rival, "Rival")
            repository.objectsByKind.getValue(LayerKind.STARS).value =
                listOf(
                    catalogObject(rival, RaDec(LOOK_RA + 2.0, LOOK_DEC)),
                    catalogObject(SIRIUS_ID, RaDec(LOOK_RA + 0.5, LOOK_DEC)),
                )
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `a labeled star without a curated card opens its sparse card`() =
        testScope.runCurrentTest {
            givenStars(star(TABIT_ID, offsetDeg = 0.0))
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(TABIT_ID)
        }

    @Test
    fun `an uncarded star with only a secondary name is not tappable`() =
        testScope.runCurrentTest {
            givenStars(star(TABIT_ID, offsetDeg = 0.0).copy(nameIsPrimary = false))
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `an uncarded star too faint to be labeled at this zoom is not tappable`() =
        testScope.runCurrentTest {
            // The label cutoff is about 3.7 at the camera's 60 degrees and 6.0 at 25.
            givenStars(star(TABIT_ID, offsetDeg = 0.0).copy(magnitude = 5.0))
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value).isNull()

            vm.tapAtCenter(
                camera =
                    SkyCamera(CAMERA.lineOfSight, CAMERA.up, fovDeg = 25.0),
            )
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(TABIT_ID)
        }

    @Test
    fun `a carded star is tappable even where it has no label`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            givenStars(
                star(SIRIUS_ID, offsetDeg = 0.0).copy(magnitude = 5.0, nameIsPrimary = false),
            )
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `a carded object beats an uncarded neighbor that is slightly nearer the tap`() =
        testScope.runCurrentTest {
            // A label's reach is about 3.2 degrees here.
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            givenStars(star(TABIT_ID, offsetDeg = 0.0), star(SIRIUS_ID, offsetDeg = 2.0))
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `an uncarded star wins a tap clearly nearer to it than to a carded one`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            givenStars(star(TABIT_ID, offsetDeg = 0.0), star(SIRIUS_ID, offsetDeg = 5.0))
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(TABIT_ID)
        }

    @Test
    fun `the nearer of two uncarded stars wins`() =
        testScope.runCurrentTest {
            val rival = CelestialObjectId("star/rival")
            repository.infos[rival] = objectInfo(rival, "Rival").copy(description = null)
            repository.cardedIds = emptySet()
            givenStars(star(rival, offsetDeg = 2.0), star(TABIT_ID, offsetDeg = 0.5))
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(TABIT_ID)
        }

    @Test
    fun `objects on a hidden layer are not tappable`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection()
            settings.setLayerEnabled(CatalogLayers.STARS_LAYER_ID, false)
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `the master switch disables tap-to-identify`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection()
            settings.setTapToIdentify(false)
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `the sensor frame honors the auto-mode opt-out`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection()
            val vm = viewModel()

            settings.setTapToIdentifyInAutoMode(false)
            vm.tapAtCenter(sensorFrame = true)
            runCurrent()
            assertThat(vm.card.value).isNull()

            settings.setTapToIdentifyInAutoMode(true)
            vm.tapAtCenter(sensorFrame = true)
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `solar-system bodies are tappable at their ephemeris positions`() =
        testScope.runCurrentTest {
            val jupiterId = CelestialObjectId("planet/jupiter")
            repository.infos[jupiterId] = objectInfo(jupiterId, "Jupiter")
            val jupiter =
                KeplerianEphemeris.geocentricPosition(SolarSystemBody.JUPITER, NOW)
            val vm = viewModel()

            vm.onSkyTap(
                xPx = WIDTH / 2f,
                yPx = HEIGHT / 2f,
                widthPx = WIDTH,
                heightPx = HEIGHT,
                camera = camera(jupiter),
                sensorFrame = false,
                densityDpPerPx = DENSITY,
                overCamera = false,
            )
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(jupiterId)
        }

    @Test
    fun `tapping a star past the magnitude limit selects nothing`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection(magnitude = 6.0)
            val vm = viewModel(magnitudeLimit = 4.0)

            vm.tapAtCenter()
            runCurrent()

            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `tapping a star within the magnitude limit still selects it`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection(magnitude = 3.0)
            val vm = viewModel(magnitudeLimit = 4.0)

            vm.tapAtCenter()
            runCurrent()

            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `a planet past the magnitude limit is not tappable but a bright one is`() =
        testScope.runCurrentTest {
            // Neptune is about magnitude 7.8, far past any limit the slider offers.
            val neptuneId = CelestialObjectId("planet/neptune")
            repository.infos[neptuneId] = objectInfo(neptuneId, "Neptune")
            val neptune = KeplerianEphemeris.geocentricPosition(SolarSystemBody.NEPTUNE, NOW)
            val vm = viewModel(magnitudeLimit = 1.0)

            vm.onSkyTap(
                xPx = WIDTH / 2f,
                yPx = HEIGHT / 2f,
                widthPx = WIDTH,
                heightPx = HEIGHT,
                camera = camera(neptune),
                sensorFrame = false,
                densityDpPerPx = DENSITY,
                overCamera = false,
            )
            runCurrent()
            assertThat(vm.card.value?.id).isNull()

            val tolerant = viewModel(magnitudeLimit = null)
            tolerant.onSkyTap(
                xPx = WIDTH / 2f,
                yPx = HEIGHT / 2f,
                widthPx = WIDTH,
                heightPx = HEIGHT,
                camera = camera(neptune),
                sensorFrame = false,
                densityDpPerPx = DENSITY,
                overCamera = false,
            )
            runCurrent()
            assertThat(tolerant.card.value?.id).isEqualTo(neptuneId)
        }

    @Test
    fun `a planet card shows its current magnitude`() =
        testScope.runCurrentTest {
            val jupiterId = CelestialObjectId("planet/jupiter")
            repository.infos[jupiterId] = objectInfo(jupiterId, "Jupiter")
            val vm = viewModel()

            vm.show(jupiterId)
            runCurrent()

            // Jupiter is always brighter than -1 and never brighter than -3.
            assertThat(liveMagnitude(vm)).isIn(-3.0..-1.0)
        }

    @Test
    fun `the Sun card shows its magnitude near minus 27`() =
        testScope.runCurrentTest {
            repository.infos[SUN_ID] = objectInfo(SUN_ID, "Sun")
            val vm = viewModel()

            vm.show(SUN_ID)
            runCurrent()

            assertThat(liveMagnitude(vm)).isIn(-27.5..-26.0)
        }

    @Test
    fun `the Moon card shows a magnitude`() =
        testScope.runCurrentTest {
            repository.infos[MOON_ID] = objectInfo(MOON_ID, "Moon")
            val vm = viewModel()

            vm.show(MOON_ID)
            runCurrent()

            assertThat(liveMagnitude(vm)).isIn(-13.0..-2.0)
        }

    @Test
    fun `the live facts carry the map time the card counts days from`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val vm = viewModel(at = NOW + 3.hours)

            vm.show(SIRIUS_ID)
            runCurrent()

            val live = vm.live.value
            assertThat(live?.time).isEqualTo(NOW + 3.hours)
            assertThat(live).isEqualTo(CardLive(live?.now.orEmpty(), null, NOW + 3.hours))
        }

    @Test
    fun `the card time is the travelled time and survives the upcoming update`() =
        testScope.runCurrentTest {
            val travelled = NOW + 400.days
            val gate = CompletableDeferred<List<SatellitePass>>()
            val vm =
                viewModel(
                    satellites = listOf(issAt(SIRIUS_POSITION)),
                    passSearch = { gate.await() },
                    at = travelled,
                )

            vm.show(ISS_ID)
            runCurrent()
            assertThat(vm.live.value).isEqualTo(CardLive(emptyList(), null, travelled))

            gate.complete(listOf(pass()))
            runCurrent()
            val live = vm.live.value
            assertThat(live?.upcoming).isInstanceOf(Upcoming.Events::class)
            assertThat(live).isEqualTo(CardLive(emptyList(), live?.upcoming, travelled))
        }

    @Test
    fun `the card of a star the limit hides says it is too faint to see`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Faint").copy(layerKind = LayerKind.STARS, magnitude = 6.0)
            val hidden = viewModel(magnitudeLimit = 4.0)
            val shown = viewModel(magnitudeLimit = null)

            hidden.show(SIRIUS_ID)
            runCurrent()
            assertThat(hidden.live.value?.now.orEmpty()).contains(CardFact.TooFaint)

            shown.show(SIRIUS_ID)
            runCurrent()
            assertThat(shown.live.value?.now.orEmpty()).doesNotContain(CardFact.TooFaint)
        }

    @Test
    fun `the card of a star horizon dimming hides says it is too faint to see`() =
        testScope.runCurrentTest {
            // Within the 6.0 limit, but below the horizon dimming takes 1.5 off it.
            val nadir = -SkyModel.localFrame(NOW, LONDON).up
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Low").copy(
                    layerKind = LayerKind.STARS,
                    magnitude = 5.5,
                    position = RaDec.fromGeocentricVector(nadir),
                )

            fun card(dimming: Boolean): List<CardFact> {
                val fake = FakeSettings()
                fake.faintestStarState.value = 6.0
                fake.dimTowardHorizonState.value = dimming
                val vm = viewModel(skySettings = SkySettings(fake))
                vm.show(SIRIUS_ID)
                runCurrent()
                return vm.live.value?.now.orEmpty()
            }
            assertThat(card(dimming = true)).contains(CardFact.TooFaint)
            assertThat(card(dimming = false)).doesNotContain(CardFact.TooFaint)
        }

    @Test
    fun `a planet's card judges too faint by where the planet is now`() =
        testScope.runCurrentTest {
            val uranus = SolarSystemBody.URANUS
            val uranusId = CelestialObjectId("planet/uranus")
            val below =
                hourBelowHorizon {
                    KeplerianEphemeris.topocentricPosition(uranus, it, LONDON).toGeocentricVector()
                }
            // Its catalog position, overhead, must not count: Uranus itself is below the horizon.
            val overhead = RaDec.fromGeocentricVector(SkyModel.localFrame(below, LONDON).up)
            repository.infos[uranusId] = objectInfo(uranusId, "Uranus").copy(position = overhead)
            val limit = KeplerianEphemeris.magnitude(uranus, below) + 0.5
            val vm = viewModel(at = below, skySettings = limitOf(limit, dimming = true))

            vm.show(uranusId)
            runCurrent()

            assertThat(vm.live.value?.now.orEmpty()).contains(CardFact.TooFaint)
        }

    @Test
    fun `a star horizon dimming hides can be tapped only when searched for`() =
        testScope.runCurrentTest {
            // Within the 6.0 limit, but below the horizon, where dimming takes 1.5 off it.
            givenCardedStarAtLookDirection(magnitude = 5.5)
            val look = RaDec(LOOK_RA, LOOK_DEC).toGeocentricVector()
            val below = hourBelowHorizon { look }

            fun tapped(
                dimming: Boolean,
                pin: PinnedObject? = null,
                at: Instant = below,
            ): CelestialObjectId? {
                val vm = viewModel(at = at, skySettings = limitOf(6.0, dimming), searchPin = pin)
                vm.tapAtCenter()
                runCurrent()
                return vm.card.value?.id
            }
            assertThat(tapped(dimming = true)).isNull()
            assertThat(tapped(dimming = false)).isEqualTo(SIRIUS_ID)
            val pin = PinnedObject(look, "Sirius", magnitude = 5.5, id = SIRIUS_ID)
            assertThat(tapped(dimming = true, pin = pin)).isEqualTo(SIRIUS_ID)
            // High in the sky, past the dimming's 15°, the same star is tappable with it on.
            val high = firstHour { altitudeSin(look, it) > 0.5 }
            assertThat(tapped(dimming = true, at = high)).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `a planet horizon dimming hides can be tapped only when searched for`() =
        testScope.runCurrentTest {
            val uranus = SolarSystemBody.URANUS
            val uranusId = SolarSystemIds.idFor(uranus)
            repository.infos[uranusId] = objectInfo(uranusId, "Uranus")

            fun position(at: Instant) =
                KeplerianEphemeris.topocentricPosition(uranus, at, LONDON).toGeocentricVector()
            val below = hourBelowHorizon(::position)
            val limit = KeplerianEphemeris.magnitude(uranus, below) + 0.5
            val camera = camera(RaDec.fromGeocentricVector(position(below)))

            fun tapped(pinned: Boolean): CelestialObjectId? {
                val vm =
                    viewModel(
                        at = below,
                        skySettings = limitOf(limit, dimming = true),
                        searchPinBody = uranus.takeIf { pinned },
                    )
                vm.tapAtCenter(camera = camera)
                runCurrent()
                return vm.card.value?.id
            }
            assertThat(tapped(pinned = false)).isNull()
            assertThat(tapped(pinned = true)).isEqualTo(uranusId)
        }

    /** The first hour from [NOW] at which [direction] is well below London's horizon. */
    private fun hourBelowHorizon(direction: (Instant) -> Vector3): Instant =
        firstHour { altitudeSin(direction(it), it) < -0.2 }

    private fun firstHour(condition: (Instant) -> Boolean): Instant =
        (0 until 24).map { NOW + it.hours }.firstOrNull(condition)
            ?: error("no hour in the day after NOW meets the condition")

    private fun altitudeSin(
        direction: Vector3,
        at: Instant,
    ) = direction.normalized() dot SkyModel.localFrame(at, LONDON).up.normalized()

    private fun limitOf(
        limit: Double,
        dimming: Boolean,
    ): SkySettings {
        val fake = FakeSettings()
        fake.faintestStarState.value = limit
        fake.dimTowardHorizonState.value = dimming
        return SkySettings(fake)
    }

    @Test
    fun `the pin drawn for a searched faint star can be tapped without a curated card`() =
        testScope.runCurrentTest {
            repository.cardedIds = emptySet()
            // Past the limit, so the stars layer is told not to draw it; only the pin is there.
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Faint").copy(layerKind = LayerKind.STARS, magnitude = 6.0)
            val pin =
                PinnedObject(
                    RaDec(LOOK_RA, LOOK_DEC).toGeocentricVector(),
                    "Faint",
                    magnitude = 6.0,
                    id = SIRIUS_ID,
                )

            val withPin = viewModel(magnitudeLimit = 4.0, searchPin = pin)
            withPin.tapAtCenter()
            runCurrent()
            assertThat(withPin.card.value?.id).isEqualTo(SIRIUS_ID)

            val withoutPin = viewModel(magnitudeLimit = 4.0)
            withoutPin.tapAtCenter()
            runCurrent()
            assertThat(withoutPin.card.value).isNull()
        }

    @Test
    fun `a star revealed by zoom can be tapped and one hidden at the same limit cannot`() =
        testScope.runCurrentTest {
            givenCardedStarAtLookDirection(magnitude = 5.0)

            fun limit(
                zoomReveals: Boolean,
                fovDeg: Double,
            ): SkySettings {
                val fake = FakeSettings()
                fake.faintestStarState.value = 4.0
                fake.zoomRevealsState.value = zoomReveals
                fake.dimTowardHorizonState.value = false
                return SkySettings(fake).also { it.reportFov(fovDeg) }
            }

            val zoomed = viewModel(skySettings = limit(zoomReveals = true, fovDeg = 3.0))
            zoomed.tapAtCenter()
            runCurrent()
            assertThat(zoomed.card.value?.id).isEqualTo(SIRIUS_ID)

            val wide = viewModel(skySettings = limit(zoomReveals = true, fovDeg = 45.0))
            wide.tapAtCenter()
            runCurrent()
            assertThat(wide.card.value).isNull()

            val off = viewModel(skySettings = limit(zoomReveals = false, fovDeg = 3.0))
            off.tapAtCenter()
            runCurrent()
            assertThat(off.card.value).isNull()
        }

    @Test
    fun `the info button for a searched faint star opens a card that says so`() =
        testScope.runCurrentTest {
            // The search bar's info button is show(objectId) with the search target's id.
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Faint").copy(layerKind = LayerKind.STARS, magnitude = 6.0)
            val vm = viewModel(magnitudeLimit = 4.0)

            vm.show(SIRIUS_ID)
            runCurrent()

            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
            assertThat(vm.live.value?.now.orEmpty()).contains(CardFact.TooFaint)
        }

    @Test
    fun `a planet past the limit says it is too faint and a bright one does not`() =
        testScope.runCurrentTest {
            val neptuneId = CelestialObjectId("planet/neptune")
            repository.infos[neptuneId] = objectInfo(neptuneId, "Neptune").copy(magnitude = 7.8)
            val vm = viewModel(magnitudeLimit = 1.0)

            vm.show(neptuneId)
            runCurrent()

            assertThat(vm.live.value?.now.orEmpty()).contains(CardFact.TooFaint)

            val jupiterId = CelestialObjectId("planet/jupiter")
            repository.infos[jupiterId] = objectInfo(jupiterId, "Jupiter")
            vm.show(jupiterId)
            runCurrent()
            assertThat(vm.live.value?.now.orEmpty()).doesNotContain(CardFact.TooFaint)
        }

    @Test
    fun `an active meteor shower is tappable at its radiant`() =
        testScope.runCurrentTest {
            repository.infos[PERSEIDS_ID] = objectInfo(PERSEIDS_ID, "Perseids")
            repository.showers.value = listOf(activeShower())
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(PERSEIDS_ID)
        }

    @Test
    fun `an out-of-season shower is not tappable`() =
        testScope.runCurrentTest {
            // Same radiant, dead ahead — but `now` sits outside the activity window, so the
            // layer draws nothing there and the tap must find nothing.
            repository.infos[PERSEIDS_ID] = objectInfo(PERSEIDS_ID, "Perseids")
            repository.showers.value =
                listOf(
                    activeShower().copy(
                        activeFrom = MonthDay(11, 1),
                        peak = MonthDay(11, 17),
                        activeTo = MonthDay(11, 30),
                    ),
                )
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `showers on a hidden layer are not tappable`() =
        testScope.runCurrentTest {
            repository.infos[PERSEIDS_ID] = objectInfo(PERSEIDS_ID, "Perseids")
            repository.showers.value = listOf(activeShower())
            settings.setLayerEnabled(MeteorShowerLayer.LAYER_ID, false)
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `a shower without a curated card is tappable`() =
        testScope.runCurrentTest {
            repository.infos[PERSEIDS_ID] = objectInfo(PERSEIDS_ID, "Perseids")
            repository.cardedIds = emptySet()
            repository.showers.value = listOf(activeShower())
            val vm = viewModel()

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(PERSEIDS_ID)
        }

    @Test
    fun `a hidden solar-system layer hides its bodies from taps`() =
        testScope.runCurrentTest {
            val jupiterId = CelestialObjectId("planet/jupiter")
            repository.infos[jupiterId] = objectInfo(jupiterId, "Jupiter")
            settings.setLayerEnabled(SolarSystemLayer.LAYER_ID, false)
            val jupiter =
                KeplerianEphemeris.geocentricPosition(SolarSystemBody.JUPITER, NOW)
            val vm = viewModel()

            vm.onSkyTap(
                xPx = WIDTH / 2f,
                yPx = HEIGHT / 2f,
                widthPx = WIDTH,
                heightPx = HEIGHT,
                camera = camera(jupiter),
                sensorFrame = false,
                densityDpPerPx = DENSITY,
                overCamera = false,
            )
            runCurrent()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `a satellite is tappable and opens its synthesized card`() =
        testScope.runCurrentTest {
            // No catalog row: the card exists only as the tracked satellite's own.
            val vm = viewModel(satellites = listOf(issAt(RaDec(LOOK_RA, LOOK_DEC))))

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(ISS_ID)
        }

    @Test
    fun `a satellite card takes its prose and image from its catalog row`() =
        testScope.runCurrentTest {
            repository.infos[ISS_ID] =
                objectInfo(ISS_ID, "").copy(
                    description = "The station",
                    imageRef = "spacecraft/nasa_iss.webp",
                )
            val vm = viewModel(satellites = listOf(issAt(RaDec(LOOK_RA, LOOK_DEC))))

            vm.show(ISS_ID)
            runCurrent()

            assertThat(vm.card.value?.name).isEqualTo("ISS (ZARYA)")
            assertThat(vm.card.value?.description).isEqualTo("The station")
            assertThat(vm.card.value?.imageRef).isEqualTo("spacecraft/nasa_iss.webp")
        }

    @Test
    fun `a satellite that is not currently tracked has no card despite its catalog row`() =
        testScope.runCurrentTest {
            repository.infos[ISS_ID] = objectInfo(ISS_ID, "")
            val vm = viewModel()

            vm.show(ISS_ID)
            runCurrent()

            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `show opens a satellite card by its id as a widget pass row does`() =
        testScope.runCurrentTest {
            val vm = viewModel(satellites = listOf(issAt(RaDec(LOOK_RA, LOOK_DEC))))

            vm.show(ISS_ID)
            runCurrent()
            assertThat(vm.card.value?.name).isEqualTo("ISS (ZARYA)")
        }

    @Test
    fun `a satellite card has no rise-set line`() =
        testScope.runCurrentTest {
            // Its position is a moment's snapshot; solved as a fixed point it would give
            // confident nonsense times.
            val vm = viewModel(satellites = listOf(issAt(SIRIUS_POSITION)))

            vm.show(ISS_ID)
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(ISS_ID)
            assertThat(vm.riseSetState()).isNull()
        }

    @Test
    fun `a fixed-position card carries the next rise and set after now`() =
        testScope.runCurrentTest {
            // Sirius from London crosses the horizon twice a day; both events land in the
            // day after `now`.
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Sirius").copy(position = SIRIUS_POSITION)
            val vm = viewModel()

            vm.show(SIRIUS_ID)
            runCurrent()
            val times = vm.riseSetState() as RiseSetState.Times
            assertThat(times.rise).isNotNull()
            assertThat(times.set).isNotNull()
            assertThat(times.rise).isGreaterThan(NOW)
            assertThat(times.set).isGreaterThan(NOW)
        }

    @Test
    fun `a solar-system card resolves rise and set through the ephemeris`() =
        testScope.runCurrentTest {
            // Position-less in the catalog (the ephemeris owns it), as the planet rows are.
            val jupiterId = CelestialObjectId("planet/jupiter")
            repository.infos[jupiterId] = objectInfo(jupiterId, "Jupiter")
            val vm = viewModel()

            vm.show(jupiterId)
            runCurrent()
            val times = vm.riseSetState() as RiseSetState.Times
            assertThat(times.rise).isNotNull()
            assertThat(times.set).isNotNull()
        }

    @Test
    fun `a moon rides its parent planet for rise and set`() =
        testScope.runCurrentTest {
            val ioId = CelestialObjectId("moon/io")
            repository.infos[ioId] =
                objectInfo(ioId, "Io").copy(parent = CelestialObjectId("planet/jupiter"))
            val vm = viewModel()

            vm.show(ioId)
            runCurrent()
            assertThat(vm.riseSetState()).isInstanceOf(RiseSetState.Times::class)
        }

    @Test
    fun `circumpolar and never-risen objects report the no-crossing states`() =
        testScope.runCurrentTest {
            val polarisId = CelestialObjectId("star/polaris")
            val acruxId = CelestialObjectId("star/acrux")
            repository.infos[polarisId] =
                objectInfo(polarisId, "Polaris").copy(position = RaDec(37.955, 89.264))
            repository.infos[acruxId] =
                objectInfo(acruxId, "Acrux").copy(position = RaDec(186.650, -63.099))
            val vm = viewModel()

            // From London: Polaris never sets, Acrux never rises.
            vm.show(polarisId)
            runCurrent()
            assertThat(vm.riseSetState()).isEqualTo(RiseSetState.AlwaysAbove)

            vm.show(acruxId)
            runCurrent()
            assertThat(vm.riseSetState()).isEqualTo(RiseSetState.AlwaysBelow)
        }

    @Test
    fun `a band card has no rise-set line although it has a position`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Milky Way")
                    .copy(
                        position = SIRIUS_POSITION,
                        extent = Extent.Band(RaDec(192.859, 27.128), 10.0),
                    )
            val vm = viewModel()

            vm.show(SIRIUS_ID)
            runCurrent()

            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
            assertThat(vm.riseSetState()).isNull()
        }

    @Test
    fun `a card-only object has no rise-set line and dismiss clears it`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Sirius").copy(position = SIRIUS_POSITION)
            val shower = CelestialObjectId("shower/perseids")
            repository.infos[shower] = objectInfo(shower, "Perseids")
            val vm = viewModel()

            vm.show(SIRIUS_ID)
            runCurrent()
            assertThat(vm.riseSetState()).isNotNull()

            vm.show(shower)
            runCurrent()
            assertThat(vm.riseSetState()).isNull()

            vm.show(SIRIUS_ID)
            runCurrent()
            vm.dismiss()
            assertThat(vm.riseSetState()).isNull()
        }

    @Test
    fun `a satellite card lists its upcoming passes`() =
        testScope.runCurrentTest {
            val passes = listOf(pass())
            val vm =
                viewModel(satellites = listOf(issAt(SIRIUS_POSITION)), upcomingPasses = passes)

            vm.show(ISS_ID)
            runCurrent()
            val upcoming = vm.live.value?.upcoming as Upcoming.Events
            assertThat(upcoming.events.map { (it as SkyEvent.SatellitePassTonight).pass })
                .isEqualTo(passes)
        }

    @Test
    fun `a satellite card with no passes says nothing is coming`() =
        testScope.runCurrentTest {
            val vm = viewModel(satellites = listOf(issAt(SIRIUS_POSITION)))

            vm.show(ISS_ID)
            runCurrent()
            assertThat(vm.live.value?.upcoming)
                .isEqualTo(Upcoming.NothingComing(UpcomingKind.SATELLITE_PASSES))
        }

    @Test
    fun `a satellite card with stale elements says the data is too old`() =
        testScope.runCurrentTest {
            val vm =
                viewModel(
                    satellites = listOf(issAt(SIRIUS_POSITION)),
                    upcomingPasses = listOf(pass()),
                    passTimesReliable = false,
                )

            vm.show(ISS_ID)
            runCurrent()
            assertThat(vm.live.value?.upcoming).isEqualTo(Upcoming.DataTooOld)
        }

    @Test
    fun `the Moon card lists the next full moon and new moon and eclipse`() =
        testScope.runCurrentTest {
            val moonId = SolarSystemIds.idFor(SolarSystemBody.MOON)
            repository.infos[moonId] = objectInfo(moonId, "Moon")
            val vm = viewModel()

            vm.show(moonId)
            runCurrent()
            val events = (vm.live.value?.upcoming as Upcoming.Events).events
            val phases = events.filterIsInstance<SkyEvent.MoonPhaseTonight>()
            assertThat(phases.map { it.phase }.toSet())
                .isEqualTo(setOf(LunarPhase.FULL, LunarPhase.NEW))
            phases.forEach {
                assertThat(it.time)
                    .isEqualTo(nextLunarPhaseEvent(it.phase, NOW, KeplerianEphemeris))
            }
            assertThat(events.filterIsInstance<SkyEvent.LunarEclipseUpcoming>().size)
                .isEqualTo(1)
        }

    @Test
    fun `the Moon card lists its upcoming events soonest first`() =
        testScope.runCurrentTest {
            val moonId = SolarSystemIds.idFor(SolarSystemBody.MOON)
            repository.infos[moonId] = objectInfo(moonId, "Moon")
            val vm = viewModel()

            vm.show(moonId)
            runCurrent()
            val times =
                (vm.live.value?.upcoming as Upcoming.Events).events.map {
                    if (it is SkyEvent.MoonPhaseTonight) {
                        it.time
                    } else {
                        (it as SkyEvent.LunarEclipseUpcoming).circumstances.greatestEclipse
                    }
                }
            assertThat(times).isEqualTo(times.sorted())
        }

    @Test
    fun `now facts are published before the upcoming search finishes`() =
        testScope.runCurrentTest {
            val gate = CompletableDeferred<List<SatellitePass>>()
            val vm =
                viewModel(
                    satellites = listOf(issAt(SIRIUS_POSITION)),
                    passSearch = { gate.await() },
                )

            vm.show(ISS_ID)
            runCurrent()
            assertThat(vm.live.value?.now).isEqualTo(emptyList<CardFact>())
            assertThat(vm.live.value?.upcoming).isNull()

            gate.complete(listOf(pass()))
            runCurrent()
            assertThat(vm.live.value?.upcoming).isInstanceOf(Upcoming.Events::class)
        }

    @Test
    fun `a pass search finishing after a card switch does not write under the new card`() =
        testScope.runCurrentTest {
            val gate = CompletableDeferred<List<SatellitePass>>()
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Sirius").copy(position = SIRIUS_POSITION)
            // Ignores cancellation, as a non-suspending caller-supplied lambda would.
            val vm =
                viewModel(
                    satellites = listOf(issAt(SIRIUS_POSITION)),
                    passSearch = { withContext(NonCancellable) { gate.await() } },
                )

            vm.show(ISS_ID)
            runCurrent()
            vm.show(SIRIUS_ID)
            runCurrent()
            gate.complete(listOf(pass()))
            runCurrent()

            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
            assertThat(vm.live.value?.upcoming).isNull()
        }

    @Test
    fun `the Moon card carries phase and illumination and age beside rise and set`() =
        testScope.runCurrentTest {
            val moonId = SolarSystemIds.idFor(SolarSystemBody.MOON)
            repository.infos[moonId] = objectInfo(moonId, "Moon")
            val vm = viewModel()

            vm.show(moonId)
            runCurrent()
            val expected = moonWidgetModel(NOW, location = null)
            val now = vm.live.value?.now.orEmpty()
            assertThat(now.filterIsInstance<CardFact.RiseSet>()).isNotEmpty()
            assertThat(now.filterIsInstance<CardFact.MoonPhase>())
                .isEqualTo(
                    listOf(
                        CardFact.MoonPhase(
                            expected.phase,
                            expected.illuminationPercent,
                            expected.waxing,
                            mirrored = false,
                        ),
                    ),
                )
            assertThat(now.filterIsInstance<CardFact.MoonAge>())
                .isEqualTo(listOf(CardFact.MoonAge(expected.dayOfCycle)))
        }

    @Test
    fun `the Moon phase is mirrored for a southern observer only`() =
        testScope.runCurrentTest {
            val moonId = SolarSystemIds.idFor(SolarSystemBody.MOON)
            repository.infos[moonId] = objectInfo(moonId, "Moon")
            val flags =
                listOf(SYDNEY, LONDON, LatLong(0.0, 0.0)).map { place ->
                    val vm = viewModel(observer = place)
                    vm.show(moonId)
                    runCurrent()
                    vm.live.value
                        ?.now
                        .orEmpty()
                        .filterIsInstance<CardFact.MoonPhase>()
                        .single()
                        .mirrored
                }
            assertThat(flags).isEqualTo(listOf(true, false, false))
        }

    @Test
    fun `only the Moon card carries Moon facts`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Sirius").copy(position = SIRIUS_POSITION)
            val vm = viewModel()

            vm.show(SIRIUS_ID)
            runCurrent()
            val now = vm.live.value?.now.orEmpty()
            assertThat(now.filterIsInstance<CardFact.MoonAge>()).isEmpty()
            assertThat(now.filterIsInstance<CardFact.MoonPhase>()).isEmpty()
        }

    @Test
    fun `a meteor shower card lists its next peak`() =
        testScope.runCurrentTest {
            repository.infos[PERSEIDS_ID] = objectInfo(PERSEIDS_ID, "Perseids")
            repository.showers.value = listOf(activeShower())
            val vm = viewModel()

            vm.show(PERSEIDS_ID)
            runCurrent()
            val events = (vm.live.value?.upcoming as Upcoming.Events).events
            assertThat((events.single() as SkyEvent.ShowerPeak).shower.id).isEqualTo(PERSEIDS_ID)
        }

    @Test
    fun `a well placed planet card lists when and where to look`() =
        testScope.runCurrentTest {
            val jupiter = SolarSystemIds.idFor(SolarSystemBody.JUPITER)
            repository.infos[jupiter] = objectInfo(jupiter, "Jupiter")
            // Jupiter near its 2023-11-03 opposition: high all evening in London.
            val vm = viewModel(at = Instant.parse("2023-11-10T17:00:00Z"))

            vm.show(jupiter)
            runCurrent()
            val events = (vm.live.value?.upcoming as Upcoming.Events).events
            assertThat((events.single() as SkyEvent.WellPlacedPlanet).body)
                .isEqualTo(SolarSystemBody.JUPITER)
        }

    @Test
    fun `the Sun card shows the next solar eclipse seen from here`() =
        testScope.runCurrentTest {
            val sun = SolarSystemIds.idFor(SolarSystemBody.SUN)
            repository.infos[sun] = objectInfo(sun, "Sun")
            val vm = viewModel()

            vm.show(sun)
            runCurrent()
            // From London, the deep partial of 12 August 2026.
            val events = (vm.live.value?.upcoming as Upcoming.Events).events
            val eclipse = events.filterIsInstance<SkyEvent.SolarEclipseUpcoming>().single()
            assertThat(eclipse.circumstances.greatestEclipse.toString()).startsWith("2026-08-12")
        }

    @Test
    fun `an ordinary card has no upcoming section`() =
        testScope.runCurrentTest {
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Sirius").copy(position = SIRIUS_POSITION)
            val vm = viewModel()

            vm.show(SIRIUS_ID)
            runCurrent()
            assertThat(vm.live.value?.upcoming).isNull()
        }

    @Test
    fun `a constellation card carries its own figure`() =
        testScope.runCurrentTest {
            val orion = CelestialObjectId("constellation/orion")
            val strokes = listOf(listOf(RaDec(88.8, 7.4), RaDec(78.6, -8.2)))
            val lyra = CelestialObjectId("constellation/lyra")
            repository.figures.value =
                listOf(Figure(lyra, listOf(listOf(RaDec(279.2, 38.8)))), Figure(orion, strokes))
            repository.infos[orion] =
                objectInfo(orion, "Orion").copy(
                    type = TypeCode("constellation"),
                    layerKind = LayerKind.CONSTELLATIONS,
                )
            val vm = viewModel()

            vm.show(orion)
            runCurrent()
            assertThat(vm.live.value?.figure).isEqualTo(strokes)
        }

    @Test
    fun `other cards carry no figure`() =
        testScope.runCurrentTest {
            repository.figures.value = listOf(Figure(SIRIUS_ID, listOf(listOf(SIRIUS_POSITION))))
            repository.infos[SIRIUS_ID] =
                objectInfo(SIRIUS_ID, "Sirius").copy(layerKind = LayerKind.STARS)
            val vm = viewModel()

            vm.show(SIRIUS_ID)
            runCurrent()
            assertThat(vm.live.value?.figure).isEmpty()
        }

    @Test
    fun `asSearchHit carries the card's search payload`() {
        val info =
            objectInfo(SIRIUS_ID, "Sirius").copy(
                position = RaDec(101.287, -16.716),
                searchSubtext = "Star in Canis Major",
                searchFovDeg = 20.0,
            )
        val hit = viewModel().asSearchHit(info)
        assertThat(hit.id).isEqualTo(SIRIUS_ID)
        assertThat(hit.name).isEqualTo("Sirius")
        assertThat(hit.subtext).isEqualTo("Star in Canis Major")
        assertThat(hit.position).isEqualTo(RaDec(101.287, -16.716))
        assertThat(hit.searchFovDeg).isEqualTo(20.0)
    }

    @Test
    fun `findability needs a position or an ephemeris body`() {
        val vm = viewModel()
        val positioned = objectInfo(SIRIUS_ID, "Sirius").copy(position = RaDec(1.0, 2.0))
        val planet = objectInfo(CelestialObjectId("planet/neptune"), "Neptune")
        val moon =
            objectInfo(CelestialObjectId("moon/io"), "Io")
                .copy(parent = CelestialObjectId("planet/jupiter"))
        val shower = objectInfo(CelestialObjectId("shower/perseids"), "Perseids")

        assertThat(vm.isFindable(positioned)).isTrue()
        assertThat(vm.isFindable(planet)).isTrue()
        assertThat(vm.isFindable(moon)).isTrue()
        assertThat(vm.isFindable(shower)).isFalse()
    }

    private fun liveMagnitude(vm: ObjectInfoViewModel): Double? =
        vm.live.value
            ?.now
            ?.filterIsInstance<CardFact.Magnitude>()
            ?.firstOrNull()
            ?.value

    private fun star(
        id: CelestialObjectId,
        offsetDeg: Double,
    ) = catalogObject(id, RaDec(LOOK_RA, LOOK_DEC + offsetDeg))

    /** Puts [stars] on the map; those not already in the repository get a sparse, uncarded card. */
    private fun givenStars(vararg stars: CatalogObject) {
        if (repository.cardedIds == null) repository.cardedIds = repository.infos.keys.toSet()
        for (star in stars) {
            repository.infos.getOrPut(star.id) { objectInfo(star.id, star.name) }
        }
        repository.objectsByKind.getValue(LayerKind.STARS).value = stars.toList()
    }

    private fun givenCardedStarAtLookDirection(magnitude: Double = 1.0) {
        repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
        repository.objectsByKind.getValue(LayerKind.STARS).value =
            listOf(catalogObject(SIRIUS_ID, RaDec(LOOK_RA, LOOK_DEC)).copy(magnitude = magnitude))
    }

    private fun givenCardedDeepSkyAtLookDirection(magnitude: Double) {
        repository.infos[DSO_ID] =
            objectInfo(DSO_ID, "Faint Galaxy")
                .copy(layerKind = LayerKind.DEEP_SKY, magnitude = magnitude)
        repository.objectsByKind.getValue(LayerKind.DEEP_SKY).value =
            listOf(
                catalogObject(DSO_ID, RaDec(LOOK_RA, LOOK_DEC))
                    .copy(layerKind = LayerKind.DEEP_SKY, magnitude = magnitude),
            )
    }

    @Test
    fun `a deep-sky object past the magnitude limit is not tappable`() =
        testScope.runCurrentTest {
            givenCardedDeepSkyAtLookDirection(magnitude = 9.0)
            val vm = viewModel(magnitudeLimit = 4.0)

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value).isNull()
        }

    @Test
    fun `a deep-sky object within the magnitude limit is tappable`() =
        testScope.runCurrentTest {
            givenCardedDeepSkyAtLookDirection(magnitude = 3.0)
            val vm = viewModel(magnitudeLimit = 4.0)

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(DSO_ID)
        }

    @Test
    fun `a searched deep-sky object is tappable even past the limit`() =
        testScope.runCurrentTest {
            givenCardedDeepSkyAtLookDirection(magnitude = 9.0)
            val pin =
                PinnedObject(
                    direction = RaDec(LOOK_RA, LOOK_DEC).toGeocentricVector(),
                    name = "Faint Galaxy",
                    magnitude = 9.0,
                    id = DSO_ID,
                    layerKind = LayerKind.DEEP_SKY,
                    type = TypeCode("galaxy"),
                )
            val vm = viewModel(magnitudeLimit = 4.0, searchPin = pin)

            vm.tapAtCenter()
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(DSO_ID)
        }

    @Test
    fun `a hidden deep-sky object's card says it is too faint`() =
        testScope.runCurrentTest {
            givenCardedDeepSkyAtLookDirection(magnitude = 9.0)
            val vm = viewModel(magnitudeLimit = 4.0)

            vm.show(DSO_ID)
            runCurrent()
            assertThat(vm.live.value?.now.orEmpty()).contains(CardFact.TooFaint)

            val bright = viewModel(magnitudeLimit = null)
            bright.show(DSO_ID)
            runCurrent()
            assertThat(bright.live.value?.now.orEmpty()).doesNotContain(CardFact.TooFaint)
        }

    @Test
    fun `a searched planet is tappable even past the limit`() =
        testScope.runCurrentTest {
            val neptuneId = CelestialObjectId("planet/neptune")
            repository.infos[neptuneId] = objectInfo(neptuneId, "Neptune")
            val neptune = KeplerianEphemeris.geocentricPosition(SolarSystemBody.NEPTUNE, NOW)

            val pinned = viewModel(magnitudeLimit = 1.0, searchPinBody = SolarSystemBody.NEPTUNE)
            pinned.onSkyTap(
                xPx = WIDTH / 2f,
                yPx = HEIGHT / 2f,
                widthPx = WIDTH,
                heightPx = HEIGHT,
                camera = camera(neptune),
                sensorFrame = false,
                densityDpPerPx = DENSITY,
                overCamera = false,
            )
            runCurrent()
            assertThat(pinned.card.value?.id).isEqualTo(neptuneId)
        }

    private fun givenMilkyWayCard() {
        repository.infos[MILKY_WAY_ID] = objectInfo(MILKY_WAY_ID, "Milky Way")
        repository.cardedIds = repository.infos.keys.toSet()
    }

    /** A camera looking [offsetDeg] north of the Milky Way's [index]th name. */
    private fun atMilkyWayName(
        index: Int = 0,
        offsetDeg: Double = 0.0,
    ): SkyCamera {
        val name = RaDec.fromGeocentricVector(MilkyWayBand.LABEL_DIRECTIONS[index])
        return camera(RaDec(name.raDeg, name.decDeg + offsetDeg))
    }

    private fun TestScope.assertOpensMilkyWay(
        vm: ObjectInfoViewModel,
        at: SkyCamera = atMilkyWayName(),
    ) {
        var misses = 0
        vm.tapAtCenter(camera = at, onMiss = { misses++ })
        runCurrent()
        assertThat(vm.card.value?.id).isEqualTo(MILKY_WAY_ID)
        assertThat(misses).isEqualTo(0)
    }

    @Test
    fun `a tap near any of the Milky Way names opens its card`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()

            MilkyWayBand.LABEL_DIRECTIONS.indices.forEach {
                assertOpensMilkyWay(viewModel(), atMilkyWayName(it, offsetDeg = 2.0))
            }
        }

    @Test
    fun `a tap on the band away from its names is a miss`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()

            assertMiss(viewModel(), atMilkyWayName(offsetDeg = 10.0))
        }

    @Test
    fun `an object nearer the tap than a Milky Way name wins`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()
            val name = RaDec.fromGeocentricVector(MilkyWayBand.LABEL_DIRECTIONS[0])
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            repository.cardedIds = repository.infos.keys.toSet()
            repository.objectsByKind.getValue(LayerKind.STARS).value =
                listOf(catalogObject(SIRIUS_ID, RaDec(name.raDeg, name.decDeg + 0.5)))
            val vm = viewModel()

            vm.tapAtCenter(camera = atMilkyWayName(offsetDeg = 1.0))
            runCurrent()
            assertThat(vm.card.value?.id).isEqualTo(SIRIUS_ID)
        }

    @Test
    fun `the Milky Way names cannot be tapped with its experiment off`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()

            assertMiss(viewModel(milkyWayEnabled = false), atMilkyWayName())
        }

    @Test
    fun `the Milky Way names cannot be tapped with its layer off`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()
            settings.setLayerEnabled(MilkyWayLayer.LAYER_ID, false)

            assertMiss(viewModel(), atMilkyWayName())
        }

    @Test
    fun `the Milky Way names cannot be tapped with its labels off`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()
            settings.setLayerParameter(MilkyWayLayer.LAYER_ID, LayerParameter.LABELS, "false")

            assertMiss(viewModel(), atMilkyWayName())
        }

    @Test
    fun `the Milky Way names can be tapped only while the limit shows them`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()

            assertMiss(viewModel(magnitudeLimit = 4.0), atMilkyWayName())
            assertOpensMilkyWay(viewModel(magnitudeLimit = 4.5))
        }

    @Test
    fun `the Milky Way cannot be tapped where the catalog gives it no name to draw`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()
            repository.unnamed += MILKY_WAY_ID

            assertMiss(viewModel(), atMilkyWayName())
        }

    @Test
    fun `the Milky Way names cannot be tapped over the camera`() =
        testScope.runCurrentTest {
            givenMilkyWayCard()
            val vm = viewModel()
            var misses = 0

            vm.tapAtCenter(camera = atMilkyWayName(), overCamera = true, onMiss = { misses++ })
            runCurrent()
            assertThat(vm.card.value).isNull()
            assertThat(misses).isEqualTo(1)
        }

    private fun TestScope.assertMiss(
        vm: ObjectInfoViewModel,
        at: SkyCamera,
    ) {
        var misses = 0
        vm.tapAtCenter(camera = at, onMiss = { misses++ })
        runCurrent()
        assertThat(vm.card.value).isNull()
        assertThat(misses).isEqualTo(1)
    }

    private fun ObjectInfoViewModel.tapAtCenter(
        sensorFrame: Boolean = false,
        overCamera: Boolean = false,
        onMiss: () -> Unit = {},
        camera: SkyCamera = CAMERA,
    ) = onSkyTap(
        xPx = WIDTH / 2f,
        yPx = HEIGHT / 2f,
        widthPx = WIDTH,
        heightPx = HEIGHT,
        camera = camera,
        sensorFrame = sensorFrame,
        densityDpPerPx = DENSITY,
        overCamera = overCamera,
        onMiss = onMiss,
    )

    @Test
    fun `the moon card offers the widget until one is placed - then only quietly`() =
        testScope.runCurrentTest {
            repository.infos[MOON_ID] = objectInfo(MOON_ID, "Moon")
            val noWidget = viewModel(moonWidgetPlaced = { false })
            val hasWidget = viewModel(moonWidgetPlaced = { true })
            backgroundScope.launch { noWidget.widgetPromo.collect {} }
            backgroundScope.launch { hasWidget.widgetPromo.collect {} }
            backgroundScope.launch { noWidget.widgetPromoIsSun.collect {} }

            noWidget.show(MOON_ID)
            hasWidget.show(MOON_ID)
            runCurrent()

            assertThat(noWidget.widgetPromo.value).isEqualTo(WidgetPromo.OFFER)
            assertThat(hasWidget.widgetPromo.value).isEqualTo(WidgetPromo.PLACED)
            assertThat(noWidget.widgetPromoIsSun.value).isFalse()
        }

    @Test
    fun `the sun card offers the same widget row`() =
        testScope.runCurrentTest {
            repository.infos[SUN_ID] = objectInfo(SUN_ID, "Sun")
            val noWidget = viewModel(moonWidgetPlaced = { false })
            val hasWidget = viewModel(moonWidgetPlaced = { true })
            backgroundScope.launch { noWidget.widgetPromo.collect {} }
            backgroundScope.launch { hasWidget.widgetPromo.collect {} }
            backgroundScope.launch { noWidget.widgetPromoIsSun.collect {} }

            noWidget.show(SUN_ID)
            hasWidget.show(SUN_ID)
            runCurrent()

            assertThat(noWidget.widgetPromo.value).isEqualTo(WidgetPromo.OFFER)
            assertThat(hasWidget.widgetPromo.value).isEqualTo(WidgetPromo.PLACED)
            assertThat(noWidget.widgetPromoIsSun.value).isTrue()
        }

    @Test
    fun `the widget row is hidden when no card is open`() =
        testScope.runCurrentTest {
            val vm = viewModel()
            backgroundScope.launch { vm.widgetPromo.collect {} }
            runCurrent()

            assertThat(vm.widgetPromo.value).isEqualTo(WidgetPromo.HIDDEN)
        }

    @Test
    fun `other cards show no widget row`() =
        testScope.runCurrentTest {
            repository.infos[MOON_ID] = objectInfo(MOON_ID, "Moon")
            repository.infos[SIRIUS_ID] = objectInfo(SIRIUS_ID, "Sirius")
            val onSirius = viewModel()
            backgroundScope.launch { onSirius.widgetPromo.collect {} }

            onSirius.show(SIRIUS_ID)
            runCurrent()

            assertThat(onSirius.widgetPromo.value).isEqualTo(WidgetPromo.HIDDEN)
        }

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
        val LONDON = LatLong(51.51, -0.13)
        val SYDNEY = LatLong(-33.87, 151.21)

        const val WIDTH = 1080
        const val HEIGHT = 2280

        /** A typical 3x phone, so the label-inclusive tap tolerance gets a realistic scale. */
        const val DENSITY = 3f

        const val LOOK_RA = 30.0
        const val LOOK_DEC = 10.0

        val MOON_ID = SolarSystemIds.idFor(SolarSystemBody.MOON)
        val SUN_ID = SolarSystemIds.idFor(SolarSystemBody.SUN)
        val SIRIUS_ID = CelestialObjectId("star/sirius")
        val MILKY_WAY_ID = MilkyWayBand.OBJECT_ID
        val SIRIUS_POSITION = RaDec(101.287, -16.716)

        val PERSEIDS_ID = CelestialObjectId("shower/perseids")

        val ISS_ID = SatelliteIds.idFor(25544)
        val ISS_TLE =
            Tle.parse(
                line1 = "1 25544U 98067A   26227.08368470  .00004985  00000+0  97076-4 0  9993",
                line2 = "2 25544  51.6331   8.6030 0007568  47.4901 312.6726 15.49446860580882",
                name = "ISS (ZARYA)",
            )

        fun issAt(position: RaDec) =
            TrackedSatellite(
                tle = ISS_TLE,
                info = SatelliteIds.cardFor(ISS_TLE, position, null),
                position = position,
            )

        /** A shower radiating from the look direction, active on [NOW] (2026-07-03). */
        fun activeShower() =
            MeteorShower(
                id = PERSEIDS_ID,
                name = "Perseids",
                radiant = RaDec(LOOK_RA, LOOK_DEC),
                activeFrom = MonthDay(7, 1),
                peak = MonthDay(7, 15),
                activeTo = MonthDay(7, 31),
                peakZhr = 100,
            )

        val CAMERA = camera(RaDec(LOOK_RA, LOOK_DEC))

        fun camera(lookAt: RaDec) =
            SkyCamera(
                lineOfSight = lookAt.toGeocentricVector(),
                up = Vector3(0.0, 0.0, 1.0),
                fovDeg = 60.0,
            )

        val DSO_ID = CelestialObjectId("dso/test-galaxy")
        val TABIT_ID = CelestialObjectId("star/tabit")

        fun catalogObject(
            id: CelestialObjectId,
            position: RaDec,
        ) = CatalogObject(
            id = id,
            layerKind = LayerKind.STARS,
            type = TypeCode("star"),
            position = position,
            magnitude = 1.0,
            colorIndex = null,
            name = "Star",
            nameIsPrimary = true,
            searchFovDeg = null,
        )

        fun objectInfo(
            id: CelestialObjectId,
            name: String,
        ) = ObjectInfo(
            id = id,
            name = name,
            type = TypeCode("star"),
            position = null,
            parent = null,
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
