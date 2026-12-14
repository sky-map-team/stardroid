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
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.catalog.CelestialObjectId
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

/** Windows cached so flipping between zoom chips does not recompute. */
private const val CACHE_SIZE = 8

/** Past the occurrence just found, so the next search moves on to the following one. */
private val NEXT_AFTER =
    mapOf(
        TimeTravelEventType.NEXT_SUNRISE to 1.minutes,
        TimeTravelEventType.NEXT_SUNSET to 1.minutes,
    )
private val DEFAULT_NEXT_AFTER = 1.days

/** Per-search occurrence caps: a year holds ~13 lunar phases but eclipses are dear to find. */
private fun occurrenceCap(type: TimeTravelEventType): Int =
    when (type) {
        TimeTravelEventType.NEXT_SUNRISE, TimeTravelEventType.NEXT_SUNSET -> 6
        TimeTravelEventType.NEXT_FULL_MOON, TimeTravelEventType.NEXT_NEW_MOON -> 14
        TimeTravelEventType.NEXT_LUNAR_ECLIPSE, TimeTravelEventType.NEXT_SOLAR_ECLIPSE -> 3
        TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK -> 8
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

private data class BaseKey(
    val window: TimeSpan,
    val location: LatLong,
)

private data class ObjectKey(
    val base: BaseKey,
    val id: CelestialObjectId,
)

/**
 * The track's overlay for the visible window, computed on [dispatcher] and cached per window.
 * A new window cancels the old one's work; a new object recomputes only its own strip.
 *
 * Preset ticks resolve forward from the window start, so only occurrences from there on are found;
 * fixed historical events inside the window are always included.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScrubberOverlay(
    scope: CoroutineScope,
    window: Flow<TimeSpan>,
    location: Flow<LatLong?>,
    selected: Flow<CelestialObjectId?>,
    private val dispatcher: CoroutineDispatcher,
    private val presets: List<TimeTravelPreset>,
    private val resolve: (preset: TimeTravelPreset, from: Instant) -> TimeTravelDestination?,
    private val objectRef: suspend (CelestialObjectId) -> ScrubberObjectRef?,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val ephemeris: Ephemeris = KeplerianEphemeris,
) {
    // Touched only inside the transformLatest block, which runs one at a time.
    private val baseCache = LinkedHashMap<BaseKey, ScrubberOverlayState>()
    private val objectCache = LinkedHashMap<ObjectKey, Pair<List<TimeSpan>, List<DayDarkHoursUp>>>()

    val state: StateFlow<ScrubberOverlayState> =
        combine(window, location, selected, ::Triple)
            .distinctUntilChanged()
            .transformLatest { (span, here, id) ->
                if (here == null) {
                    emit(ScrubberOverlayState.EMPTY)
                    return@transformLatest
                }
                val key = BaseKey(span, here)
                val base = baseCache[key] ?: withContext(dispatcher) { computeBase(key) }
                remember(baseCache, key, base)
                if (id == null) {
                    emit(base)
                    return@transformLatest
                }
                val objectKey = ObjectKey(key, id)
                val cached = objectCache[objectKey]
                if (cached == null) emit(base)
                val (up, dark) =
                    cached ?: withContext(dispatcher) { computeObject(objectKey) }
                remember(objectCache, objectKey, up to dark)
                emit(base.copy(objectUp = up, dailyDarkHoursUp = dark))
            }.stateIn(scope, SharingStarted.WhileSubscribed(), ScrubberOverlayState.EMPTY)

    private fun <K, V> remember(
        cache: LinkedHashMap<K, V>,
        key: K,
        value: V,
    ) {
        cache.remove(key)
        cache[key] = value
        if (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
    }

    private suspend fun computeBase(key: BaseKey): ScrubberOverlayState {
        val (span, here) = key
        val fine = span.end - span.start <= FINE_PATH_MAX
        val bands = if (fine) skyBrightnessSpans(span, here, ephemeris) else emptyList()
        currentCoroutineContext().ensureActive()
        val daily = if (fine) emptyList() else dailySkyBrightness(span, here, zone(), ephemeris)
        return ScrubberOverlayState(
            span,
            bands,
            daily,
            emptyList(),
            emptyList(),
            ticks(span),
        )
    }

    private suspend fun computeObject(key: ObjectKey): Pair<List<TimeSpan>, List<DayDarkHoursUp>> {
        val (span, here) = key.base
        val ref = objectRef(key.id) ?: return emptyList<TimeSpan>() to emptyList()
        val position =
            objectSkyPosition(key.id, ref.parent, ref.position, here, ephemeris)
                ?: return emptyList<TimeSpan>() to emptyList()
        return if (span.end - span.start <= FINE_PATH_MAX) {
            objectUpSpans(span, here, position.horizonDeg, position.at) to emptyList()
        } else {
            emptyList<TimeSpan>() to
                dailyDarkHoursUp(span, here, zone(), position.horizonDeg, ephemeris, position.at)
        }
    }

    private suspend fun ticks(span: TimeSpan): List<ScrubberTick> {
        val showSun = span.end - span.start <= SUN_TICKS_MAX
        return presets.flatMap { preset ->
            when (preset.type) {
                TimeTravelEventType.NOW -> emptyList()
                TimeTravelEventType.FIXED ->
                    listOfNotNull(
                        preset.timestamp
                            ?.takeIf { it in span }
                            ?.let { ScrubberTick(preset.type, it, preset.searchTarget) },
                    )
                TimeTravelEventType.NEXT_SUNRISE, TimeTravelEventType.NEXT_SUNSET ->
                    if (showSun) occurrences(preset, span) else emptyList()
                else -> occurrences(preset, span)
            }
        }.sortedBy { it.at }
    }

    /** [preset]'s occurrences in [span], each searched from just past the one before. */
    private suspend fun occurrences(
        preset: TimeTravelPreset,
        span: TimeSpan,
    ): List<ScrubberTick> {
        val found = mutableListOf<ScrubberTick>()
        var from = span.start
        repeat(occurrenceCap(preset.type)) {
            currentCoroutineContext().ensureActive()
            val hit = resolve(preset, from) ?: return found
            if (hit.time > span.end) return found
            if (hit.time >= span.start) {
                found += ScrubberTick(preset.type, hit.time, hit.searchTarget)
            }
            from = hit.time + (NEXT_AFTER[preset.type] ?: DEFAULT_NEXT_AFTER)
        }
        return found
    }
}
