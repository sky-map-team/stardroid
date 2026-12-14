/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Renders a composable to PNG at a fixed pixel size without showing it (share-object-card.md §6,
 * §9a). Draws at `Density(1f)` with font scale 1, so 1.dp is 1 px and the image is the same on
 * every device whatever its density or the user's font size.
 *
 * Needs one [OffscreenRenderHost] for this renderer in the composition: the content is composed
 * there and recorded into a graphics layer that is never drawn to the screen.
 */
@Stable
class OffscreenRenderer internal constructor() {
    private val mutex = Mutex()
    internal var request by mutableStateOf<Request?>(null)
        private set

    // The last capture or encode failure, which renderPng otherwise reports only as null.
    internal var lastFailure: Throwable? = null
        private set

    /**
     * Composes [content] at [widthPx] x [heightPx], waits until it calls `onReady` (once its
     * images have loaded, say), and returns the PNG. Call `onReady` only after the state it
     * reports has been applied, as the capture follows the next draw. Null if [timeout] passes
     * first (which is also how a missing host shows), or capture or encoding fails. One render
     * runs at a time; a second call waits for the first, and [timeout] doesn't cover that wait.
     */
    suspend fun renderPng(
        widthPx: Int,
        heightPx: Int,
        timeout: Duration = DEFAULT_TIMEOUT,
        content: @Composable (onReady: () -> Unit) -> Unit,
    ): ByteArray? {
        require(widthPx > 0 && heightPx > 0) { "Size must be positive: ${widthPx}x$heightPx" }
        return mutex.withLock {
            val pending = Request(widthPx, heightPx, content)
            request = pending
            try {
                withTimeoutOrNull(timeout) {
                    pending.ready.await()
                    pending.captureAfterNextDraw()
                }?.let { withContext(Dispatchers.Default) { encodePng(it) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastFailure = e
                null
            } finally {
                request = null
            }
        }
    }

    internal class Request(
        val widthPx: Int,
        val heightPx: Int,
        val content: @Composable (onReady: () -> Unit) -> Unit,
    ) {
        val ready = CompletableDeferred<Unit>()

        // Read in the draw block, so bumping it forces a fresh recording after `ready`.
        var drawRequest by mutableIntStateOf(0)
        private var drawn: CompletableDeferred<GraphicsLayer>? = null

        suspend fun captureAfterNextDraw(): ImageBitmap {
            val next = CompletableDeferred<GraphicsLayer>()
            drawn = next
            drawRequest++
            return next.await().toImageBitmap()
        }

        fun onDrawn(layer: GraphicsLayer) {
            drawn?.complete(layer)
        }
    }

    companion object {
        val DEFAULT_TIMEOUT = 5.seconds
    }
}

@Composable
fun rememberOffscreenRenderer(): OffscreenRenderer = remember { OffscreenRenderer() }

/**
 * Where [renderer]'s content is composed. It takes no space and draws nothing, but a layout
 * that spaces its children (a `Column` with `spacedBy`) still spaces it, so put it in a `Box`.
 * Emits nothing while no render is pending.
 */
@Composable
fun OffscreenRenderHost(renderer: OffscreenRenderer) {
    val request = renderer.request ?: return
    // Keyed so a back-to-back render starts from fresh composition state and a fresh layer, not
    // the previous request's (its LaunchedEffect would never call the new request's onReady).
    key(request) {
        val layer = rememberGraphicsLayer()
        CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 1f)) {
            Box(
                Modifier
                    .clearAndSetSemantics {}
                    .layout { measurable, _ ->
                        val placeable =
                            measurable.measure(Constraints.fixed(request.widthPx, request.heightPx))
                        // Zero-sized to the parent, so the host's layout is untouched.
                        layout(0, 0) { placeable.place(0, 0) }
                    }.drawWithContent {
                        request.drawRequest
                        // Record only; never drawn to the canvas.
                        layer.record { this@drawWithContent.drawContent() }
                        request.onDrawn(layer)
                    },
            ) {
                request.content { request.ready.complete(Unit) }
            }
        }
    }
}

/** PNG bytes of [image], or null if encoding fails. Consumes [image]: don't use it afterwards. */
internal expect fun encodePng(image: ImageBitmap): ByteArray?
