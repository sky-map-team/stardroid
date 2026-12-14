/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.render.api.GroundFrame
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.SceneFrame
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HorizonLayerTest {
    private val strings = MutableStateFlow<LayerStrings>(FakeLayerStrings())

    private fun TestScope.layer() =
        HorizonLayer(
            strings,
            mapContext = UnconfinedTestDispatcher(testScheduler),
        )

    @Test
    fun `scene is the ground-frame horizon - placed by the camera rather than the clock`() =
        runTest {
            val scene = layer().buildScene(FakeLayerStrings())

            assertThat(scene.frame).isEqualTo(SceneFrame.GROUND)
            assertThat(scene.depth).isEqualTo(90)
            val horizon = scene.lines.single()
            // N → E → S → W, closed back at north.
            assertThat(horizon.vertices)
                .containsExactly(
                    GroundFrame.NORTH,
                    GroundFrame.EAST,
                    -GroundFrame.NORTH,
                    -GroundFrame.EAST,
                    GroundFrame.NORTH,
                )
                .inOrder()
            // The horizon reads as one green element (D40): line and labels.
            assertThat(horizon.color).isEqualTo(SkyColors.HORIZON_LINE)
            assertThat(horizon.widthDp).isEqualTo(2.5)

            val byText = scene.labels.associateBy { it.text }
            // Zenith/nadir moved to AltAzGridLayer (#1022): this layer only labels the compass
            // points now.
            assertThat(byText.keys).containsExactly("NORTH", "SOUTH", "EAST", "WEST")
            assertThat(byText.getValue("NORTH").pos).isEqualTo(GroundFrame.NORTH)
            assertThat(byText.getValue("EAST").pos).isEqualTo(GroundFrame.EAST)
            assertThat(byText.getValue("NORTH").style.color).isEqualTo(SkyColors.HORIZON_LABEL)
        }

    @Test
    fun `the layer submits reference geometry only - with no shading of its own`() =
        runTest {
            // The glow that used to hang below the line is now `Ground`, a render-state block the
            // backends shade for themselves. What is left here is the horizon's *position*: a line
            // and four letters. If a gradient ever reappears in this layer, something has gone
            // back to faking shading with geometry.
            val scene = layer().buildScene(FakeLayerStrings())
            assertThat(scene.lines).hasSize(1)
            assertThat(scene.labels).hasSize(4)
            assertThat(scene.points).isEmpty()
            assertThat(scene.images).isEmpty()
        }

    @Test
    fun `the horizon draws in front of the ground - so its line stays legible on top of it`() =
        runTest {
            // The ground is a translucent wash drawn at GROUND_DEPTH, which only works if the
            // horizon furniture comes after it. Nothing about either integer says so on its own,
            // and a layer added deeper than the ground would silently be washed over with no error
            // anywhere, so the invariant is asserted rather than commented.
            assertThat(layer().depth).isGreaterThan(LayerScene.GROUND_DEPTH)
        }

    @Test
    fun `builds once - and again only when the strings change`() =
        runTest {
            val scenes = collectInBackground(layer().scenes())
            assertThat(scenes).hasSize(1)

            strings.value = FakeLayerStrings()
            assertThat(scenes).hasSize(1)

            strings.value = FakeLayerStrings(suffix = "-fr")
            assertThat(scenes).hasSize(2)
        }

    private fun <T> TestScope.collectInBackground(flow: Flow<T>): List<T> {
        val items = mutableListOf<T>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            flow.collect { items += it }
        }
        return items
    }
}
