/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.lifecycle.viewModelScope
import com.google.android.stardroid.astronomy.KeplerianEphemeris
import com.google.android.stardroid.astronomy.SkyTime
import com.google.android.stardroid.astronomy.SolarSystemBody
import com.google.android.stardroid.layers.HorizonLayer
import com.google.android.stardroid.layers.LayerStrings
import com.google.android.stardroid.location.LocationController
import com.google.android.stardroid.math.Matrix3
import com.google.android.stardroid.math.Vector3
import com.google.android.stardroid.render.RenderBinder
import com.google.android.stardroid.render.api.FrameLimit
import com.google.android.stardroid.render.api.LayerId
import com.google.android.stardroid.render.api.LayerScene
import com.google.android.stardroid.render.api.RenderState
import com.google.android.stardroid.render.api.SceneViews
import com.google.android.stardroid.render.api.SkyCamera
import com.google.android.stardroid.render.api.SkyRenderer
import com.google.android.stardroid.render.api.Viewport
import com.google.android.stardroid.sensors.OrientationSource
import com.google.android.stardroid.sensors.SensorPath
import com.google.android.stardroid.sensors.ZeroMagneticDeclinationSource
import com.google.android.stardroid.settings.FakeSettings
import com.google.android.stardroid.settings.SkySettings
import com.google.android.stardroid.testing.assertThat
import com.google.android.stardroid.time.TimeTravelTrip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * #1586: the view model's camera and a real [HorizonLayer] reach a recording renderer through
 * [RenderBinder] from one clock, and every state the renderer could draw is checked. Under the
 * ground anchor the horizon must not move on screen however far time jumps; under the sky anchor
 * it must.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GroundFrameCameraTest {
    private val dispatcher = StandardTestDispatcher()
    private val times = MutableStateFlow(TIME)
    private val trip = MutableStateFlow<TimeTravelTrip?>(null)
    private val settings = FakeSettings()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Records, after every call the renderer could draw from, where the horizon's north point sits
     * in camera space — computed with [SceneViews], the same maths every backend draws with.
     */
    private class NorthPointRenderer : SkyRenderer {
        private var camera: SkyCamera? = null
        private var horizon: LayerScene? = null
        val northInCameraSpace = mutableListOf<Vector3>()

        override fun submit(
            layerId: LayerId,
            scene: LayerScene?,
        ) {
            if (layerId == HorizonLayer.LAYER_ID) horizon = scene
            record()
        }

        override fun setCamera(camera: SkyCamera) {
            this.camera = camera
            record()
        }

        override fun setRenderState(state: RenderState) = Unit

        private fun record() {
            val camera = camera ?: return
            val scene = horizon ?: return
            val view = SceneViews(camera, VIEWPORT, FrameLimit.NONE).forScene(scene) ?: return
            val north = scene.labels.single { it.text == "N" }.pos
            val los = view.camera.lineOfSight
            val up = view.camera.up
            northInCameraSpace += Vector3(north dot (los cross up), north dot up, north dot los)
        }
    }

    private object Strings : LayerStrings {
        override val northPole = "NP"
        override val southPole = "SP"
        override val zenith = "Z"
        override val nadir = "Nadir"
        override val north = "N"
        override val south = "S"
        override val east = "E"
        override val west = "W"
        override val ecliptic = "Ecliptic"

        override fun bodyName(body: SolarSystemBody) = body.name

        override fun tooFaintLabel(name: String) = name
    }

    private object NoSensors : OrientationSource {
        override val available = false

        override fun orientations(): Flow<Matrix3> = emptyFlow()

        override fun sensorPath(disableGyro: Boolean) = SensorPath.FUSED
    }

    private fun TestScope.wire(): Pair<MapViewModel, NorthPointRenderer> {
        val vm =
            MapViewModel(
                orientationSource = NoSensors,
                declinationSource = ZeroMagneticDeclinationSource,
                locations = flowOf(LocationController.DEFAULT_LOCATION),
                settings = settings,
                skySettings = SkySettings(settings),
                ephemeris = KeplerianEphemeris,
                timeFlow = times.map(::SkyTime),
                now = { SkyTime(times.value) },
                timeTravelTrip = trip,
                frameTicker =
                    object : FrameTicker {
                        override suspend fun awaitFrame(): Long {
                            delay(16)
                            return testScheduler.currentTime * 1_000_000L
                        }
                    },
            )
        val renderer = NorthPointRenderer()
        val binder = RenderBinder(renderer)
        binder.bindCamera(backgroundScope, vm.camera)
        binder.bindLayer(backgroundScope, HorizonLayer(flowOf(Strings), dispatcher)) {
            flowOf(true)
        }
        runCurrent()
        // Off the wall clock, as the scrubber is: a trip starts with its first tick.
        trip.value = TimeTravelTrip(DEPART, 1)
        times.value = DEPART
        runCurrent()
        return vm to renderer
    }

    /** Ticks [count] times, two hours apart, letting every collector run after each. */
    private fun TestScope.jump(count: Int) {
        for (i in 1..count) {
            times.value = DEPART + (2 * i).hours
            runCurrent()
        }
    }

    @Test
    fun `under the ground anchor the horizon holds still on screen as time jumps`() =
        runTest(dispatcher) {
            val (vm, renderer) = wire()
            try {
                assertThat(vm.timeTravelAnchor.value).isEqualTo(TimeTravelAnchor.GROUND)
                val start = renderer.northInCameraSpace.size
                jump(12)

                // From the state the trip began in: every tick reached the renderer.
                val held = renderer.northInCameraSpace.drop(start - 1)
                assertThat(held.size).isAtLeast(13)
                for (point in held) {
                    assertThat(point.distanceTo(held.first())).isLessThan(TOL)
                }
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun `under the sky anchor the horizon moves as time jumps`() =
        runTest(dispatcher) {
            val (vm, renderer) = wire()
            try {
                vm.setTimeTravelAnchor(TimeTravelAnchor.SKY)
                runCurrent()
                val before = renderer.northInCameraSpace.last()
                jump(1)

                assertThat(renderer.northInCameraSpace.last().distanceTo(before))
                    .isGreaterThan(0.1)
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    private companion object {
        val TIME = Instant.parse("2026-07-03T21:00:00Z")
        val DEPART = TIME + 1.minutes
        val VIEWPORT = Viewport(1080, 2400, 2.75f)
        const val TOL = 1e-9
    }
}
