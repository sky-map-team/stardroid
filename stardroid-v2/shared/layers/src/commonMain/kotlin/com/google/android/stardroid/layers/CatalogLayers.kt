/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.catalog.CatalogObject
import com.google.android.stardroid.catalog.CatalogRepository
import com.google.android.stardroid.catalog.Figure
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.render.api.DeepSkyVisibility
import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.LabelDeclutterer
import com.google.android.stardroid.render.api.LabelPrimitive
import com.google.android.stardroid.render.api.LabelSize
import com.google.android.stardroid.render.api.LabelStyle
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.LinePrimitive
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.Rgba
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

/**
 * The three catalog-backed layer instances and their [PrimitiveMapping] policies
 * (layers-and-app.md). Colors come from the [SkyColors] palette (D40) and are layer policy,
 * applied at mapping time, because the DB stores semantics only (D12) — v1 baked them into the
 * generated catalogs (`StellarAsciiProtoWriter`, `DeepSkyObjectAsciiProtoWriter`,
 * `constellations.ascii`).
 */
object CatalogLayers {
    val STARS_LAYER_ID = LayerId("catalog/stars")
    val DEEP_SKY_LAYER_ID = LayerId("catalog/deep_sky")
    val CONSTELLATIONS_LAYER_ID = LayerId("catalog/constellations")

    // v1 depth table: constellations 10, deep-sky 20, stars 30.
    private const val CONSTELLATIONS_DEPTH = 10
    private const val DEEP_SKY_DEPTH = 20
    private const val STARS_DEPTH = 30

    private const val CONSTELLATION_LINE_WIDTH_DP = 1.5

    /** The v1 icons are 40 px bitmaps authored for ~2x density: 20 dp on screen. */
    internal const val DSO_ICON_SIZE_DP = 20.0

    /**
     * All three catalog layers, wired to [catalog] and re-emitting on [locale] change. Stars are
     * tinted by B−V while [starColors] is true (sky-legibility.md §3).
     */
    fun create(
        catalog: CatalogRepository,
        locale: Flow<LocaleSpec>,
        starColors: Flow<Boolean>,
    ): List<CatalogLayer> =
        listOf(
            CatalogLayer(
                id = STARS_LAYER_ID,
                depth = STARS_DEPTH,
                kind = LayerKind.STARS,
                catalog = catalog,
                locale = locale,
                mapping = starColors.map { StarsMapping(colors = it) },
            ),
            CatalogLayer(
                id = DEEP_SKY_LAYER_ID,
                depth = DEEP_SKY_DEPTH,
                kind = LayerKind.DEEP_SKY,
                catalog = catalog,
                locale = locale,
                mapping = flowOf(DeepSkyMapping),
            ),
            CatalogLayer(
                id = CONSTELLATIONS_LAYER_ID,
                depth = CONSTELLATIONS_DEPTH,
                kind = LayerKind.CONSTELLATIONS,
                catalog = catalog,
                locale = locale,
                mapping = flowOf(ConstellationsMapping),
            ),
        )

    /**
     * Stars: one stellar point per object (D12 styling in the backend), labels for named ones.
     * Without [colors] the B−V index is withheld, so the backend draws every star white.
     */
    internal data class StarsMapping(
        val colors: Boolean = true,
    ) : PrimitiveMapping {
        override fun toScene(
            depth: Int,
            objects: List<CatalogObject>,
            figures: List<Figure>,
        ): LayerScene {
            val points =
                objects.map {
                    PointPrimitive(
                        it.position.toGeocentricVector(),
                        PointAppearance.Stellar(
                            // The rare magnitude-less star renders at the faint floor, not
                            // maximally bright.
                            magnitude = it.magnitude ?: FAINT_MAGNITUDE_FALLBACK,
                            colorIndex = it.colorIndex.takeIf { colors },
                        ),
                    )
                }
            val labels =
                objects.mapNotNull { obj ->
                    label(
                        obj,
                        LabelSize.STANDARD,
                        SkyColors.STAR_LABEL,
                        fovMagnitude = obj.magnitude,
                        skyLimitMagnitude = obj.magnitude,
                    )
                }
            return LayerScene(depth = depth, points = points, labels = labels)
        }
    }

    /** Deep sky: one Lens-Blue-tinted type icon per object (render-API addendum, D40 colors). */
    internal object DeepSkyMapping : PrimitiveMapping {
        override fun toScene(
            depth: Int,
            objects: List<CatalogObject>,
            figures: List<Figure>,
        ): LayerScene {
            val points =
                objects.map {
                    PointPrimitive(
                        it.position.toGeocentricVector(),
                        PointAppearance.Icon(
                            iconFor(it.type),
                            DSO_ICON_SIZE_DP,
                            tint = SkyColors.DEEP_SKY_ICON,
                            magnitude = effectiveMagnitude(it),
                        ),
                    )
                }
            val labels =
                objects.mapNotNull { obj ->
                    label(
                        obj,
                        LabelSize.MINOR,
                        SkyColors.DEEP_SKY_LABEL,
                        skyLimitMagnitude = effectiveMagnitude(obj),
                        // Past the type icon's lower half.
                        offsetDp = DSO_ICON_SIZE_DP / 2 + 2.0,
                    )
                }
            return LayerScene(depth = depth, points = points, labels = labels)
        }
    }

