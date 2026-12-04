/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.layers

import com.google.android.stardroid.astronomy.altitudeDeg
import com.google.android.stardroid.catalog.CatalogObject
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.datetime.Instant
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToLong

/**
 * "About N stars above the horizon right now" (sky-legibility.md §1.2): the catalogue stars at or
 * brighter than the limit that are above the horizon. The horizon pass is per place and time
 * bucket so that dragging the slider costs a lookup, not a pass over the catalogue.
 *
 * The star list is read once and kept: a deeper catalogue pack would need that cache refreshed.
 * [context] is where the horizon pass runs, injected so tests need no real threads.
 */
class VisibleStarCounter(
    private val stars: suspend () -> List<CatalogObject>,
    private val locations: Flow<LatLong>,
    private val times: Flow<Instant>,
    private val context: CoroutineContext = Dispatchers.Default,
    private val logError: (message: String, cause: Throwable) -> Unit = { _, _ -> },
) {
    /**
     * A null limit counts every star. The flow is empty until the catalogue has loaded, and the
     * count may lag the clock by up to one [BUCKET_MS].
     */
    fun counts(limit: Flow<Double?>): Flow<Int> {
        val skyState =
            combine(
                locations.map(::quantize).distinctUntilChanged(),
                timeBuckets(),
            ) { place, bucket ->
                place to bucket
            }.distinctUntilChanged()
        val tallies =
            skyState
                .mapLatest { (place, bucket) ->
                    tally(sortedStars(), place, Instant.fromEpochMilliseconds(bucket * BUCKET_MS))
                }
                .flowOn(context)
        return combine(tallies, limit) { tally, faintest -> tally.countAtOrBrighter(faintest) }
            .distinctUntilChanged()
            // A catalogue that fails to load leaves the line out rather than crashing the sheet.
            .catch { logError("Star count failed", it) }
    }

    private fun timeBuckets(): Flow<Long> =
        times.map { it.toEpochMilliseconds().floorDiv(BUCKET_MS) }.distinctUntilChanged()

    private var sorted: List<Star>? = null

    private suspend fun sortedStars(): List<Star> =
        sorted
            ?: stars()
                .mapNotNull { star -> star.magnitude?.let { Star(it, star.position) } }
                .sortedBy { it.magnitude }
                .also { sorted = it }

    private class Star(
        val magnitude: Double,
        val position: RaDec,
    )

    /** [aboveHorizon] is the running count of stars above the horizon along [magnitudes]. */
    private class Tally(
        private val magnitudes: DoubleArray,
        private val aboveHorizon: IntArray,
    ) {
        fun countAtOrBrighter(limit: Double?): Int {
            val n = if (limit == null) magnitudes.size else upperBound(limit)
            return if (n == 0) 0 else aboveHorizon[n - 1]
        }

        // First index whose magnitude is fainter than [limit].
        private fun upperBound(limit: Double): Int {
            var lo = 0
            var hi = magnitudes.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (magnitudes[mid] <= limit) lo = mid + 1 else hi = mid
            }
            return lo
        }
    }

    /** Test hook: how many horizon passes have run, to pin when a pass is and is not repeated. */
    internal var tallyRuns = 0
        private set

    private fun tally(
        stars: List<Star>,
        place: LatLong,
        time: Instant,
    ): Tally {
        tallyRuns++
        val running = IntArray(stars.size)
        var up = 0
        for ((i, star) in stars.withIndex()) {
            if (altitudeDeg(star.position, time, place) > 0.0) up++
            running[i] = up
        }
        return Tally(DoubleArray(stars.size) { stars[it].magnitude }, running)
    }

    companion object {
        // Stars cross the sky at 15° an hour, so five minutes moves the total by a handful.
        const val BUCKET_MS = 5 * 60 * 1000L

        // Half a degree of latitude changes the total by a few stars at most.
        private const val PLACE_STEP_DEG = 0.5

        private fun quantize(place: LatLong) =
            LatLong(snap(place.latitudeDeg), snap(place.longitudeDeg))

        private fun snap(degrees: Double) =
            (degrees / PLACE_STEP_DEG).roundToLong() * PLACE_STEP_DEG

        /**
         * What the Sky section says: the nearest ten, or 0 for "fewer than 10", so the line never
         * needs a singular form.
         */
        internal fun displayCount(count: Int): Int = if (count < FEW) 0 else (count + 5) / 10 * 10

        private const val FEW = 10
    }
}
