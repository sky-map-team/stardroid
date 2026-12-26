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
import kotlin.jvm.JvmInline

/**
 * Stable key for a catalog entry, e.g. `"star/sirius"`, `"dso/m31"`, `"planet/jupiter"`,
 * `"constellation/orion"`. Identity survives pack updates: names, info cards, and links attach
 * to this id (catalog-and-schema.md).
 */
@JvmInline
value class CelestialObjectId(val value: String)

/**
 * Hierarchical object type code, e.g. `"galaxy.spiral.barred"`. Types are **data** (the
 * `object_type` table), not an enum: downloaded packs may introduce subtypes the shipped app has
 * never seen. Code anchors only on root codes; behavior (icons, grouping) resolves by walking
 * *up* the hierarchy via [isA], so unknown subtypes inherit their nearest known ancestor's
 * treatment.
 */
@JvmInline
value class TypeCode(val path: String) {
    /** `"galaxy.spiral".isA(TypeCode("galaxy"))` and `x.isA(x)` are both `true`. */
    fun isA(ancestor: TypeCode): Boolean =
        path == ancestor.path || path.startsWith(ancestor.path + ".")
}

/**
 * The renderable layer a catalog object belongs to. Future kinds are data, not code — this enum
 * only names the layers the shipped app renders (catalog-and-schema.md).
 */
enum class LayerKind {
    STARS,
    DEEP_SKY,
    CONSTELLATIONS,
    METEOR_SHOWERS,
}

/** The area of sky an extended object covers, for objects that a point doesn't describe. */
sealed interface Extent {
    /** A strip either side of a great circle, such as the Milky Way. */
    data class Band(
        /** J2000 pole of the great circle. */
        val pole: RaDec,
        val halfWidthDeg: Double,
        /** Relative brightness along the centre line, if known. */
        val profile: List<Double>? = null,
    ) : Extent {
        companion object {
            /** The catalog's `extent_kind` for a band, also its `kind` in `objects.json`. */
            const val KIND = "band"
        }
    }
}

/**
 * The galactic longitudes, at latitude 0, where the map names the Milky Way. Each is at least
 * 3° from every object with a map label or an info card (sky-legibility.md §6.3).
 */
val MILKY_WAY_LABEL_LONGITUDES_DEG: List<Double> = listOf(3.0, 65.0, 153.5, 281.0)

/**
 * One render-ready catalog object: semantic data only (type, magnitude, color index) — styling
 * is layer/backend policy (D12). [name] is already resolved for the requesting [LocaleSpec].
 */
data class CatalogObject(
    val id: CelestialObjectId,
    val layerKind: LayerKind,
    val type: TypeCode,
    /** J2000. */
    val position: RaDec,
    val magnitude: Double?,
    /** B–V where known (stars). */
    val colorIndex: Double?,
    val name: String,
    /**
     * Whether [name] is the object's primary name rather than a secondary designation
     * ("Alpha Cygni"). Map labels use primary names only; secondary names are search-only.
     */
    val nameIsPrimary: Boolean,
    /** Target FOV in degrees when this object is searched (v1's `search_level`). */
    val searchFovDeg: Double?,
    /** Deep-sky angular size, for the sky limit's surface-brightness penalty; not loaded yet (issue 1428). */
    val sizeArcmin: Double? = null,
    /** Not loaded by the layer queries yet; read it from [ObjectInfo.extent]. */
    val extent: Extent? = null,
)

/**
 * A named figure on the sky (constellation stick figure): [strokes] are independent polylines in
 * J2000 coordinates, owned by a searchable catalog object (the constellation itself).
 */
data class Figure(val owner: CelestialObjectId, val strokes: List<List<RaDec>>)

/**
 * A year-agnostic calendar day ("July 17"), the unit of a meteor shower's activity window.
 * Comparable in calendar order. Day arithmetic ([dayOfYear], [daysSince]) uses a leap-year
 * calendar, so Feb 29 is valid and results are identical in every year.
 */
data class MonthDay(val month: Int, val day: Int) : Comparable<MonthDay> {
    init {
        require(month in 1..12) { "month out of range: $month" }
        // 29 for February keeps leap-day rows representable year-agnostically.
        val maxDays =
            when (month) {
                2 -> 29
                4, 6, 9, 11 -> 30
                else -> 31
            }
        require(day in 1..maxDays) { "day $day out of range for month $month" }
    }

    override fun compareTo(other: MonthDay): Int =
        compareValuesBy(this, other, { it.month }, { it.day })

    /** 1-based day of a leap year (Jan 1 = 1, Dec 31 = 366). */
    val dayOfYear: Int get() = DAYS_BEFORE_MONTH[month - 1] + day

    /** Days forward from [start] to this date, wrapping past Dec 31: 0..365. */
    fun daysSince(start: MonthDay): Int =
        (dayOfYear - start.dayOfYear + DAYS_IN_YEAR) % DAYS_IN_YEAR

    companion object {
        /** Parses the schema's `"MM-DD"` column format ("07-17"). */
        fun parse(text: String): MonthDay {
            val (month, day) = text.split('-').map { it.toInt() }
            return MonthDay(month, day)
        }

        private const val DAYS_IN_YEAR = 366
        private val DAYS_BEFORE_MONTH =
            intArrayOf(0, 31, 60, 91, 121, 152, 182, 213, 244, 274, 305, 335)
    }
}

/**
 * One meteor shower: a radiant position plus the annual activity window from the
 * `meteor_shower` sidecar table (layers-and-app.md — static annual data as catalog rows, not
 * code). [name] is already resolved for the requesting [LocaleSpec]; [peakZhr] is the peak
 * zenithal hourly rate the layer interpolates toward across the window.
 */
data class MeteorShower(
    val id: CelestialObjectId,
    val name: String,
    /** J2000. */
    val radiant: RaDec,
    val activeFrom: MonthDay,
    /** The date the peak night ends on: "night of 13/14 Dec" is 14 Dec. */
    val peak: MonthDay,
    val activeTo: MonthDay,
    val peakZhr: Int,
    /** The constellations the radiant lies in (the shower's `see_also` constellations). */
    val constellationIds: List<CelestialObjectId> = emptyList(),
) {
    /**
     * Whether this shower is active on [date]. The window runs forward from [activeFrom] to
     * [activeTo] and may wrap past Dec 31 (the Quadrantids: Dec 28 – Jan 12). Drawing and
     * tapping share this one definition — a radiant is tappable exactly while the layer draws it.
     */
    fun isActiveOn(date: MonthDay): Boolean = daysIntoWindow(date) <= windowLength

    /** Days from [activeFrom] to [date], wrapping; beyond [windowLength] means inactive. */
    fun daysIntoWindow(date: MonthDay): Int = date.daysSince(activeFrom)

    /** Days from [activeFrom] to [activeTo], wrapping. */
    val windowLength: Int get() = activeTo.daysSince(activeFrom)

    /** Days from [activeFrom] to the [peak], wrapping. */
    val peakOffset: Int get() = peak.daysSince(activeFrom)

    companion object {
        /** Longest plausible window: catches a from/to typo that would otherwise wrap the year. */
        const val MAX_WINDOW_DAYS = 180

        /**
         * Whether from → peak → to runs forward in order, wrapping past Dec 31 if needed, in a
         * window of at most [MAX_WINDOW_DAYS] days.
         */
        fun isWindowOrdered(
            from: MonthDay,
            peak: MonthDay,
            to: MonthDay,
        ): Boolean {
            val length = to.daysSince(from)
            return peak.daysSince(from) <= length && length <= MAX_WINDOW_DAYS
        }
    }
}
