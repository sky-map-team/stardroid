/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.MILKY_WAY_LABEL_LONGITUDES_DEG
import com.google.android.stardroid.layers.SkyColors.withAlphaScaled
import com.google.android.stardroid.math.GalacticCoordinates
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.math.galacticToEquatorial
import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.LabelPrimitive
import com.google.android.stardroid.render.api.LabelSize
import com.google.android.stardroid.render.api.LabelStyle
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.SkyPatchMesh
import com.google.android.stardroid.render.api.SkyPatchPrimitive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The band the Milky Way texture drapes over (sky-legibility.md §6.4), shared so that everything
 * drawing it uses one [mesh] instance: backends cache GPU buffers by identity.
 */
object MilkyWayBand {
    val IMAGE = ImageRef("sky/milky_way_band")

    /** The catalog object whose extent and card are the band's. */
    val OBJECT_ID = CelestialObjectId("dso/milky_way")

    /** Where the band is named, and so where it can be tapped. */
    val LABEL_DIRECTIONS: List<Vector3> =
        MILKY_WAY_LABEL_LONGITUDES_DEG.map { l ->
            galacticToEquatorial(GalacticCoordinates(l, 0.0)).toGeocentricVector()
        }

    private const val CELL_DEG = 5
    private const val HALF_WIDTH_DEG = 35
    private const val L_CELLS = 360 / CELL_DEG
    private const val B_CELLS = 2 * HALF_WIDTH_DEG / CELL_DEG

    /**
     * A galactic grid in J2000 equatorial coordinates, with u = l / 360 and v running from
     * b = +35° down to −35° (tools/milky-way/README.md). l = 0 and l = 360 are separate vertices,
     * so the texture does not run backwards across the seam.
     */
    val mesh: SkyPatchMesh by lazy {
        val columns = L_CELLS + 1
        val vertices =
            FloatArray(columns * (B_CELLS + 1) * SkyPatchMesh.FLOATS_PER_VERTEX)
        var next = 0
        for (row in 0..B_CELLS) {
            val b = HALF_WIDTH_DEG - row * CELL_DEG
            for (column in 0..L_CELLS) {
                // Wrapped, so that both seam vertices are bit for bit the same direction.
                val l = column * CELL_DEG % 360
                val direction =
                    galacticToEquatorial(GalacticCoordinates(l.toDouble(), b.toDouble()))
                        .toGeocentricVector()
                vertices[next++] = direction.x.toFloat()
                vertices[next++] = direction.y.toFloat()
                vertices[next++] = direction.z.toFloat()
                vertices[next++] = column.toFloat() / L_CELLS
                vertices[next++] = row.toFloat() / B_CELLS
            }
        }
        val indices = IntArray(L_CELLS * B_CELLS * 6)
        var index = 0
        for (row in 0 until B_CELLS) {
            for (column in 0 until L_CELLS) {
                val topLeft = row * columns + column
                val bottomLeft = topLeft + columns
                indices[index++] = topLeft
                indices[index++] = bottomLeft
                indices[index++] = topLeft + 1
                indices[index++] = topLeft + 1
                indices[index++] = bottomLeft
                indices[index++] = bottomLeft + 1
            }
        }
        SkyPatchMesh(vertices, indices)
    }
}

/**
 * The Milky Way as a faint band under everything else (sky-legibility.md §6.3), named at
 * [MilkyWayBand.LABEL_DIRECTIONS], fading out as the sky brightens. Night mode needs nothing
 * here: the backends redden patches and labels.
 */
class MilkyWayLayer(
    private val limit: Flow<Double?>,
    private val catalog: CatalogRepository,
    private val locale: Flow<LocaleSpec>,
) : SkyLayer {
    override val id = LAYER_ID
    override val depth = DEPTH

    override fun scenes(): Flow<LayerScene> =
        combine(limit.map(::opacity).distinctUntilChanged(), names(), ::buildScene)

    private fun names(): Flow<String?> = locale.distinctUntilChanged().map { name(catalog, it) }

    private fun buildScene(
        opacity: Double,
        name: String?,
    ): LayerScene =
        LayerScene(
            depth = depth,
            patches =
                listOf(
                    SkyPatchPrimitive(
                        mesh = MilkyWayBand.mesh,
                        image = MilkyWayBand.IMAGE,
                        tint = SkyColors.MILKY_WAY,
                        opacity = opacity,
                        drawOverCamera = false,
                    ),
                ),
            labels =
                if (name != null && namesDrawn(opacity, name)) {
                    labels(name, opacity)
                } else {
                    emptyList()
                },
        )

    /** Styled as deep-sky names, and as faint as the band itself. */
    private fun labels(
        name: String,
        opacity: Double,
    ): List<LabelPrimitive> {
        val color = SkyColors.DEEP_SKY_LABEL.withAlphaScaled(opacity.toFloat())
        return MilkyWayBand.LABEL_DIRECTIONS.map {
            LabelPrimitive(
                pos = it,
                text = name,
                style = LabelStyle(LabelSize.MINOR, color),
                priority = CatalogLayers.labelPriority(magnitude = null),
                drawOverCamera = false,
            )
        }
    }

    companion object {
        val LAYER_ID = LayerId("catalog/milky_way")

        /** Below the grid (0), so every line, figure and star draws over the band. */
        internal const val DEPTH = -10

        /** The limiting magnitudes at which the band is gone and at which it is at full strength. */
        private const val HIDDEN_LIMIT = 4.0
        private const val FULL_LIMIT = 6.0

        /** The band's name in [locale], or null if the catalog has none. */
        suspend fun name(
            catalog: CatalogRepository,
            locale: LocaleSpec,
        ): String? = catalog.searchHits(listOf(MilkyWayBand.OBJECT_ID), locale).firstOrNull()?.name

        /**
         * Whether the names are on the map, for drawing and for tapping alike, as far as the layer
         * decides it: its switches and the camera feed are the caller's to apply.
         */
        fun namesDrawn(
            opacity: Double,
            name: String?,
        ): Boolean = name != null && opacity > 0.0

        /** [limit] is the faintest magnitude shown; null shows everything. */
        fun opacity(limit: Double?): Double =
            if (limit == null) {
                1.0
            } else {
                ((limit - HIDDEN_LIMIT) / (FULL_LIMIT - HIDDEN_LIMIT)).coerceIn(0.0, 1.0)
            }
    }
}
