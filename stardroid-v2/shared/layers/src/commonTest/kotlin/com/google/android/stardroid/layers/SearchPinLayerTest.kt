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
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.render.api.StellarRamps
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.PinnedObject
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class SearchPinLayerTest {
    private val strings = FakeLayerStrings()
    private val layer = SearchPinLayer(flowOf(null), flowOf(null), flowOf(FakeLayerStrings()))
    private val faint = PinnedObject(Vector3(1.0, 0.0, 0.0), "Faint", magnitude = 7.0)

    @Test
    fun `a searched star past the limit is drawn at full strength with its label`() {
        val scene = layer.sceneFor(faint, limit = 4.0, strings)

        val star = scene.points.first().appearance as PointAppearance.Stellar
        assertThat(StellarRamps.magnitudeAlpha(star.magnitude, 4.0)).isEqualTo(1f)
        val label = scene.labels.single()
        assertThat(label.text).isEqualTo("Faint (too faint)")
        // Exempt from the zoom-dependent label gate, so the name shows however far out.
        assertThat(label.magnitudeForThresholding).isNull()
    }

    @Test
    fun `a searched star within the limit is left to the Stars layer`() {
        val scene = layer.sceneFor(faint.copy(magnitude = 3.0), limit = 4.0, strings)
        assertThat(scene.points).isEmpty()
        assertThat(scene.labels).isEmpty()
    }

    @Test
    fun `a star the zoom reveals gets no duplicate pin`() =
        runTest {
            val fake = FakeSettings()
            fake.faintestStarState.value = 4.0
            fake.zoomRevealsState.value = true
            val sky = SkySettings(fake)
            val zoomLayer =
                SearchPinLayer(
                    flowOf(faint.copy(magnitude = 5.0)),
                    sky.effectiveLimit,
                    flowOf(FakeLayerStrings()),
                )
            // 45 deg: limit 4.0, so the star is hidden and pinned.
            sky.reportFov(45.0)
            assertThat(zoomLayer.scenes().first().points).hasSize(1)
            // 3 deg: limit 5.5, so the Stars layer draws it and the pin steps aside.
            sky.reportFov(3.0)
            assertThat(zoomLayer.scenes().first().points).isEmpty()
        }

    @Test
    fun `nothing is drawn with no search or no limit`() {
        assertThat(layer.sceneFor(null, limit = 4.0, strings).points).isEmpty()
        assertThat(layer.sceneFor(faint, limit = null, strings).points).isEmpty()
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
        val scene = layer.sceneFor(galaxy, limit = 4.0, strings)

        val icon = scene.points.first().appearance as PointAppearance.Icon
        // No magnitude, so the renderer never fades it.
        assertThat(icon.magnitude).isNull()
        assertThat(scene.labels.single().text).isEqualTo("Faint Galaxy (too faint)")
        assertThat(scene.labels.single().skyLimitMagnitude).isNull()
    }

    @Test
    fun `a bright deep-sky object is left to its own layer`() {
        val galaxy =
            PinnedObject(
                Vector3(1.0, 0.0, 0.0),
                "M31",
                magnitude = 3.0,
                layerKind = LayerKind.DEEP_SKY,
                type = TypeCode("galaxy.spiral"),
            )
        assertThat(layer.sceneFor(galaxy, limit = 4.0, strings).points).isEmpty()
    }
}
