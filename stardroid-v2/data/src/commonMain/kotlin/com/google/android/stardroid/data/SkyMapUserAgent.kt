/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.data

/**
 * The User-Agent for the app's own requests: descriptive, contactable and versioned, so a host can
 * tell releases and platforms apart. Only the number of [appVersionName] is sent, not a release
 * name ("2.3.2:Cassini").
 */
fun skyMapUserAgent(
    appVersionName: String,
    platform: String,
): String {
    val version = appVersionName.substringBefore(':').trim().ifEmpty { "unknown" }
    return "SkyMap/$version ($platform; +https://github.com/sky-map-team/stardroid)"
}
