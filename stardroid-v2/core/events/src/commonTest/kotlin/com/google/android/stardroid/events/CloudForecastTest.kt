/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.events

import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.testing.assertWithMessage
import kotlinx.datetime.Instant
import kotlin.test.Test

class CloudForecastTest {
    @Test
    fun proxyResponse_isRead() {
        val forecast = parseCloudForecast(body())!!

        assertThat(forecast.start).isEqualTo(Instant.fromEpochSeconds(1798070400))
        assertThat(forecast.cover).containsExactly(12, 8, null, 0, 100).inOrder()
        assertThat(forecast.fetched).isEqualTo(Instant.fromEpochSeconds(1798113600))
        assertThat(forecast.credit)
            .isEqualTo(CloudCredit("Weather data by Open-Meteo.com", "https://open-meteo.com/"))
    }

    @Test
    fun unknownFields_areIgnored() {
        val extended =
            body().replaceFirst("{", """{"low": [1, 2], "model": {"name": "icon"},""")

        val forecast = parseCloudForecast(extended)

        assertThat(forecast).isNotNull()
        assertThat(forecast).isEqualTo(parseCloudForecast(body()))
    }

    @Test
    fun malformedOrImplausibleBodies_giveNull() {
        val bodies =
            listOf(
                "",
                "   ",
                "<html>502 Bad Gateway</html>",
                body().dropLast(5),
                "[]",
                "42",
                "null",
                "{}",
                body(start = null),
                body(start = "\"1798070400\""),
                body(start = "1798070400.5"),
                body(start = "-1"),
                body(start = "1798070400000"),
                body(start = "{}"),
                body(cover = null),
                body(cover = "[]"),
                body(cover = "12"),
                body(cover = "[12, -1]"),
                body(cover = "[101]"),
                body(cover = "[4294967297]"),
                body(cover = "[12.5]"),
                body(cover = "[\"12\"]"),
                body(cover = "[true]"),
                body(cover = "[[12]]"),
                body(cover = List(409) { 0 }.toString()),
                body(fetched = null),
                body(fetched = "99999999999999999999"),
                body(credit = null),
                body(credit = "\"Open-Meteo\""),
                body(credit = """{"url": "https://open-meteo.com/"}"""),
                body(credit = """{"text": " "}"""),
                body(credit = """{"text": 3}"""),
            )

        for (bad in bodies) assertWithMessage(bad).that(parseCloudForecast(bad)).isNull()
    }

    @Test
    fun theEdgesOfWhatIsPlausible_areAccepted() {
        assertThat(parseCloudForecast(body(cover = List(408) { 0 }.toString()))!!.cover)
            .hasSize(408)
        for (seconds in listOf(1_577_836_800L, 4_102_444_800L)) {
            val forecast = parseCloudForecast(body(start = "$seconds", fetched = "$seconds"))!!

            assertThat(forecast.start).isEqualTo(Instant.fromEpochSeconds(seconds))
            assertThat(forecast.fetched).isEqualTo(Instant.fromEpochSeconds(seconds))
        }
        for (outside in listOf("1577836799", "4102444801")) {
            assertThat(parseCloudForecast(body(start = outside))).isNull()
            assertThat(parseCloudForecast(body(fetched = outside))).isNull()
        }
    }

    @Test
    fun deeplyNestedBodies_giveNull() {
        val deep = 100_000
        val bodies =
            listOf(
                "[".repeat(deep),
                "[".repeat(deep) + "]".repeat(deep),
                "{\"a\":".repeat(deep),
                body(cover = "[".repeat(deep) + "]".repeat(deep)),
                withExtra("[".repeat(deep) + "]".repeat(deep)),
                // A closing bracket in a string must not offset the nesting.
                "[\"]\",".repeat(deep),
                withExtra("[".repeat(32) + "]".repeat(32)),
            )

        for (bad in bodies) assertThat(parseCloudForecast(bad)).isNull()
    }

    @Test
    fun modestNestingAndBracketsInStrings_areAccepted() {
        assertThat(parseCloudForecast(withExtra("[".repeat(31) + "]".repeat(31)))).isNotNull()
        val quoted = "\"\\\"" + "[{".repeat(100) + "\\\\\""
        assertThat(parseCloudForecast(withExtra(quoted))).isNotNull()
    }

    private fun withExtra(value: String) = body().replaceFirst("{", "{\"extra\": $value, ")

    @Test
    fun unsafeCreditUrls_areDropped() {
        val refused =
            listOf(
                "\"http://open-meteo.com/\"",
                "\"javascript:alert(1)\"",
                "\"intent://open-meteo.com/\"",
                "\"//open-meteo.com/\"",
                "\"https://\"",
                "\"https:///path\"",
                "\"https://open meteo.com/\"",
                "\" https://open-meteo.com/\"",
                "7",
                "null",
            )
        for (url in refused) {
            val forecast = parseCloudForecast(body(credit = """{"text": "By", "url": $url}"""))

            assertWithMessage(url).that(forecast!!.credit).isEqualTo(CloudCredit("By", null))
        }
        assertThat(parseCloudForecast(body(credit = """{"text": "By"}"""))!!.credit.url).isNull()
    }

    @Test
    fun locations_roundToTheNearestQuarterDegree() {
        assertCell(51.5074, -0.1278, "51.50", "-0.25")
        assertCell(0.0, 0.0, "0.00", "0.00")
        assertCell(-0.1, -0.1, "0.00", "0.00")
        assertCell(0.125, -0.125, "0.25", "0.00")
        assertCell(-33.8688, 151.2093, "-33.75", "151.25")
        assertCell(9.99, -9.99, "10.00", "-10.00")
        assertCell(-0.2, 100.8, "-0.25", "100.75")
    }

    @Test
    fun polesAndTheDateLine_stayInRange() {
        assertCell(90.0, 0.0, "90.00", "0.00")
        assertCell(-90.0, 0.0, "-90.00", "0.00")
        assertCell(95.0, 0.0, "90.00", "0.00")
        assertCell(89.9, 0.0, "90.00", "0.00")
        assertCell(0.0, 180.0, "0.00", "-180.00")
        assertCell(0.0, -180.0, "0.00", "-180.00")
        assertCell(0.0, 179.9, "0.00", "-180.00")
        assertCell(0.0, -179.9, "0.00", "-180.00")
        assertCell(0.0, 179.8, "0.00", "179.75")
        assertCell(0.0, 540.0, "0.00", "-180.00")
    }

    private fun assertCell(
        latitude: Double,
        longitude: Double,
        lat: String,
        lon: String,
    ) {
        val cell = CloudGridCell.of(LatLong(latitude, longitude))

        assertWithMessage("$latitude, $longitude").that(cell.lat to cell.lon).isEqualTo(lat to lon)
    }

    private fun body(
        start: String? = "1798070400",
        cover: String? = "[12, 8, null, 0, 100]",
        fetched: String? = "1798113600",
        credit: String? =
            """{"text": "Weather data by Open-Meteo.com", "url": "https://open-meteo.com/"}""",
    ): String =
        listOf("start" to start, "cover" to cover, "fetched" to fetched, "credit" to credit)
            .filter { it.second != null }
            .joinToString(prefix = "{", postfix = "}") { "\"${it.first}\": ${it.second}" }
}
