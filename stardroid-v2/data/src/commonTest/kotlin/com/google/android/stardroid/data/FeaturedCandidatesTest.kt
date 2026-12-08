/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.data

import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Equipment
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** Tonight's-pick pool and observing notes (tonight-sheet-redesign.md §6.2). */
class FeaturedCandidatesTest {
    private lateinit var database: SkyMapDatabase
    private lateinit var repository: RoomCatalogRepository

    private val english = LocaleSpec("en")
    private val spanish = LocaleSpec("es")

    @BeforeTest
    fun createDb() =
        runTest {
            database = inMemoryCatalog()
            database.packDao().applyPack(FixtureCatalog.corePack(), contents())
            repository = RoomCatalogRepository(database)
        }

    @AfterTest
    fun closeDb() {
        database.close()
    }

    @Test
    fun featuredCandidates_returnsOnlyFeaturedObjectsWithTheirFields() =
        runTest {
            val candidates = repository.featuredCandidates(english)

            assertThat(candidates.map { it.id.value })
                .containsExactly("constellation/orion", "dso/m31", "dso/m45", "star/sirius")
                .inOrder()
            val m31 = candidates.single { it.id.value == "dso/m31" }
            assertThat(m31.name).isEqualTo("Andromeda Galaxy")
            assertThat(m31.position).isEqualTo(RaDec(10.685, 41.269))
            assertThat(m31.kind).isEqualTo(PickKind.GALAXY_NEBULA)
            assertThat(m31.magnitude).isEqualTo(3.44)
            assertThat(m31.equipment).isEqualTo(Equipment.NAKED_EYE)
            assertThat(m31.interest).isEqualTo(0.95)
            assertThat(m31.needsDarkSky).isTrue()
            assertThat(m31.imageRef).isEqualTo("m31")
            assertThat(m31.imageCredit).isEqualTo("NASA")
            assertThat(m31.observingNote).isEqualTo("A faint smudge to the eye.")
            assertThat(m31.description).isEqualTo("The nearest large spiral galaxy.")
        }

    @Test
    fun featuredCandidates_mapsTypesToKindsAndDefaultsDarkSkyToFalse() =
        runTest {
            val byId = repository.featuredCandidates(english).associateBy { it.id.value }

            assertThat(byId.getValue("dso/m45").kind).isEqualTo(PickKind.CLUSTER)
            assertThat(byId.getValue("dso/m45").equipment).isEqualTo(Equipment.BINOCULARS)
            assertThat(byId.getValue("dso/m45").needsDarkSky).isFalse()
            assertThat(byId.getValue("star/sirius").kind).isEqualTo(PickKind.STAR)
            assertThat(byId.getValue("constellation/orion").kind)
                .isEqualTo(PickKind.CONSTELLATION)
            // A constellation's position is its label position.
            assertThat(byId.getValue("constellation/orion").position).isEqualTo(RaDec(83.0, 5.0))
            // No card at all: the optional card fields are simply absent.
            assertThat(byId.getValue("star/sirius").observingNote).isNull()
            assertThat(byId.getValue("star/sirius").description).isNull()
        }

    @Test
    fun featuredCandidates_resolvesNamesAndCardsThroughTheLocaleChain() =
        runTest {
            val m31 = repository.featuredCandidates(spanish).single { it.id.value == "dso/m31" }

            assertThat(m31.name).isEqualTo("Galaxia de Andrómeda")
            // Whole-row fallback: the Spanish card exists, so its note (here none) wins.
            assertThat(m31.observingNote).isEqualTo("Una mancha tenue a simple vista.")
            val sirius =
                repository.featuredCandidates(
                    spanish,
                ).single { it.id.value == "star/sirius" }
            assertThat(sirius.name).isEqualTo("Sirius")
        }

    @Test
    fun objectInfo_carriesTheObservingNoteOnlyWhereThereIsOne() =
        runTest {
            val m31 = repository.objectInfo(CelestialObjectId("dso/m31"), english)!!
            val m45 = repository.objectInfo(CelestialObjectId("dso/m45"), english)!!

            assertThat(m31.observingNote).isEqualTo("A faint smudge to the eye.")
            assertThat(m45.observingNote).isNull()
            assertThat(m45.description).isEqualTo("The Seven Sisters.")
        }

    @Test
    fun meteorShowers_listTheirConstellationsInLinkOrder() =
        runTest {
            val showers = repository.meteorShowers(english).first().associateBy { it.id.value }

            assertThat(showers.getValue("shower/perseids").constellationIds)
                .containsExactly(CelestialObjectId("constellation/orion"))
            // A comet link is not a constellation; the rest keep their see-also order.
            assertThat(showers.getValue("shower/twoconstellations").constellationIds)
                .containsExactly(
                    CelestialObjectId("constellation/orion2"),
                    CelestialObjectId("constellation/orion"),
                ).inOrder()
        }

