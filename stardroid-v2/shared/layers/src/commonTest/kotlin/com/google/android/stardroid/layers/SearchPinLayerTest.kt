/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.PointPrimitive
import com.google.android.stardroid.render.api.PointVertices
import com.google.android.stardroid.render.api.Rgba
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.PinnedExtent
import com.google.android.stardroid.settings.PinnedObject
import com.google.android.stardroid.settings.SkyPreset
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SearchPinLayerTest {
    private val strings = FakeLayerStrings()
    private val layer =
        SearchPinLayer(
            flowOf(null),
            flowOf(null),
            flowOf(null),
            flowOf(true),
            flowOf(FakeLayerStrings()),
        )
    private val faint = PinnedObject(Vector3(1.0, 0.0, 0.0), "Faint", magnitude = 7.0)

    @Test
    fun `a searched star past the limit is drawn at full strength with its label`() {
        val scene = layer.sceneFor(faint, limit = 4.0, starColors = true, strings)

        val star = scene.points.first().appearance as PointAppearance.Fixed
        assertThat(star.sizeDp).isEqualTo(StellarRamps.starSizeDp(4.0).toDouble())
        val label = scene.labels.single()
        assertThat(label.text).isEqualTo("Faint (too faint)")
        // Exempt from the zoom-dependent label gate, so the name shows however far out.
        assertThat(label.magnitudeForThresholding).isNull()
    }

    @Test
    fun `the pin star carries no magnitude so no backend can fade it`() {
        val scene = layer.sceneFor(faint, limit = 4.0, starColors = true, strings)

        val vertices = PointVertices.build(scene.points)
        assertThat(vertices.data[8]).isEqualTo(PointVertices.NO_MAGNITUDE)
    }

    private fun fixedOf(scene: LayerScene) =
        scene.points.single().appearance as PointAppearance.Fixed

    /** The Stars layer's bake of a star, read back from its vertex: r, g, b, a at 3..6. */
    private fun stellarBake(
        magnitude: Double,
        colorIndex: Double?,
    ): Rgba {
        val star = PointPrimitive(faint.direction, PointAppearance.Stellar(magnitude, colorIndex))
        val data = PointVertices.build(listOf(star)).data
        return Rgba(data[3], data[4], data[5], data[6])
    }

    @Test
    fun `a visible pinned star is drawn as the Stars layer draws it`() {
        val vega = faint.copy(magnitude = 0.0, colorIndex = 0.0)
        val fixed = fixedOf(layer.sceneFor(vega, limit = 4.5, starColors = true, strings))
        assertThat(fixed.sizeDp).isEqualTo(StellarRamps.starSizeDp(0.0).toDouble())
        assertThat(fixed.color).isEqualTo(stellarBake(0.0, 0.0))
    }

    @Test
    fun `a hidden pinned star is held at the limit`() {
        val fixed = fixedOf(layer.sceneFor(faint, limit = 4.5, starColors = true, strings))
        assertThat(fixed.sizeDp).isEqualTo(StellarRamps.starSizeDp(4.5).toDouble())
        assertThat(fixed.color).isEqualTo(stellarBake(4.5, null))
    }

    @Test
    fun `with star colours off the pin is untinted`() {
        val red = faint.copy(magnitude = 0.0, colorIndex = 1.85)
        val fixed = fixedOf(layer.sceneFor(red, limit = 4.5, starColors = false, strings))
        assertThat(fixed.color).isEqualTo(stellarBake(0.0, null))
    }

    @Test
    fun `a searched star within the limit gets a point but no label`() {
        val scene =
            layer.sceneFor(
                faint.copy(magnitude = 3.0),
                limit = 4.0,
                starColors = true,
                strings,
            )
        assertThat(scene.points).hasSize(1)
        assertThat(scene.labels).isEmpty()
    }

    @Test
    fun `a star the zoom reveals loses its too-faint label`() =
        runTest {
            val fake = FakeSettings()
            fake.faintestStarState.value = 4.0
            fake.zoomRevealsState.value = true
            val sky = SkySettings(fake)
            val zoomLayer =
                SearchPinLayer(
                    flowOf(faint.copy(magnitude = 5.0)),
                    sky.effectiveLimit,
                    flowOf(null),
                    flowOf(true),
                    flowOf(FakeLayerStrings()),
                )
            // 45 deg: limit 4.0, so the star is hidden and pinned.
            sky.reportFov(45.0)
            assertThat(zoomLayer.scenes().first().points).hasSize(1)
            assertThat(zoomLayer.scenes().first().labels).hasSize(1)
            // 3 deg: limit 5.5, so the Stars layer draws it; the pin stays but loses its label.
            sky.reportFov(3.0)
            val scene = zoomLayer.scenes().first()
            assertThat(scene.points).hasSize(1)
            assertThat(scene.labels).isEmpty()
        }

    @Test
    fun `a limit change that leaves the scene as it was emits nothing new`() =
        runTest {
            // The zoom bonus changes the limit every pinch frame; with no pin the scene is empty.
            val limit = MutableStateFlow<Double?>(4.0)
            val idle =
                SearchPinLayer(flowOf(null), limit, flowOf(null), flowOf(true), flowOf(strings))
            val scenes = mutableListOf<LayerScene>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                idle.scenes().toList(scenes)
            }
            limit.value = 4.5
            limit.value = 5.0
            assertThat(scenes).hasSize(1)
        }

    @Test
    fun `a star the horizon dims past the limit is labelled too faint`() {
        // Rasalhague under a 2.2 limit: on the horizon, dimming takes 1.5 off the limit there,
        // so the Stars layer drops its name and the pin must say why.
        val rasalhague = faint.copy(magnitude = 2.08)

        fun labels(zenith: Vector3?) =
            layer.sceneFor(
                rasalhague,
                2.2,
                starColors = true,
                strings,
                horizonZenith = zenith,
            ).labels
        assertThat(labels(zenith = Vector3.UNIT_Z)).hasSize(1)
        // Overhead, or with dimming off, the Stars layer names it and the pin adds nothing.
        assertThat(labels(zenith = Vector3.UNIT_X)).isEmpty()
        assertThat(labels(zenith = null)).isEmpty()
    }

    @Test
    fun `nothing is drawn with no search or no limit`() {
        assertThat(layer.sceneFor(null, limit = 4.0, starColors = true, strings).points).isEmpty()
        assertThat(layer.sceneFor(faint, limit = null, starColors = true, strings).points).isEmpty()
    }

    private val milkyWay =
        PinnedExtent(
            CelestialObjectId("dso/milky_way"),
            "Milky Way",
            Extent.Band(RaDec(192.859, 27.128), 10.0),
        )

    private fun bandLayer(
        extent: Flow<PinnedExtent?>,
        limit: Double? = null,
    ) = SearchPinLayer(
        flowOf(null),
        flowOf(limit),
        flowOf(null),
        flowOf(true),
        flowOf(strings),
        extent,
    )

    private fun TestScope.collect(layer: SearchPinLayer): List<LayerScene> {
        val scenes = mutableListOf<LayerScene>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            layer.scenes().toList(scenes)
        }
        return scenes
    }

    @Test
    fun `a pinned band is drawn with the Milky Way's mesh below the grid`() =
        runTest {
            // A city limit, at which the layer itself has faded out.
            val scene =
                bandLayer(flowOf(milkyWay), limit = SkyPreset.CITY.magnitude).scenes().first()

            val patch = scene.patches.single()
            assertThat(patch.mesh === MilkyWayBand.mesh).isTrue()
            assertThat(patch.image).isEqualTo(MilkyWayBand.IMAGE)
            assertThat(patch.tint).isEqualTo(SkyColors.MILKY_WAY_HIGHLIGHT)
            // The ring is gone in AR too, so the highlight must not be.
            assertThat(patch.drawOverCamera).isTrue()
            assertThat(scene.depth).isEqualTo(MilkyWayLayer.DEPTH)
            assertThat(scene.depth).isLessThan(GridLayer(flowOf(strings)).depth)
            assertThat(scene.points).isEmpty()
            assertThat(scene.labels).isEmpty()
        }

    @Test
    fun `a pinned band is drawn with no limit set`() =
        runTest {
            assertThat(bandLayer(flowOf(milkyWay)).scenes().first().patches).hasSize(1)
        }

    @Test
    fun `the band redraws at no more than 20 Hz`() =
        runTest {
            val scenes = collect(bandLayer(flowOf(milkyWay)))

            advanceTimeBy(1.seconds + 1.milliseconds)

            // At most 21 emissions, one every 50 ms from t = 0 to 1000 ms: exactly 20 Hz.
            assertThat(scenes.size).isLessThan(22)
        }

    @Test
    fun `the band pulses between full strength and the minimum`() =
        runTest {
            val scenes = collect(bandLayer(flowOf(milkyWay)))

            advanceTimeBy(SearchPinLayer.PULSE_PERIOD + 1.milliseconds)

            val opacities = scenes.map { it.patches.single().opacity }
            assertThat(opacities.max()).isWithin(1e-9).of(1.0)
            assertThat(opacities.min()).isWithin(1e-9).of(SearchPinLayer.PULSE_MIN_OPACITY)
            assertThat(opacities.last()).isWithin(1e-9).of(opacities.first())
        }

    @Test
    fun `clearing the band removes it and stops the ticker`() =
        runTest {
            val pin = MutableStateFlow<PinnedExtent?>(null)
            val scenes = collect(bandLayer(pin))
            advanceTimeBy(1.seconds)
            // No pin, no ticker.
            assertThat(scenes).hasSize(1)

            pin.value = milkyWay
            advanceTimeBy(1.seconds)
            pin.value = null
            val count = scenes.size
            advanceTimeBy(10.seconds)

            assertThat(scenes.last().patches).isEmpty()
            assertThat(scenes).hasSize(count)
        }

    @Test
    fun `a searched deep-sky object past the limit is drawn as an icon with its label`() {
        val galaxy =
            PinnedObject(
                Vector3(1.0, 0.0, 0.0),
                "Faint Galaxy",
                magnitude = 11.0,
                layerKind = LayerKind.DEEP_SKY,
                type = TypeCode("galaxy.spiral"),
            )
        val scene = layer.sceneFor(galaxy, limit = 4.0, starColors = true, strings)

        val icon = scene.points.first().appearance as PointAppearance.Icon
        // No magnitude, so the renderer never fades it.
        assertThat(icon.magnitude).isNull()
        assertThat(scene.labels.single().text).isEqualTo("Faint Galaxy (too faint)")
        assertThat(scene.labels.single().skyLimitMagnitude).isNull()
    }

    @Test
    fun `a bright deep-sky object gets a point but no label`() {
        val galaxy =
            PinnedObject(
                Vector3(1.0, 0.0, 0.0),
                "M31",
                magnitude = 3.0,
                layerKind = LayerKind.DEEP_SKY,
                type = TypeCode("galaxy.spiral"),
            )
        val scene = layer.sceneFor(galaxy, limit = 4.0, starColors = true, strings)
        assertThat(scene.points).hasSize(1)
        assertThat(scene.labels).isEmpty()
    }
}
