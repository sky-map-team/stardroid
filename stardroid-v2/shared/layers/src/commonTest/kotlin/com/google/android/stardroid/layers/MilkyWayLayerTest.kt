/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.ObjectInfo
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.math.equatorialToGalactic
import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.SkyPatchMesh
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MilkyWayLayerTest {
    private val mesh = MilkyWayBand.mesh

    private fun direction(
        column: Int,
        row: Int,
    ): Vector3 {
        val at = (row * COLUMNS + column) * SkyPatchMesh.FLOATS_PER_VERTEX
        return Vector3(
            mesh.vertices[at].toDouble(),
            mesh.vertices[at + 1].toDouble(),
            mesh.vertices[at + 2].toDouble(),
        )
    }

    private fun uv(
        column: Int,
        row: Int,
    ): Pair<Float, Float> {
        val at = (row * COLUMNS + column) * SkyPatchMesh.FLOATS_PER_VERTEX
        return mesh.vertices[at + 3] to mesh.vertices[at + 4]
    }

    @Test
    fun theMeshIs72By14CellsWithEveryIndexInBounds() {
        assertThat(mesh.vertexCount).isEqualTo(COLUMNS * ROWS)
        assertThat(mesh.indices.size).isEqualTo(72 * 14 * 6)
        assertThat(mesh.indices.min()).isEqualTo(0)
        assertThat(mesh.indices.max()).isEqualTo(mesh.vertexCount - 1)
    }

    @Test
    fun noTriangleWrapsAcrossTheTextureSeam() {
        for (triangle in mesh.indices.toList().chunked(3)) {
            val us = triangle.map { mesh.vertices[it * SkyPatchMesh.FLOATS_PER_VERTEX + 3] }
            assertThat((us.max() - us.min()).toDouble()).isLessThan(0.02)
        }
    }

    @Test
    fun theSeamVerticesShareADirectionButNotAU() {
        for (row in 0 until ROWS) {
            assertThat(direction(0, row)).isEqualTo(direction(72, row))
            assertThat(uv(0, row).first).isEqualTo(0f)
            assertThat(uv(72, row).first).isEqualTo(1f)
        }
    }

    @Test
    fun theGalacticCentreLandsBesideSagittariusAStar() {
        val sgrAStar = RaDec(266.41684, -29.00781).toGeocentricVector()
        assertThat(uv(0, EQUATOR_ROW)).isEqualTo(0f to 0.5f)
        assertThat(direction(0, EQUATOR_ROW) dot sgrAStar).isGreaterThan(COS_0_1_DEG)
    }

    // A mesh mirrored in longitude would put this point at l = 270°.
    @Test
    fun longitudeIncreasesWithU() {
        // l = 90°, b = 0°, in Cygnus.
        val l90 = RaDec(318.004, 48.330).toGeocentricVector()
        assertThat(uv(18, EQUATOR_ROW).first).isEqualTo(0.25f)
        assertThat(direction(18, EQUATOR_ROW) dot l90).isGreaterThan(COS_0_1_DEG)
    }

    @Test
    fun vRunsFromTheNorthEdgeToTheSouthEdge() {
        val northPole = RaDec(192.85948, 27.12825).toGeocentricVector()
        assertThat(uv(0, 0).second).isEqualTo(0f)
        assertThat(uv(0, ROWS - 1).second).isEqualTo(1f)
        // sin(+35°) and sin(−35°).
        assertThat(abs((direction(0, 0) dot northPole) - 0.5736)).isLessThan(1e-3)
        assertThat(abs((direction(0, ROWS - 1) dot northPole) + 0.5736)).isLessThan(1e-3)
    }

    @Test
    fun opacityRampsFromLimit4To6() {
        assertThat(MilkyWayLayer.opacity(3.9)).isEqualTo(0.0)
        assertThat(MilkyWayLayer.opacity(4.0)).isEqualTo(0.0)
        assertThat(MilkyWayLayer.opacity(5.0)).isEqualTo(0.5)
        assertThat(MilkyWayLayer.opacity(6.0)).isEqualTo(1.0)
        assertThat(MilkyWayLayer.opacity(7.0)).isEqualTo(1.0)
        assertThat(MilkyWayLayer.opacity(null)).isEqualTo(1.0)
    }

    @Test
    fun theSceneIsOnePatchBelowTheGridAndNotOverTheCamera() =
        runTest {
            val scenes = ArrayList<LayerScene>()
            layer(flowOf(5.0)).scenes().toList(scenes)

            val scene = scenes.single()
            assertThat(scene.depth).isLessThan(0)
            val patch = scene.patches.single()
            assertThat(patch.mesh === mesh).isTrue()
            assertThat(patch.image).isEqualTo(ImageRef("sky/milky_way_band"))
            assertThat(patch.opacity).isEqualTo(0.5)
            assertThat(patch.drawOverCamera).isFalse()
        }

    @Test
    fun theBandIsNamedAtFourPointsOnTheGalacticEquator() =
        runTest {
            val labels = layer(flowOf(5.0)).scenes().first().labels

            assertThat(labels.map { it.text }.distinct()).containsExactly("Milky Way")
            assertThat(labels.all { !it.drawOverCamera }).isTrue()
            val where = labels.map { equatorialToGalactic(RaDec.fromGeocentricVector(it.pos)) }
            assertThat(where.map { (it.lDeg * 10).roundToInt() })
                .containsExactly(30, 650, 1535, 2810)
                .inOrder()
            assertThat(where.all { abs(it.bDeg) < 1e-6 }).isTrue()
        }

    @Test
    fun theNamesFadeWithTheBand() =
        runTest {
            suspend fun alphas(limit: Double) =
                layer(flowOf(limit)).scenes().first().labels.map { it.style.color.a }.distinct()

            assertThat(alphas(5.0)).containsExactly(SkyColors.DEEP_SKY_LABEL.a * 0.5f)
            assertThat(alphas(6.0)).containsExactly(SkyColors.DEEP_SKY_LABEL.a)
            assertThat(alphas(4.0)).isEmpty()
        }

    @Test
    fun aCatalogWithoutTheNameStillDrawsTheBand() =
        runTest {
            val scene =
                MilkyWayLayer(flowOf(5.0), FakeCatalogRepository(), flowOf(LocaleSpec("en")))
                    .scenes()
                    .first()

            assertThat(scene.labels).isEmpty()
            assertThat(scene.patches.size).isEqualTo(1)
        }

    private fun layer(limit: Flow<Double?>): MilkyWayLayer {
        val catalog = FakeCatalogRepository()
        catalog.infoById[MilkyWayBand.OBJECT_ID] = milkyWayInfo()
        return MilkyWayLayer(limit, catalog, flowOf(LocaleSpec("en")))
    }

    private fun milkyWayInfo() =
        ObjectInfo(
            id = MilkyWayBand.OBJECT_ID,
            name = "Milky Way",
            type = TypeCode("galaxy.spiral"),
            position = null,
            parent = null,
            magnitude = null,
            description = null,
            funFact = null,
            distance = null,
            size = null,
            mass = null,
            spectralClass = null,
            imageRef = null,
            imageCredit = null,
            searchSubtext = null,
        )

    @Test
    fun aNewSceneOnlyWhenTheOpacityChangesAndAlwaysWithTheSameMesh() =
        runTest(UnconfinedTestDispatcher()) {
            val limit = MutableStateFlow<Double?>(2.0)
            val scenes = ArrayList<LayerScene>()
            val job = launch { layer(limit).scenes().toList(scenes) }

            limit.value = 3.0
            limit.value = 5.0
            limit.value = null

            assertThat(scenes.map { it.patches.single().opacity })
                .containsExactly(0.0, 0.5, 1.0)
                .inOrder()
            assertThat(scenes.all { it.patches.single().mesh === mesh }).isTrue()
            job.cancel()
        }

    private companion object {
        const val COLUMNS = 73
        const val ROWS = 15
        const val EQUATOR_ROW = 7
        const val COS_0_1_DEG = 0.9999985
    }
}