    private fun contents(): PackContents {
        return PackContents(
            types =
                listOf(
                    ObjectTypeEntity("star", null),
                    ObjectTypeEntity("galaxy", null),
                    ObjectTypeEntity("galaxy.spiral", "galaxy"),
                    ObjectTypeEntity("cluster", null),
                    ObjectTypeEntity("cluster.open", "cluster"),
                    ObjectTypeEntity("constellation", null),
                    ObjectTypeEntity("meteor_shower", null),
                    ObjectTypeEntity("comet", null),
                ),
            objects =
                listOf(
                    FixtureCatalog.obj(
                        "dso/m31",
                        "deep_sky",
                        "galaxy.spiral",
                        10.685 to 41.269,
                        3.44,
                        imageRef = "m31",
                    )
                        .copy(
                            featuredEquipment = "naked_eye",
                            featuredInterest = 0.95,
                            featuredDarkSky = true,
                        ),
                    FixtureCatalog.obj(
                        "dso/m45",
                        "deep_sky",
                        "cluster.open",
                        56.75 to 24.1,
                        1.6,
                        imageRef = "m45",
                    )
                        .copy(featuredEquipment = "binoculars", featuredInterest = 1.0),
                    FixtureCatalog.obj(
                        "star/sirius",
                        "stars",
                        "star",
                        101.287 to -16.716,
                        -1.46,
                        imageRef = "sirius",
                    )
                        .copy(featuredEquipment = "naked_eye", featuredInterest = 0.7),
                    FixtureCatalog.obj(
                        "constellation/orion",
                        "constellations",
                        "constellation",
                        83.0 to 5.0,
                        imageRef = "orion",
                    )
                        .copy(featuredEquipment = "naked_eye", featuredInterest = 0.6),
                    FixtureCatalog.obj(
                        "constellation/orion2",
                        "constellations",
                        "constellation",
                        85.0 to 6.0,
                    ),
                    // In no pool: has an image and a card but no featured block.
                    FixtureCatalog.obj(
                        "dso/m13",
                        "deep_sky",
                        "cluster.open",
                        250.4 to 36.5,
                        5.8,
                        imageRef = "m13",
                    ),
                    FixtureCatalog.obj("comet/halley", null, "comet", null),
                    FixtureCatalog.obj(
                        "shower/perseids",
                        "meteor_showers",
                        "meteor_shower",
                        48.0 to 58.0,
                    ),
                    FixtureCatalog.obj(
                        "shower/twoconstellations",
                        "meteor_showers",
                        "meteor_shower",
                        90.0 to 0.0,
                    ),
                ),
            showers =
                listOf(
                    MeteorShowerEntity("shower/perseids", "07-17", "08-13", "08-24", 100),
                    MeteorShowerEntity("shower/twoconstellations", "01-01", "01-05", "01-10", 10),
                ),
            names =
                listOf(
                    name("dso/m31", "en", "Andromeda Galaxy"),
                    name("dso/m31", "es", "Galaxia de Andrómeda"),
                    name("dso/m45", "en", "Pleiades"),
                    name("star/sirius", "en", "Sirius"),
                    name("constellation/orion", "en", "Orion"),
                    name("shower/perseids", "en", "Perseids"),
                ),
            links =
                listOf(
                    ObjectLinkEntity("shower/perseids", "constellation/orion", 0),
                    ObjectLinkEntity("shower/twoconstellations", "comet/halley", 0),
                    ObjectLinkEntity("shower/twoconstellations", "constellation/orion2", 1),
                    ObjectLinkEntity("shower/twoconstellations", "constellation/orion", 2),
                ),
            infoCards =
                listOf(
                    card(
                        "dso/m31",
                        "en",
                        "The nearest large spiral galaxy.",
                        "A faint smudge to the eye.",
                        "NASA",
                    ),
                    card(
                        "dso/m31",
                        "es",
                        "La galaxia espiral mas cercana.",
                        "Una mancha tenue a simple vista.",
                        null,
                    ),
                    card("dso/m45", "en", "The Seven Sisters.", null, "Hubble"),
                ),
        )
    }

    private fun name(
        objectId: String,
        locale: String,
        name: String,
    ) = ObjectNameEntity(
        objectId = objectId,
        locale = locale,
        name = name,
        nameNormalized = "",
        isPrimary = true,
    )

    private fun card(
        objectId: String,
        locale: String,
        description: String,
        note: String?,
        credit: String?,
    ) = InfoCardEntity(
        objectId = objectId,
        locale = locale,
        description = description,
        funFact = null,
        distance = null,
        size = null,
        mass = null,
        spectralClass = null,
        imageCredit = credit,
        searchSubtext = null,
        observingNote = note,
    )
}
