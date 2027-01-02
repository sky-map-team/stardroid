/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.google.android.stardroid.share.ShareBranding
import com.google.android.stardroid.share.ShareCompositor
import com.google.android.stardroid.share.ShareLayouts
import com.google.android.stardroid.share.release
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What [SkySharing] asks of the app around it. */
internal interface SkySharingHost {
    /** Settings' Sharing. Off, a picture is only saved, and nothing is offered for sending. */
    val sharingEnabled: Boolean
    val arModeOn: Boolean

    suspend fun captureMap(): ImageBitmap?

    suspend fun takeStill(): ImageBitmap?

    /** How dark the screen makes the camera: 0 is as shot, 1 black. */
    suspend fun cameraDim(): Double

    fun branding(): ShareBranding

    fun logShare()

    /** Shows the system share sheet and returns once it has gone; false if it couldn't show. */
    suspend fun send(image: ImageBitmap): Boolean

    suspend fun save(image: ImageBitmap): PhotoSave

    suspend fun showCaptureFailed()

    suspend fun showSaveResult(result: PhotoSave)
}

/**
 * The shutter, as Android's `MapRoute` has it: capture, let the user pick a layout, then send or
 * save it. Unlike Android, a picture that is sent isn't saved first: the share sheet offers that.
 */
internal class SkySharing(
    private val scope: CoroutineScope,
    private val compositor: ShareCompositor,
    private val host: SkySharingHost,
) {
    /** The choice on offer, while the layout sheet is up. */
    var layouts by mutableStateOf<ShareLayouts?>(null)
        private set

    var capturing by mutableStateOf(false)
        private set

    private var delivering by mutableStateOf(false)

    /** From the shutter until the picture has gone, which an announcement mustn't interrupt. */
    val inProgress: Boolean get() = capturing || layouts != null || delivering

    private var delivery: Job? = null

    fun start(timeLabel: String?) {
        if (inProgress) return
        capturing = true
        if (host.sharingEnabled) host.logShare()
        // Not in a finally: a scope cancelled before the body starts never runs it.
        scope.launch { capture(timeLabel) }.invokeOnCompletion { capturing = false }
    }

    private suspend fun capture(timeLabel: String?) {
        val map = host.captureMap()
        var still: ImageBitmap? = null
        var branding: ShareBranding? = null
        try {
            still = if (map != null && host.arModeOn) host.takeStill() else null
            when {
                map == null -> reportFailure()
                still != null -> {
                    branding = host.branding()
                    offer(
                        compositor.arLayouts(map, still, host.cameraDim(), branding, timeLabel),
                    )
                }
                // The map alone is only worth sending, not saving as a photo.
                host.sharingEnabled -> {
                    branding = host.branding()
                    val image = compositor.mapOnly(map, branding, timeLabel)
                    try {
                        if (!host.send(image)) reportFailure()
                    } finally {
                        image.release()
                    }
                }
                else -> reportFailure()
            }
        } finally {
            map?.release()
            still?.release()
            branding?.icon?.release()
        }
    }

    // On its own: showing a message waits until it goes, and the shutter shouldn't.
    private fun reportFailure() {
        scope.launch { host.showCaptureFailed() }
    }

    private fun offer(composed: ShareLayouts) {
        // Turned off meanwhile (a toggle, heat): nothing left to choose for.
        if (host.arModeOn) layouts = composed else composed.release()
    }

    fun pick(image: ImageBitmap) {
        // Before the layouts go, so inProgress has no gap.
        delivering = true
        layouts = null
        delivery =
            scope.launch {
                // Settings can't change while the sheet is up, so this is what its title said.
                if (host.sharingEnabled) {
                    if (!host.send(image)) reportFailure()
                } else {
                    // A save under way finishes even if this screen goes.
                    val result = withContext(NonCancellable) { host.save(image) }
                    scope.launch { host.showSaveResult(result) }
                }
            }
        delivery?.invokeOnCompletion { delivering = false }
    }

    fun dismiss() {
        layouts = null
    }

    // Not before the sheet that draws them has gone, and not while one is being written out.
    fun onSheetGone(shown: ShareLayouts) {
        // Only covered by a page: it comes back with the same pictures.
        if (layouts === shown) return
        // Not launched: the scope may be gone with the screen.
        val sending = delivery ?: return shown.release()
        sending.invokeOnCompletion { shown.release() }
    }
}

private fun ShareLayouts.release() {
    overlay.release()
    sideBySide.release()
}
