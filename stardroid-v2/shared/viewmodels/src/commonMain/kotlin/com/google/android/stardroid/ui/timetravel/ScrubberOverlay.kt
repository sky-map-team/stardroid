/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.astronomy.Ephemeris
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.MeteorShower
import com.google.android.stardroid.events.DayBrightness
import com.google.android.stardroid.events.DayDarkHoursUp
import com.google.android.stardroid.events.SkyBrightnessSpan
import com.google.android.stardroid.events.TimeSpan
import com.google.android.stardroid.events.dailyDarkHoursUp
import com.google.android.stardroid.events.dailySkyBrightness
import com.google.android.stardroid.events.objectUpSpans
import com.google.android.stardroid.events.skyBrightnessSpans
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.time.TimeTravelEventType
import com.google.android.stardroid.ui.objectinfo.objectSkyPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** Windows longer than this draw per-day texture, not per-minute spans. */
private val FINE_PATH_MAX = 3.days

/** Sun rise/set ticks only help on windows this short; past it they are a comb. */
private val SUN_TICKS_MAX = 3.days

/** Entries kept per cache, so flipping between zoom chips or objects does not recompute. */
private const val CACHE_SIZE = 8

/** Past the occurrence just found, so the next search moves on to the following one. */
private val NEXT_AFTER =
    mapOf(
        TimeTravelEventType.NEXT_SUNRISE to 1.minutes,
        TimeTravelEventType.NEXT_SUNSET to 1.minutes,
    )
private val DEFAULT_NEXT_AFTER = 1.days

/**
 * Safety caps per preset on one window. Sun and lunar phases are cheap and stop at the window's
 * end anyway; eclipses and showers are dear, and these still cover a two-year window.
 */
private fun occurrenceCap(type: TimeTravelEventType): Int =
    when (type) {
        TimeTravelEventType.NEXT_SUNRISE, TimeTravelEventType.NEXT_SUNSET -> 6
        TimeTravelEventType.NEXT_FULL_MOON, TimeTravelEventType.NEXT_NEW_MOON -> 40
        TimeTravelEventType.NEXT_LUNAR_ECLIPSE, TimeTravelEventType.NEXT_SOLAR_ECLIPSE -> 6
        TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK -> 24
        TimeTravelEventType.NOW, TimeTravelEventType.FIXED -> 1
    }

/** A picker preset as the overlay needs it; `:shared:ui` maps its localized list onto these. */
data class TimeTravelPreset(
    val type: TimeTravelEventType,
    val timestamp: Instant? = null,
    val searchTarget: CelestialObjectId? = null,
)

/** A tappable event on the track: everything `TimeTravelViewModel.goTo` needs. */
data class ScrubberTick(
    val type: TimeTravelEventType,
    val at: Instant,
    val searchTarget: CelestialObjectId?,
)

/** Catalog facts the overlay can't derive from an id: what the object tracks or sits at. */
data class ScrubberObjectRef(
    val parent: CelestialObjectId?,
    val position: RaDec?,
)

/** What the track draws for [window]; the [objectUp] strip belongs to the selected object. */
data class ScrubberOverlayState(
    val window: TimeSpan?,
    /** Short windows: the sky's brightness as spans. Empty on the daily path. */
    val bands: List<SkyBrightnessSpan>,
    /** Long windows: each day's share at every level. Empty on the fine path. */
    val dailyBands: List<DayBrightness>,
    val objectUp: List<TimeSpan>,
    val dailyDarkHoursUp: List<DayDarkHoursUp>,
    val ticks: List<ScrubberTick>,
) {
    companion object {
        val EMPTY =
            ScrubberOverlayState(
                null,
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
            )
    }
}

private data class BandKey(
    val window: TimeSpan,
    val location: LatLong,
    val zone: TimeZone,
)

private data class TickKey(
    val window: TimeSpan,
    val context: ResolveContext,
)

private data class ObjectKey(
    val bandKey: BandKey,
    val id: CelestialObjectId,
)

private class Bands(
    val fine: List<SkyBrightnessSpan>,
    val daily: List<DayBrightness>,
)

/** When the selected object is up: spans on the fine path, dark hours per day on the daily one. */
private class ObjectStrip(
    val up: List<TimeSpan>,
    val darkHours: List<DayDarkHoursUp>,
) {
    companion object {
        val NONE = ObjectStrip(emptyList(), emptyList())
    }
}

