/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.HorizonDimming
import com.google.android.stardroid.render.api.LabelPrimitive
import com.google.android.stardroid.render.api.LabelSize
import com.google.android.stardroid.render.api.LabelStyle
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.SkyPatchPrimitive
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.settings.HiddenObjects
import com.google.android.stardroid.settings.PinnedExtent
import com.google.android.stardroid.settings.PinnedObject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.time.Duration.Companion.milliseconds

/**
 * Draws the object being searched for whenever a limit is set, so the search arrow never leads to
 * empty sky (sky-legibility.md §1.9: search always wins). Labeled "too faint" exactly where the
 * map drops the object's own label: past the limit as lowered toward the horizon, the rule
 * `LabelFrame` applies.
 *
 * A searched extent has no point to draw: its band pulses instead, whatever the limit and whether
 * or not its own layer is on.
 *
 * Not user-toggleable: it is a part of search, not a layer of the sky.
 */
class SearchPinLayer(
    private val pinned: Flow<PinnedObject?>,
    private val magnitudeLimit: Flow<Double?>,
    /** `SkySettings.horizonZeniths`: the zenith the renderer lowers labels' limit toward. */
    private val horizonZenith: Flow<Vector3?>,
    private val starColors: Flow<Boolean>,
    private val strings: Flow<LayerStrings>,
    private val extent: Flow<PinnedExtent?> = flowOf(null),
) : SkyLayer {
    override val id: LayerId = LAYER_ID

    // The band scene draws at MilkyWayLayer.DEPTH (-10) instead, to pulse behind the grid.
    override val depth: Int = DEPTH

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun scenes(): Flow<LayerScene> =
        extent
            .distinctUntilChanged()
            // The only band in the catalog is the Milky Way, so the pin picks no mesh.
            .flatMapLatest { if (it == null) pointScenes() else pulseScenes() }

    private fun pointScenes(): Flow<LayerScene> =
        combine(
            pinned,
            magnitudeLimit,
            horizonZenith,
            starColors,
            strings,
        ) { target, limit, zenith, colors, str -> sceneFor(target, limit, colors, str, zenith) }
            // Each new scene rebuilds the backend's buffers and label atlas.
            .distinctUntilChanged()

    private fun pulseScenes(): Flow<LayerScene> =
        flow {
            var step = 0
            while (true) {
                emit(bandScene(pulseOpacity(step)))
                delay(PULSE_STEP)
                step = (step + 1) % PULSE_STEPS
            }
        }

    private fun bandScene(opacity: Double) =
        LayerScene(
            // With the band's own layer, so the grid, figures and stars stay over it.
            depth = MilkyWayLayer.DEPTH,
            patches =
                listOf(
                    SkyPatchPrimitive(
                        mesh = MilkyWayBand.mesh,
                        image = MilkyWayBand.IMAGE,
                        tint = SkyColors.MILKY_WAY_HIGHLIGHT,
                        opacity = opacity,
                        // There is no ring either, so this is all that marks it in AR.
                        drawOverCamera = true,
                    ),
                ),
        )

    /** A cosine from full strength down to [PULSE_MIN_OPACITY] and back. */
    private fun pulseOpacity(step: Int): Double {
        val swing = (1.0 + cos(2.0 * PI * step / PULSE_STEPS)) / 2.0
        return PULSE_MIN_OPACITY + (1.0 - PULSE_MIN_OPACITY) * swing
    }

    internal fun sceneFor(
        pinned: PinnedObject?,
        limit: Double?,
        starColors: Boolean,
        strings: LayerStrings,
        horizonZenith: Vector3? = null,
    ): LayerScene {
        if (pinned == null || limit == null) return LayerScene(depth = DEPTH)
        val labelLimit = HorizonDimming.limit(limit, pinned.direction, horizonZenith)
        val hidden =
            HiddenObjects.isHidden(
                pinned.layerKind,
                pinned.magnitude,
                labelLimit,
                pinned.sizeArcmin,
            )
        val deepSky = pinned.layerKind == LayerKind.DEEP_SKY
        val appearance =
            if (deepSky) {
                // No magnitude: drawn at full strength, whatever the limit.
                PointAppearance.Icon(
                    CatalogLayers.iconFor(pinned.type ?: TypeCode("")),
                    CatalogLayers.DSO_ICON_SIZE_DP,
                    tint = SkyColors.DEEP_SKY_ICON,
                )
            } else {
                // Fixed carries no magnitude, so no backend fades it, horizon dimming included.
                // It draws over the Stars layer, so a visible star keeps its own magnitude and
                // only a hidden one is held at the limit.
                val drawn = minOf(pinned.magnitude, limit)
                PointAppearance.Fixed(
                    StellarRamps.starColor(pinned.colorIndex.takeIf { starColors }, drawn),
                    StellarRamps.starSizeDp(drawn).toDouble(),
                )
            }
        return LayerScene(
            depth = DEPTH,
            points = listOf(PointPrimitive(pinned.direction, appearance)),
            labels = if (hidden) listOf(tooFaintLabel(pinned, strings)) else emptyList(),
        )
    }

    private fun tooFaintLabel(
        pinned: PinnedObject,
        strings: LayerStrings,
    ) = LabelPrimitive(
        pos = pinned.direction,
        text = strings.tooFaintLabel(pinned.name),
        style =
            if (pinned.layerKind == LayerKind.DEEP_SKY) {
                LabelStyle(LabelSize.MINOR, SkyColors.DEEP_SKY_LABEL, offsetDp = LABEL_OFFSET_DP)
            } else {
                LabelStyle(LabelSize.STANDARD, SkyColors.STAR_LABEL, offsetDp = LABEL_OFFSET_DP)
            },
        priority = PRIORITY,
        // Exempt from the label gates: search wins.
        magnitudeForThresholding = null,
    )

    companion object {
        /** Clears the search reticle drawn over the object. */
        internal const val LABEL_OFFSET_DP = 24.0

        val LAYER_ID = LayerId("search/pin")

        /** 20 Hz: smooth enough for a slow pulse without redrawing at the display's rate. */
        private val PULSE_STEP = 50.milliseconds
        private const val PULSE_STEPS = 30
        internal val PULSE_PERIOD = PULSE_STEP * PULSE_STEPS
        internal const val PULSE_MIN_OPACITY = 0.3

        // Over the Stars layer (30), under the horizon furniture.
        private const val DEPTH = 35
        private const val PRIORITY = 100
    }
}
