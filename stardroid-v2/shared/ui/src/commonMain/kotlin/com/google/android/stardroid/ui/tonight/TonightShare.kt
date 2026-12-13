/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.google.android.stardroid.ui.tonight

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.google.android.stardroid.ui.common.OffscreenRenderer
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.share_text
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

private const val CARD_WIDTH_PX = 1080
private const val CARD_HEIGHT_PX = 1350

/**
 * What the platform supplies for sharing the Tonight card (share-object-card.md section 9a):
 * the localized home [link], the app's icon for the poster's footer (null leaves the slot out),
 * and [send], which opens the system share sheet with the PNG and the invitation text.
 * The sheet takes this as null when the share flag is off.
 */
class TonightShareAction(
    val link: String,
    val appIcon: (@Composable () -> Unit)?,
    val send: (png: ByteArray, text: String) -> Unit,
)

/**
 * Share is offered only with share data, which exists only when the location is known (the
 * card is image-only and carries live times), so it is hidden rather than shown dead without one.
 */
internal fun canShareTonight(
    state: TonightState?,
    action: TonightShareAction?,
): Boolean = action != null && state?.share != null

/** The pick arrives late; sharing waits for it rather than send the fallback hero. */
internal fun shareReady(state: TonightState?): Boolean = state?.pick != PickState.Loading

/** Renders the poster off-screen and hands it to the platform. */
internal class TonightSharer(
    private val renderer: OffscreenRenderer,
    private val action: TonightShareAction,
) {
    suspend fun share(state: TonightState): Boolean {
        val refs = shareCardImageRefs(state)
        val png =
            renderer.renderPng(CARD_WIDTH_PX, CARD_HEIGHT_PX) { onReady ->
                val images = rememberShareCardImages(refs)
                LaunchedEffect(images.ready) { if (images.ready) onReady() }
                ShareCardImage(state, action.link, images, action.appIcon)
            } ?: return false
        action.send(png, getString(Res.string.share_text, action.link))
        return true
    }
}

/** Tap state for the share button: one render at a time, and the button dims while it runs. */
internal class TonightShareButtonState(
    val busy: Boolean,
    val onClick: () -> Unit,
)

@Composable
internal fun rememberTonightShareButton(
    state: TonightState?,
    action: TonightShareAction?,
    renderer: OffscreenRenderer,
    onShare: () -> Unit,
): TonightShareButtonState? {
    if (action == null || !canShareTonight(state, action)) return null
    val scope = rememberCoroutineScope()
    val sharer = remember(renderer, action) { TonightSharer(renderer, action) }
    var busy by remember { mutableStateOf(false) }
    return TonightShareButtonState(busy = busy || !shareReady(state)) {
        val current = state
        if (!busy && current != null) {
            onShare()
            busy = true
            scope.launch {
                try {
                    sharer.share(current)
                } finally {
                    busy = false
                }
            }
        }
    }
}
