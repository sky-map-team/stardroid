/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** A rectangle in root pixels. */
internal data class EdgeRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val isEmpty: Boolean get() = right <= left || bottom <= top
}

/**
 * How far above the container's bottom a chip centred on [chipLeft]..[chipRight] must sit to
 * clear what owns the bottom edge: the highest of [owners] that overlaps it sideways and ends in
 * the container's lowest quarter, plus [gapPx]. Never less than [floorPx] (the resting place
 * with nothing there). Owners elsewhere, such as a column centred on the side edge, don't count.
 */
internal fun chipBottomOffsetPx(
    container: EdgeRect,
    chipLeft: Float,
    chipRight: Float,
    owners: Collection<EdgeRect>,
    floorPx: Float,
    gapPx: Float,
): Float {
    val zoneTop = container.bottom - (container.bottom - container.top) * BOTTOM_ZONE_FRACTION
    val clearance =
        owners
            .filter {
                !it.isEmpty && it.right > chipLeft && it.left < chipRight && it.bottom > zoneTop
            }
            .maxOfOrNull { container.bottom - it.top }
    return if (clearance == null) floorPx else maxOf(floorPx, clearance + gapPx)
}

private const val BOTTOM_ZONE_FRACTION = 0.25f

/**
 * What currently owns the bottom edge of the map: the controls and notices that the search chip
 * has to sit above. Each reports its real bounds with [claimsBottomEdge], so the chip follows
 * wherever the layout puts them rather than a hard-coded inset. To make something else stack
 * under the chip (the time-travel player, once it moves to the bottom), add that modifier.
 */
@Stable
class BottomEdgeTracker {
    private val claims = mutableStateMapOf<Any, EdgeRect>()

    internal val owners: Collection<EdgeRect> get() = claims.values

    internal fun claim(
        key: Any,
        rect: EdgeRect,
    ) {
        if (claims[key] != rect) claims[key] = rect
    }

    internal fun release(key: Any) {
        claims.remove(key)
    }
}

/** Reports this element's bounds to [tracker], while it is composed; null reports nothing. */
@Composable
internal fun Modifier.claimsBottomEdge(tracker: BottomEdgeTracker?): Modifier {
    if (tracker == null) return this
    val key = remember { Any() }
    DisposableEffect(tracker, key) { onDispose { tracker.release(key) } }
    return onGloballyPositioned {
        val b = it.boundsInRoot()
        tracker.claim(key, EdgeRect(b.left, b.top, b.right, b.bottom))
    }
}

/**
 * Places [content] centred at the bottom of the container, above whatever [tracker] says owns
 * the edge, and above the navigation bar when nothing does. It is not part of the chrome, so it
 * stays when the chrome hides.
 */
@Composable
internal fun BoxScope.AboveBottomEdge(
    tracker: BottomEdgeTracker,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var container by remember { mutableStateOf(EdgeRect(0f, 0f, 0f, 0f)) }
    var contentWidthPx by remember { mutableIntStateOf(0) }
    val navBarPx = WindowInsets.navigationBars.getBottom(density)
    val offsetPx =
        with(density) {
            val centre = (container.left + container.right) / 2f
            chipBottomOffsetPx(
                container = container,
                chipLeft = centre - contentWidthPx / 2f,
                chipRight = centre + contentWidthPx / 2f,
                owners = tracker.owners,
                floorPx = navBarPx + RESTING_GAP.toPx(),
                gapPx = OWNER_GAP.toPx(),
            )
        }
    Box(
        Modifier.matchParentSize().onGloballyPositioned {
            val b = it.boundsInRoot()
            container = EdgeRect(b.left, b.top, b.right, b.bottom)
        },
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = with(density) { offsetPx.toDp() }),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.onSizeChanged { contentWidthPx = it.width }) { content() }
        }
    }
}

private val RESTING_GAP = 18.dp
private val OWNER_GAP = 8.dp
