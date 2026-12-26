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
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MonthDay
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * Repository behavior against an in-memory DB seeded with [FixtureCatalog] — locale fallback,
 * FTS prefix search and ranking, position resolution, and figure grouping
 * (catalog-and-schema.md test plan).
 */
class RoomCatalogRepositoryTest {
    private lateinit var database: SkyMapDatabase
    private lateinit var repository: RoomCatalogRepository

    private val english = LocaleSpec("en")
    private val spanish = LocaleSpec("es")

    @BeforeTest
    fun createDb() =
        runTest {
            database = inMemoryCatalog()
            database.packDao().applyPack(FixtureCatalog.corePack(), FixtureCatalog.coreContents())
            database.packDao().applyPack(FixtureCatalog.extraPack(), FixtureCatalog.extraContents())
            repository = RoomCatalogRepository(database)
        }

    @AfterTest
    fun closeDb() {
        database.close()
    }

    // --- layerObjects ---

    @Test
    fun layerObjects_returnsOnlyPositionedObjectsOfThatLayer() =
        runTest {
            val stars = repository.layerObjects(LayerKind.STARS, english).first()

            assertThat(stars.map { it.id.value }).containsExactly(
                "star/sirius",
                "star/rigel",
                "star/little-sirius",
                "star/altair",
                "star/alderamin",
                "star/marsic",
                // From the second installed pack — both packs feed the same layer.
                "star/vega",
            )
        }

    @Test
    fun layerObjects_carriesSemanticFields() =
        runTest {
            val sirius =
                repository.layerObjects(LayerKind.STARS, english).first()
                    .single { it.id.value == "star/sirius" }

            assertThat(sirius.name).isEqualTo("Sirius")
            assertThat(sirius.magnitude).isEqualTo(-1.46)
            assertThat(sirius.colorIndex).isEqualTo(0.0)
            assertThat(sirius.type.isA(com.google.android.stardroid.catalog.TypeCode("star")))
                .isTrue()
            assertThat(sirius.position)
                .isEqualTo(RaDec(FixtureCatalog.SIRIUS_POS.first, FixtureCatalog.SIRIUS_POS.second))
        }

    @Test
    fun layerObjects_resolvesNamesThroughLocaleChain() =
        runTest {
            val m31InSpanish =
                repository.layerObjects(LayerKind.DEEP_SKY, spanish).first().single()
            val m31InGerman =
                repository.layerObjects(LayerKind.DEEP_SKY, LocaleSpec("de")).first().single()

            assertThat(m31InSpanish.name).isEqualTo("Galaxia de Andrómeda")
            // No German names in the fixture: falls back to English.
            assertThat(m31InGerman.name).isEqualTo("Andromeda Galaxy")
        }

    @Test
    fun layerObjects_prefersPrimaryNameWithinSameLocale() =
        runTest {
            val sirius =
                repository.layerObjects(LayerKind.STARS, english).first()
                    .single { it.id.value == "star/sirius" }

            // "Dog Star" (en, non-primary) must lose to "Sirius" (en, primary) regardless of
            // the order the database returns the candidate rows in.
            assertThat(sirius.name).isEqualTo("Sirius")
        }

    // --- meteorShowers ---

    @Test
    fun meteorShowers_carriesRadiantWindowAndLocalizedName() =
        runTest {
            val showers = repository.meteorShowers(english).first()

            val perseids = showers.single()
            assertThat(perseids.id.value).isEqualTo("shower/perseids")
            assertThat(perseids.name).isEqualTo("Perseids")
            val (ra, dec) = FixtureCatalog.PERSEIDS_POS
            assertThat(perseids.radiant).isEqualTo(RaDec(ra, dec))
            assertThat(perseids.activeFrom).isEqualTo(MonthDay(7, 17))
            assertThat(perseids.peak).isEqualTo(MonthDay(8, 13))
            assertThat(perseids.activeTo).isEqualTo(MonthDay(8, 24))
            assertThat(perseids.peakZhr).isEqualTo(100)
        }

    // --- figures ---

