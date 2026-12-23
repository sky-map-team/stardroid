/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.tonight

import com.google.android.stardroid.analytics.Analytics
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.analytics.FakeAnalytics
import com.google.android.stardroid.analytics.NoOpAnalytics
import com.google.android.stardroid.astronomy.SatellitePass
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.FeaturedCandidate
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.clouds.CachedClouds
import com.google.android.stardroid.events.CloudCredit
import com.google.android.stardroid.events.CloudForecast
import com.google.android.stardroid.events.NightKind
import com.google.android.stardroid.events.NightWindow
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.TimelineMark
import com.google.android.stardroid.events.TonightPick
import com.google.android.stardroid.events.nightWindow
import com.google.android.stardroid.events.tonightSky
import com.google.android.stardroid.layers.FakeCatalogRepository
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.surfaces.NotificationText
import com.google.android.stardroid.surfaces.targetObjectId
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.text.TextSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TonightViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val catalog =
        FakeCatalogRepository().apply {
            featured = listOf(VEGA)
            showers.value = listOf(PERSEIDS)
        }
    private val settings = FakeSettings().apply { faintestStarState.value = 5.5 }

    // As both apps wire the sheet and the warm-up.
    private val inputs: suspend (LatLong) -> PickInputs = {
        pickInputs(it, catalog, settings, LocaleSpec("en"))
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val now = LocalDateTime(2024, 8, 11, 18, 0, 0).toInstant(TimeZone.UTC)

    private fun viewModel(
        at: Instant = now,
        location: LatLong? = LONDON,
        passes: suspend (LatLong) -> List<SatellitePass> = { emptyList() },
        notices: suspend () -> List<TonightNotice> = { emptyList() },
        limit: Int = SHEET_HIGHLIGHT_LIMIT,
        tileImage: (suspend (String) -> String?)? = null,
        analytics: Analytics = NoOpAnalytics,
        // A fake: the real replay takes seconds on the iOS simulator; TonightPickStateTest has it.
        pick: suspend (NightWindow, PickInputs) -> TonightPick? = { _, _ -> null },
        clouds: TonightClouds? = null,
        formatTime: (Instant) -> String = { "t" },
    ) = TonightViewModel(
        now = { at },
        location = { location },
        showers = { listOf(PERSEIDS) },
        passes = passes,
        notices = notices,
        words = {
            TonightWords(
                NotificationText(TextSource { id, args -> "$id(${args.joinToString()})" }) { "t" },
                formatTime = formatTime,
                formatDate = { it.toString() },
                formatDateMedium = { "${it.year} $it" },
                formatHour = { "h$it" },
            )
        },
        pickInputs = inputs,
        zone = { TimeZone.UTC },
        computeContext = dispatcher,
        limit = limit,
        tileImage = tileImage,
        analytics = analytics,
        pick = pick,
        cloudSource = clouds,
    )

    @Test
    fun `opening logs where the sheet was opened from`() =
        runTest(dispatcher) {
            val analytics = FakeAnalytics()
            val vm = viewModel(analytics = analytics)
            vm.open(AnalyticsEvents.TONIGHT_SOURCE_WIDGET)
            runCurrent()

            val event = analytics.events.single()
            assertThat(event.name).isEqualTo(AnalyticsEvents.TONIGHT_SHEET_OPENED_EVENT)
            assertThat(event.params)
                .isEqualTo(mapOf(AnalyticsEvents.TONIGHT_SOURCE to "widget"))
        }

    @Test
    fun `a tap logs its action and the object`() =
        runTest(dispatcher) {
            val analytics = FakeAnalytics()
            val vm = viewModel(analytics = analytics)
            vm.logAction(AnalyticsEvents.TONIGHT_ACTION_FIND, "planet/mars")

            val event = analytics.events.single()
            assertThat(event.name).isEqualTo(AnalyticsEvents.TONIGHT_ACTION_EVENT)
            assertThat(event.params)
                .isEqualTo(
                    mapOf(
                        AnalyticsEvents.TONIGHT_ACTION to "find",
                        AnalyticsEvents.OBJECT_INFO_ID to "planet/mars",
                    ),
                )
        }

    @Test
    fun `a share tap logs one event with no parameters`() =
        runTest(dispatcher) {
            val analytics = FakeAnalytics()
            viewModel(analytics = analytics).logShare()

            val event = analytics.events.single()
            assertThat(event.name).isEqualTo(AnalyticsEvents.TONIGHT_SHARE_EVENT)
            assertThat(event.params).isEmpty()
        }

    @Test
    fun `it is hidden until opened and hidden again after closing`() =
        runTest(dispatcher) {
            val vm = viewModel()
            assertThat(vm.visible.value).isFalse()

            vm.open(SOURCE)
            runCurrent()
            assertThat(vm.visible.value).isTrue()

            vm.close()
            assertThat(vm.visible.value).isFalse()
        }

    @Test
    fun `the rows are the highlights tonightSky ranks and each opens its object`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.open(SOURCE)
            runCurrent()

            val expected = tonightSky(now, LONDON, listOf(PERSEIDS), TimeZone.UTC)
            val state = vm.state.value!!
            assertThat(state.rows.size).isEqualTo(expected.highlights.size)
            assertThat(state.rows.first().targetId).isEqualTo("shower/perseids")
        }

    @Test
    fun `coming up lists the next events soonest first and leaves out tonight`() =
        runTest(dispatcher) {
            // The Perseids peak tonight, so they are a highlight and not coming up.
            val vm = viewModel()
            vm.open(SOURCE)
            runCurrent()

            val rows = vm.state.value!!.comingUp
            assertThat(rows.size).isAtMost(3)
            assertThat(rows.map { it.days }).isEqualTo(rows.map { it.days }.sorted())
            assertThat(rows.any { it.targetId == "shower/perseids" }).isFalse()
        }

    @Test
    fun `a coming-up shower row carries its name and days and date and card`() =
        runTest(dispatcher) {
            val vm = viewModel(at = LocalDateTime(2024, 7, 20, 18, 0, 0).toInstant(TimeZone.UTC))
            vm.open(SOURCE)
            runCurrent()

            val row = vm.state.value!!.comingUp.single { it.kind == ComingUpKind.SHOWER_PEAK }
            assertThat(row.title).isEqualTo("Perseids")
            assertThat(row.days).isEqualTo(22)
            assertThat(row.date).isEqualTo("2024-08-12")
            assertThat(row.targetId).isEqualTo("shower/perseids")
        }

    @Test
    fun `moon rows open the Moon and eclipse rows need a location`() =
        runTest(dispatcher) {
            val at = LocalDateTime(2024, 3, 20, 18, 0, 0).toInstant(TimeZone.UTC)
            val vm = viewModel(at = at, location = null)
            vm.open(SOURCE)
            runCurrent()

            val rows = vm.state.value!!.comingUp
            assertThat(rows.any { it.kind == ComingUpKind.ECLIPSE }).isFalse()
            rows.filter { it.kind != ComingUpKind.SHOWER_PEAK }
                .forEach { assertThat(it.targetId).isEqualTo("planet/moon") }
        }

    @Test
    fun `a shower peaking under a dark Moon is flagged as dark skies`() =
        runTest(dispatcher) {
            // New Moon 2023-08-16, so the 12th is a thin crescent; 2025-08-12 is nearly full.
            val dark = darkSkiesFor(LocalDateTime(2023, 7, 20, 18, 0, 0))
            val bright = darkSkiesFor(LocalDateTime(2025, 7, 20, 18, 0, 0))

            assertThat(dark).isTrue()
            assertThat(bright).isFalse()
        }

    @Test
    fun `a solar eclipse row opens the Sun`() =
        runTest(dispatcher) {
            val at = LocalDateTime(2024, 3, 26, 18, 0, 0).toInstant(TimeZone.UTC)
            val vm = viewModel(at = at, location = DENVER)
            vm.open(SOURCE)
            runCurrent()

            val eclipse = vm.state.value!!.comingUp.single { it.kind == ComingUpKind.ECLIPSE }
            assertThat(eclipse.targetId).isEqualTo("planet/sun")
        }

    @Test
    fun `without a location there is no header but there is a date`() =
        runTest(dispatcher) {
            val vm = viewModel(location = null)
            vm.open(SOURCE)
            runCurrent()

            val state = vm.state.value!!
            assertThat(state.window).isNull()
            assertThat(state.header).isNull()
            assertThat(state.date).isEqualTo("2024-08-11")
        }

    @Test
    fun `the header is tonight's night at the saved location`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.open(SOURCE)
            runCurrent()

            val state = vm.state.value!!
            assertThat(state.window).isEqualTo(nightWindow(now, LONDON))
            assertThat(state.header!!.kind).isEqualTo(NightKind.NORMAL)
            assertThat(state.header!!.sunset).isEqualTo("t")
            assertThat(state.header!!.dark).isEqualTo(DarkSpan("t", "t"))
            assertThat(state.header!!.sunrise).isEqualTo("t")
        }

    @Test
    fun `the timeline spans the night and carries its labels`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.open(SOURCE)
            runCurrent()

            val state = vm.state.value!!
            val timeline = state.timeline!!
            assertThat(timeline.window).isEqualTo(state.window)
            assertThat(timeline.bands.isNotEmpty()).isTrue()
            val labels = state.timelineLabels!!
            assertThat(labels.ticks.isNotEmpty()).isTrue()
            assertThat(labels.ticks.all { it.label.startsWith("h") }).isTrue()
            assertThat(labels.lanes.size).isEqualTo(timeline.lanes.size)
        }

    @Test
    fun `before sunset the now line is not drawn`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.state.value!!.timelineLabels!!.now).isNull()
        }

    @Test
    fun `after dark the now line is the moment of opening`() =
        runTest(dispatcher) {
            val late = LocalDateTime(2024, 8, 12, 23, 0, 0).toInstant(TimeZone.UTC)
            val vm = viewModel(at = late)
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.state.value!!.timelineLabels!!.now).isEqualTo(late)
        }

    @Test
    fun `without a location there is no timeline`() =
        runTest(dispatcher) {
            val vm = viewModel(location = null)
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.state.value!!.timeline).isNull()
            assertThat(vm.state.value!!.timelineLabels).isNull()
        }

    @Test
    fun `a midnight sun has no timeline`() =
        runTest(dispatcher) {
            val noon = LocalDateTime(2024, 6, 21, 12, 0, 0).toInstant(TimeZone.UTC)
            val vm = viewModel(location = LatLong(70.0, 25.0), at = noon)
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.state.value!!.window!!.kind).isEqualTo(NightKind.MIDNIGHT_SUN)
            assertThat(vm.state.value!!.timeline).isNull()
        }

    @Test
    fun `the share card draws from a wider fetch than the sheet lists`() =
        runTest(dispatcher) {
            // 3 Aug 2024: three planets, then the full Moon in fourth place.
            val at = LocalDateTime(2024, 8, 3, 18, 0, 0).toInstant(TimeZone.UTC)
            val vm = viewModel(at = at, limit = 1)
            vm.open(SOURCE)
            runCurrent()

            val state = vm.state.value!!
            assertThat(state.rows.size).isEqualTo(1)
            val expected =
                tonightSky(
                    at,
                    LONDON,
                    listOf(PERSEIDS),
                    TimeZone.UTC,
                    limit = SHARE_HIGHLIGHT_FETCH,
                )
                    .highlights
                    .filterNot { it is SkyEvent.MoonPhaseTonight || it is SkyEvent.BrightMoon }
                    .map { it.targetObjectId }
            assertThat(expected.size).isEqualTo(SHARE_EXTRA_TILES)
            val share = state.share!!
            assertThat(share.tiles.map { it.objectId }).isEqualTo(expected)
            assertThat(share.date).isEqualTo("2024 2024-08-03")
        }

    @Test
    fun `a wider fetch keeps the same top highlights as the sheet limit`() {
        listOf(
            LocalDateTime(2024, 8, 3, 18, 0, 0),
            LocalDateTime(2024, 12, 13, 18, 0, 0),
            LocalDateTime(2025, 3, 14, 18, 0, 0),
        ).forEach {
            val at = it.toInstant(TimeZone.UTC)
            val ids = { limit: Int ->
                tonightSky(at, LONDON, listOf(PERSEIDS), TimeZone.UTC, limit = limit)
                    .highlights
                    .map { e -> e.targetObjectId }
            }
            assertThat(ids(SHARE_HIGHLIGHT_FETCH).take(3)).isEqualTo(ids(3))
        }
    }

    @Test
    fun `a planet tile gets its photo from the lookup and a failing lookup leaves none`() =
        runTest(dispatcher) {
            val withImages = viewModel(tileImage = { "img/$it" })
            withImages.open(SOURCE)
            runCurrent()
            val planets =
                withImages.state.value!!.share!!.tiles.filter { it.kind == ShareTileKind.PLANET }
            assertThat(planets.isNotEmpty()).isTrue()
            planets.forEach { assertThat(it.imageRef).isEqualTo("img/${it.objectId}") }

            val failing = viewModel(tileImage = { error("catalog is down") })
            failing.open(SOURCE)
            runCurrent()
            val share = failing.state.value!!.share!!
            assertThat(share.tiles.isNotEmpty()).isTrue()
            share.tiles.forEach { assertThat(it.imageRef).isNull() }
        }

    @Test
    fun `a dull night still has a Moon and shows the next event`() =
        runTest(dispatcher) {
            val at = LocalDateTime(2024, 5, 3, 18, 0, 0).toInstant(TimeZone.UTC)
            val sky = tonightSky(at, DENVER, listOf(PERSEIDS), TimeZone.UTC, limit = 4)
            assertThat(sky.worthAnnouncing).isFalse()
            val vm = viewModel(at = at, location = DENVER)
            vm.open(SOURCE)
            runCurrent()

            val share = vm.state.value!!.share!!
            assertThat(share.tiles).isEmpty()
            assertThat(share.next).isNotNull()
        }

    @Test
    fun `an eclipse night has an eclipse tile and a midnight sun still has a Moon`() =
        runTest(dispatcher) {
            val eclipse = LocalDateTime(2025, 3, 14, 3, 0, 0).toInstant(TimeZone.UTC)
            val vm = viewModel(at = eclipse, location = DENVER)
            vm.open(SOURCE)
            runCurrent()
            assertThat(vm.state.value!!.share!!.tiles.first().kind).isEqualTo(ShareTileKind.ECLIPSE)

            val noon = LocalDateTime(2024, 6, 21, 12, 0, 0).toInstant(TimeZone.UTC)
            val sun = viewModel(location = LatLong(70.0, 25.0), at = noon)
            sun.open(SOURCE)
            runCurrent()
            assertThat(sun.state.value!!.share).isNotNull()
        }

    @Test
    fun `a southern hemisphere sheet mirrors the Moon and no location means no card`() =
        runTest(dispatcher) {
            val south = viewModel(location = LatLong(-33.87, 151.21))
            south.open(SOURCE)
            runCurrent()
            assertThat(south.state.value!!.share!!.moon.mirrored).isTrue()

            val none = viewModel(location = null)
            none.open(SOURCE)
            runCurrent()
            assertThat(none.state.value!!.share).isNull()
        }

    @Test
    fun `passes are asked for at the saved location`() =
        runTest(dispatcher) {
            var askedAt: LatLong? = null
            val vm =
                viewModel(
                    passes = {
                        askedAt = it
                        emptyList()
                    },
                )
            vm.open(SOURCE)
            runCurrent()

            assertThat(askedAt).isEqualTo(LONDON)
        }

    @Test
    fun `announcements are carried through in full`() =
        runTest(dispatcher) {
            val notice = TonightNotice("Voyager", "A long body", searchQuery = "Voyager 1")
            val vm = viewModel(notices = { listOf(notice) })
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.state.value!!.notices).isEqualTo(listOf(notice))
        }

    @Test
    fun `a failing announcement source leaves the highlights`() =
        runTest(dispatcher) {
            val vm = viewModel(notices = { error("remote config unavailable") })
            vm.open(SOURCE)
            runCurrent()

            val state = vm.state.value!!
            assertThat(state.notices).isEqualTo(emptyList<TonightNotice>())
            assertThat(state.rows.isNotEmpty()).isTrue()
        }

    @Test
    fun `a failing build shows an empty sheet rather than crashing`() =
        runTest(dispatcher) {
            val vm = viewModel(passes = { error("elements unreadable") })
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.state.value!!.rows).isEqualTo(emptyList<TonightRow>())
        }

    @Test
    fun `opening again clears the old contents and uses the latest inputs`() =
        runTest(dispatcher) {
            var announced = listOf(TonightNotice("First", "", null))
            val vm = viewModel(notices = { announced })
            vm.open(SOURCE)
            runCurrent()
            vm.close()

            announced = listOf(TonightNotice("Second", "", null))
            vm.open(SOURCE)
            assertThat(vm.state.value).isNull()
            runCurrent()

            assertThat(vm.state.value!!.notices.map { it.title }).isEqualTo(listOf("Second"))
        }

    @Test
    fun `closing the card the sheet opened brings the sheet back`() =
        runTest(dispatcher) {
            val vm = openedViewModel()

            vm.leave(TonightExit.CARD, MARS)
            assertThat(vm.visible.value).isFalse()
            assertThat(vm.pendingReturn).isEqualTo(TonightExit.CARD)

            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            runCurrent()
            assertThat(vm.visible.value).isTrue()
            assertThat(vm.pendingReturn).isNull()
            assertThat(vm.state.value).isNotNull()
        }

    @Test
    fun `a see-also from the sheet's card still returns`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.CARD, MARS)
            vm.cardShown(MARS)
            vm.cardShown(VEGA_ID)

            vm.cardClosed(VEGA_ID)
            assertThat(vm.visible.value).isTrue()
        }

    @Test
    fun `a different card opened and closed leaves the sheet closed`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.CARD, MARS)

            // The sheet's card never appeared; another did.
            vm.cardShown(VEGA_ID)
            vm.cardClosed(VEGA_ID)
            assertThat(vm.visible.value).isFalse()
            assertThat(vm.pendingReturn).isNull()

            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            assertThat(vm.visible.value).isFalse()
        }

    @Test
    fun `back from a find the sheet started brings the sheet back`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.FIND, MARS)
            vm.searchStarted(MARS)

            // A card opened on the way, from the search bar or the sky, isn't the trip.
            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            assertThat(vm.visible.value).isFalse()

            vm.searchEnded(MARS, back = true)
            assertThat(vm.visible.value).isTrue()
            assertThat(vm.pendingReturn).isNull()
        }

    @Test
    fun `a notice find on one match acts like a row's find`() =
        runTest(dispatcher) {
            val analytics = FakeAnalytics()
            val vm = openedViewModel(analytics)
            var found: String? = null
            var searched: String? = null
            vm.findForNotice("mars", { MARS }, { found = it }, { searched = it })
            runCurrent()

            assertThat(found).isEqualTo(MARS)
            assertThat(searched).isNull()
            assertThat(vm.visible.value).isFalse()
            assertThat(vm.pendingReturn).isEqualTo(TonightExit.FIND)
            val event = analytics.events.last()
            assertThat(event.name).isEqualTo(AnalyticsEvents.TONIGHT_ACTION_EVENT)
            assertThat(event.params)
                .isEqualTo(
                    mapOf(
                        AnalyticsEvents.TONIGHT_ACTION to AnalyticsEvents.TONIGHT_ACTION_FIND,
                        AnalyticsEvents.OBJECT_INFO_ID to MARS,
                    ),
                )

            vm.searchStarted(MARS)
            vm.searchEnded(MARS, back = true)
            assertThat(vm.visible.value).isTrue()
        }

    @Test
    fun `a notice find with no single match falls back to a search`() =
        runTest(dispatcher) {
            val analytics = FakeAnalytics()
            val vm = openedViewModel(analytics)
            val before = analytics.events.size
            var found: String? = null
            var searched: String? = null
            vm.findForNotice("alpha", { null }, { found = it }, { searched = it })
            runCurrent()

            assertThat(found).isNull()
            assertThat(searched).isEqualTo("alpha")
            assertThat(vm.visible.value).isFalse()
            assertThat(vm.pendingReturn).isNull()
            assertThat(analytics.events.size).isEqualTo(before)
        }

    @Test
    fun `a notice find still resolving is dropped when the sheet is dismissed`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            val resolved = CompletableDeferred<String?>()
            var found: String? = null
            vm.findForNotice("mars", { resolved.await() }, { found = it }, {})
            runCurrent()
            vm.close()
            resolved.complete(MARS)
            runCurrent()

            assertThat(found).isNull()
            assertThat(vm.pendingReturn).isNull()
        }

    @Test
    fun `a second tap on a notice find replaces the first`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            val first = CompletableDeferred<String?>()
            val found = mutableListOf<String>()
            vm.findForNotice("mars", { first.await() }, { found += it }, {})
            runCurrent()
            vm.findForNotice("mars", { MARS }, { found += it }, {})
            first.complete(MARS)
            runCurrent()

            assertThat(found).isEqualTo(listOf(MARS))
        }

    @Test
    fun `back from a different search leaves the sheet closed`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.FIND, MARS)
            vm.searchStarted(MARS)

            vm.searchStarted(VEGA_ID)
            vm.searchEnded(VEGA_ID, back = true)
            assertThat(vm.visible.value).isFalse()
            assertThat(vm.pendingReturn).isNull()
        }

    @Test
    fun `back from a search for another object never returns`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.FIND, MARS)

            vm.searchEnded(VEGA_ID, back = true)
            assertThat(vm.visible.value).isFalse()
        }

    @Test
    fun `back from a search with no object never returns`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.FIND, MARS)

            vm.searchEnded(null, back = true)
            assertThat(vm.visible.value).isFalse()
        }

    @Test
    fun `cancelling the find drops the return`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.FIND, MARS)
            vm.searchStarted(MARS)

            vm.searchEnded(MARS, back = false)
            assertThat(vm.visible.value).isFalse()
            assertThat(vm.pendingReturn).isNull()

            vm.searchEnded(MARS, back = true)
            assertThat(vm.visible.value).isFalse()
        }

    @Test
    fun `the returned sheet closes as normal the second time`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.CARD, MARS)
            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            runCurrent()

            vm.close()
            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            assertThat(vm.visible.value).isFalse()
        }

    @Test
    fun `cards and searches from elsewhere never open the sheet`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            vm.searchEnded(MARS, back = true)
            assertThat(vm.visible.value).isFalse()

            vm.open(SOURCE)
            runCurrent()
            assertThat(vm.pendingReturn).isNull()
            vm.close()
            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            assertThat(vm.visible.value).isFalse()
        }

    @Test
    fun `opening the sheet from elsewhere clears a pending return`() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.leave(TonightExit.CARD, MARS)

            vm.open(AnalyticsEvents.TONIGHT_SOURCE_MENU)
            runCurrent()
            assertThat(vm.pendingReturn).isNull()
        }

    @Test
    fun `a return is not logged as another open`() =
        runTest(dispatcher) {
            val analytics = FakeAnalytics()
            val vm = viewModel(analytics = analytics)
            vm.open(SOURCE)
            runCurrent()
            vm.leave(TonightExit.CARD, MARS)
            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            runCurrent()

            assertThat(analytics.events.size).isEqualTo(1)
        }

    @Test
    fun `a returning sheet keeps its pick while it refreshes and rebuilds the rest`() =
        runTest(dispatcher) {
            var arrived = CompletableDeferred<TonightPick?>()
            var announced = listOf(TonightNotice("First", "", null))
            val vm = viewModel(pick = { _, _ -> arrived.await() }, notices = { announced })
            vm.open(SOURCE)
            runCurrent()
            arrived.complete(vegaPick(vm.state.value!!.window!!))
            runCurrent()
            vm.leave(TonightExit.CARD, MARS)

            arrived = CompletableDeferred()
            announced = listOf(TonightNotice("Second", "", null))
            vm.cardShown(MARS)
            vm.cardClosed(MARS)
            runCurrent()
            assertThat(vm.state.value!!.pick is PickState.Card).isTrue()
            assertThat(vm.state.value!!.notices.map { it.title }).isEqualTo(listOf("Second"))

            arrived.complete(vegaPick(vm.state.value!!.window!!))
            runCurrent()
            assertThat(vm.state.value!!.pick is PickState.Card).isTrue()
        }

    private fun TestScope.openedViewModel(analytics: Analytics = NoOpAnalytics): TonightViewModel {
        val vm = viewModel(analytics = analytics)
        vm.open(SOURCE)
        runCurrent()
        return vm
    }

    @Test
    fun `the sheet shows before the pick and keeps its place until it arrives`() =
        runTest(dispatcher) {
            val arrived = CompletableDeferred<TonightPick?>()
            val vm = viewModel(pick = { _, _ -> arrived.await() })
            vm.open(SOURCE)
            runCurrent()

            val first = vm.state.value!!
            assertThat(first.pick).isEqualTo(PickState.Loading)
            assertThat(first.header).isNotNull()
            assertThat(first.timeline!!.pick).isNull()

            arrived.complete(vegaPick(first.window!!))
            runCurrent()

            assertThat(vm.state.value!!.pick is PickState.Card).isTrue()
        }

    @Test
    fun `tonight's pick is a card with its credit and a lane on the timeline`() =
        runTest(dispatcher) {
            var asked: PickInputs? = null
            val vm =
                viewModel(
                    pick = { night, inputs ->
                        asked = inputs
                        vegaPick(night)
                    },
                )
            vm.open(SOURCE)
            runCurrent()

            assertThat(asked).isEqualTo(PickInputs(LONDON, listOf(VEGA), 5.5, listOf(PERSEIDS)))
            val state = vm.state.value!!
            val card = state.pick as PickState.Card
            assertThat(card.objectId).isEqualTo("star/vega")
            assertThat(card.name).isEqualTo("Vega")
            assertThat(card.imageRef).isEqualTo("stars/vega.webp")
            assertThat(card.credit).isEqualTo("NASA")
            assertThat(card.equipment).isEqualTo(Equipment.NAKED_EYE)
            assertThat(card.note).isEqualTo("A blue-white jewel.")
            // Opened at 18:00 UTC, before dark: the line says from when.
            assertThat(card.upNow).isFalse()

            val lane = state.timeline!!.pick!!
            assertThat(lane.objectId).isEqualTo("star/vega")
            assertThat((lane.mark as TimelineMark.Bar).spans.isNotEmpty()).isTrue()
            assertThat(state.timelineLabels!!.pick).isEqualTo("Vega")
        }

    @Test
    fun `the warm-up asks the cache with the same inputs as the sheet`() =
        runTest(dispatcher) {
            val asked = mutableListOf<PickInputs>()
            val record: suspend (NightWindow, PickInputs) -> TonightPick? = { _, inputs ->
                asked += inputs
                null
            }
            viewModel(pick = record).open(SOURCE)
            runCurrent()
            backgroundScope.launch {
                TonightPickWarmUp(
                    pick = record,
                    locations = flowOf(LONDON),
                    inputs = inputs,
                    now = { now },
                    context = dispatcher,
                ).run()
            }
            advanceTimeBy(10.seconds)
            runCurrent()

            assertThat(asked).hasSize(2)
            assertThat(asked[1]).isEqualTo(asked[0])
        }

    @Test
    fun `without a location the pick asks for one`() =
        runTest(dispatcher) {
            var asked = false
            val vm =
                viewModel(
                    location = null,
                    pick = { _, _ ->
                        asked = true
                        null
                    },
                )
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.state.value!!.pick).isEqualTo(PickState.NoLocation)
            assertThat(asked).isFalse()
        }

    @Test
    fun `when nothing qualifies there is no pick and no pick lane`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.open(SOURCE)
            runCurrent()

            val state = vm.state.value!!
            assertThat(state.pick).isNull()
            assertThat(state.timeline!!.pick).isNull()
            assertThat(state.timelineLabels!!.pick).isNull()
        }

    @Test
    fun `a failing pick leaves the rest of the sheet`() =
        runTest(dispatcher) {
            val vm = viewModel(pick = { _, _ -> error("catalog unreadable") })
            vm.open(SOURCE)
            runCurrent()

            val state = vm.state.value!!
            assertThat(state.pick).isNull()
            assertThat(state.header).isNotNull()
        }

    @Test
    fun `a pick tap logs its action and the object`() =
        runTest(dispatcher) {
            val analytics = FakeAnalytics()
            val vm = viewModel(analytics = analytics)
            vm.logAction(AnalyticsEvents.TONIGHT_ACTION_PICK_FIND, "star/vega")

            assertThat(analytics.events.single().params)
                .isEqualTo(
                    mapOf(
                        AnalyticsEvents.TONIGHT_ACTION to "pick_find",
                        AnalyticsEvents.OBJECT_INFO_ID to "star/vega",
                    ),
                )
        }

    /** A cloud source each test steers: what is offered and cached, and when a request ends. */
    private class FakeClouds(
        var offer: Boolean = false,
        var cached: CachedClouds = CachedClouds(null, requestFollows = true),
    ) : TonightClouds {
        var answer: suspend () -> CloudForecast? = { null }
        var save: suspend () -> Unit = {}
        var offeredGate = CompletableDeferred(Unit)
        val asked = mutableListOf<LatLong>()
        val choices = mutableListOf<String>()

        // What it answers is read before the wait, so it can be out of date by the time it returns.
        override suspend fun offered(): Boolean {
            val read = offer
            offeredGate.await()
            return read
        }

        override suspend fun cached(location: LatLong) = cached

        override suspend fun fetch(location: LatLong): CloudForecast? {
            asked += location
            return answer()
        }

        override suspend fun agree() {
            save()
            choices += "on"
            offer = false
            cached = CachedClouds(null, requestFollows = true)
        }

        override suspend fun decline() {
            save()
            choices += "off"
            offer = false
            cached = NO_CLOUDS
        }
    }

    // Three days of one cover value, so the night at [around] is covered.
    private fun forecast(
        cover: Int = 10,
        around: Instant = now,
    ) = CloudForecast(around - 1.days, List(72) { cover }, around, CREDIT)

    private val TonightViewModel.clouds get() = state.value!!.clouds

    private val TonightViewModel.sentence get() = (clouds as? CloudsState.Forecast)?.sentence

    @Test
    fun `without a cloud source there are no clouds`() =
        runTest(dispatcher) {
            assertThat(openedViewModel().clouds).isNull()
        }

    @Test
    fun `a cached forecast is in the first state and makes no request`() =
        runTest(dispatcher) {
            val clouds = FakeClouds(cached = CachedClouds(forecast(), requestFollows = false))
            val vm = viewModel(clouds = clouds)
            val states = mutableListOf<TonightState?>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                vm.state.collect { states += it }
            }
            vm.open(SOURCE)
            runCurrent()

            val shown = states.filterNotNull()
            assertThat(shown.all { it.clouds is CloudsState.Forecast }).isTrue()
            val first = shown.first().clouds as CloudsState.Forecast
            assertThat(first.sentence).isEqualTo(CloudSentence.ClearAllNight)
            assertThat(first.credit).isEqualTo(CREDIT)
            val window = shown.first().window!!
            assertThat(first.hours.first().span.start).isEqualTo(window.start)
            assertThat(first.hours.last().span.end).isEqualTo(window.end)
            assertThat(clouds.asked).isEmpty()
        }

    @Test
    fun `the lane is held while a request runs and the sheet does not wait`() =
        runTest(dispatcher) {
            val arrived = CompletableDeferred<CloudForecast?>()
            val clouds = FakeClouds().apply { answer = { arrived.await() } }
            val vm = viewModel(clouds = clouds, pick = { night, _ -> vegaPick(night) })
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.clouds).isEqualTo(CloudsState.Loading)
            assertThat(vm.state.value!!.pick is PickState.Card).isTrue()
            assertThat(vm.state.value!!.share).isNotNull()
            assertThat(clouds.asked).isEqualTo(listOf(LONDON))

            arrived.complete(forecast())
            runCurrent()
            assertThat(vm.sentence).isEqualTo(CloudSentence.ClearAllNight)
            assertThat(vm.state.value!!.pick is PickState.Card).isTrue()
            assertThat(vm.state.value!!.share).isNotNull()
        }

    @Test
    fun `a forecast arriving first survives the share card and the pick`() =
        runTest(dispatcher) {
            val image = CompletableDeferred<String?>()
            val picked = CompletableDeferred<Unit>()
            val clouds = FakeClouds().apply { answer = { forecast() } }
            val vm =
                viewModel(
                    clouds = clouds,
                    tileImage = { image.await() },
                    pick = { night, _ ->
                        picked.await()
                        vegaPick(night)
                    },
                )
            vm.open(SOURCE)
            runCurrent()
            assertThat(vm.state.value!!.share).isNull()
            assertThat(vm.sentence).isNotNull()

            image.complete(null)
            runCurrent()
            assertThat(vm.state.value!!.share).isNotNull()
            assertThat(vm.state.value!!.pick).isEqualTo(PickState.Loading)
            assertThat(vm.sentence).isNotNull()

            picked.complete(Unit)
            runCurrent()
            assertThat(vm.state.value!!.pick is PickState.Card).isTrue()
            assertThat(vm.sentence).isNotNull()
        }

    @Test
    fun `a forecast arriving between the share card and the pick survives a failing pick`() =
        runTest(dispatcher) {
            val arrived = CompletableDeferred<CloudForecast?>()
            val picked = CompletableDeferred<Unit>()
            val vm =
                viewModel(
                    clouds = FakeClouds().apply { answer = { arrived.await() } },
                    pick = { _, _ ->
                        picked.await()
                        error("catalog unreadable")
                    },
                )
            vm.open(SOURCE)
            runCurrent()
            assertThat(vm.state.value!!.share).isNotNull()

            arrived.complete(forecast())
            runCurrent()
            assertThat(vm.sentence).isNotNull()

            picked.complete(Unit)
            runCurrent()
            assertThat(vm.state.value!!.pick).isNull()
            assertThat(vm.sentence).isNotNull()
        }

    @Test
    fun `a request that fails or throws leaves no clouds and the rest of the sheet`() =
        runTest(dispatcher) {
            val failures = listOf<suspend () -> CloudForecast?>({ null }, { error("no network") })
            for (failure in failures) {
                val vm = viewModel(clouds = FakeClouds().apply { answer = failure })
                vm.open(SOURCE)
                runCurrent()

                assertThat(vm.clouds).isNull()
                assertThat(vm.state.value!!.timeline).isNotNull()
            }
        }

    @Test
    fun `a forecast for another day counts as none`() =
        runTest(dispatcher) {
            val old = forecast().let { it.copy(start = it.start - 30.days) }
            val cached = FakeClouds(cached = CachedClouds(old, requestFollows = false))
            val fetched = FakeClouds().apply { answer = { old } }
            for (clouds in listOf(cached, fetched)) {
                val vm = viewModel(clouds = clouds)
                vm.open(SOURCE)
                runCurrent()
                assertThat(vm.clouds).isNull()
            }
        }

    @Test
    fun `the times in the sentence are formatted`() =
        runTest(dispatcher) {
            val window = nightWindow(now, LONDON)
            val turns = window.darkStart!! + 3.hours
            val cover = List(72) { if (now - 1.days + it.hours < turns) 0 else 100 }
            val clouds =
                FakeClouds(
                    cached = CachedClouds(forecast().copy(cover = cover), requestFollows = false),
                )
            val vm = viewModel(clouds = clouds, formatTime = { "at $it" })
            vm.open(SOURCE)
            runCurrent()

            // The first cloudy hour: [now] is on the hour, so the forecast's hours are too.
            val until = now - 1.days + cover.indexOf(100).hours
            assertThat(vm.sentence).isEqualTo(CloudSentence.ClearUntil("at $until"))
        }

    @Test
    fun `once dark has begun the sentence is about the rest of the night`() =
        runTest(dispatcher) {
            val dark = nightWindow(now, LONDON).darkStart!! + 1.hours
            val expected =
                mapOf(
                    10 to CloudSentence.ClearRestOfNight,
                    90 to CloudSentence.CloudyRestOfNight,
                )
            for ((cover, sentence) in expected) {
                val clouds = FakeClouds(cached = CachedClouds(forecast(cover), false))
                val vm = viewModel(at = dark, clouds = clouds)
                vm.open(SOURCE)
                runCurrent()

                val shown = vm.clouds as CloudsState.Forecast
                assertThat(shown.sentence).isEqualTo(sentence)
                // The lane still covers the whole night.
                assertThat(shown.hours.first().span.start)
                    .isEqualTo(vm.state.value!!.window!!.start)
            }
        }

    @Test
    fun `after dark ends nothing is drawn or held or offered or requested`() =
        runTest(dispatcher) {
            val window = nightWindow(now, LONDON)
            val dawn = window.darkEnd!! + 1.minutes
            val cached = FakeClouds(cached = CachedClouds(forecast(), requestFollows = false))
            val pending = FakeClouds().apply { answer = { forecast() } }
            val unasked = FakeClouds(offer = true)
            for (clouds in listOf(cached, pending, unasked)) {
                val vm = viewModel(at = dawn, clouds = clouds)
                val states = mutableListOf<TonightState?>()
                val watching =
                    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                        vm.state.collect { states += it }
                    }
                vm.open(SOURCE)
                runCurrent()
                watching.cancel()

                // Still the same night, with its timeline.
                assertThat(vm.state.value!!.timeline!!.window.darkEnd).isEqualTo(window.darkEnd)
                assertThat(states.filterNotNull().all { it.clouds == null }).isTrue()
                assertThat(clouds.asked).isEmpty()
            }
        }

    @Test
    fun `between sunset and dark the forecast is offered and requested`() =
        runTest(dispatcher) {
            val window = nightWindow(now, LONDON)
            val dusk = window.start + (window.darkStart!! - window.start) / 2
            checkOfferedAndRequested(dusk, LONDON, NightKind.NORMAL)
        }

    @Test
    fun `on a night that never gets dark the forecast is offered and requested`() =
        runTest(dispatcher) {
            val midnight = LocalDateTime(2024, 6, 22, 0, 0, 0).toInstant(TimeZone.UTC)
            checkOfferedAndRequested(midnight, LatLong(58.0, 0.0), NightKind.NO_FULL_DARKNESS)
        }

    private fun TestScope.checkOfferedAndRequested(
        at: Instant,
        where: LatLong,
        kind: NightKind,
    ) {
        val unasked = viewModel(at = at, location = where, clouds = FakeClouds(offer = true))
        unasked.open(SOURCE)
        runCurrent()
        assertThat(unasked.state.value!!.window!!.kind).isEqualTo(kind)
        assertThat(unasked.clouds).isEqualTo(CloudsState.Offer)

        val clouds = FakeClouds().apply { answer = { forecast(around = at) } }
        val agreed = viewModel(at = at, location = where, clouds = clouds)
        agreed.open(SOURCE)
        runCurrent()
        assertThat(clouds.asked).isEqualTo(listOf(where))
        assertThat(agreed.sentence).isNotNull()
    }

    @Test
    fun `nothing is offered or requested without a location or a timeline`() =
        runTest(dispatcher) {
            val noon = LocalDateTime(2024, 6, 21, 12, 0, 0).toInstant(TimeZone.UTC)
            for (offer in listOf(true, false)) {
                val clouds = FakeClouds(offer = offer)
                val nowhere = viewModel(location = null, clouds = clouds)
                val midnightSun =
                    viewModel(location = LatLong(70.0, 25.0), at = noon, clouds = clouds)
                for (vm in listOf(nowhere, midnightSun)) {
                    vm.open(SOURCE)
                    runCurrent()
                    assertThat(vm.clouds).isNull()
                }
                assertThat(clouds.asked).isEmpty()
            }
        }

    @Test
    fun `a forecast arriving after the sheet closed is dropped`() =
        runTest(dispatcher) {
            val arrived = CompletableDeferred<CloudForecast?>()
            // Ignores cancellation, as a blocking client would.
            val clouds =
                FakeClouds().apply {
                    answer = { withContext(NonCancellable) { arrived.await() } }
                }
            val vm = viewModel(clouds = clouds)
            vm.open(SOURCE)
            runCurrent()
            vm.close()

            arrived.complete(forecast())
            runCurrent()
            assertThat(vm.sentence).isNull()
        }

    @Test
    fun `a late forecast from an earlier sheet never reaches a newer one`() =
        runTest(dispatcher) {
            val first = CompletableDeferred<CloudForecast?>()
            val clouds =
                FakeClouds().apply {
                    answer = { withContext(NonCancellable) { first.await() } }
                }
            val vm = viewModel(clouds = clouds)
            vm.open(SOURCE)
            runCurrent()
            vm.close()

            val second = CompletableDeferred<CloudForecast?>()
            clouds.answer = { second.await() }
            vm.open(SOURCE)
            runCurrent()
            first.complete(forecast(cover = 100))
            runCurrent()
            assertThat(vm.clouds).isEqualTo(CloudsState.Loading)

            second.complete(forecast())
            runCurrent()
            assertThat(vm.sentence).isEqualTo(CloudSentence.ClearAllNight)
        }

    @Test
    fun `a sheet returning from a card shows the forecast cached meanwhile`() =
        runTest(dispatcher) {
            val clouds = FakeClouds().apply { answer = { CompletableDeferred<Nothing>().await() } }
            val vm = viewModel(clouds = clouds)
            vm.open(SOURCE)
            runCurrent()
            vm.leave(TonightExit.CARD, MARS)
            vm.cardShown(MARS)

            clouds.cached = CachedClouds(forecast(), requestFollows = false)
            vm.cardClosed(MARS)
            runCurrent()
            assertThat(vm.sentence).isEqualTo(CloudSentence.ClearAllNight)
            assertThat(clouds.asked).hasSize(1)
        }

    @Test
    fun `the offer survives every stage and requests nothing until answered`() =
        runTest(dispatcher) {
            val clouds = FakeClouds(offer = true)
            val vm = viewModel(clouds = clouds, pick = { night, _ -> vegaPick(night) })
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.state.value!!.pick is PickState.Card).isTrue()
            assertThat(vm.clouds).isEqualTo(CloudsState.Offer)
            assertThat(clouds.asked).isEmpty()

            // Dismissing the dialog tells the ViewModel nothing, so the next sheet offers again.
            vm.close()
            vm.open(SOURCE)
            runCurrent()
            assertThat(vm.clouds).isEqualTo(CloudsState.Offer)
            assertThat(clouds.choices).isEmpty()
        }

    @Test
    fun `turning it on loads the forecast and leaves the rest of the sheet alone`() =
        runTest(dispatcher) {
            val arrived = CompletableDeferred<CloudForecast?>()
            val clouds = FakeClouds(offer = true).apply { answer = { arrived.await() } }
            var builds = 0
            val vm =
                viewModel(
                    clouds = clouds,
                    notices = {
                        builds++
                        emptyList()
                    },
                )
            vm.open(SOURCE)
            runCurrent()
            val before = vm.state.value!!

            vm.agreeToClouds()
            assertThat(vm.clouds).isEqualTo(CloudsState.Loading)
            runCurrent()
            assertThat(clouds.choices).isEqualTo(listOf("on"))
            assertThat(clouds.asked).isEqualTo(listOf(LONDON))

            arrived.complete(forecast())
            runCurrent()
            assertThat(vm.sentence).isEqualTo(CloudSentence.ClearAllNight)
            assertThat(vm.state.value!!.copy(clouds = null))
                .isEqualTo(before.copy(clouds = null))
            assertThat(builds).isEqualTo(1)
        }

    @Test
    fun `nothing is requested until the agreement is saved`() =
        runTest(dispatcher) {
            val saved = CompletableDeferred<Unit>()
            val clouds = FakeClouds(offer = true).apply { save = { saved.await() } }
            val vm = viewModel(clouds = clouds)
            vm.open(SOURCE)
            runCurrent()
            vm.agreeToClouds()
            runCurrent()
            assertThat(clouds.asked).isEmpty()

            saved.complete(Unit)
            runCurrent()
            assertThat(clouds.asked).hasSize(1)
        }

    @Test
    fun `an agreement is saved even if the sheet closes at once`() =
        runTest(dispatcher) {
            val saved = CompletableDeferred<Unit>()
            val clouds = FakeClouds(offer = true).apply { save = { saved.await() } }
            val vm = viewModel(clouds = clouds)
            vm.open(SOURCE)
            runCurrent()
            vm.agreeToClouds()
            runCurrent()
            vm.close()
            saved.complete(Unit)
            runCurrent()

            assertThat(clouds.choices).isEqualTo(listOf("on"))
            assertThat(clouds.asked).isEmpty()
        }

    @Test
    fun `turning it on while the sheet is rebuilding still loads the forecast`() =
        runTest(dispatcher) {
            val clouds = FakeClouds(offer = true).apply { answer = { forecast() } }
            var gate = CompletableDeferred(Unit)
            val vm =
                viewModel(
                    clouds = clouds,
                    notices = {
                        gate.await()
                        emptyList()
                    },
                )
            vm.open(SOURCE)
            runCurrent()
            vm.leave(TonightExit.CARD, MARS)
            vm.cardShown(MARS)
            gate = CompletableDeferred()
            vm.cardClosed(MARS)
            runCurrent()

            vm.agreeToClouds()
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            assertThat(vm.sentence).isEqualTo(CloudSentence.ClearAllNight)
        }

    @Test
    fun `turning it on after the offer was read but before it shows loads the forecast`() =
        runTest(dispatcher) {
            for (savedFirst in listOf(true, false)) {
                val saved = CompletableDeferred<Unit>()
                val clouds =
                    FakeClouds(offer = true).apply {
                        answer = { forecast() }
                        save = { saved.await() }
                        offeredGate = CompletableDeferred()
                    }
                val vm = viewModel(clouds = clouds)
                vm.open(SOURCE)
                runCurrent()
                assertThat(vm.state.value).isNull()

                vm.agreeToClouds()
                if (savedFirst) saved.complete(Unit)
                runCurrent()
                clouds.offeredGate.complete(Unit)
                runCurrent()
                if (!savedFirst) {
                    assertThat(vm.clouds).isEqualTo(CloudsState.Loading)
                    assertThat(clouds.asked).isEmpty()
                    saved.complete(Unit)
                    runCurrent()
                }
                assertThat(vm.sentence).isEqualTo(CloudSentence.ClearAllNight)
                assertThat(clouds.asked).hasSize(1)
            }
        }

    @Test
    fun `an answer that can't be saved brings the offer back and requests nothing`() =
        runTest(dispatcher) {
            val answers =
                listOf(TonightViewModel::agreeToClouds, TonightViewModel::declineClouds)
            for (answer in answers) {
                val clouds = FakeClouds(offer = true).apply { save = { error("disk full") } }
                val vm = viewModel(clouds = clouds)
                vm.open(SOURCE)
                runCurrent()

                answer(vm)
                runCurrent()
                assertThat(vm.clouds).isEqualTo(CloudsState.Offer)
                vm.close()
                vm.open(SOURCE)
                runCurrent()
                assertThat(vm.clouds).isEqualTo(CloudsState.Offer)
                assertThat(clouds.asked).isEmpty()

                clouds.save = {}
                answer(vm)
                runCurrent()
                assertThat(clouds.offer).isFalse()
            }
        }

    @Test
    fun `not now removes the offer for good and requests nothing`() =
        runTest(dispatcher) {
            val clouds = FakeClouds(offer = true)
            val vm = viewModel(clouds = clouds)
            vm.open(SOURCE)
            runCurrent()

            vm.declineClouds()
            assertThat(vm.clouds).isNull()
            runCurrent()
            vm.close()
            vm.open(SOURCE)
            runCurrent()

            assertThat(vm.clouds).isNull()
            assertThat(clouds.choices).isEqualTo(listOf("off"))
            assertThat(clouds.asked).isEmpty()
        }

    @Test
    fun `the answer to the offer is logged as a preference change once saved`() =
        runTest(dispatcher) {
            val answers =
                listOf(
                    TonightViewModel::agreeToClouds to "cloud_forecast:true",
                    TonightViewModel::declineClouds to "cloud_forecast:false",
                )
            for ((answer, value) in answers) {
                val analytics = FakeAnalytics()
                val clouds = FakeClouds(offer = true).apply { save = { error("disk full") } }
                val vm = viewModel(clouds = clouds, analytics = analytics)
                vm.open(SOURCE)
                runCurrent()
                val opened = analytics.events.size

                answer(vm)
                runCurrent()
                assertThat(analytics.events.size).isEqualTo(opened)

                clouds.save = {}
                answer(vm)
                runCurrent()
                val event = analytics.events.last()
                assertThat(analytics.events.size).isEqualTo(opened + 1)
                assertThat(event.name).isEqualTo(AnalyticsEvents.PREFERENCE_CHANGE_EVENT)
                assertThat(event.params)
                    .isEqualTo(mapOf(AnalyticsEvents.PREFERENCE_CHANGE_EVENT_VALUE to value))
            }
        }

    private fun vegaPick(night: NightWindow): TonightPick {
        val dark = TimeSpan(night.darkStart!!, night.darkEnd!!)
        return TonightPick(VEGA, dark, 80.0, dark.start + (dark.end - dark.start) / 2, null)
    }

    private suspend fun TestScope.darkSkiesFor(at: LocalDateTime): Boolean {
        val vm = viewModel(at = at.toInstant(TimeZone.UTC))
        vm.open(SOURCE)
        runCurrent()
        return vm.state.value!!.comingUp.single { it.kind == ComingUpKind.SHOWER_PEAK }.darkSkies
    }

    private companion object {
        val DENVER = LatLong(39.74, -104.99)
        val NO_CLOUDS = CachedClouds(null, requestFollows = false)
        val CREDIT = CloudCredit("Weather data by Example", "https://example.com/")
        const val SOURCE = AnalyticsEvents.TONIGHT_SOURCE_MENU
        const val MARS = "planet/mars"
        const val VEGA_ID = "star/vega"
        val LONDON = LatLong(51.51, -0.13)
        val VEGA =
            FeaturedCandidate(
                id = CelestialObjectId("star/vega"),
                name = "Vega",
                position = RaDec(279.23, 38.78),
                kind = PickKind.STAR,
                magnitude = 0.03,
                equipment = Equipment.NAKED_EYE,
                interest = 0.8,
                needsDarkSky = false,
                imageRef = "stars/vega.webp",
                imageCredit = "NASA",
                observingNote = "A blue-white jewel.",
                description = "The fifth-brightest star.",
            )
        val PERSEIDS =
            MeteorShower(
                id = CelestialObjectId("shower/perseids"),
                name = "Perseids",
                radiant = RaDec(46.2, 57.4),
                activeFrom = MonthDay(7, 17),
                peak = MonthDay(8, 12),
                activeTo = MonthDay(8, 24),
                peakZhr = 100,
            )
    }
}