/**
 * The track's overlay for the visible window, computed on [dispatcher] and cached per window.
 * A new window cancels the old one's work; a new object recomputes only its own strip. It emits in
 * stages: the bands and strip first, then the ticks once their searches finish.
 *
 * Preset ticks resolve forward from the window start, so the whole window gets them; fixed
 * historical events inside the window are always included. [resolve] is searched against the
 * location, zone and showers the overlay was computed for.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScrubberOverlay(
    scope: CoroutineScope,
    window: Flow<TimeSpan>,
    location: Flow<LatLong?>,
    zone: Flow<TimeZone>,
    showers: Flow<List<MeteorShower>>,
    selected: Flow<CelestialObjectId?>,
    private val dispatcher: CoroutineDispatcher,
    private val presets: List<TimeTravelPreset>,
    private val resolve: (
        preset: TimeTravelPreset,
        from: Instant,
        context: ResolveContext,
    ) -> TimeTravelDestination?,
    private val objectRef: suspend (CelestialObjectId) -> ScrubberObjectRef?,
    private val ephemeris: Ephemeris,
    private val logError: (message: String, cause: Throwable) -> Unit = { _, _ -> },
) {
    // Touched only inside the transformLatest block, which runs one at a time.
    private val bandCache = LinkedHashMap<BandKey, Bands>()
    private val tickCache = LinkedHashMap<TickKey, List<ScrubberTick>>()
    private val objectCache = LinkedHashMap<ObjectKey, ObjectStrip>()

    private data class Inputs(
        val window: TimeSpan,
        val location: LatLong?,
        val zone: TimeZone,
        val showers: List<MeteorShower>,
        val id: CelestialObjectId?,
    )

    val state: StateFlow<ScrubberOverlayState> =
        combine(window, location, zone, showers, selected, ::Inputs)
            .distinctUntilChanged()
            .transformLatest { inputs ->
                val here = inputs.location
                if (here == null) {
                    emit(ScrubberOverlayState.EMPTY)
                    return@transformLatest
                }
                var latest = ScrubberOverlayState.EMPTY
                try {
                    val span = inputs.window
                    val bandKey = BandKey(span, here, inputs.zone)
                    val bands = cached(bandCache, bandKey) { computeBands(bandKey) }
                    val strip =
                        inputs.id?.let { id ->
                            try {
                                val key = ObjectKey(bandKey, id)
                                cached(objectCache, key) { computeStrip(key) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                // Not cached, so the next try asks again.
                                logError("Object strip failed", e)
                                ObjectStrip.NONE
                            }
                        } ?: ObjectStrip.NONE
                    val tickKey = TickKey(span, ResolveContext(here, inputs.zone, inputs.showers))
                    val cachedTicks = tickCache.getAndRefresh(tickKey)
                    latest = overlay(span, bands, strip, cachedTicks.orEmpty())
                    emit(latest)
                    if (cachedTicks == null) {
                        val ticks = withContext(dispatcher) { computeTicks(tickKey) }
                        putBounded(tickCache, tickKey, ticks)
                        latest = latest.copy(ticks = ticks)
                        emit(latest)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Whatever stage failed, keep the stages already drawn.
                    logError("Scrubber overlay failed", e)
                    emit(latest)
                }
            }.stateIn(scope, SharingStarted.WhileSubscribed(), ScrubberOverlayState.EMPTY)

    private fun overlay(
        span: TimeSpan,
        bands: Bands,
        strip: ObjectStrip,
        ticks: List<ScrubberTick>,
    ) = ScrubberOverlayState(span, bands.fine, bands.daily, strip.up, strip.darkHours, ticks)

    private fun <K, V> LinkedHashMap<K, V>.getAndRefresh(key: K): V? =
        remove(key)?.also { this[key] = it }

    private fun <K, V> putBounded(
        cache: LinkedHashMap<K, V>,
        key: K,
        value: V,
    ) {
        cache.remove(key)
        cache[key] = value
        if (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
    }

    private suspend fun <K, V> cached(
        cache: LinkedHashMap<K, V>,
        key: K,
        compute: suspend () -> V,
    ): V {
        cache.getAndRefresh(key)?.let { return it }
        return withContext(dispatcher) { compute() }.also { putBounded(cache, key, it) }
    }

    private fun isFine(span: TimeSpan) = span.end - span.start <= FINE_PATH_MAX

    private fun computeBands(key: BandKey): Bands =
        if (isFine(key.window)) {
            Bands(skyBrightnessSpans(key.window, key.location, ephemeris), emptyList())
        } else {
            Bands(emptyList(), dailySkyBrightness(key.window, key.location, key.zone, ephemeris))
        }

    private suspend fun computeStrip(key: ObjectKey): ObjectStrip {
        val (span, here, zone) = key.bandKey
        val ref = objectRef(key.id) ?: return ObjectStrip.NONE
        val position =
            objectSkyPosition(key.id, ref.parent, ref.position, here, ephemeris)
                ?: return ObjectStrip.NONE
        currentCoroutineContext().ensureActive()
        return if (isFine(span)) {
            ObjectStrip(objectUpSpans(span, here, position.horizonDeg, position.at), emptyList())
        } else {
            ObjectStrip(
                emptyList(),
                dailyDarkHoursUp(span, here, zone, position.horizonDeg, ephemeris, position.at),
            )
        }
    }

    private suspend fun computeTicks(key: TickKey): List<ScrubberTick> {
        val span = key.window
        val showSun = span.end - span.start <= SUN_TICKS_MAX
        return presets.flatMap { preset ->
            try {
                when (preset.type) {
                    TimeTravelEventType.NOW -> emptyList()
                    TimeTravelEventType.FIXED ->
                        listOfNotNull(
                            preset.timestamp
                                ?.takeIf { it in span }
                                ?.let { ScrubberTick(preset.type, it, preset.searchTarget) },
                        )
                    TimeTravelEventType.NEXT_SUNRISE, TimeTravelEventType.NEXT_SUNSET ->
                        if (showSun) occurrences(preset, span, key.context) else emptyList()
                    else -> occurrences(preset, span, key.context)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One failing solver drops only its own ticks.
                logError("Scrubber ticks failed for ${preset.type}", e)
                emptyList()
            }
        }.sortedBy { it.at }
    }

    /** [preset]'s occurrences in [span], each searched from just past the one before. */
    private suspend fun occurrences(
        preset: TimeTravelPreset,
        span: TimeSpan,
        context: ResolveContext,
    ): List<ScrubberTick> {
        val found = mutableListOf<ScrubberTick>()
        // Back by the slack so an event right at the start is not taken for one already under way.
        var from = span.start - ARRIVAL_SLACK
        repeat(occurrenceCap(preset.type)) {
            currentCoroutineContext().ensureActive()
            val hit = resolve(preset, from, context) ?: return found
            if (hit.time > span.end) return found
            if (hit.time >= span.start) {
                found += ScrubberTick(preset.type, hit.time, hit.searchTarget)
            }
            from = hit.time + (NEXT_AFTER[preset.type] ?: DEFAULT_NEXT_AFTER)
        }
        return found
    }
}
