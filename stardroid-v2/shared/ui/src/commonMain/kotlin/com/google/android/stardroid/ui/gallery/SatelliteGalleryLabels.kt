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
