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
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MILKY_WAY_LABEL_LONGITUDES_DEG
import com.google.android.stardroid.catalog.PickKind
import com.google.android.stardroid.catalog.toSearchHit
import com.google.android.stardroid.math.GalacticCoordinates
import com.google.android.stardroid.math.RADIANS_TO_DEGREES
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.galacticToEquatorial
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.testing.assertWithMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.math.acos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * End-to-end proof of the 4c pipeline: the `skymap.db` produced by `:data:generateCatalogDb`
 * opens as each platform ships it (through each platform's [SkyMapDatabaseFactory], which
 * copies it), Room validates the generator's schema and
 * identity hash, and the repository answers queries with the harvested v1 content. It runs on an
 * Android device and on the iOS simulator, so both platforms' SQLite must agree on every answer
 * — search included.
 */
class BundledCatalogTest {
    private lateinit var database: SkyMapDatabase
    private lateinit var repository: RoomCatalogRepository

    private val english = LocaleSpec("en")
    private val french = LocaleSpec("fr")

    @BeforeTest
    fun openBundledDatabase() {
        database = openBundledCatalog()
        repository = RoomCatalogRepository(database)
    }

    @AfterTest
    fun cleanup() {
        // Guarded so a failure in setup surfaces itself, not an uninitialized-property error.
        if (::database.isInitialized) {
            database.close()
        }
        deleteBundledCatalog()
    }

    @Test
    fun batchSearchHitsMatchTheCardsInTheOrderAsked() =
        runTest {
            val ids =
                listOf("dso/m31", "nonexistent/object", "constellation/orion", "dso/m1")
                    .map(::CelestialObjectId)
            for (locale in listOf(english, french)) {
                val hits = repository.searchHits(ids, locale)
                assertThat(hits.map { it.id.value })
                    .containsExactly("dso/m31", "constellation/orion", "dso/m1")
                    .inOrder()
                for (hit in hits) {
                    val card = repository.objectInfo(hit.id, locale)!!.toSearchHit()
                    assertThat(hit.name).isEqualTo(card.name)
                    assertThat(hit.primaryName).isNull()
                    assertThat(hit.typeName).isEqualTo(card.typeName)
                    assertThat(hit.subtext).isEqualTo(card.subtext)
                    assertThat(hit.layerKind).isEqualTo(card.layerKind)
                    assertThat(hit.magnitude).isEqualTo(card.magnitude)
                    assertThat(hit.position).isEqualTo(card.position)
                    assertThat(hit.searchFovDeg).isEqualTo(card.searchFovDeg)
                }
            }
        }

    @Test
    fun theMilkyWayNamesKeepClearOfEverythingNamedOrCarded() =
        runTest {
            val labelled =
                listOf(LayerKind.STARS, LayerKind.DEEP_SKY, LayerKind.CONSTELLATIONS)
                    .flatMap { repository.layerObjects(it, english).first() }
                    .filter { it.name.isNotEmpty() && it.nameIsPrimary }
                    .map { it.id to it.position }
            val radiants = repository.meteorShowers(english).first().map { it.id to it.radiant }
            val carded =
                // The names open this card themselves, so its own position is no collision.
                (repository.infoCardObjectIds() - CelestialObjectId("dso/milky_way"))
                    .mapNotNull { id ->
                        repository.objectInfo(id, english)?.position?.let { id to it }
                    }
            val objects = labelled + radiants + carded
            for (l in MILKY_WAY_LABEL_LONGITUDES_DEG) {
                val spot =
                    galacticToEquatorial(GalacticCoordinates(l, 0.0)).toGeocentricVector()
                val (id, cosine) =
                    objects
                        .map { (id, at) -> id to (spot dot at.toGeocentricVector()) }
                        .maxBy { it.second }
                assertWithMessage("nearest to l = $l is ${id.value}")
                    .that(acos(cosine) * RADIANS_TO_DEGREES)
                    .isAtLeast(3.0)
            }
        }