    @Test
    fun figures_groupsStrokesInOrder() =
        runTest {
            val figures = repository.figures(LayerKind.CONSTELLATIONS).first()

            val orion = figures.single()
            assertThat(orion.owner).isEqualTo(CelestialObjectId("constellation/orion"))
            assertThat(orion.strokes).hasSize(2)
            assertThat(orion.strokes[0]).containsExactly(
                RaDec(83.0, 5.0),
                RaDec(84.0, 6.0),
                RaDec(85.0, 7.0),
            ).inOrder()
            assertThat(orion.strokes[1]).containsExactly(
                RaDec(80.0, 0.0),
                RaDec(81.0, 1.0),
            ).inOrder()
        }

    @Test
    fun figures_filtersByCulture() =
        runTest {
            val other = repository.figures(LayerKind.CONSTELLATIONS, culture = "other").first()

            assertThat(other.single().strokes.single()).containsExactly(
                RaDec(70.0, 2.0),
                RaDec(71.0, 3.0),
            ).inOrder()
        }

    // --- searchByPrefix ---

    @Test
    fun search_wholeNamePrefixRanksAboveWordPrefix() =
        runTest {
            val hits = repository.searchByPrefix("sir", english, limit = 10)

            assertThat(hits.map { it.name })
                .containsExactly("Sirius", "Little Sirius")
                .inOrder()
        }

    @Test
    fun search_equalQualityHitsRankBrighterFirst() =
        runTest {
            val hits = repository.searchByPrefix("al", english, limit = 10)

            // Both whole-name-prefix primaries; Altair (0.76) outshines Alderamin (2.51).
            assertThat(hits.map { it.name })
                .containsExactly("Altair", "Alderamin")
                .inOrder()
        }

    @Test
    fun search_unlayeredObjectOutranksAnEquallyGoodMatchingStar() =
        runTest {
            val hits = repository.searchByPrefix("mars", english, limit = 10)

            // Mars (planet, no fixed magnitude) must outrank Marsic (a magnitude-5.0 star)
            // even though the magnitude-last tiebreak would otherwise put an unknown
            // magnitude behind any star, however faint (#1016).
            assertThat(hits.map { it.name }).containsExactly("Mars", "Marsic").inOrder()
        }

    @Test
    fun search_exactNameOutranksLongerPrefixMatchesEvenWhenSecondary() =
        runTest {
            // "Mar" is Altair's non-primary designation; Mars and Marsic are primary names that
            // also start with it. The exact match must still lead (the "M1" vs M10-M19 bug).
            val hits = repository.searchByPrefix("mar", english, limit = 10)

            assertThat(hits.map { it.name }).containsExactly("Mar", "Mars", "Marsic").inOrder()
            assertThat(repository.searchByPrefix("mar", english, limit = 1).single().name)
                .isEqualTo("Mar")
        }

    @Test
    fun search_multiWordQueryMatchesWordPrefixes() =
        runTest {
            val hits = repository.searchByPrefix("andr gal", english, limit = 10)

            assertThat(hits.single().id).isEqualTo(CelestialObjectId("dso/m31"))
        }

    @Test
    fun search_foldsDiacriticsBothWays() =
        runTest {
            // Accent-free query matching the accented Spanish name...
            val bareQuery = repository.searchByPrefix("galaxia de andro", spanish, limit = 10)
            // ...and an accented query matching it too.
            val accentedQuery = repository.searchByPrefix("Andrómeda", spanish, limit = 10)

            assertThat(bareQuery.single().id).isEqualTo(CelestialObjectId("dso/m31"))
            assertThat(accentedQuery.single().id).isEqualTo(CelestialObjectId("dso/m31"))
        }

    @Test
    fun search_universalDesignationsMatchInEveryLocale() =
        runTest {
            val hits = repository.searchByPrefix("ngc 2", spanish, limit = 10)

            assertThat(hits.single().name).isEqualTo("NGC 224")
        }

    @Test
    fun search_localeOutsideChainDoesNotMatch() =
        runTest {
            // The Spanish name is invisible to an English request (chain en → "").
            val hits = repository.searchByPrefix("galaxia", english, limit = 10)

            assertThat(hits).isEmpty()
        }

    @Test
    fun search_oneHitPerObjectPreferringBestMatchedName() =
        runTest {
            // "gal" whole-name-prefixes the es name and word-prefixes the universal ones;
            // one hit, displaying the better match.
            val hits = repository.searchByPrefix("gal", spanish, limit = 10)

            assertThat(hits).hasSize(1)
            assertThat(hits.single().name).isEqualTo("Galaxia de Andrómeda")
        }

