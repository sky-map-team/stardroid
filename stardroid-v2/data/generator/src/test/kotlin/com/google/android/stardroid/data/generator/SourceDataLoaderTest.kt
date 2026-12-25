/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.data.generator

import com.google.android.stardroid.astronomy.BAND_PROFILE_SIZE
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * The `objects.json` overlay merge, exercised against a patched copy of the real
 * `source-data/` (path injected by the Gradle build).
 */
class SourceDataLoaderTest {
    private val sourceData =
        Path.of(
            requireNotNull(System.getProperty("skymap.sourceData")) {
                "System property 'skymap.sourceData' is not set — the Gradle test task passes it."
            },
        )

    private val gemini = "constellation/gemini"

    /** A copy of the real tree with [patch] applied to `objects.json`'s [gemini] entry. */
    private fun loadWithGeminiPatch(patch: Map<String, JsonElement>): CatalogData {
        val dir = Files.createTempDirectory("source-data-test")
        try {
            sourceData.toFile().copyRecursively(dir.toFile())
            val objectsFile = dir.resolve("objects.json")
            val root = Json.parseToJsonElement(Files.readString(objectsFile)).jsonObject
            val objects = root.getValue("objects").jsonObject
            val patched = JsonObject(objects.getValue(gemini).jsonObject + patch)
            Files.writeString(
                objectsFile,
                Json.encodeToString(
                    JsonObject(root + ("objects" to JsonObject(objects + (gemini to patched)))),
                ),
            )
            return SourceDataLoader.load(dir)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    private fun CatalogData.gemini() = objects.single { it.id == gemini }

    /**
     * No positional catalog sets a search FOV, so an overlaid one is the only one there is —
     * dropping it would silently leave search unable to frame the constellation.
     */
    @Test
    fun `an overlaid search_fov reaches the constellation`() {
        val loaded = loadWithGeminiPatch(mapOf("search_fov" to JsonPrimitive(30.0)))
        assertThat(loaded.gemini().searchFov).isEqualTo(30.0)
    }

    /** iau.json owns constellation positions; the overlay must not be able to move them. */
    @Test
    fun `an overlaid position does not displace the positional catalog`() {
        val loaded =
            loadWithGeminiPatch(
                mapOf("ra" to JsonPrimitive(0.0), "dec" to JsonPrimitive(0.0)),
            )
        assertThat(loaded.gemini().ra).isWithin(1e-6).of(103.00154)
        assertThat(loaded.gemini().dec).isWithin(1e-6).of(24.82)
    }

    @Test
    fun `an unknown key inside a featured block is rejected`() {
        val featured =
            JsonObject(
                mapOf(
                    "equipment" to JsonPrimitive("naked_eye"),
                    "interest" to JsonPrimitive(0.5),
                    "needs_dark_skies" to JsonPrimitive(true),
                ),
            )
        val error =
            runCatching { loadWithGeminiPatch(mapOf("featured" to featured)) }.exceptionOrNull()
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
        assertThat(error).hasMessageThat().contains("needs_dark_skies")
        assertThat(error).hasMessageThat().contains(gemini)
    }

    @Test
    fun `a featured block with an unknown equipment names the object`() {
        val featured =
            JsonObject(
                mapOf("equipment" to JsonPrimitive("monocle"), "interest" to JsonPrimitive(0.5)),
            )
        val error =
            runCatching { loadWithGeminiPatch(mapOf("featured" to featured)) }.exceptionOrNull()
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
        assertThat(error).hasMessageThat().contains(gemini)
    }

    private fun band(vararg overrides: Pair<String, JsonElement?>): JsonObject {
        val values =
            mutableMapOf<String, JsonElement?>(
                "kind" to JsonPrimitive("band"),
                "pole_ra" to JsonPrimitive(10.0),
                "pole_dec" to JsonPrimitive(-20.0),
                "half_width_deg" to JsonPrimitive(5.0),
            )
        values.putAll(overrides)
        return JsonObject(values.mapNotNull { (k, v) -> v?.let { k to it } }.toMap())
    }

    @Test
    fun `a band extent is parsed, with and without a profile`() {
        val plain = loadWithGeminiPatch(mapOf("extent" to band()))
        assertThat(plain.gemini().extent).isEqualTo(BandExtentRow(10.0, -20.0, 5.0))

        val values = List(BAND_PROFILE_SIZE) { it / 100.0 }
        val profile = JsonArray(values.map(::JsonPrimitive))
        val profiled = loadWithGeminiPatch(mapOf("extent" to band("profile" to profile)))
        assertThat(profiled.gemini().extent?.profile).containsExactlyElementsIn(values).inOrder()
    }

    @Test
    fun `only the Milky Way has a shipped extent`() {
        val extents =
            SourceDataLoader.load(sourceData).objects
                .mapNotNull { o -> o.extent?.let { o.id to it.copy(profile = null) } }
        assertThat(extents)
            .containsExactly("dso/milky_way" to BandExtentRow(192.859, 27.128, 10.0))
    }

    /** The `#` comment line atop the shipped CSV must not be read as a header or a row. */
    @Test
    fun `the Milky Way profile is read from its CSV, skipping the comment line`() {
        val profile =
            SourceDataLoader.load(sourceData).objects
                .single { it.id == "dso/milky_way" }.extent!!.profile!!
        assertThat(profile).hasSize(72)
        assertThat(profile.all { it > 0.0 }).isTrue()
        assertThat(profile.indexOf(profile.max())).isIn((0..3) + (68..71))
    }

    @Test
    fun `a Milky Way profile of the wrong length fails naming the file`() {
        assertBadProfile("l_deg,brightness\n0,1.0\n5,0.5\n") { it.contains("needs 72 rows") }
    }

    @Test
    fun `a Milky Way profile out of 5 degree order fails naming the row`() {
        val rows = (0 until 72).joinToString("\n") { "${it * 5 + if (it == 3) 1 else 0},1.0" }
        assertBadProfile("l_deg,brightness\n$rows\n") { it.contains("row 3 has l_deg 16") }
    }

    @Test
    fun `a non-numeric Milky Way brightness fails naming the row`() {
        val rows = (0 until 72).joinToString("\n") { "${it * 5},${if (it == 3) "x" else "1.0"}" }
        assertBadProfile("l_deg,brightness\n$rows\n") { it.contains("row 3 has brightness x") }
    }

    /** objects.json and the CSV must not both supply the band's profile. */
    @Test
    fun `a profile in objects json conflicts with the Milky Way CSV`() {
        val dir = Files.createTempDirectory("source-data-test")
        try {
            sourceData.toFile().copyRecursively(dir.toFile())
            val root =
                Json.parseToJsonElement(Files.readString(dir.resolve("objects.json")))
                    .jsonObject
            val objects = root.getValue("objects").jsonObject
            val milkyWay = objects.getValue("dso/milky_way").jsonObject
            val extent =
                JsonObject(
                    milkyWay.getValue("extent").jsonObject +
                        ("profile" to JsonArray(listOf(JsonPrimitive(1.0)))),
                )
            val patched = JsonObject(milkyWay + ("extent" to extent))
            Files.writeString(
                dir.resolve("objects.json"),
                Json.encodeToString(
                    JsonObject(
                        root + ("objects" to JsonObject(objects + ("dso/milky_way" to patched))),
                    ),
                ),
            )
            val error = runCatching { SourceDataLoader.load(dir) }.exceptionOrNull()
            assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
            assertThat(error).hasMessageThat().contains("milky_way_profile.csv")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    private fun assertBadProfile(
        csv: String,
        message: (String) -> Boolean,
    ) {
        val dir = Files.createTempDirectory("source-data-test")
        try {
            sourceData.toFile().copyRecursively(dir.toFile())
            Files.writeString(dir.resolve("milky_way_profile.csv"), csv)
            val error = runCatching { SourceDataLoader.load(dir) }.exceptionOrNull()
            assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
            assertWithMessage(
                csv,
            ).that(error?.message.orEmpty()).matches(".*milky_way_profile.csv.*")
            assertWithMessage(csv).that(message(error?.message.orEmpty())).isTrue()
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a negative band profile value fails naming the object`() {
        val values = List(BAND_PROFILE_SIZE) { JsonPrimitive(1.0) }.toMutableList()
        values[7] = JsonPrimitive(-0.1)
        val error =
            runCatching {
                loadWithGeminiPatch(mapOf("extent" to band("profile" to JsonArray(values))))
            }.exceptionOrNull()
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
        assertThat(error).hasMessageThat().contains("finite and non-negative")
        assertThat(error).hasMessageThat().contains(gemini)
    }

    @Test
    fun `a malformed extent fails naming the object`() {
        val bad =
            listOf(
                band("kind" to JsonPrimitive("ellipse")),
                band("kind" to null),
                band("pole_ra" to null),
                band("pole_dec" to null),
                band("half_width_deg" to null),
                band("pole_ra" to JsonPrimitive("10")),
                band("pole_ra" to JsonPrimitive(361.0)),
                band("pole_dec" to JsonPrimitive(91.0)),
                band("half_width_deg" to JsonPrimitive(0.0)),
                band("half_width_deg" to JsonPrimitive(-5.0)),
                band("half_width_deg" to JsonPrimitive(90.5)),
                band("pole_dec" to JsonPrimitive(-91.0)),
                band("half_width" to JsonPrimitive(5.0)),
                band("profile" to JsonPrimitive(1.0)),
                band("profile" to JsonArray(List(BAND_PROFILE_SIZE - 1) { JsonPrimitive(1.0) })),
                band("profile" to JsonArray(List(BAND_PROFILE_SIZE + 1) { JsonPrimitive(1.0) })),
                band("profile" to JsonArray(emptyList())),
                band("profile" to JsonArray(listOf(JsonPrimitive("bright")))),
                JsonPrimitive("band"),
            )
        for (extent in bad) {
            val error =
                runCatching { loadWithGeminiPatch(mapOf("extent" to extent)) }.exceptionOrNull()
            assertWithMessage("$extent").that(error)
                .isInstanceOf(IllegalArgumentException::class.java)
            assertWithMessage("$extent").that(error).hasMessageThat().contains(gemini)
        }
    }

    /** The shipped data declares no constellation FOV — the field stays opt-in. */
    @Test
    fun `constellations carry no search FOV by default`() {
        assertThat(SourceDataLoader.load(sourceData).gemini().searchFov).isNull()
    }

    /** Snapped vertices carry a third element (the star id); the loader must read only ra/dec. */
    @Test
    fun `snapped figure vertices load with their positions intact`() {
        val loaded = SourceDataLoader.load(sourceData)
        val figure = loaded.vertices.filter { it.figureId == "figure/gemini-iau" }
        assertThat(figure).isNotEmpty()
        assertThat(figure.all { it.ra in 0.0..360.0 && it.dec in -90.0..90.0 }).isTrue()
    }

    /** A stroke ending exactly on RA 0h/360 is a figure split at the wrap (figure audit). */
    @Test
    fun `no figure stroke is split at the RA seam`() {
        val loaded = SourceDataLoader.load(sourceData)
        val ends =
            loaded.vertices.groupBy { it.figureId to it.stroke }.values.flatMap {
                listOf(it.minBy { v -> v.seq }, it.maxBy { v -> v.seq })
            }
        assertThat(ends.filter { it.ra == 0.0 || it.ra == 360.0 }).isEmpty()
    }

    /** The bundled pack ships stars brighter than v1's cutoff, magnitude 5.6. */
    @Test
    fun `stars at or above the bundled magnitude cutoff are excluded`() {
        val loaded = SourceDataLoader.load(sourceData)
        val stars = loaded.objects.filter { it.id.startsWith("star/") }
        // The single exact-count parity pin; other tests derive their expectation from the
        // loader rather than repeating this hand-counted value.
        assertThat(stars).hasSize(3191)
        assertThat(
            stars.filter { it.magnitude!! >= SourceDataLoader.BUNDLED_STAR_MAX_MAGNITUDE },
        ).isEmpty()
    }

    @Test
    fun `stars carry their B-V colour index, blank as null`() {
        val stars = SourceDataLoader.load(sourceData).objects.filter { it.id.startsWith("star/") }
        assertThat(stars.single { it.id == "star/betelgeuse" }.colorIndex).isEqualTo(1.85)
        assertThat(stars.single { it.id == "star/rigel" }.colorIndex).isEqualTo(-0.03)
        assertThat(stars.count { it.colorIndex == null }).isLessThan(stars.size / 20)
    }

    /** Names of filtered-out stars are pruned rather than failing validation. */
    @Test
    fun `names of excluded faint stars are pruned`() {
        // p Eridani is magnitude 5.9 with a primary name in universal.csv.
        val loaded = SourceDataLoader.load(sourceData)
        assertThat(loaded.objects.filter { it.id == "star/p_eridani" }).isEmpty()
        assertThat(loaded.names.filter { it.objectId == "star/p_eridani" }).isEmpty()
    }

    /**
     * Several pool images are CC BY or CC BY-SA, which need a credit wherever they appear, and
     * the Tonight sheet's pick card shows the credit it is given (D151 §6.6).
     */
    @Test
    fun `every tonight's-pick candidate credits its image in English`() {
        val loaded = SourceDataLoader.load(sourceData)
        val credited =
            loaded.cards
                .filter { it.locale == "en" && !it.imageCredit.isNullOrBlank() }
                .map { it.objectId }
                .toSet()

        val featured = loaded.objects.filter { it.featuredEquipment != null }.map { it.id }

        assertThat(featured).isNotEmpty()
        assertThat(featured.filterNot { it in credited }).isEmpty()
    }

    /** Cards of filtered-out stars are pruned too, so card text can lead the bundle. */
    @Test
    fun `info cards for excluded faint stars are pruned`() {
        // R Coronae Borealis is magnitude 5.89 and carries a card in info_cards/en.json.
        val loaded = SourceDataLoader.load(sourceData)
        assertThat(loaded.objects.filter { it.id == "star/n25" }).isEmpty()
        assertThat(loaded.cards.filter { it.objectId == "star/n25" }).isEmpty()
    }

    /** The star-card prune must not loosen validation for other namespaces. */
    @Test
    fun `a dangling non-star info card still fails validation`() {
        val dir = Files.createTempDirectory("source-data-test")
        try {
            sourceData.toFile().copyRecursively(dir.toFile())
            val en = dir.resolve("info_cards/en.json")
            Files.writeString(
                en,
                Files.readString(en).replaceFirst(
                    "\"cards\": {",
                    "\"cards\": {\n  \"dso/does_not_exist\": { \"description\": \"x\" },",
                ),
            )
            val failure = runCatching { SourceDataLoader.load(dir) }.exceptionOrNull()
            assertThat(failure).isInstanceOf(IllegalArgumentException::class.java)
            assertThat(failure).hasMessageThat().contains("dso/does_not_exist")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    /** The star-name prune must not loosen validation for other namespaces. */
    @Test
    fun `a dangling non-star name still fails validation`() {
        val dir = Files.createTempDirectory("source-data-test")
        try {
            sourceData.toFile().copyRecursively(dir.toFile())
            val universal = dir.resolve("names/universal.csv")
            Files.writeString(
                universal,
                Files.readString(universal) + "dso/does_not_exist,Nowhere Nebula,1\n",
            )
            val failure =
                runCatching { SourceDataLoader.load(dir) }.exceptionOrNull()
            assertThat(failure).isInstanceOf(IllegalArgumentException::class.java)
            assertThat(failure).hasMessageThat().contains("dso/does_not_exist")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    private fun CatalogData.hasName(
        id: String,
        locale: String,
        name: String,
    ) = names.any { it.objectId == id && it.locale == locale && it.name == name }

    /** Well-known asterisms resolve to the constellation that contains them (issue #1199). */
    @Test
    fun `asterism nicknames are searchable aliases of their constellation`() {
        val loaded = SourceDataLoader.load(sourceData)
        assertThat(loaded.hasName("constellation/ursa_major", "en", "Big Dipper")).isTrue()
        assertThat(loaded.hasName("constellation/ursa_minor", "en", "Little Dipper")).isTrue()
        assertThat(loaded.hasName("constellation/crux", "en", "Southern Cross")).isTrue()
        assertThat(loaded.hasName("constellation/ursa_major", "zh-hans", "北斗七星")).isTrue()
        assertThat(loaded.hasName("constellation/orion", "en", "Orion's Belt")).isTrue()
        assertThat(loaded.hasName("constellation/sagittarius", "en", "The Teapot")).isTrue()
        assertThat(loaded.hasName("constellation/leo", "en", "The Sickle")).isTrue()
    }

    /** Earth is a card-only entry so searching for it has an answer in the locales users type in. */
    @Test
    fun `earth is searchable in its common names`() {
        val loaded = SourceDataLoader.load(sourceData)
        assertThat(loaded.objects.single { it.id == "planet/earth" }.ra).isNull()
        listOf("en" to "Earth", "id" to "Bumi", "es" to "Tierra", "it" to "Terra", "tr" to "Dünya")
            .forEach { (locale, name) ->
                assertThat(loaded.hasName("planet/earth", locale, name)).isTrue()
            }
    }

    /** A search-only asterism: centred on the triangle, with no layer so nothing is drawn. */
    @Test
    fun `summer triangle is a positioned object with no layer`() {
        val loaded = SourceDataLoader.load(sourceData)
        val triangle = loaded.objects.single { it.id == "asterism/summer_triangle" }
        assertThat(triangle.layerKind).isNull()
        assertThat(triangle.ra).isWithin(1.0).of(295.5)
        assertThat(triangle.dec).isWithin(1.0).of(31.7)
        assertThat(triangle.searchFov).isEqualTo(45.0)
        assertThat(loaded.hasName("asterism/summer_triangle", "en", "Summer Triangle")).isTrue()
    }
}
