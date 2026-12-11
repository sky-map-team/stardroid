/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.map

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimeTravelPlayerLayoutTest {
    private val player = 104.dp

    @Test
    fun noPlayerInRealTime() {
        for (collapsed in listOf(false, true)) {
            for (chromeShown in listOf(false, true)) {
                assertEquals(
                    TimeTravelPlayerForm.HIDDEN,
                    timeTravelPlayerForm(travelling = false, collapsed, chromeShown),
                )
            }
        }
    }

    @Test
    fun expandedWhileTravellingWithTheChromeUp() {
        assertEquals(
            TimeTravelPlayerForm.EXPANDED,
            timeTravelPlayerForm(travelling = true, collapsed = false, chromeShown = true),
        )
    }

    @Test
    fun chipWhenCollapsedOrTheChromeIsHidden() {
        for ((collapsed, chromeShown) in listOf(true to true, true to false, false to false)) {
            assertEquals(
                TimeTravelPlayerForm.CHIP,
                timeTravelPlayerForm(travelling = true, collapsed, chromeShown),
            )
        }
    }

    @Test
    fun shutterRestsOnTheBottomEdgeWithoutThePlayer() {
        assertEquals(16.dp, shutterBottomPadding(landscape = false))
        assertEquals(8.dp, shutterBottomPadding(landscape = true))
    }

    @Test
    fun shutterSitsAboveTheExpandedPlayer() {
        for (landscape in listOf(false, true)) {
            val shutter = shutterBottomPadding(landscape, player)
            assertTrue(shutter > playerBottomPadding(landscape) + player)
        }
    }

    @Test
    fun snackbarStaysAboveTheShutter() {
        for (landscape in listOf(false, true)) {
            for (height in listOf(0.dp, player)) {
                val shutterTop = shutterBottomPadding(landscape, height) + SHUTTER_SIZE
                val snackbar = snackbarBottomPadding(landscape, shutterShown = true, height)
                assertTrue(snackbar > shutterTop)
            }
        }
    }

    @Test
    fun snackbarClearsThePlayerWithoutAShutter() {
        // 16 under the player, 104 of player, 8 gap.
        assertEquals(128.dp, snackbarBottomPadding(landscape = false, shutterShown = false, player))
        assertEquals(16.dp, snackbarBottomPadding(landscape = false, shutterShown = false))
    }

    @Test
    fun arPanelReservesThePortraitShutterBand() {
        assertEquals(136.dp, arPanelBottomReserve(landscape = false))
        // 16 under the player, 104 of player, 8 gap, 56 of shutter, 12 clear.
        assertEquals(196.dp, arPanelBottomReserve(landscape = false, player))
    }

    @Test
    fun arPanelClearsTheLandscapePlayer() {
        assertEquals(8.dp, arPanelBottomReserve(landscape = true))
        assertEquals(120.dp, arPanelBottomReserve(landscape = true, player))
    }

    @Test
    fun landscapePlayerClearsTheActionColumn() {
        assertEquals(ACTION_COLUMN_CLEARANCE, playerSidePadding(landscape = true))
    }

    @Test
    fun onlyThePortraitPlayerPushesTheRailUp() {
        assertEquals(128.dp, railBottomReserve(landscape = false, player))
        assertEquals(0.dp, railBottomReserve(landscape = false, 0.dp))
        assertEquals(0.dp, railBottomReserve(landscape = true, player))
    }
}
