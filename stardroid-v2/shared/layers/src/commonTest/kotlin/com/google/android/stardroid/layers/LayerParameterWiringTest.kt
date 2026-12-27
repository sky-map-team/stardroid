/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.layers

import com.google.android.stardroid.astronomy.MeeusEphemeris
import com.google.android.stardroid.astronomy.SkyModel
import com.google.android.stardroid.astronomy.SkyTime
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.catalog.CatalogObject
import com.google.android.stardroid.catalog.CelestialObjectId
import com.google.android.stardroid.catalog.Extent
import com.google.android.stardroid.catalog.LayerKind
import com.google.android.stardroid.catalog.LocaleSpec
import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.data.satellites.ElementFreshness
import com.google.android.stardroid.data.satellites.SatelliteElements
import com.google.android.stardroid.math.LatLong
import com.google.android.stardroid.math.RaDec
import com.google.android.stardroid.render.api.ImageRef
import com.google.android.stardroid.render.api.PointAppearance
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.PinnedExtent
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.testing.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test

/**
 * The path a parameter actually travels: stored preference → [LayerRegistry] → the layer → the
 * primitive it submits.
 *
 * This exists because that seam broke silently. `LayerRegistry.create` took the disc-size flow
 * with a default so existing callers kept compiling, and the one real caller was never updated —
 * so the sheet wrote the user's choice to DataStore and the layer read a constant. Everything
 * compiled, every unit test passed, and the setting did nothing. Tests that hand the mode
 * straight to the layer cannot see that; this one starts from [Settings] instead.
 *
 * D91 has since closed that hole structurally — the registry takes `Settings` and the layer
 * reads its own parameter — so this test now guards the shape rather than a live bug.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LayerParameterWiringTest {
    private val time = Instant.parse("2026-08-14T22:00:00Z")
    private val london = LatLong(51.5, -0.13)

    private fun registryOver(
        settings: FakeSettings,
        catalog: FakeCatalogRepository = FakeCatalogRepository(),
        skySettings: SkySettings = SkySettings(settings),
        milkyWayEnabled: Boolean = false,
    ) = LayerRegistry.create(
        catalog = catalog,
        locale = flowOf(LocaleSpec("en")),
        strings = flowOf(FakeLayerStrings()),
        clock = MutableStateFlow(time),
        skyClock = MutableStateFlow(SkyTime(time)),
        location = MutableStateFlow(london),
        ephemeris = MeeusEphemeris,
        settings = settings,
        skySettings = skySettings,
        satelliteElements =
            flowOf(
                SatelliteElements(emptyList(), ElementFreshness.ABSENT, null, null),
            ),
        satellitesEnabled = false,
        milkyWayEnabled = milkyWayEnabled,
    )

    private suspend fun jupiterSizeFrom(settings: FakeSettings): Double {
        val layer =
            registryOver(settings).layers.single { it.id == SolarSystemLayer.LAYER_ID }
        return layer
            .scenes()
            .first()
            .images
            .single { it.image == ImageRef("planet/jupiter") }
            .angularSizeDeg
    }

    @Test
    fun `the Milky Way layer is registered only when its experiment is on`() {
        fun ids(milkyWayEnabled: Boolean) =
            registryOver(FakeSettings(), milkyWayEnabled = milkyWayEnabled).layers.map { it.id }

        assertThat(ids(true)).contains(MilkyWayLayer.LAYER_ID)
        assertThat(ids(false)).doesNotContain(MilkyWayLayer.LAYER_ID)
    }

    @Test
    fun `the sky limit reaches the Milky Way layer`() =
        runTest {
            val settings = FakeSettings()
            val skySettings = SkySettings(settings)
            skySettings.commit(5.0)

            val layer =
                registryOver(settings, skySettings = skySettings, milkyWayEnabled = true)
                    .layers
                    .single { it.id == MilkyWayLayer.LAYER_ID }

            assertThat(layer.scenes().first().patches.single().opacity).isEqualTo(0.5)
        }

    @Test
    fun `a stored choice reaches the primitives the layer submits`() =
        runTest {
            val settings = FakeSettings()
            settings.setLayerParameter(
                SolarSystemLayer.LAYER_ID,
                LayerParameter.DISC_SIZE,
                LayerParameter.DISC_SIZE_TRUE,
            )

            // True scale: Jupiter's real disc, tens of arcseconds.
            assertThat(jupiterSizeFrom(settings)).isLessThan(0.02)

            settings.setLayerParameter(
                SolarSystemLayer.LAYER_ID,
                LayerParameter.DISC_SIZE,
                LayerParameter.DISC_SIZE_GLYPHS,
            )
            // Glyphs: the compressed physical size, hundreds of times larger than the truth.
            assertThat(jupiterSizeFrom(settings)).isWithin(0.1).of(2.05)
        }

    @Test
    fun `the star colours setting reaches the stars the layer submits`() =
        runTest {
            val settings = FakeSettings()
            val catalog = FakeCatalogRepository()
            catalog.objectsByKind.getValue(LayerKind.STARS).value =
                listOf(
                    CatalogObject(
                        id = CelestialObjectId("star/betelgeuse"),
                        layerKind = LayerKind.STARS,
                        type = TypeCode("star"),
                        position = RaDec(88.8, 7.4),
                        magnitude = 0.45,
                        colorIndex = 1.85,
                        name = "Betelgeuse",
                        nameIsPrimary = true,
                        searchFovDeg = null,
                    ),
                )
            val stars =
                registryOver(settings, catalog).layers.single {
                    it.id == CatalogLayers.STARS_LAYER_ID
                }

            suspend fun colorIndex() =
                (stars.scenes().first().points.single().appearance as PointAppearance.Stellar)
                    .colorIndex

            assertThat(colorIndex()).isEqualTo(1.85)
            settings.setStarColors(false)
            assertThat(colorIndex()).isNull()
        }

    @Test
    fun `with nothing stored the layer gets the declared default`() =
        runTest {
            val settings = FakeSettings()
            val size = jupiterSizeFrom(settings)
            val expected =
                when (LayerParameter.DISC_SIZE_PARAMETER.defaultOption) {
                    LayerParameter.DISC_SIZE_GLYPHS -> 2.05
                    else -> 0.0087
                }
            assertThat(size).isWithin(expected * 0.1).of(expected)
        }

    @Test
    fun `a pinned band reaches the search pin layer`() =
        runTest {
            val settings = FakeSettings()
            val sky = SkySettings(settings)
            sky.searchPin.pin(
                null,
                extent =
                    PinnedExtent(
                        CelestialObjectId("dso/milky_way"),
                        "Milky Way",
                        Extent.Band(RaDec(192.859, 27.128), 10.0),
                    ),
            )
            val layer =
                registryOver(settings, skySettings = sky).layers.single {
                    it.id == SearchPinLayer.LAYER_ID
                }

            assertThat(layer.scenes().first().patches).hasSize(1)
        }

    @Test
    fun `a pinned planet is judged by the zoomed limit the map draws`() =
        runTest {
            val settings = FakeSettings()
            settings.faintestStarState.value = 4.5
            settings.zoomRevealsState.value = true
            // Uranus is low here, so dimming would mark it on its own; the test below covers that.
            settings.dimTowardHorizonState.value = false
            val sky = SkySettings(settings)
            // Zoomed in: the effective limit passes Uranus (about 5.7), the raw 4.5 does not.
            sky.reportFov(3.0)
            sky.searchPin.pin(null, SolarSystemBody.URANUS)
            val layer =
                registryOver(settings, skySettings = sky).layers.single {
                    it.id == SolarSystemLayer.LAYER_ID
                }

            val labels = layer.scenes().first().labels.map { it.text }

            assertThat(labels.filter { it.startsWith("URANUS") }).isNotEmpty()
            assertThat(labels.none { it.contains("too faint") }).isTrue()
        }

    @Test
    fun `a pinned planet is judged by the limit horizon dimming lowers`() =
        runTest {
            suspend fun labelsWith(dimming: Boolean): List<String> {
                val settings = FakeSettings()
                settings.faintestStarState.value = 6.0
                settings.dimTowardHorizonState.value = dimming
                val sky = SkySettings(settings)
                sky.searchPin.pin(null, SolarSystemBody.URANUS)
                val layer =
                    registryOver(settings, skySettings = sky).layers.single {
                        it.id == SolarSystemLayer.LAYER_ID
                    }
                val labels = layer.scenes().first().labels.map { it.text }
                return labels.filter { it.startsWith("URANUS") }
            }
            // Uranus (about 5.7) is within 6.0, but below the horizon here, where dimming takes
            // 1.5 off the limit.
            val uranus = MeeusEphemeris.topocentricPosition(SolarSystemBody.URANUS, time, london)
            val up = SkyModel.localFrame(time, london).up
            assertThat(uranus.toGeocentricVector() dot up).isLessThan(0.0)
            assertThat(labelsWith(dimming = true).single()).contains("too faint")
            assertThat("too faint" in labelsWith(dimming = false).single()).isFalse()
        }

    @Test
    fun `the layer declares the parameter the sheet renders`() {
        val layer =
            registryOver(FakeSettings()).layers.single { it.id == SolarSystemLayer.LAYER_ID }
        assertThat(layer.parameters).containsExactly(
            LayerParameter.DISC_SIZE_PARAMETER,
            LayerParameter.ECLIPSE_ALERTS_PARAMETER,
        )
        // D91: the sheet's static list and the live instance's are one declaration, so a
        // parameter cannot exist for the UI without existing for the layer that serves it.
        // containsAtLeast, not containsExactly: other layers declare parameters too now (the
        // satellite layer's pass-alert toggle). What D91 requires is that this layer's static and
        // live declarations are the same objects, not that it is the only layer with any.
        assertThat(LayerRegistry.PARAMETERS)
            .containsAtLeastElementsIn(layer.parameters.map { SolarSystemLayer.LAYER_ID to it })
        // Every option the sheet can offer is one the layer will accept.
        assertThat(LayerParameter.DISC_SIZE_PARAMETER.options)
            .containsExactly(
                LayerParameter.DISC_SIZE_TRUE,
                LayerParameter.DISC_SIZE_GLYPHS,
                LayerParameter.DISC_SIZE_AUTO,
            )
    }
}