    @Test
    fun starsLayerServesTheV1StarSet() =
        runTest {
            val stars = repository.layerObjects(LayerKind.STARS, english).first()
            // v1's bundled cutoff: magnitude < 5.6 (generator BUNDLED_STAR_MAX_MAGNITUDE).
            // Deliberately duplicates SourceDataLoaderTest's exact pin: this one gates the
            // packaged skymap.db asset end-to-end, catching a stale or mis-generated bundle
            // that the JVM-side loader test cannot see.
            assertThat(stars.size).isEqualTo(3191)
            assertThat(stars.filter { it.magnitude!! >= 5.6 }).isEmpty()
            val sirius = stars.single { it.id.value == "star/sirius" }
            assertThat(sirius.name).isEqualTo("Sirius")
            assertThat(sirius.magnitude).isEqualTo(-1.43)
            assertThat(sirius.nameIsPrimary).isTrue()
        }

    @Test
    fun bayerDesignationsAreSearchableButNeverTheDisplayedPrimary() =
        runTest {
            // Deneb by its Bayer and Flamsteed forms; the layer still shows "Deneb".
            assertThat(repository.searchByPrefix("alpha cyg", english, 10).map { it.id.value })
                .contains("star/deneb")
            assertThat(repository.searchByPrefix("50 cyg", english, 10).map { it.id.value })
                .contains("star/deneb")
            val deneb =
                repository.layerObjects(LayerKind.STARS, english).first()
                    .single { it.id.value == "star/deneb" }
            assertThat(deneb.name).isEqualTo("Deneb")
            assertThat(deneb.nameIsPrimary).isTrue()

            // Gamma Cassiopeiae has no IAU proper name: searchable, but its designation is
            // secondary so it must not become a map label (CatalogLayers gates on primary).
            assertThat(repository.searchByPrefix("gamma cas", english, 10).map { it.id.value })
                .contains("star/j005700+604312")
            val gammaCas =
                repository.layerObjects(LayerKind.STARS, english).first()
                    .single { it.id.value == "star/j005700+604312" }
            assertThat(gammaCas.nameIsPrimary).isFalse()
        }

    @Test
    fun aSearchHitSaysWhatItIsAndWhichNameItMatched() =
        runTest {
            // Matched by a designation: the row shows the name and the alias it matched.
            val byAlias =
                repository.searchByPrefix("alpha ori", english, 10)
                    .single { it.id.value == "star/betelgeuse" }
            assertThat(byAlias.name).isEqualTo("Alpha Orionis")
            assertThat(byAlias.primaryName).isEqualTo("Betelgeuse")
            assertThat(byAlias.typeName).isEqualTo("Star")
            assertThat(byAlias.layerKind).isEqualTo(LayerKind.STARS)
            assertThat(byAlias.magnitude).isNotNull()

            // Matched by its own name: nothing to add.
            val byName =
                repository.searchByPrefix("betelg", english, 10)
                    .single { it.id.value == "star/betelgeuse" }
            assertThat(byName.primaryName).isNull()

            // Unlayered objects carry their type too, for the row's icon and words.
            val mars =
                repository.searchByPrefix(
                    "mars",
                    english,
                    10,
                ).first { it.id.value == "planet/mars" }
            assertThat(mars.type?.path).isEqualTo("planet")
            assertThat(mars.typeName).isEqualTo("Planet")
            assertThat(mars.layerKind).isNull()
        }

    @Test
    fun constellationFiguresCoverTheWholeSky() =
        runTest {
            val figures = repository.figures(LayerKind.CONSTELLATIONS).first()
            // Serpens Cauda has no strokes: its tail is drawn with Serpens Caput.
            assertThat(figures).hasSize(88)
            val orion =
                figures.single { it.owner == CelestialObjectId("constellation/orion") }
            assertThat(orion.strokes).isNotEmpty()
        }

    @Test
    fun searchFindsSiriusByPrefix() =
        runTest {
            val hits = repository.searchByPrefix("siri", english, 10)
            assertThat(hits.map { it.id.value }).contains("star/sirius")
        }