    @Test
    fun search_translatedObjectIsNotMatchableUnderTheNamesItShadows() =
        runTest {
            // "galaxy" is a word only the en name carries — the es name has "Galaxia".
            assertThat(repository.searchByPrefix("galaxy", english, limit = 10)).isNotEmpty()

            // In es the translation shadows the en rows, so the English name is neither
            // matchable nor displayable: a Spanish user gets no English completion.
            assertThat(repository.searchByPrefix("galaxy", spanish, limit = 10)).isEmpty()
        }

    @Test
    fun search_untranslatedObjectStillFallsBackToEnglish() =
        runTest {
            // star/sirius has no es rows, so en wins the chain and stays matchable in es.
            val hits = repository.searchByPrefix("dog st", spanish, limit = 10)

            assertThat(hits.map { it.name }).containsExactly("Dog Star")
        }

    @Test
    fun search_carriesSubtextFromLocaleChainBestCard() =
        runTest {
            val englishHit = repository.searchByPrefix("andromeda", english, limit = 10).single()
            val spanishHit = repository.searchByPrefix("andromeda", spanish, limit = 10).single()

            assertThat(englishHit.subtext).isEqualTo("Galaxy in Andromeda")
            assertThat(spanishHit.subtext).isEqualTo("Galaxia en Andrómeda")
        }

    @Test
    fun search_parentlessUnpositionedObjectYieldsCardOnlyHit() =
        runTest {
            val hit = repository.searchByPrefix("celestial eq", english, limit = 10).single()

            assertThat(hit.position).isNull()
            assertThat(hit.searchFovDeg).isNull()
        }

    @Test
    fun search_unpositionedObjectResolvesToParentPositionAndFov() =
        runTest {
            val io = repository.searchByPrefix("io", english, limit = 10).single()

            assertThat(io.name).isEqualTo("Io")
            assertThat(io.subtext).isEqualTo("Orbits Jupiter")
            assertThat(io.position)
                .isEqualTo(
                    RaDec(FixtureCatalog.JUPITER_POS.first, FixtureCatalog.JUPITER_POS.second),
                )
            // Io has no search FOV of its own; Jupiter's applies at Jupiter's position.
            assertThat(io.searchFovDeg).isEqualTo(2.0)
        }

    @Test
    fun search_respectsLimit() =
        runTest {
            val hits = repository.searchByPrefix("a", english, limit = 2)

            assertThat(hits).hasSize(2)
        }

    @Test
    fun search_ftsOperatorKeywordsAreLiteralTerms() =
        runTest {
            // Uppercase AND/OR/NOT are FTS4 operator keywords; as queries they must be treated
            // as ordinary prefix terms, not blow up the MATCH expression.
            val hits = repository.searchByPrefix("AND", english, limit = 10)

            assertThat(hits.single().name).isEqualTo("Andromeda Galaxy")
        }

    @Test
    fun search_blankQueryReturnsNothing() =
        runTest {
            assertThat(repository.searchByPrefix("   ", english, limit = 10)).isEmpty()
        }

    @Test
    fun search_matchesInsideAWord() =
        runTest {
            // No word starts with "ius" (#971).
            val hits = repository.searchByPrefix("ius", english, limit = 10)

            assertThat(hits.map { it.name }).containsExactly("Sirius", "Little Sirius").inOrder()
        }

    @Test
    fun search_wordStartMatchesRankAboveMatchesInsideAWord() =
        runTest {
            // A secondary name that starts with the query beats primary names that only hold it
            // mid-word; among those, the usual order (the unlayered planet first) applies.
            val hits = repository.searchByPrefix("ars", english, limit = 10)

            assertThat(hits.map { it.name }).containsExactly("Ars 1", "Mars", "Marsic").inOrder()
            assertThat(repository.searchByPrefix("ars", english, limit = 1).single().name)
                .isEqualTo("Ars 1")
        }

    @Test
    fun search_ignoresWordBreaks() =
        runTest {
            assertThat(repository.searchByPrefix("ngc224", english, limit = 10).single().name)
                .isEqualTo("NGC 224")
            assertThat(repository.searchByPrefix("hd4891", english, limit = 10).single().name)
                .isEqualTo("HD 48915")
        }

    @Test
    fun search_twoLetterQueriesDoNotMatchInsideAWord() =
        runTest {
            // "ar" is inside Mars, Marsic and Altair: too short to mean anything there.
            assertThat(repository.searchByPrefix("ar", english, limit = 10).map { it.name })
                .containsExactly("Ars 1")
        }

