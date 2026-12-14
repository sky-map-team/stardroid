/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.objectinfo

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.astronomy.horizonAltitudeDeg
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.SatelliteIds
import com.google.android.stardroid.catalog.SolarSystemIds
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import kotlinx.datetime.Instant

/** Where an object is over time, and the altitude at which it counts as up. */
class ObjectSkyPosition(
    val horizonDeg: Double,
    val at: (Instant) -> RaDec,
)

/**
 * A solar-system body (or a moon, which rides its [parent] planet) tracks the [ephemeris];
 * everything else sits at its catalog [fixed] position. Null for a satellite, which crosses the sky
 * in minutes so rise/set from a snapshot is meaningless, and for an object with no position.
 */
fun objectSkyPosition(
    id: CelestialObjectId,
    parent: CelestialObjectId?,
    fixed: RaDec?,
    observer: LatLong,
    ephemeris: Ephemeris,
): ObjectSkyPosition? {
    if (SatelliteIds.noradIdFor(id) != null) return null
    val body = SolarSystemIds.bodyFor(id) ?: parent?.let { SolarSystemIds.bodyFor(it) }
    return when {
        body != null ->
            ObjectSkyPosition(horizonAltitudeDeg(body)) {
                ephemeris.topocentricPosition(body, it, observer)
            }
        fixed != null -> ObjectSkyPosition(0.0) { fixed }
        else -> null
    }
}
