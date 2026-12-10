/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.gallery

import com.google.android.stardroid.astronomy.SpaceStations
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.GalleryItem
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.layers.FakeCatalogRepository
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class GalleryRepository(
        private val items: (LocaleSpec) -> List<GalleryItem>,
    ) : CatalogRepository by FakeCatalogRepository() {
        constructor(items: List<GalleryItem>) : this({ items })

        var requestedLocale: LocaleSpec? = null

        override suspend fun galleryItems(locale: LocaleSpec): List<GalleryItem> {
            requestedLocale = locale
            return items(locale)
        }
    }

    @Test
    fun items_loadFromTheCatalogForTheAppLocale() =
        runTest(dispatcher) {
            val catalogItems =
                listOf(
                    GalleryItem(CelestialObjectId("dso/m31"), "Andromeda Galaxy", "m31.webp"),
                    GalleryItem(CelestialObjectId("planet/jupiter"), "Jupiter", "jupiter.webp"),
                )
            val repository = GalleryRepository(catalogItems)
            val locale = LocaleSpec("es")

            val viewModel =
                GalleryViewModel(
                    catalog = { repository },
                    locale = MutableStateFlow(locale),
                    satelliteLabel = { null },
                    satelliteSearchNames = { emptyList() },
                )
            runCurrent()

            assertThat(viewModel.items.value).isEqualTo(catalogItems)
            assertThat(repository.requestedLocale).isEqualTo(locale)
        }

    @Test
    fun items_startEmptyBeforeTheCatalogAnswers() =
        runTest(dispatcher) {
            val viewModel =
                GalleryViewModel(
                    catalog = { GalleryRepository(emptyList()) },
                    locale = MutableStateFlow(LocaleSpec("en")),
                    satelliteLabel = { null },
                    satelliteSearchNames = { emptyList() },
                )

            assertThat(viewModel.items.value).isEmpty()
        }

    @Test
    fun items_reListWhenTheAppLanguageChanges() =
        runTest(dispatcher) {
            val m31 = CelestialObjectId("dso/m31")
            val repository =
                GalleryRepository { locale ->
                    val name =
                        if (locale.tag == "es") "Galaxia de Andrómeda" else "Andromeda Galaxy"
                    listOf(GalleryItem(m31, name, "m31.webp"))
                }
            val locale = MutableStateFlow(LocaleSpec("en"))

            val viewModel =
                GalleryViewModel(
                    catalog = { repository },
                    locale = locale,
                    satelliteLabel = { null },
                    satelliteSearchNames = { emptyList() },
                )
            runCurrent()
            assertThat(viewModel.items.value.single().name).isEqualTo("Andromeda Galaxy")

            // The view model outlives the activity recreation a language switch triggers.
            locale.value = LocaleSpec("es")
            runCurrent()

            assertThat(viewModel.items.value.single().name).isEqualTo("Galaxia de Andrómeda")
        }

    @Test
    fun items_labelBlankSatelliteTilesAndKeepSortOrder() =
        runTest(dispatcher) {
            val repository =
                GalleryRepository(
                    listOf(
                        GalleryItem(CelestialObjectId("satellite/25544"), "", "iss.webp"),
                        GalleryItem(CelestialObjectId("satellite/48274"), "", "css.webp"),
                        GalleryItem(CelestialObjectId("satellite/99999"), "Named", "x.webp"),
                        GalleryItem(CelestialObjectId("satellite/20580"), "Hubble", "h.webp"),
                        GalleryItem(CelestialObjectId("planet/jupiter"), "Jupiter", "j.webp"),
                    ),
                )

            val viewModel =
                GalleryViewModel(
                    catalog = { repository },
                    locale = MutableStateFlow(LocaleSpec("en")),
                    satelliteLabel = {
                        mapOf(
                            SpaceStations.ISS_NORAD_ID to "ISS",
                            SpaceStations.TIANGONG_NORAD_ID to "CSS",
                        )[it]
                    },
                    satelliteSearchNames = { emptyList() },
                )
            runCurrent()

            assertThat(viewModel.items.value.map { it.name })
                .containsExactly("CSS", "Hubble", "ISS", "Jupiter", "Named")
                .inOrder()
        }

    @Test
    fun items_relabelSatelliteTilesWhenTheAppLanguageChanges() =
        runTest(dispatcher) {
            val repository =
                GalleryRepository(
                    listOf(GalleryItem(CelestialObjectId("satellite/25544"), "", "iss.webp")),
                )
            val locale = MutableStateFlow(LocaleSpec("en"))

            val viewModel =
                GalleryViewModel(
                    catalog = { repository },
                    locale = locale,
                    satelliteLabel = { if (locale.value.tag == "ru") "МКС" else "ISS" },
                    satelliteSearchNames = { emptyList() },
                )
            runCurrent()
            assertThat(viewModel.items.value.single().name).isEqualTo("ISS")

            locale.value = LocaleSpec("ru")
            runCurrent()

            assertThat(viewModel.items.value.single().name).isEqualTo("МКС")
        }

    @Test
    fun items_sortMessierNumbersByValue() =
        runTest(dispatcher) {
            val names = listOf("M101", "M10", "Mars", "M2", "M1", "M45", "Jupiter")
            val repository =
                GalleryRepository(
                    names.map { GalleryItem(CelestialObjectId("dso/$it"), it, "$it.webp") },
                )

            val viewModel =
                GalleryViewModel(
                    catalog = { repository },
                    locale = MutableStateFlow(LocaleSpec("en")),
                    satelliteLabel = { null },
                    satelliteSearchNames = { emptyList() },
                )
            runCurrent()

            assertThat(viewModel.items.value.map { it.name })
                .containsExactly("Jupiter", "M1", "M2", "M10", "M45", "M101", "Mars")
                .inOrder()
        }

    private fun item(
        id: String,
        name: String,
        vararg otherNames: String,
    ) = GalleryItem(CelestialObjectId(id), name, "$id.webp", listOf(name, *otherNames))

    private val searchable =
        listOf(
            item("dso/m31", "Galaxia de Andrómeda", "Andromeda Galaxy", "M31", "NGC 224"),
            item("dso/m45", "Pléyades", "Pleiades", "Seven Sisters", "M45"),
            item("planet/jupiter", "Júpiter", "Jupiter"),
        )

    private fun found(query: String) =
        GallerySearchIndex(searchable).matching(query).map {
            it.item.id.value
        }

    private fun otherNames(query: String) =
        GallerySearchIndex(searchable).matching(query).map { it.otherName }

    @Test
    fun matching_reportsTheOtherNameOnlyWhenTheTitleDoesNotMatch() {
        assertThat(otherNames("seven")).containsExactly("Seven Sisters")
        assertThat(otherNames("pley")).containsExactly(null)
    }

    @Test
    fun matching_reportsTheShortestOfSeveralMatchingNames() {
        val index =
            GallerySearchIndex(
                listOf(item("dso/m45", "Pleiades", "Seven Little Sisters", "Seven Sisters")),
            )

        assertThat(index.matching("seven").single().otherName).isEqualTo("Seven Sisters")
    }

    @Test
    fun matching_listsTitleMatchesFirst() {
        val index =
            GallerySearchIndex(
                listOf(item("dso/m45", "Pleiades", "Seven Sisters"), item("star/s", "Sirius")),
            )

        assertThat(index.matching("si").map { it.item.name })
            .containsExactly("Sirius", "Pleiades")
            .inOrder()
    }

    @Test
    fun matching_findsLocalizedAndEnglishNamesAndAliases() {
        assertThat(found("galaxia")).containsExactly("dso/m31")
        assertThat(found("galaxy")).containsExactly("dso/m31")
        assertThat(found("ngc 224")).containsExactly("dso/m31")
        assertThat(found("seven sis")).containsExactly("dso/m45")
    }

    @Test
    fun matching_ignoresCaseAccentsAndSurroundingSpace() {
        assertThat(found("  ANDROMEDA ")).containsExactly("dso/m31")
        assertThat(found("pleya")).containsExactly("dso/m45")
        assertThat(found("júp")).containsExactly("planet/jupiter")
    }

    @Test
    fun matching_needsEveryWordToStartAWordOfOneName() {
        // Mid-word text, and words split across two names, don't match.
        assertThat(found("dromeda")).isEmpty()
        assertThat(found("pleiades sisters")).isEmpty()
    }

    @Test
    fun matching_keepsEverythingInOrderForABlankQuery() {
        val all = searchable.map { GalleryMatch(it) }
        assertThat(GallerySearchIndex(searchable).matching("")).isEqualTo(all)
        assertThat(GallerySearchIndex(searchable).matching("  - ")).isEqualTo(all)
    }

    @Test
    fun matching_findsSatelliteTilesByLabelAndSearchNames() =
        runTest(dispatcher) {
            val repository =
                GalleryRepository(
                    listOf(
                        GalleryItem(CelestialObjectId("satellite/25544"), "", "iss.webp"),
                        item("planet/jupiter", "Jupiter"),
                    ),
                )
            val viewModel =
                GalleryViewModel(
                    catalog = { repository },
                    locale = MutableStateFlow(LocaleSpec("es")),
                    satelliteLabel = { "EEI" },
                    satelliteSearchNames = { listOf("International Space Station") },
                )
            runCurrent()

            for (query in listOf("eei", "space stat")) {
                assertThat(
                    GallerySearchIndex(viewModel.items.value).matching(query).map { it.item.name },
                )
                    .containsExactly("EEI")
            }
        }
}
