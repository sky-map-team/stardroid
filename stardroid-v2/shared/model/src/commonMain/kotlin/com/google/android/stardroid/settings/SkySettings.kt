/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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

    /** The star being searched for, drawn even past the limit (sky-legibility.md §1.9). */
    val searchPin = SearchPin()

    /** The faintest star the user wants drawn, or null for no limit (the default). */
    val faintestStarMagnitude: Flow<Double?> =
        combine(settings.faintestStarMagnitude, preview) { stored, live ->
            if (live != null) live.magnitude else stored
        }.distinctUntilChanged()

    /** What `RenderState.magnitudeLimit` gets. Only the manual limit feeds it so far. */
    val magnitudeLimit: Flow<Double?> get() = faintestStarMagnitude

    /** The user's "Dim toward the horizon" choice, whether or not a limit is set. */
    val dimTowardHorizon: Flow<Boolean> get() = settings.dimTowardHorizon

    /** Whether the horizon term applies: chosen, and there is a limit for it to lower. */
    val horizonDimmingActive: Flow<Boolean> =
        combine(dimTowardHorizon, magnitudeLimit) { on, limit -> on && limit != null }
            .distinctUntilChanged()

    suspend fun setDimTowardHorizon(enabled: Boolean) {
        settings.setDimTowardHorizon(enabled)
    }

    /** The user's "Show hidden objects as faint outlines" choice, whether or not a limit is set. */
    val hiddenOutlines: Flow<Boolean> get() = settings.hiddenOutlines

    /** Whether outlines apply: chosen, and there is a limit to hide things past. */
    val hiddenOutlinesActive: Flow<Boolean> =
        combine(hiddenOutlines, magnitudeLimit) { on, limit -> on && limit != null }
            .distinctUntilChanged()

    /** The limit Uranus and Neptune are outlined below, or null while outlines are inactive. */
    val outlineLimit: Flow<Double?> =
        combine(hiddenOutlines, magnitudeLimit) { on, limit -> limit.takeIf { on } }
            .distinctUntilChanged()

    suspend fun setHiddenOutlines(enabled: Boolean) {
        settings.setHiddenOutlines(enabled)
    }

    fun preview(magnitude: Double?) {
        preview.value = Preview(normalize(magnitude))
    }

    suspend fun commit(magnitude: Double?) {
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
