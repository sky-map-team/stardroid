/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.gallery

import com.google.android.stardroid.layers.SatelliteLayer
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.gallery_label_iss
import com.google.android.stardroid.ui.resources.satellite_search_name_iss
import com.google.android.stardroid.ui.resources.satellite_search_name_tiangong
import org.jetbrains.compose.resources.getString

/** The Chinese Space Station's official abbreviation, so it isn't translated. */
const val TIANGONG_ABBREVIATION = "CSS"

/** The gallery tile label for a tracked station, or null for any other satellite. */
suspend fun satelliteGalleryLabel(noradId: Int): String? =
    when (noradId) {
        SatelliteLayer.ISS_NORAD_ID -> getString(Res.string.gallery_label_iss)
        SatelliteLayer.TIANGONG_NORAD_ID -> TIANGONG_ABBREVIATION
        else -> null
    }

/** Extra names search matches a tracked station by, in the current language. */
suspend fun satelliteSearchAliases(noradId: Int): List<String> =
    when (noradId) {
        SatelliteLayer.ISS_NORAD_ID -> listOf(getString(Res.string.satellite_search_name_iss))
        SatelliteLayer.TIANGONG_NORAD_ID ->
            listOf(getString(Res.string.satellite_search_name_tiangong), TIANGONG_ABBREVIATION)
        else -> emptyList()
    }

/**
 * What the gallery's filter finds a station's tile by: [satelliteSearchAliases] plus the English
 * names, which the string resources only give in the current language.
 */
suspend fun satelliteGallerySearchNames(noradId: Int): List<String> =
    satelliteSearchAliases(noradId) +
        when (noradId) {
            SatelliteLayer.ISS_NORAD_ID -> listOf("ISS", "International Space Station")
            SatelliteLayer.TIANGONG_NORAD_ID -> listOf("Tiangong Space Station")
            else -> emptyList()
        }