    /** Constellations: figure polylines plus a name label at each constellation's position. */
    internal object ConstellationsMapping : PrimitiveMapping {
        override val usesFigures: Boolean = true

        override fun toScene(
            depth: Int,
            objects: List<CatalogObject>,
            figures: List<Figure>,
        ): LayerScene {
            val lines =
                figures.flatMap { figure ->
                    figure.strokes.map { stroke ->
                        LinePrimitive(
                            stroke.map { it.toGeocentricVector() },
                            SkyColors.CONSTELLATION_LINE,
                            CONSTELLATION_LINE_WIDTH_DP,
                        )
                    }
                }
            val labels =
                objects.mapNotNull { obj ->
                    label(obj, LabelSize.STANDARD, SkyColors.CONSTELLATION_LABEL)
                }
            return LayerScene(depth = depth, lines = lines, labels = labels)
        }
    }

    /**
     * Maps a hierarchical [TypeCode] to its marker icon by walking **up** the type hierarchy
     * (catalog-and-schema.md): unknown subtypes — including ones from future downloaded packs —
     * inherit their nearest known ancestor's icon; unknown roots fall back to [ICON_OTHER].
     * These refs are resolved to bitmaps by the app's asset-backed image loader.
     */
    internal fun iconFor(type: TypeCode): ImageRef {
        var path = type.path
        while (path.isNotEmpty()) {
            DSO_ICONS_BY_TYPE[path]?.let { return it }
            path = path.substringBeforeLast('.', missingDelimiterValue = "")
        }
        return ICON_OTHER
    }

    private val ICON_OTHER = ImageRef("icon/other")

    /** v1 `getDrawableForShape`, keyed by v2 type codes instead of proto shapes. */
    private val DSO_ICONS_BY_TYPE =
        mapOf(
            "galaxy" to ImageRef("icon/galaxy"),
            "cluster.open" to ImageRef("icon/open_cluster"),
            "cluster.globular" to ImageRef("icon/globular_cluster"),
            "cluster" to ImageRef("icon/open_cluster"),
            "nebula.planetary" to ImageRef("icon/planetary_nebula"),
            "nebula.supernova_remnant" to ImageRef("icon/supernova_remnant"),
            "nebula" to ImageRef("icon/diffuse_nebula"),
            // New in the D62 icon set: previously these three objects fell through to
            // ICON_OTHER for want of a glyph.
            "asterism" to ImageRef("icon/asterism"),
            "star_cloud" to ImageRef("icon/asterism"),
        )

    /**
     * Whether the map names [obj] when the zoom's label cutoff is [fovMagnitudeLimit], setting
     * aside the sky limit and decluttering. Only star labels have the zoom gate.
     */
    fun isLabeled(
        obj: CatalogObject,
        fovMagnitudeLimit: Double,
    ): Boolean =
        hasLabelName(obj) &&
            (
                obj.layerKind != LayerKind.STARS ||
                    LabelDeclutterer.passesMagnitude(obj.magnitude, fovMagnitudeLimit)
            )

    private fun hasLabelName(obj: CatalogObject): Boolean =
        obj.name.isNotEmpty() && obj.nameIsPrimary

    /**
     * Unnamed objects get no label, and so do objects whose best name is a secondary
     * designation ("Alpha Cygni" — searchable, but not label-worthy); the declutterer ranks
     * the rest by [labelPriority].
     *
     * Stars pass both gates: the zoom-dependent [fovMagnitude] one, being ~10^5 of them, and the
     * [skyLimitMagnitude] one. A deep-sky label passes only the sky gate, and the declutterer
     * only resolves overlap, by [labelPriority].
     */
    private fun label(
        obj: CatalogObject,
        size: LabelSize,
        color: Rgba,
        fovMagnitude: Double? = null,
        skyLimitMagnitude: Double? = null,
        offsetDp: Double = LabelStyle.DEFAULT_OFFSET_DP,
    ): LabelPrimitive? {
        if (!hasLabelName(obj)) return null
        return LabelPrimitive(
            pos = obj.position.toGeocentricVector(),
            text = obj.name,
            style = LabelStyle(size, color, offsetDp = offsetDp),
            priority = labelPriority(obj.magnitude),
            magnitudeForThresholding = fovMagnitude,
            skyLimitMagnitude = skyLimitMagnitude,
        )
    }

    /**
     * Decluttering rank: brighter objects win screen-space conflicts. Magnitude −1.5 (Sirius)
     * maps to ~100, magnitude 10 to ~0; magnitude-less objects (constellations) rank mid-band,
     * below every bright star but above faint ones.
     */
    internal fun labelPriority(magnitude: Double?): Int {
        if (magnitude == null) return 50
        return (((10.0 - magnitude) / 11.5) * 100).roundToInt().coerceIn(0, 100)
    }

    private const val FAINT_MAGNITUDE_FALLBACK = 6.0

    private fun effectiveMagnitude(obj: CatalogObject): Double? =
        DeepSkyVisibility.effectiveMagnitude(obj.magnitude, obj.sizeArcmin)
}