    @Test
    fun commonlyFailedObjectSearchesResolveToAPosition() =
        runTest {
            // Issue 1288's catalog gaps, by failed-search count.
            val expected =
                mapOf(
                    "milky way" to "dso/milky_way",
                    "proxima centauri" to "dso/proxima_centauri",
                    "stephenson 2-18" to "dso/stephenson_2_18",
                    "uy scuti" to "dso/uy_scuti",
                    "phoenix a" to "dso/phoenix_a",
                    "horsehead nebula" to "dso/horsehead_nebula",
                    "barnard 33" to "dso/horsehead_nebula",
                    "barnard's star" to "dso/barnards_star",
                    "rosette nebula" to "dso/rosette_nebula",
                    "pillars of creation" to "dso/m16",
                    "trappist-1" to "dso/trappist_1",
                    "r136a1" to "dso/r136a1",
                    "vy canis majoris" to "dso/vy_canis_majoris",
                    "wolf 359" to "dso/wolf_359",
                    "veil nebula" to "dso/veil_nebula",
                    // GA4 failed searches, 15 Nov to 14 Dec 2026.
                    "j1407b" to "dso/j1407b",
                    "super saturn" to "dso/j1407b",
                    "crab pulsar" to "dso/crab_pulsar",
                    "vela pulsar" to "dso/vela_pulsar",
                    "ngc 1433" to "dso/ngc_1433",
                    "ic 1101" to "dso/ic_1101",
                    "kepler 452b" to "dso/kepler_452b",
                    "gaia bh1" to "dso/gaia_bh1",
                    "ic 434" to "dso/horsehead_nebula",
                    "mira" to "star/mira",
                    "chi cygni" to "star/j195034+325451",
                    "eta carinae" to "star/j104504-594103",
                    "geminga" to "dso/geminga",
                    "lgm-1" to "dso/psr_b1919_21",
                    "psr j0108-1431" to "dso/psr_j0108_1431",
                    "kepler 22b" to "dso/kepler_22b",
                    "gaia bh2" to "dso/gaia_bh2",
                    "gaia bh3" to "dso/gaia_bh3",
                )
            for ((query, id) in expected) {
                val hit = repository.searchByPrefix(query, english, 5).first()
                assertWithMessage(query).that(hit.id.value).isEqualTo(id)
                assertWithMessage(query).that(hit.position).isNotNull()
            }
        }

    @Test
    fun pulsarSearchListsThePulsars() =
        runTest {
            val ids = repository.searchByPrefix("pulsar", english, 10).map { it.id.value }
            assertThat(ids).containsAtLeast("dso/crab_pulsar", "dso/vela_pulsar")
        }

    @Test
    fun crabPulsarShowsTheNebulaItPowers() =
        runTest {
            val m1 = repository.searchByPrefix("crab nebula", english, 1).single()
            val pulsar = repository.searchByPrefix("crab pulsar", english, 1).single()
            assertThat(pulsar.position).isEqualTo(m1.position)
            val links = repository.objectInfo(CelestialObjectId("dso/m1"), english)!!.links
            assertThat(links.map { it.id.value }).contains("dso/crab_pulsar")
        }

    @Test
    fun localNamesFromFailedSearchesResolve() =
        runTest {
            // Each typed on devices in that language (GA4 search_failed_ev, Dec 2026).
            val expected =
                listOf(
                    Triple("es", "cinturón de orión", "constellation/orion"),
                    Triple("es", "cruz del sur", "constellation/crux"),
                    Triple("ja", "北斗七星", "constellation/ursa_major"),
                    Triple("ja", "カシオペア", "constellation/cassiopeia"),
                    Triple("ko", "북두칠성", "constellation/ursa_major"),
                    Triple("de", "kleiner wagen", "constellation/ursa_minor"),
                    Triple("th", "ดาวพุธ", "planet/mercury"),
                    Triple("en-IN", "sukran", "planet/venus"),
                    Triple("en-IN", "dhruv tara", "star/polaris"),
                )
            for ((tag, query, id) in expected) {
                val hit = repository.searchByPrefix(query, LocaleSpec(tag), 5).firstOrNull()
                assertWithMessage("$tag: $query").that(hit?.id?.value).isEqualTo(id)
            }
            // en-in carries whole objects, so the English names still match there.
            assertThat(repository.searchByPrefix("venus", LocaleSpec("en-IN"), 5).first().id.value)
                .isEqualTo("planet/venus")
        }

