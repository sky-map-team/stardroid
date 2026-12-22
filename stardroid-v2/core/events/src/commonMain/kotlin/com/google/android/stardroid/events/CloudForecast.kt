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
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs
import kotlin.math.floor

/** The proxy's answer (cloud-forecast.md §4). */
data class CloudForecast(
    /** The start of the first hour. */
    val start: Instant,
    /** Total cloud cover in percent; entry i covers [start] + i h until an hour later. */
    val cover: List<Int?>,
    val fetched: Instant,
    val credit: CloudCredit,
)

/** The provider's attribution. [url] is null unless it is safe to open. */
data class CloudCredit(
    val text: String,
    val url: String?,
)

// 2020-01-01 to 2100-01-01. Anything else is not a forecast for tonight, and may be milliseconds.
private val PLAUSIBLE_EPOCH_SECONDS = 1_577_836_800L..4_102_444_800L

// Sixteen days, the most Open-Meteo forecasts, plus the past day.
private const val MAX_HOURS = 17 * 24

// The JSON parser recurses into arrays, and running out of stack is fatal on iOS.
private const val MAX_DEPTH = 32

/** Null for a body that is malformed or implausible; unknown fields are ignored. */
fun parseCloudForecast(body: String): CloudForecast? {
    if (nestsDeeperThan(body, MAX_DEPTH)) return null
    val root =
        try {
            Json.parseToJsonElement(body) as? JsonObject
        } catch (e: IllegalArgumentException) {
            null
        } ?: return null
    val start = root["start"].epochSeconds() ?: return null
    val fetched = root["fetched"].epochSeconds() ?: return null
    val entries = root["cover"] as? JsonArray ?: return null
    if (entries.isEmpty() || entries.size > MAX_HOURS) return null
    val cover =
        entries.map {
            if (it is JsonNull) {
                null
            } else {
                it.integer()?.takeIf { percent -> percent in 0..100 }?.toInt() ?: return null
            }
        }
    val credit = root["credit"] as? JsonObject ?: return null
    val text = credit["text"].string()?.takeIf { it.isNotBlank() } ?: return null
    val url = credit["url"].string()?.takeIf { it.isHttpsUrl() }
    return CloudForecast(start, cover, fetched, CloudCredit(text, url))
}

/** Brackets inside strings don't nest. */
private fun nestsDeeperThan(
    json: String,
    limit: Int,
): Boolean {
    var depth = 0
    var inString = false
    var escaped = false
    for (c in json) {
        if (inString) {
            if (!escaped && c == '"') inString = false
            escaped = !escaped && c == '\\'
        } else {
            when (c) {
                '"' -> inString = true
                '[', '{' -> if (++depth > limit) return true
                ']', '}' -> depth--
            }
        }
    }
    return false
}

private fun JsonElement?.integer(): Long? =
    (this as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull

private fun JsonElement?.string(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonElement?.epochSeconds(): Instant? =
    integer()?.takeIf { it in PLAUSIBLE_EPOCH_SECONDS }?.let { Instant.fromEpochSeconds(it) }

private fun String.isHttpsUrl(): Boolean {
    val scheme = "https://"
    return startsWith(scheme, ignoreCase = true) &&
        length > scheme.length &&
        this[scheme.length] !in "/?#" &&
        none { it.isWhitespace() || it.isISOControl() }
}

private const val CELLS_PER_DEGREE = 4

/**
 * A location rounded to the 0.25° grid. [lat] and [lon] are the query values, two decimals with a
 * '.' in every locale.
 */
@ConsistentCopyVisibility
data class CloudGridCell private constructor(
    val lat: String,
    val lon: String,
) {
    companion object {
        fun of(location: LatLong): CloudGridCell {
            val lat = quarters(location.latitudeDeg)
            var lon = quarters(location.longitudeDeg)
            // Rounding can reach +180, which is the same meridian as -180.
            if (lon == 180 * CELLS_PER_DEGREE) lon = -lon
            return CloudGridCell(twoDecimals(lat), twoDecimals(lon))
        }

        private fun quarters(degrees: Double): Int = floor(degrees * CELLS_PER_DEGREE + 0.5).toInt()

        private fun twoDecimals(quarters: Int): String {
            val hundredths = abs(quarters) * (100 / CELLS_PER_DEGREE)
            val sign = if (quarters < 0) "-" else ""
            return "$sign${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
        }
    }
}
