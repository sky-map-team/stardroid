/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.ic_layer_constellations
import com.google.android.stardroid.ui.resources.ic_layer_deep_sky
import com.google.android.stardroid.ui.resources.ic_layer_meteor_showers
import com.google.android.stardroid.ui.resources.ic_layer_satellites
import com.google.android.stardroid.ui.resources.ic_layer_solar_system
import com.google.android.stardroid.ui.resources.ic_layer_stars
import org.jetbrains.compose.resources.DrawableResource

private val DEEP_SKY_TYPES =
    listOf("galaxy", "nebula", "cluster", "star_cloud", "black_hole").map(::TypeCode)
private val CONSTELLATION_TYPES = listOf("constellation", "asterism").map(::TypeCode)

/** The layer icon for a type, shared with the map's layer list. */
fun kindIcon(type: TypeCode): DrawableResource? =
    when {
        type.isA(TypeCode("star")) -> Res.drawable.ic_layer_stars
        DEEP_SKY_TYPES.any(type::isA) -> Res.drawable.ic_layer_deep_sky
        CONSTELLATION_TYPES.any(type::isA) -> Res.drawable.ic_layer_constellations
        type.isA(TypeCode("meteor_shower")) -> Res.drawable.ic_layer_meteor_showers
        type.isA(TypeCode("satellite")) -> Res.drawable.ic_layer_satellites
        else -> Res.drawable.ic_layer_solar_system
    }

/** Hidden when the label would repeat the title ("Moon" over "Moon"). */
fun showKindLabel(info: ObjectInfo): Boolean =
    info.typeName != null && !info.typeName.equals(info.name, ignoreCase = true)