    @Test
    fun search_insideAWordKeepsTheLocaleRules() =
        runTest {
            // "laxy" is inside the en name only, which the es translation shadows.
            assertThat(repository.searchByPrefix("laxy", english, limit = 10)).hasSize(1)
            assertThat(repository.searchByPrefix("laxy", spanish, limit = 10)).isEmpty()
            assertThat(repository.searchByPrefix("laxia", spanish, limit = 10).single().name)
                .isEqualTo("Galaxia de Andrómeda")
        }

    // --- didYouMean ---

    @Test
    fun didYouMean_offersCloseSpellingsClosestFirst() =
        runTest {
            val hits = repository.didYouMean("siruis", english, limit = 10)

            // The whole name first, then the same misspelling of a later word.
            assertThat(hits.map { it.name }).containsExactly("Sirius", "Little Sirius").inOrder()
            assertThat(repository.didYouMean("siruis", english, limit = 1).single().name)
                .isEqualTo("Sirius")
        }

    @Test
    fun didYouMean_equallyCloseObjectsRankLikeSearch() =
        runTest {
            // One edit from both whole names; the unlayered planet leads, as in search, and
            // a limit keeps the better-ranked one rather than whichever was scored first.
            assertThat(repository.didYouMean("marsc", english, limit = 10).map { it.name })
                .containsExactly("Mars", "Marsic")
                .inOrder()
            assertThat(repository.didYouMean("marsc", english, limit = 1).single().name)
                .isEqualTo("Mars")
        }

    @Test
    fun didYouMean_hitsResolveLikeSearchHits() =
        runTest {
            val jupiter = repository.didYouMean("jupitr", english, limit = 10).single()

            assertThat(jupiter.id).isEqualTo(CelestialObjectId("planet/jupiter"))
            assertThat(jupiter.position)
                .isEqualTo(
                    RaDec(FixtureCatalog.JUPITER_POS.first, FixtureCatalog.JUPITER_POS.second),
                )
            assertThat(jupiter.searchFovDeg).isEqualTo(2.0)
        }

    @Test
    fun didYouMean_keepsTheLocaleRules() =
        runTest {
            assertThat(repository.didYouMean("andromeda galaxi", english, limit = 10).single().id)
                .isEqualTo(CelestialObjectId("dso/m31"))
            // Shadowed by the es translation...
            assertThat(repository.didYouMean("andromeda galaxi", spanish, limit = 10)).isEmpty()
            // ...which is itself matchable, as are universal designations.
            assertThat(repository.didYouMean("galaxia de andromda", spanish, 10).single().name)
                .isEqualTo("Galaxia de Andrómeda")
            assertThat(repository.didYouMean("ngc 225", spanish, limit = 10).single().name)
                .isEqualTo("NGC 224")
        }

    @Test
    fun didYouMean_shortOrFarQueriesGetNothing() =
        runTest {
            assertThat(repository.didYouMean("vga", english, limit = 10)).isEmpty()
            assertThat(repository.didYouMean("xyzzyq", english, limit = 10)).isEmpty()
            assertThat(repository.didYouMean("siruis", english, limit = 0)).isEmpty()
        }

    // --- objectInfo ---

    @Test
    fun objectInfo_readsABandExtentAndDropsAnUnreadableOne() =
        runTest {
            fun extentRow(
                id: String,
                kind: String,
                profile: String? = null,
            ) = FixtureCatalog.obj(id, null, "concept", null, packId = FixtureCatalog.EXTRA)
                .copy(
                    extentKind = kind,
                    extentPoleRa = 192.859,
                    extentPoleDec = 27.128,
                    extentHalfWidth = 10.0,
                    extentProfile = profile,
                )
            database.packDao().applyPack(
                FixtureCatalog.extraPack(version = 2),
                PackContents(
                    objects =
                        listOf(
                            extentRow("concept/band", "band"),
                            extentRow("concept/profiled", "band", profile = "1.0,0.5"),
                            extentRow("concept/blob", "polygon"),
                            extentRow("concept/no-pole", "band").copy(extentPoleDec = null),
                            extentRow("concept/no-width", "band").copy(extentHalfWidth = null),
                            extentRow("concept/bad-profile", "band", profile = "1.0,x"),
                        ),
                ),
            )

            suspend fun extent(id: String) =
                repository.objectInfo(CelestialObjectId(id), english)!!.extent

            val pole = RaDec(192.859, 27.128)
            assertThat(extent("concept/band")).isEqualTo(Extent.Band(pole, 10.0))
            assertThat(extent("concept/profiled"))
                .isEqualTo(Extent.Band(pole, 10.0, listOf(1.0, 0.5)))
            assertThat(extent("concept/blob")).isNull()
            assertThat(extent("concept/no-pole")).isNull()
            assertThat(extent("concept/no-width")).isNull()
            assertThat(extent("concept/bad-profile")).isNull()
            assertThat(extent("dso/m31")).isNull()
            assertThat(repository.extents())
                .containsExactly(
                    CelestialObjectId("concept/band"),
                    Extent.Band(pole, 10.0),
                    CelestialObjectId("concept/profiled"),
                    Extent.Band(pole, 10.0, listOf(1.0, 0.5)),
                )
        }

