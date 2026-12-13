/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import com.google.android.stardroid.astronomy.SkyModel
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.HorizonDimming
import com.google.android.stardroid.render.api.ZoomReveal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlin.math.roundToInt

/**
 * The sky-conditions settings behind the one limiting magnitude (sky-legibility.md §1.1, §1.7).
 * Global, not a parameter of the Stars layer, so there is one instance per app, shared by the
 * Layers sheet that sets it and the map that draws with it.
 *
 * A drag [preview]s the limit in memory, so the map follows the slider at frame rate without a
 * DataStore write per frame, and [commit] persists it when the drag ends.
 */
class SkySettings(
    private val settings: Settings,
) {
    // Wrapped so "previewing no limit" differs from "no preview".
    private data class Preview(
        val magnitude: Double?,
    )

    private val preview = MutableStateFlow<Preview?>(null)

    // Bumped by every write that is not the running animation, which then stands down.
    private val generation = MutableStateFlow(0)
    private val animatingTo = MutableStateFlow<Preview?>(null)

    /** The star, deep-sky object or planet being searched for, drawn even past the limit. */
    val searchPin = SearchPin()

    /** The faintest object the user wants drawn, or null for no limit (the default). */
    val magnitudeLimit: Flow<Double?> =
        combine(settings.faintestStarMagnitude, preview) { stored, live ->
            if (live != null) live.magnitude else stored
        }.distinctUntilChanged()

    /**
     * The preset the limit is at (or animating to), null for none. Derived from the limit, so
     * any other route (slider, calibration) that moves it off a preset clears this.
     */
    val selectedPreset: Flow<SkyPreset?> =
        combine(magnitudeLimit, animatingTo) { live, target ->
            SkyPreset.matching(target?.magnitude ?: live)
        }.distinctUntilChanged()

    /** Whether the horizon term applies: chosen, and there is a limit for it to lower. */
    val horizonDimmingActive: Flow<Boolean> =
        combine(settings.dimTowardHorizon, magnitudeLimit) { on, limit -> on && limit != null }
            .distinctUntilChanged()

    /**
     * The observer's unit up while the horizon term applies, else null. The renderer lowers the
     * limit toward it, and the search pin must judge "too faint" by the same zenith, so both take
     * it from here with the map's own [time] and [location].
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun horizonZeniths(
        time: Flow<Instant>,
        location: Flow<LatLong>,
    ): Flow<Vector3?> =
        horizonDimmingActive.flatMapLatest { active ->
            if (!active) return@flatMapLatest flowOf(null)
            combine(time, location, ::zenithAt).distinctUntilChanged()
        }

    /**
     * [effectiveLimit] toward [direction] at [time], lowered toward the horizon while that term
     * applies. [direction] is in the celestial frame of `SkyModel.localFrame(...).up`.
     */
    suspend fun limitToward(
        direction: Vector3,
        time: Instant,
        location: LatLong,
    ): Double? = limitsToward(time, location)(direction)

    /**
     * [limitToward] for any direction, with the settings read once: reading them costs a few
     * milliseconds, too much once per row of a long list.
     */
    suspend fun limitsToward(
        time: Instant,
        location: LatLong,
    ): (Vector3) -> Double? {
        val limit = effectiveLimit.first()
        val zenith = horizonZenith(time, location)
        return { direction -> HorizonDimming.limit(limit, direction, zenith) }
    }

    /** What [horizonZeniths] gives at [time], read once. */
    suspend fun horizonZenith(
        time: Instant,
        location: LatLong,
    ): Vector3? = if (horizonDimmingActive.first()) zenithAt(time, location) else null

    private fun zenithAt(
        time: Instant,
        location: LatLong,
    ): Vector3 = SkyModel.localFrame(time, location).up.normalized()

    private val fovDeg = MutableStateFlow(NO_ZOOM_FOV_DEG)

    /** The map reports its field of view here, for [effectiveLimit]. */
    fun reportFov(fovDegrees: Double) {
        fovDeg.value = fovDegrees
    }

    /**
     * The limit as the map draws it right now: [magnitudeLimit] plus the zoom bonus at the reported
     * field of view. What tap and search compare stars against, so what you see is what you can
     * tap. Horizon dimming is per direction and stays out of it.
     */
    val effectiveLimit: Flow<Double?> =
        combine(magnitudeLimit, settings.zoomReveals, fovDeg) { limit, zoom, fov ->
            ZoomReveal.limit(limit, zoom, fov)
        }.distinctUntilChanged()

    /** A drag: the map follows, nothing is written. Stops a running [setLimit] animation. */
    fun preview(magnitude: Double?) {
        supersede()
        previewNow(magnitude)
    }

    /** A drag's end: persists. Stops a running [setLimit] animation. */
    suspend fun commit(magnitude: Double?) {
        supersede()
        commitNow(magnitude)
    }

    /**
     * Sets the limit (null for none), persisted, for presets and calibration. With [animate] it
     * eases from where the map is now over [TRANSITION_MILLIS], so stars visibly drain away or
     * fill in. Any [preview], [commit] or later [setLimit] stops it where it is and wins. If the
     * caller is cancelled midway (the screen goes away) the limit still lands on [magnitude].
     */
    suspend fun setLimit(
        magnitude: Double?,
        animate: Boolean = false,
    ) {
        val to = normalize(magnitude)
        val mine = generation.updateAndGet { it + 1 }
        animatingTo.value = null
        if (!animate) return commitNow(to)
        try {
            val from = preview.value?.magnitude ?: settings.faintestStarMagnitude.first()
            // The read above can suspend; a write that superseded us meanwhile must not be undone.
            if (generation.value != mine) return
            animatingTo.value = Preview(to)
            for (frame in 1..FRAMES) {
                delay(FRAME_MILLIS)
                if (generation.value != mine) return
                previewNow(
                    SkyPreset.transition(
                        from ?: MAX_FAINTEST_STAR,
                        to ?: MAX_FAINTEST_STAR,
                        frame / FRAMES.toDouble(),
                    ),
                )
            }
        } finally {
            if (generation.value == mine) {
                withContext(NonCancellable) {
                    try {
                        commitNow(to)
                    } finally {
                        // The write suspends; a newer setLimit may own animatingTo by now.
                        if (generation.value == mine) animatingTo.value = null
                    }
                }
            }
        }
    }

    private fun supersede() {
        generation.update { it + 1 }
        animatingTo.value = null
    }

    private fun previewNow(magnitude: Double?) {
        preview.value = Preview(normalize(magnitude))
    }

    private suspend fun commitNow(magnitude: Double?) {
        val value = Preview(normalize(magnitude))
        preview.value = value
        try {
            settings.setFaintestStarMagnitude(value.magnitude)
        } finally {
            // A drag that started during the write keeps its own preview.
            preview.compareAndSet(value, null)
        }
    }

    companion object {
        // Wider than ZoomReveal's onset, so no bonus until the map reports a field of view.
        private const val NO_ZOOM_FOV_DEG = 90.0

        const val TRANSITION_MILLIS = 600L
        private const val FRAME_MILLIS = 16L
        private val FRAMES = (TRANSITION_MILLIS / FRAME_MILLIS).toInt()

        const val MIN_FAINTEST_STAR = 1.0

        /** The slider's far end, which means no limit rather than this magnitude. */
        const val MAX_FAINTEST_STAR = 6.5

        /**
         * Tenths of a magnitude; finer is invisible under the 0.5-mag fade. Rounded before the
         * far-end check, so whatever rounds to the end reads, stores and draws as no limit.
         */
        fun normalize(magnitude: Double?): Double? {
            if (magnitude == null) return null
            val rounded = (magnitude.coerceAtLeast(MIN_FAINTEST_STAR) * 10).roundToInt() / 10.0
            return rounded.takeIf { it < MAX_FAINTEST_STAR }
        }
    }
}
