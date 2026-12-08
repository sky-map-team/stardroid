/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.catalog

import com.google.android.stardroid.math.RaDec

/** The least equipment that shows an object as its observing note describes it. */
enum class Equipment { NAKED_EYE, BINOCULARS, TELESCOPE }

/** What the rotation and Moon rules treat an object as (tonight-sheet-redesign.md §6.1). */
enum class PickKind { CONSTELLATION, STAR, CLUSTER, GALAXY_NEBULA }

/** One object in tonight's-pick pool, with everything the picker and the card need. */
data class FeaturedCandidate(
    val id: CelestialObjectId,
    val name: String,
    /** J2000; a constellation's is its label position. */
    val position: RaDec,
    val kind: PickKind,
    val magnitude: Double?,
    val equipment: Equipment,
    /** 0 to 1, hand-set. */
    val interest: Double,
    val needsDarkSky: Boolean,
    val imageRef: String,
    val imageCredit: String?,
    val observingNote: String?,
    val description: String?,
)

/** The [PickKind] of an object of this type, or `null` for types the pool does not use. */
fun TypeCode.pickKind(): PickKind? =
    when {
        isA(TypeCode("constellation")) -> PickKind.CONSTELLATION
        isA(TypeCode("star")) -> PickKind.STAR
        isA(TypeCode("cluster")) || isA(TypeCode("asterism")) -> PickKind.CLUSTER
        isA(TypeCode("galaxy")) || isA(TypeCode("nebula")) -> PickKind.GALAXY_NEBULA
        else -> null
    }
