/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

// Runs as an instrumented test on Android and on the iOS simulator: both must really draw.
@OptIn(ExperimentalTestApi::class, ExperimentalResourceApi::class)
class OffscreenRenderTest {
    private lateinit var renderer: OffscreenRenderer
    private lateinit var scope: CoroutineScope

    /** A host that is neither 1x density nor 1x font scale, to show neither reaches the image. */
    @Composable
    private fun Host(extra: @Composable () -> Unit = {}) {
        CompositionLocalProvider(LocalDensity provides Density(2.75f, fontScale = 1.6f)) {
            renderer = rememberOffscreenRenderer()
            scope = rememberCoroutineScope()
            Box(Modifier.size(40.dp).background(Color.White)) {
                OffscreenRenderHost(renderer)
                extra()
            }
        }
    }

    @Composable
    private fun TwoColours(onReady: () -> Unit) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(SPLIT_PX.dp).fillMaxHeight().background(Color.Red))
            Box(Modifier.fillMaxSize().background(Color.Blue))
        }
        LaunchedEffect(Unit) { onReady() }
    }

    @Test
    fun rendersAtTheRequestedPixelSizeWhateverTheHostDensity() =
        runComposeUiTest {
            assumeCaptureWorks()
            var density: Density? = null
            var png: ByteArray? = null
            var done = false
            setContent { Host() }
            scope.launch {
                png =
                    renderer.renderPng(WIDTH_PX, HEIGHT_PX, timeout = COLD_START) { onReady ->
                        density = LocalDensity.current
                        TwoColours(onReady)
                    }
                done = true
            }
            waitUntil(timeoutMillis = COLD_START_MS + 5_000) { done }

            assertEquals(Density(1f, 1f), density)
            val pixels =
                assertNotNull(
                    png,
                    "renderPng returned null",
                ).decodeToImageBitmap().toPixelMap()
            assertEquals(WIDTH_PX, pixels.width)
            assertEquals(HEIGHT_PX, pixels.height)
            assertEquals(Color.Red, pixels[0, 0])
            assertEquals(Color.Red, pixels[SPLIT_PX - 1, HEIGHT_PX - 1])
            assertEquals(Color.Blue, pixels[SPLIT_PX, 0])
            assertEquals(Color.Blue, pixels[WIDTH_PX - 1, HEIGHT_PX - 1])
            assertNull(renderer.request)
        }

    @Test
    fun backToBackRendersEachGetTheirOwnContent() =
        runComposeUiTest {
            assumeCaptureWorks()
            val pngs = mutableListOf<ByteArray?>()
            setContent { Host() }
            scope.launch {
                for (colour in listOf(Color.Red, Color.Blue)) {
                    pngs +=
                        renderer.renderPng(WIDTH_PX, HEIGHT_PX, timeout = COLD_START) { onReady ->
                            Box(Modifier.fillMaxSize().background(colour))
                            LaunchedEffect(Unit) { onReady() }
                        }
                }
            }
            waitUntil(timeoutMillis = 2 * COLD_START_MS + 5_000) { pngs.size == 2 }

            val (first, second) =
                pngs.map {
                    assertNotNull(
                        it,
                        "renderPng returned null: ${renderer.lastFailure?.stackTraceToString()}",
                    )
                }
            assertEquals(Color.Red, first.decodeToImageBitmap().toPixelMap()[0, 0])
            assertEquals(Color.Blue, second.decodeToImageBitmap().toPixelMap()[0, 0])
        }

    @Test
    fun returnsNullWhenContentIsNeverReady() =
        runComposeUiTest {
            var done = false
            var png: ByteArray? = ByteArray(0)
            setContent { Host() }
            scope.launch {
                png = renderer.renderPng(WIDTH_PX, HEIGHT_PX, timeout = 300.milliseconds) {}
                done = true
            }
            waitUntil(timeoutMillis = 5_000) { done }

            assertNull(png)
            assertNull(renderer.request)
        }

    @Test
    fun cancellingTheCallerEndsTheRender() =
        runComposeUiTest {
            lateinit var job: Job
            setContent { Host() }
            runOnIdle { job = scope.launch { renderer.renderPng(WIDTH_PX, HEIGHT_PX) {} } }
            waitUntil(timeoutMillis = 5_000) { renderer.request != null }
            job.cancel()
            waitUntil(timeoutMillis = 5_000) { job.isCompleted }

            assertTrue(job.isCancelled)
            assertNull(renderer.request)
        }

    @Test
    fun pendingRenderNeitherShowsNorMovesTheHost() =
        runComposeUiTest {
            var siblingAt: Offset? = null
            setContent {
                Host {
                    Box(
                        Modifier.size(
                            1.dp,
                        ).onGloballyPositioned { siblingAt = it.positionInRoot() },
                    )
                }
            }
            scope.launch {
                // Red everywhere and never ready, so it stays composed while we look.
                renderer.renderPng(WIDTH_PX, HEIGHT_PX) {
                    Box(Modifier.fillMaxSize().background(Color.Red))
                }
            }
            waitUntil(timeoutMillis = 5_000) { renderer.request != null }
            waitForIdle()

            assertEquals(Offset.Zero, assertNotNull(siblingAt))
            val screen = onRoot().captureToImage().toPixelMap()
            for (y in 0 until screen.height) {
                for (x in 0 until screen.width) {
                    assertTrue(screen[x, y] != Color.Red, "red at $x,$y")
                }
            }
        }

    private companion object {
        const val WIDTH_PX = 120
        const val HEIGHT_PX = 90
        const val SPLIT_PX = 50

        // The first capture on a slow software-GL emulator can outlast the 5 s default.
        const val COLD_START_MS = 30_000L
        val COLD_START = COLD_START_MS.milliseconds
    }
}