    @Test
    fun objectInfo_unknownObjectIsNull() =
        runTest {
            assertThat(repository.objectInfo(CelestialObjectId("star/nonexistent"), english))
                .isNull()
        }

    @Test
    fun objectInfo_assemblesCardForLocale() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("dso/m31"), english)!!

            assertThat(info.name).isEqualTo("Andromeda Galaxy")
            assertThat(info.type.path).isEqualTo("galaxy.spiral")
            assertThat(info.description).isEqualTo("The nearest large spiral galaxy.")
            assertThat(info.funFact).isEqualTo("It will merge with the Milky Way.")
            assertThat(info.distance).isEqualTo("2.5 million light years")
            assertThat(info.imageRef).isEqualTo("m31")
            assertThat(info.imageCredit).isEqualTo("NASA")
            assertThat(info.magnitude).isEqualTo(3.44)
            assertThat(info.parent).isNull()
        }

    @Test
    fun objectInfo_typeNameIsLocalizedWithChainFallback() =
        runTest {
            val m31 = CelestialObjectId("dso/m31")

            assertThat(repository.objectInfo(m31, english)!!.typeName).isEqualTo("Spiral galaxy")
            assertThat(repository.objectInfo(m31, spanish)!!.typeName)
                .isEqualTo("Galaxia espiral")
            // No French rows: the chain falls back to English.
            assertThat(repository.objectInfo(m31, LocaleSpec("fr"))!!.typeName)
                .isEqualTo("Spiral galaxy")
        }

    @Test
    fun objectInfo_typeNameWalksUpToTheParentTypeWhenTheCodeHasNone() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("dso/leo-i"), spanish)!!

            assertThat(info.type.path).isEqualTo("galaxy.dwarf")
            assertThat(info.typeName).isEqualTo("Galaxia")
        }

    @Test
    fun objectInfo_typeNameWalkStopsOnACycleInTheTypeTree() =
        runTest {
            database.packDao().applyPack(
                FixtureCatalog.extraPack().copy(id = "loop"),
                PackContents(
                    types =
                        listOf(
                            ObjectTypeEntity("loop.a", "loop.b"),
                            ObjectTypeEntity("loop.b", "loop.a"),
                        ),
                    objects =
                        listOf(
                            FixtureCatalog.obj("x/loop", null, "loop.a", null, packId = "loop"),
                        ),
                ),
            )

            assertThat(
                repository.objectInfo(CelestialObjectId("x/loop"), english)!!.typeName,
            ).isNull()
        }

    @Test
    fun objectInfo_typeNameIsNullWhenNoTypeInTheAncestryIsNamed() =
        runTest {
            val info =
                repository.objectInfo(
                    CelestialObjectId("concept/celestial-equator"),
                    english,
                )!!

            assertThat(info.typeName).isNull()
        }

    @Test
    fun objectInfo_localeFallbackIsWholeRow() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("dso/m31"), spanish)!!

            // The es card wins the chain whole-row: its null description is NOT backfilled
            // from the en card — cards stay coherent within one locale.
            assertThat(info.searchSubtext).isEqualTo("Galaxia en Andrómeda")
            assertThat(info.description).isNull()
        }

    @Test
    fun objectInfo_otherNamesAreSearchableAliasesExceptTheTitle() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("dso/m31"), english)!!

            // Title is the primary en name; the universal designations are the aliases a user
            // might have searched. The es name is out of the en chain, so it is not listed.
            assertThat(info.name).isEqualTo("Andromeda Galaxy")
            assertThat(info.otherNames).containsExactly("M31", "NGC 224").inOrder()
        }

    @Test
    fun objectInfo_otherNamesExcludeTheLocalesTheTranslationShadows() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("dso/m31"), spanish)!!

            // es wins the chain outright, so the en name is shadowed and never reaches a
            // Spanish card; only the universal designations join the es title, which is
            // itself excluded.
            assertThat(info.name).isEqualTo("Galaxia de Andrómeda")
            assertThat(info.otherNames).containsExactly("M31", "NGC 224").inOrder()
        }

    @Test
    fun objectInfo_otherNamesFallBackToEnglishForAnUntranslatedObject() =
        runTest {
            // star/sirius has no es rows, so en wins the chain and its alias is still shown.
            val info = repository.objectInfo(CelestialObjectId("star/sirius"), spanish)!!

            assertThat(info.name).isEqualTo("Sirius")
            assertThat(info.otherNames).containsExactly("Dog Star", "HD 48915").inOrder()
        }

    @Test
    fun objectInfo_otherNamesEmptyWhenOnlyTheTitleExists() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("star/rigel"), english)!!

            assertThat(info.name).isEqualTo("Rigel")
            assertThat(info.otherNames).isEmpty()
        }

    @Test
    fun objectInfo_cardlessObjectStillYieldsInfo() =
        runTest {
            val info = repository.objectInfo(CelestialObjectId("star/rigel"), english)!!

            assertThat(info.name).isEqualTo("Rigel")
            assertThat(info.description).isNull()
        }

    @Test
    fun objectInfo_childCarriesParentBreadcrumbAndPosition() =
        runTest {
            val io = repository.objectInfo(CelestialObjectId("moon/io"), english)!!

            assertThat(io.parent).isEqualTo(CelestialObjectId("planet/jupiter"))
            assertThat(io.position)
                .isEqualTo(
                    RaDec(FixtureCatalog.JUPITER_POS.first, FixtureCatalog.JUPITER_POS.second),
                )
            assertThat(io.searchSubtext).isEqualTo("Orbits Jupiter")
        }

    @Test
    fun objectInfo_linksAreOrderedChipsWithDanglingTargetsDropped() =
        runTest {
            val jupiter = repository.objectInfo(CelestialObjectId("planet/jupiter"), english)!!

            // moon/europa was never installed; the cross-pack star/vega link is live.
            assertThat(jupiter.links.map { it.id.value })
                .containsExactly("moon/io", "star/vega")
                .inOrder()
            val ioChip = jupiter.links.first()
            assertThat(ioChip.name).isEqualTo("Io")
            assertThat(ioChip.subtext).isEqualTo("Orbits Jupiter")
            // The chip re-aims the arrow like a search hit: Io resolves to Jupiter's position.
            assertThat(ioChip.position)
                .isEqualTo(
                    RaDec(FixtureCatalog.JUPITER_POS.first, FixtureCatalog.JUPITER_POS.second),
                )
        }

    // --- galleryItems ---

    @Test
    fun galleryItems_returnsOnlyObjectsWithImagesSortedByName() =
        runTest {
            val items = repository.galleryItems(english)

            assertThat(items.map { it.name })
                .containsExactly("Andromeda Galaxy", "Jupiter", "Sirius")
                .inOrder()
            assertThat(items.map { it.imageRef })
                .containsExactly("m31", "jupiter", "sirius")
                .inOrder()
        }

    @Test
    fun galleryItems_resolvesNamesThroughLocaleChain() =
        runTest {
            val items = repository.galleryItems(spanish)

            // m31 has a Spanish name; the others fall back to English. Order tracks the
            // resolved display names.
            assertThat(items.map { it.name })
                .containsExactly("Galaxia de Andrómeda", "Jupiter", "Sirius")
                .inOrder()
        }

    @Test
    fun galleryItems_keepTheEnglishNamesATranslationShadows() =
        runTest {
            val m31 = repository.galleryItems(spanish).first { it.id.value.endsWith("m31") }

            assertThat(m31.searchNames).contains("Galaxia de Andrómeda")
            assertThat(m31.searchNames).contains("Andromeda Galaxy")
        }
}
