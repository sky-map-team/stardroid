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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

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
 * the container's lowest quarter, or rests on one that does, plus [gapPx]. Never less than
 * [floorPx] (the resting place with nothing there). Owners elsewhere, such as a column centred
 * on the side edge, don't count.
 *
 * The resting rule matters on a short screen, where a pile (a snackbar on the time-travel player)
 * rises out of the lowest quarter.
 */
internal fun chipBottomOffsetPx(
    container: EdgeRect,
    chipLeft: Float,
    chipRight: Float,
    owners: Collection<EdgeRect>,
    floorPx: Float,
    gapPx: Float,
): Float {
    var reach = container.bottom - (container.bottom - container.top) * BOTTOM_ZONE_FRACTION
    val unplaced =
        owners
            .filter { !it.isEmpty && it.right > chipLeft && it.left < chipRight }
            .toMutableList()
    var pileTop: Float? = null
    while (true) {
        val joined = unplaced.filter { it.bottom > reach }
        if (joined.isEmpty()) break
        unplaced.removeAll(joined)
        val top = minOf(pileTop ?: Float.MAX_VALUE, joined.minOf { it.top })
        pileTop = top
        reach = minOf(reach, top - STACKED_TOLERANCE_GAPS * gapPx)
    }
    return pileTop?.let { maxOf(floorPx, container.bottom - it + gapPx) } ?: floorPx
}

/** How far above the pile an owner's bottom may be and still rest on it, in [gapPx]s. */
private const val STACKED_TOLERANCE_GAPS = 2f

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

/**
 * Reports this element's bounds to [tracker] while it is attached; null reports nothing.
 * A node, not a composable effect, so the claim is released when the element detaches even if the
 * code that built the modifier is still composed (e.g. the snackbar host).
 */
internal fun Modifier.claimsBottomEdge(tracker: BottomEdgeTracker?): Modifier =
    if (tracker == null) this else this then ClaimsBottomEdgeElement(tracker)

private data class ClaimsBottomEdgeElement(
    val tracker: BottomEdgeTracker,
) : ModifierNodeElement<ClaimsBottomEdgeNode>() {
    override fun create() = ClaimsBottomEdgeNode(tracker)

    override fun update(node: ClaimsBottomEdgeNode) {
        if (node.tracker !== tracker) {
            node.tracker.release(node)
            node.tracker = tracker
        }
    }
}

private class ClaimsBottomEdgeNode(
    var tracker: BottomEdgeTracker,
) : Modifier.Node(),
    GlobalPositionAwareModifierNode {
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val b = coordinates.boundsInRoot()
        tracker.claim(this, EdgeRect(b.left, b.top, b.right, b.bottom))
    }

    override fun onDetach() {
        tracker.release(this)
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
    val navBarPx = WindowInsets.navigationBars.getBottom(density)
    val floorPx = navBarPx + with(density) { RESTING_GAP.toPx() }
    val gapPx = with(density) { OWNER_GAP.toPx() }
    Box(
        Modifier
            .matchParentSize()
            .onGloballyPositioned {
                val b = it.boundsInRoot()
                container = EdgeRect(b.left, b.top, b.right, b.bottom)
            },
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp)
                // Offset in the layout phase: claims and the chip's width change every frame of
                // an animation, and none of that needs to recompose.
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val centre = (container.left + container.right) / 2f
                    val lift =
                        chipBottomOffsetPx(
                            container = container,
                            chipLeft = centre - placeable.width / 2f,
                            chipRight = centre + placeable.width / 2f,
                            owners = tracker.owners,
                            floorPx = floorPx,
                            gapPx = gapPx,
                        )
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, -lift.roundToInt())
                    }
                },
        ) { content() }
    }
}

private val RESTING_GAP = 18.dp
private val OWNER_GAP = 8.dp
