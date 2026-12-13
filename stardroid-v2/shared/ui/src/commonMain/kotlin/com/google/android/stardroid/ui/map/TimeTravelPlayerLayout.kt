/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Where the time-travel player sits and what has to move out of its way (time-travel.md, Part 4).
// Every height here is measured up from the bottom inset; a `playerHeight` of 0 means the
// expanded player isn't up.

internal enum class TimeTravelPlayerForm {
    HIDDEN,

    /** The time readout alone, at top centre. */
    CHIP,

    /** The full controls, at the bottom. */
    EXPANDED,
}

/**
 * The expanded player rides the chrome, so hiding the controls leaves the chip: travel is never without a status indicator.
 */
internal fun timeTravelPlayerForm(
    travelling: Boolean,
    collapsed: Boolean,
    chromeShown: Boolean,
): TimeTravelPlayerForm =
    when {
        !travelling -> TimeTravelPlayerForm.HIDDEN
        collapsed || !chromeShown -> TimeTravelPlayerForm.CHIP
        else -> TimeTravelPlayerForm.EXPANDED
    }

/**
 * The bottom edge's resting gap, for the player and for the shutter when the player isn't up.
 * The action column is centred on the right edge, so nothing else sits below them.
 */
internal fun playerBottomPadding(landscape: Boolean): Dp = if (landscape) 8.dp else 16.dp

/** Each side of the player. In landscape both clear the action column, keeping it centred. */
internal fun playerSidePadding(landscape: Boolean): Dp =
    if (landscape) ACTION_COLUMN_CLEARANCE else 8.dp

/**
 * The portrait shutter: above the expanded player, otherwise on the bottom edge. In landscape the
 * shutter sits beside the action column instead, under the right thumb of a two-handed grip.
 */
internal fun shutterBottomPadding(
    landscape: Boolean,
    playerHeight: Dp = 0.dp,
): Dp =
    if (playerHeight > 0.dp) {
        playerBottomPadding(landscape) + playerHeight + STACK_GAP
    } else {
        playerBottomPadding(landscape)
    }

/** Keeps snackbars above the shutter and the player. */
internal fun snackbarBottomPadding(
    landscape: Boolean,
    shutterShown: Boolean,
    playerHeight: Dp = 0.dp,
): Dp =
    when {
        shutterShown && !landscape ->
            shutterBottomPadding(false, playerHeight) + SHUTTER_SIZE + STACK_GAP
        playerHeight > 0.dp -> playerBottomPadding(landscape) + playerHeight + STACK_GAP
        else -> 16.dp
    }

/**
 * Room kept below the AR panel: in portrait the shutter's band, wherever the player has pushed
 * it; in landscape the shutter, centred beside the action column where a panel that has stepped
 * left of the column would reach it, and the player below that. [chromeHeight] is the height the
 * panel and the shutter are both centred in.
 */
internal fun arPanelBottomReserve(
    landscape: Boolean,
    playerHeight: Dp = 0.dp,
    chromeHeight: Dp = 0.dp,
): Dp =
    if (landscape) {
        val belowShutterTop = chromeHeight / 2 + SHUTTER_SIZE / 2 + STACK_GAP
        if (playerHeight > 0.dp) {
            maxOf(belowShutterTop, playerBottomPadding(true) + playerHeight + STACK_GAP)
        } else {
            maxOf(belowShutterTop, 8.dp)
        }
    } else {
        maxOf(
            AR_PANEL_BOTTOM_RESERVE,
            shutterBottomPadding(false, playerHeight) + SHUTTER_SIZE + 12.dp,
        )
    }

/** Room kept below the layer rail, which a full-width portrait player would otherwise reach. */
internal fun railBottomReserve(
    landscape: Boolean,
    playerHeight: Dp,
): Dp =
    if (landscape || playerHeight <= 0.dp) {
        0.dp
    } else {
        playerBottomPadding(false) + playerHeight + STACK_GAP
    }

internal val SHUTTER_SIZE: Dp = 56.dp

/** Right inset that clears the action column: 8 dp edge + 48 dp button + 8 dp gap. */
internal val ACTION_COLUMN_CLEARANCE: Dp = 64.dp

/** Portrait room kept below the AR panel when the player isn't up. */
private val AR_PANEL_BOTTOM_RESERVE: Dp = 136.dp

private val STACK_GAP: Dp = 8.dp