    @Test
    fun newObjectsDoNotOutrankTheNamesTheyExtend() =
        runTest {
            val expected =
                mapOf(
                    "alpha centauri" to "star/rigil_kentaurus_a",
                    "phoenix" to "constellation/phoenix",
                    "barnard" to "dso/barnards_star",
                )
            for ((query, id) in expected) {
                val hit = repository.searchByPrefix(query, english, 5).first()
                assertWithMessage(query).that(hit.id.value).isEqualTo(id)
            }
        }

    @Test
    fun newObjectsLinkBothWays() =
        runTest {
            val pairs =
                listOf(
                    "dso/milky_way" to "dso/sgr_a_star",
                    "dso/proxima_centauri" to "star/rigil_kentaurus_a",
                    "dso/r136a1" to "dso/tarantula_nebula",
                )
            for ((a, b) in pairs) {
                for ((from, to) in listOf(a to b, b to a)) {
                    val links = repository.objectInfo(CelestialObjectId(from), english)!!.links
                    assertWithMessage(from).that(links.map { it.id.value }).contains(to)
                }
            }
        }

    @Test
    fun milkyWaySearchFramesTheBandAroundTheGalacticCentre() =
        runTest {
            val hit = repository.searchByPrefix("milky way", english, 1).single()
            assertThat(hit.searchFovDeg).isEqualTo(90.0)
        }

