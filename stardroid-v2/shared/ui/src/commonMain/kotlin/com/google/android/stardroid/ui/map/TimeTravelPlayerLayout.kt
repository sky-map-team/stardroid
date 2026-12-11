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
 * The expanded player rides the chrome, so hiding the controls (or searching, which hides them)
 * leaves the chip: travel is never without a status indicator.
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

/** Clears the portrait action row; in landscape the actions are off to the side. */
internal fun playerBottomPadding(landscape: Boolean): Dp = if (landscape) 8.dp else 64.dp

/** Each side of the player. In landscape both clear the action column, keeping it centred. */
internal fun playerSidePadding(landscape: Boolean): Dp =
    if (landscape) ACTION_COLUMN_CLEARANCE else 8.dp

/**
 * Above the expanded player; otherwise clear of the portrait action row while the chrome is up,
 * and low once it is hidden.
 */
internal fun shutterBottomPadding(
    landscape: Boolean,
    chromeShown: Boolean,
    playerHeight: Dp = 0.dp,
): Dp =
    when {
        playerHeight > 0.dp -> playerBottomPadding(landscape) + playerHeight + STACK_GAP
        landscape -> 8.dp
        chromeShown -> 68.dp
        else -> 16.dp
    }

/** Keeps snackbars above the shutter, the player and the action row. */
internal fun snackbarBottomPadding(
    landscape: Boolean,
    chromeShown: Boolean,
    shutterShown: Boolean,
    playerHeight: Dp = 0.dp,
): Dp =
    when {
        shutterShown ->
            shutterBottomPadding(landscape, chromeShown, playerHeight) + SHUTTER_SIZE + STACK_GAP
        playerHeight > 0.dp -> playerBottomPadding(landscape) + playerHeight
        else -> 56.dp
    }

/**
 * Room kept below the AR panel. In portrait that is the shutter's band, wherever the player has
 * pushed it; in landscape the panel sits over the action column, which is usually taller than
 * the player.
 */
internal fun arPanelBottomReserve(
    landscape: Boolean,
    actionColumnReserve: Dp,
    playerHeight: Dp = 0.dp,
): Dp =
    if (landscape) {
        if (playerHeight > 0.dp) {
            maxOf(actionColumnReserve, playerBottomPadding(true) + playerHeight + STACK_GAP)
        } else {
            actionColumnReserve
        }
    } else {
        shutterBottomPadding(false, chromeShown = true, playerHeight) + SHUTTER_SIZE + 12.dp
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

/** Landscape right inset that clears the action column: 8 dp edge + 48 dp button + 8 dp gap. */
internal val ACTION_COLUMN_CLEARANCE: Dp = 64.dp

private val STACK_GAP: Dp = 8.dp