    @Test
    fun theMilkyWayCardCarriesItsBandExtent() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("dso/milky_way"), english)!!
            val band = info.extent as Extent.Band
            assertThat(band.pole).isEqualTo(RaDec(192.859, 27.128))
            assertThat(band.halfWidthDeg).isEqualTo(10.0)
            assertThat(repository.objectInfo(CelestialObjectId("dso/m31"), english)!!.extent)
                .isNull()
        }

    @Test
    fun theMilkyWayBandProfileIsPositiveAndPeaksNearTheGalacticCentre() =
        runTest {
            val profile =
                (
                    repository.objectInfo(CelestialObjectId("dso/milky_way"), english)!!
                        .extent as Extent.Band
                ).profile!!
            assertThat(profile).hasSize(72)
            assertThat(profile.all { it > 0.0 }).isTrue()
            // Value i covers longitudes 5i to 5i + 5, so index 0 is l = 0 and index 71 is l = 355.
            val peak = profile.indexOf(profile.max())
            assertWithMessage("peak index $peak").that(peak <= 3 || peak >= 68).isTrue()
        }

    @Test
    fun r136a1ShowsTheTarantulaNebulaItSitsIn() =
        runTest {
            val tarantula = repository.searchByPrefix("tarantula", english, 1).single()
            val r136a1 = repository.searchByPrefix("r136a1", english, 1).single()
            val info = repository.objectInfo(CelestialObjectId("dso/r136a1"), english)!!
            assertThat(info.parent).isEqualTo(CelestialObjectId("dso/tarantula_nebula"))
            assertThat(r136a1.position).isEqualTo(tarantula.position)
        }

    @Test
    fun searchResolvesMoonsToTheirPlanetlessPosition() =
        runTest {
            // Io has no stored position and neither does Jupiter (ephemeris-positioned):
            // the hit surfaces with a null position for the ViewModel to resolve (D-seam).
            val io =
                repository.searchByPrefix(
                    "io",
                    english,
                    25,
                ).single { it.id.value == "moon/io" }
            assertThat(io.position).isNull()
            assertThat(io.subtext).isEqualTo("Moon of Jupiter")
        }

    @Test
    fun localizedSearchMatchesDiacriticFreePrefixes() =
        runTest {
            // Index-side folding: the ASCII prefix must match the accented Spanish name.
            val hits = repository.searchByPrefix("androm", LocaleSpec("es"), 10)
            assertThat(hits.map { it.id.value }).contains("dso/m31")
            // Display name follows the best-matching name: a Spanish whole-name-prefix
            // match surfaces the harvested translation.
            val m31 =
                repository.searchByPrefix("galax", LocaleSpec("es"), 10)
                    .single { it.id.value == "dso/m31" }
            assertThat(m31.name).isEqualTo("Galaxia de Andrómeda")
        }

    @Test
    fun frenchLocaleIsNeverShownEnglishNamesOrSubtexts() =
        runTest {
            // The suggestion subtitle is card prose, not a datum, so it has to be translated
            // rather than copied from English — this read "Moon of Neptune" (D108).
            val triton =
                repository.searchByPrefix("triton", french, 10).single {
                    it.id.value == "moon/triton"
                }
            assertThat(triton.subtext).isEqualTo("Lune de Neptune")

            // "Triangulum Galaxy" lived in universal.csv, which joins every locale and is
            // excluded from translation, so it reached French untranslated *and* untranslatable.
            val m33 = repository.objectInfo(CelestialObjectId("dso/m33"), french)!!
            assertThat(m33.name).isEqualTo("Galaxie du Triangle")
            assertThat(m33.otherNames).containsExactly("M33", "NGC 598").inOrder()

            // The English name is now shadowed by the translation: not matchable, not shown.
            assertThat(repository.searchByPrefix("triangulum", french, 10).map { it.id.value })
                .doesNotContain("dso/m33")
            // The designation still reaches it, in every locale.
            assertThat(repository.searchByPrefix("m33", french, 10).map { it.id.value })
                .contains("dso/m33")
        }

    @Test
    fun designationsStayMatchableInATranslatedLocale() =
        runTest {
            val japanese = LocaleSpec("ja")

            // ja has its own name for Achernar, so the whole-object rule (D108) shadows the
            // English rows. Designations live in the universal locale, which joins the winner
            // instead of competing with it, so they survive that shadowing in every locale.
            val info = repository.objectInfo(CelestialObjectId("star/achernar"), japanese)!!
            assertThat(info.name).isEqualTo("アケルナル")
            assertThat(info.otherNames).contains("Alpha Eridani")

            val hit =
                repository.searchByPrefix("alpha eri", japanese, 10)
                    .single { it.id.value == "star/achernar" }
            // A hit displays the name that matched, not the card title — so searching a
            // designation shows the designation, exactly as searching "M31" does. The card
            // reached through it is still Japanese.
            assertThat(hit.name).isEqualTo("Alpha Eridani")
            assertThat(repository.objectInfo(hit.id, japanese)!!.name).isEqualTo("アケルナル")
        }

    @Test
    fun infoCardComesBackLocalizedWithLinks() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("planet/jupiter"), english)!!
            assertThat(info.name).isEqualTo("Jupiter")
            assertThat(info.description).isNotEmpty()
            assertThat(info.imageRef).isNotEmpty()
            assertThat(info.links.map { it.id.value })
                .containsExactly(
                    "moon/io",
                    "moon/europa",
                    "moon/ganymede",
                    "moon/callisto",
                    "probe/voyager_1",
                    "probe/voyager_2",
                ).inOrder()
        }

    @Test
    fun cardlessObjectsStillYieldInfo() =
        runTest {
            // Most stars carry no card row; the flow must still work (D33 contract).
            val faintStar =
                repository.layerObjects(LayerKind.STARS, english)
                    .first()
                    .first { it.id.value.startsWith("star/j") }
            val info = repository.objectInfo(faintStar.id, english)
            assertThat(info).isNotNull()
            assertThat(info!!.description).isNull()
        }

    @Test
    fun featuredCandidatesAreTheTonightPickPoolWithNotes() =
        runTest {
            val pool = repository.featuredCandidates(english)

            assertThat(pool.size).isEqualTo(87)
            assertThat(pool.count { it.kind == PickKind.CONSTELLATION }).isEqualTo(23)
            assertThat(pool.count { it.kind == PickKind.STAR }).isEqualTo(19)
            assertThat(pool.count { it.equipment == Equipment.TELESCOPE }).isEqualTo(10)
            assertThat(pool.count { it.needsDarkSky }).isEqualTo(9)
            assertThat(pool.all { it.name.isNotBlank() }).isTrue()
            assertThat(pool.all { !it.observingNote.isNullOrBlank() }).isTrue()
            assertThat(pool.all { it.imageRef.isNotEmpty() }).isTrue()
            val m45 = pool.single { it.id.value == "dso/m45" }
            assertThat(m45.name).isEqualTo("Pleiades")
            assertThat(m45.kind).isEqualTo(PickKind.CLUSTER)
            assertThat(m45.equipment).isEqualTo(Equipment.NAKED_EYE)
            assertThat(m45.interest).isEqualTo(1.0)
        }

    @Test
    fun featuredCandidatesAreNamedInTheRequestLocale() =
        runTest {
            val pool = repository.featuredCandidates(french)

            assertThat(pool.size).isEqualTo(87)
            assertThat(pool.single { it.id.value == "dso/m45" }.name).isNotEqualTo("Pleiades")
        }

    @Test
    fun onlyPoolObjectsCarryAnObservingNote() =
        runTest {
            val m45 = repository.objectInfo(CelestialObjectId("dso/m45"), english)!!
            val jupiter = repository.objectInfo(CelestialObjectId("planet/jupiter"), english)!!

            assertThat(m45.observingNote).isNotNull()
            assertThat(jupiter.observingNote).isNull()
        }

    @Test
    fun poolObjectsCarryTheirEquipmentOnTheCard() =
        runTest {
            val m45 = repository.objectInfo(CelestialObjectId("dso/m45"), english)!!
            val jupiter = repository.objectInfo(CelestialObjectId("planet/jupiter"), english)!!

            assertThat(m45.equipment).isEqualTo(Equipment.NAKED_EYE)
            assertThat(jupiter.equipment).isNull()
        }

    @Test
    fun meteorShowersKnowTheirRadiantConstellations() =
        runTest {
            val showers = repository.meteorShowers(english).first().associateBy { it.id.value }

            assertThat(showers.getValue("shower/perseids").constellationIds)
                .containsExactly(CelestialObjectId("constellation/perseus"))
            assertThat(showers.getValue("shower/puppidvelids").constellationIds)
                .containsExactly(
                    CelestialObjectId("constellation/puppis"),
                    CelestialObjectId("constellation/vela"),
                ).inOrder()
        }

    @Test
    fun commonlyFailedSearchesResolve() =
        runTest {
            // The top failed searches in #1199's GA4 pull, each to what it should find first.
            val expected =
                mapOf(
                    "earth" to "planet/earth",
                    "moon" to "planet/moon",
                    "ton 618" to "dso/ton_618",
                    "ton618" to "dso/ton_618",
                    "big dipper" to "constellation/ursa_major",
                    "plough" to "constellation/ursa_major",
                    "little dipper" to "constellation/ursa_minor",
                    "small dipper" to "constellation/ursa_minor",
                    "southern cross" to "constellation/crux",
                    "orion's belt" to "constellation/orion",
                    "summer triangle" to "asterism/summer_triangle",
                    "draconid" to "shower/draconids",
                )
            for ((query, id) in expected) {
                assertThat(repository.searchByPrefix(query, english, 20).firstOrNull()?.id?.value)
                    .isEqualTo(id)
            }
        }

    @Test
    fun searchFindsNamesInsideAWord() =
        runTest {
            // #971: no word in the catalog starts with "geuse".
            assertThat(repository.searchByPrefix("geuse", english, 20).first().id.value)
                .isEqualTo("star/betelgeuse")
        }

    @Test
    fun spellingsDroppedAsAliasesStillMatchThroughWordBreaks() =
        runTest {
            val thai = LocaleSpec("th")
            val expected =
                listOf(
                    Triple("orions belt", english, "constellation/orion"),
                    Triple("bepi colombo", english, "probe/bepicolombo"),
                    Triple("กระจุกดาวโคมา เบเรนิเซส", thai, "dso/coma_star_cluster"),
                )
            for ((query, locale, id) in expected) {
                val hit = repository.searchByPrefix(query, locale, 5).first()
                assertWithMessage(query).that(hit.id.value).isEqualTo(id)
            }
        }

    @Test
    fun didYouMeanOffersTheIntendedObjectFirst() =
        runTest {
            val expected =
                mapOf(
                    "betelguese" to "star/betelgeuse",
                    "moom" to "planet/moon",
                    "satrun" to "planet/saturn",
                    "pleiadies" to "dso/m45",
                    "andromda" to "constellation/andromeda",
                )
            for ((query, id) in expected) {
                // A near miss only: real search finds nothing for these.
                assertThat(repository.searchByPrefix(query, english, 20)).isEmpty()
                assertThat(repository.didYouMean(query, english, 5).firstOrNull()?.id?.value)
                    .isEqualTo(id)
            }
        }
}
